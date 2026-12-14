# ADR-006: Sessão por cookie HttpOnly com JWT RS256 e refresh rotativo (Hub por cargo)

> **Status:** Aceito
> **Data:** 2026-12-10
> **Autor:** Desenvolvedor (Fase 1 do plano `hub-fitoherb`), a partir do plano v3 aprovado
> **Regras:** `business_rules/hub.md` (P-500 a P-510) · **Contrato:** `api_contracts/auth.md`

---

## 1. Contexto do Problema
- O hub em `fitoherb.com.br/admin` abre serviços em subdomínios (`dashboard.`, `catalogo.`, `vendedor.`) que precisam saber quem é o usuário e qual o cargo.
- Com HS256, quem valida o token também consegue emiti-lo: compartilhar o segredo com os serviços permitiria forjar um ADMIN.
- O token ia para um cookie legível por JavaScript no frontend (viola `security-anti-patterns`), e o backend gravava `fitoherb_jwt` sem `Secure`/`SameSite`.
- `POST /auth/refresh` aceitava JWT expirado de qualquer idade: um token vazado podia ser renovado para sempre.

## 2. Decisão Arquitetural
1. **Token de acesso JWT RS256** com `kid`, validade de 30 dias (`auth.access-token-ttl=30d`), claims `iss` (`AUTH_ISSUER`), `aud=fitoherb`, `sub` (e-mail), `name`, `role` e `cod_vendedor` (só SELLER). Chave privada só no backend (`AUTH_JWT_PRIVATE_KEY`, PEM PKCS#8); pública em `GET /.well-known/jwks.json` (cache 300 s). Sem chave a aplicação não sobe em nenhum perfil, exceto `dev` e `test` (par efêmero) — falha fechada (S-07); em QA isso também evita pares diferentes por instância do Cloud Run.
2. **Cookies:** `fh_access` (JWT; `HttpOnly; Secure; SameSite=Lax; Path=/; Domain=AUTH_COOKIE_DOMAIN`) e `fh_refresh` (opaco; host-only da API; `HttpOnly; Secure; SameSite=Strict; Path=/auth`). O refresh nunca chega aos subdomínios.
3. **Refresh rotativo** na tabela `refresh_tokens`: só o hash SHA-256 é gravado; uso único; a família (um login) tem expiração absoluta de 30 dias (`auth.refresh.remember-me-ttl=30d` e `auth.refresh.session-ttl=30d`); reapresentar um refresh já usado revoga a família inteira. `/auth/refresh` lê só o cookie de refresh — JWT nunca renova. Linha travada (`SELECT … FOR UPDATE`) para duas renovações simultâneas não passarem.
4. **CSRF:** com sessão por cookie, `POST/PUT/PATCH/DELETE` exigem `X-Requested-With: XMLHttpRequest` (header customizado obriga preflight CORS, que só libera a allowlist). Isentos: `/auth/login`, `X-API-Key` e `X-Sync-Scheduler-Token`. Com cookie de sessão presente, `Authorization` não dispensa o header (S-06: a proteção não depende só da configuração de CORS).
5. **Transição (1 release):** o filtro aceita `Authorization: Bearer`; o backend aceita JWT HS256 antigo ainda não expirado (flag `AUTH_ACCEPT_LEGACY_HS256`), só com `JWT_SECRET` de ambiente com ≥ 32 bytes e diferente do antigo padrão público; `LoginRes.token` continua no corpo, marcado como depreciado.
6. **Autorização:** o papel efetivo é o campo `role` do banco. A matriz `HubPermissions` (enum `HubService`) é a fonte única dos serviços exibidos pelo hub (`GET /auth/me`). As regras `@PreAuthorize` existentes não foram alteradas.

## 3. Alternativas Consideradas
1. **Ticket de uso único na URL (plano v1):** desnecessário com todos os serviços sob `fitoherb.com.br`; expõe credencial em URL e histórico.
2. **Manter HS256 e distribuir o segredo:** qualquer serviço comprometido emitiria tokens de ADMIN.
3. **Token double-submit para CSRF:** exigiria cookie legível por JS e sincronização entre subdomínios; o header customizado + CORS restrito + `SameSite` resolve com menos partes móveis.
4. **Refresh deslizante (cada rotação estende o prazo):** sessão infinita na prática; preferida a expiração absoluta da família.

## 4. Consequências e Trade-offs
- **Pontos Positivos:**
  - Serviços validam o token só com a chave pública; nenhum segredo copiado.
  - Logout de verdade (revogação no banco) e detecção de roubo de refresh.
  - Token fora do alcance de JavaScript.
- **Pontos Negativos / Débito Técnico Aceito:**
  - Rotação estrita: duas abas renovando ao mesmo tempo com o mesmo refresh derrubam a sessão (a segunda vê reuso). O frontend deve serializar o refresh (o interceptor atual já faz isso com `isRefreshing`).
  - Depende do domain mapping `api.fitoherb.com.br` (Fase 0); sem ele o cookie é de terceiro e o Safari bloqueia.
  - JWKS publica só a chave atual: trocar a chave derruba os access tokens vigentes (validade de 30 dias). Rotação sem corte exigirá publicar também a chave anterior.
  - Bearer, HS256 e `LoginRes.token` devem ser removidos na release seguinte (pendência registrada).
  - Com a isenção de CSRF por `Authorization` removida (S-06), o frontend antigo (Bearer sem `X-Requested-With`) recebe 403 em escritas quando o navegador também enviar o cookie de sessão — reforça o gate de release (§4.1).
  - Vendedores já cadastrados não têm `cod_vendedor`; o ADMIN precisa preenchê-lo.

### 4.1 Gate de release (bloqueante)
A Fase 1 **não pode ir para produção nem para QA sozinha**. Ela só é publicada junto com:
1. **Fase 0:** `api.fitoherb.com.br` e `api-qa.fitoherb.com.br` mapeados no Cloud Run, e pares RS256 distintos de produção e de QA no Secret Manager, injetados como `AUTH_JWT_PRIVATE_KEY`/`AUTH_JWT_KEY_ID`, junto com `AUTH_ISSUER` e `AUTH_COOKIE_DOMAIN`;
2. **Fase 2 do frontend-v2:** cliente com `withCredentials`, `X-Requested-With` e o campo `codVendedor` no cadastro de usuários.

**Motivo:** com o frontend atual (API em `*.run.app`, ou seja, cross-site), o `fh_refresh` (`SameSite=Strict`) não acompanha o `/auth/refresh`. A sessão cai a cada 15 min, e cadastrar ou editar um SELLER responde 400 (o `codVendedor` passou a ser obrigatório). Ordem de deploy: Fase 0 → backend + frontend na mesma janela → validação da Fase 6.
