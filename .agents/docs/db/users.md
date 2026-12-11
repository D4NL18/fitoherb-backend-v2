# Documentação de Banco de Dados: Usuários e Sessão (Hub por cargo)

> **Localização:** `.agents/docs/db/users.md` · complementa `db/user.md` (estrutura base de `users`).
> **Responsável:** DBA (embutido no Desenvolvedor da Fase 1) · **Regras:** `business_rules/hub.md` (P-500…P-510)

---

## 1. Visão Geral do Módulo
- **Domínio de Negócio:** Identidade e acesso (Usuário, Cargo, Vendedor, Sessão).
- **Propósito:** vincular o Usuário de cargo `SELLER` ao seu código de vendedor no ERP (`cod_vendedor`) e guardar a sessão renovável (refresh token rotativo) de forma revogável.
- **Mecanismo de Persistência:** PostgreSQL (Supabase em produção/QA).

### 1.1 Como o schema é versionado neste repositório
O repositório **não usa Flyway nem Liquibase**. O schema é mantido por:
1. `spring.jpa.hibernate.ddl-auto=update` (cria tabelas e colunas novas a partir das entidades; nunca remove);
2. DDL idempotente em `infra/config/DatabaseConstraintInitializer` (`ApplicationRunner`), para o que o Hibernate não expressa (índice parcial, `CHECK`).

**Trava anti-perda:** os comandos do hub ficam na lista `HUB_SCHEMA_STATEMENTS` e cada um passa por `assertAdditive(sql)` antes de executar. Qualquer comando com `DROP`, `TRUNCATE`, `DELETE`, `UPDATE`, `ALTER COLUMN` ou `RENAME` é bloqueado (`IllegalStateException`) e não chega ao banco. Testado em `DatabaseConstraintInitializerTest`.

---

## 2. Estrutura de Tabelas

### 2.1. Tabela `users` — coluna nova

| Coluna | Tipo | Nulo? | Padrão | Descrição / Regra |
| :--- | :--- | :--- | :--- | :--- |
| `cod_vendedor` | `VARCHAR(20)` | `NULL` | `NULL` | Código do vendedor no ERP. Obrigatório para `SELLER`, proibido nos demais (P-508). Formato `^[A-Za-z0-9]{1,20}$`. |

#### Constraints & Índices
- **Unique parcial:** `uk_users_cod_vendedor` → `CREATE UNIQUE INDEX ... ON users (cod_vendedor) WHERE cod_vendedor IS NOT NULL`. Também serve de índice de busca por código.
- **Unique sem diferenciar maiúsculas (S-05):** `uk_users_cod_vendedor_upper` → `ON users (UPPER(cod_vendedor)) WHERE cod_vendedor IS NOT NULL`. A aplicação grava o código já normalizado (`strip` + maiúsculas).
- **Check:** `users_cod_vendedor_role_check` → `CHECK (cod_vendedor IS NULL OR role = 2)` criado com `NOT VALID` (não reprocessa linhas antigas; barra gravações novas). `role` é persistido como ordinal (`ADMIN=0`, `USER=1`, `SELLER=2`), como já fazia `users_role_check`.
- A obrigatoriedade para `SELLER` **não** está no banco (vendedores já cadastrados não têm código): é garantida pela Bean Validation em `RegisterReq`/`UserReq`. O ADMIN deve preencher o código dos vendedores existentes na próxima edição.
- Auditoria: a mudança do código fica em `updated_at`/`updated_by` (auditoria JPA já existente).

#### Migração aplicada (idempotente, aditiva)
```sql
ALTER TABLE public.users ADD COLUMN IF NOT EXISTS cod_vendedor VARCHAR(20);
CREATE UNIQUE INDEX IF NOT EXISTS uk_users_cod_vendedor ON public.users (cod_vendedor) WHERE cod_vendedor IS NOT NULL;
CREATE UNIQUE INDEX IF NOT EXISTS uk_users_cod_vendedor_upper ON public.users (UPPER(cod_vendedor)) WHERE cod_vendedor IS NOT NULL;
-- CHECK NOT VALID criado só se ainda não existir (bloco DO)
```
Rollback: a coluna é nullable e ignorada pela versão anterior do código; não é preciso remover nada para voltar uma versão.

---

### 2.2. Tabela `refresh_tokens` (nova, criada pelo Hibernate a partir de `entities/RefreshToken`)
- **Descrição de Negócio:** cada linha é um refresh token emitido para uma Sessão. Tokens da mesma Sessão (login → rotações) compartilham a `family_id` (P-504).

| Coluna | Tipo | Nulo? | Padrão | Descrição / Regra |
| :--- | :--- | :--- | :--- | :--- |
| `id` | `VARCHAR(255)` (UUID) | `NOT NULL` | gerado pela JPA | PK |
| `user_id` | `VARCHAR(255)` | `NOT NULL` | — | FK `users(id)` **`ON DELETE CASCADE`** (excluir o Usuário encerra as sessões dele) |
| `token_hash` | `VARCHAR(64)` | `NOT NULL` | — | SHA-256 (hex) do valor do cookie. **O valor em claro nunca é gravado.** Único. |
| `family_id` | `VARCHAR(36)` | `NOT NULL` | — | Agrupa as rotações de um login |
| `remember_me` | `BOOLEAN` | `NOT NULL` | — | Define se o cookie é persistente (30 dias) ou de sessão |
| `created_at` | `TIMESTAMPTZ` | `NOT NULL` | — | Emissão |
| `expires_at` | `TIMESTAMPTZ` | `NOT NULL` | — | Expiração **absoluta da família** (não é estendida na rotação): 30 dias com lembrar-me, 12 h sem |
| `revoked_at` | `TIMESTAMPTZ` | `NULL` | — | Preenchido na rotação (uso único), no logout ou na revogação da família por reuso |

#### Índices
- `uk` em `token_hash` (busca do refresh apresentado, com `SELECT ... FOR UPDATE` para impedir duas rotações simultâneas).
- `idx_refresh_tokens_family_id` (revogação da família), `idx_refresh_tokens_user_id` (FK), `idx_refresh_tokens_expires_at` (limpeza).

#### Retenção
Job `RefreshTokenService.deleteExpired` (cron `auth.refresh.cleanup-cron`, padrão 03:30) remove linhas expiradas há mais de 7 dias.

#### Migração
Tabela nova: criada por `ddl-auto=update` na primeira subida. Nenhuma tabela existente é alterada. Rollback: a versão anterior ignora a tabela.
