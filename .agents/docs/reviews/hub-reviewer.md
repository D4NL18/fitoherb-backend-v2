# Parecer do Reviewer: Hub por cargo, Fase 1 (fitoherb-backend-v2)

> **Etapa:** 4 (Quality Gate) · **Branch:** `feat/hub-por-cargo` · **Escopo:** `origin/main..HEAD`, 7 commits (`1a71618` a `51cfd27`)
> **Referências:** `../../../.agents/docs/api_contracts/auth-hub.md` (contrato compartilhado), `../../../.agents/docs/tasks/hub-fitoherb.md` (Fase 1), `C:/Users/danie/.claude/rules/`
> **Data:** 2026-12-11

## Veredito: REPROVADO

O código está bem estruturado e o build passa. A reprovação vem de **um único achado bloqueante**, e ele não pede mudança de código. A Fase 1 quebra o frontend que está hoje em produção se for publicada sozinha, e nenhum artefato da branch registra essa restrição de deploy. O próprio plano mostra `Fase 1 ─► Fase 2`, o que sugere deploys em sequência. A regra do usuário diz que o login e os endpoints atuais não podem quebrar.

---

## 1. Verificação executada

| Item | Resultado |
|---|---|
| `./gradlew clean build` (Postgres local) | **BUILD SUCCESSFUL**: 366 testes, 0 falhas, 0 erros, 0 ignorados |
| Arquivos fora de `src/` e `.agents/docs/` | nenhum (sem documentação na raiz) |
| Conventional Commits + `P-XXX` | 7/7 conformes; `feat(auth)!` com rodapé `BREAKING CHANGE` e instruções de migração |
| `@PreAuthorize` removidas ou alteradas | 0 linhas removidas (48 anotações nos controllers, intactas) |
| `ApiKeyAuthenticationFilter` / `SyncSchedulerAuthFilter` | mesma ordem relativa na chain; `CsrfHeaderFilter` entra antes deles e isenta os dois headers; cobertos por `ApiKeyAuthenticationFilterTest`, `SecurityFilterTest$SyncSchedulerAuthFilterTests` e `CsrfHeaderFilterTest` |
| Consumidores que validam HS256 (ai, sales-predictor, catálogo) | nenhum em `origin/main\|master`, então a troca para RS256 não os quebra |

---

## 2. Achado bloqueante

### B1. A Fase 1 publicada sozinha quebra o frontend atual (`fitoherb-frontend-v2@origin/master`), e a branch não registra essa restrição de deploy

**Evidência (cliente atual):**
- `environment.ts` / `environment.qa.ts` apontam a API para `*.run.app`, que é **cross-site** em relação a `fitoherb.com.br`.
- O `auth.interceptor.ts` manda `Authorization: Bearer <fitoherb_token>` e, em 401, chama `POST /auth/refresh`.

**Efeitos com este backend:**
1. **Sessão cai a cada 15 min.** `AuthProperties.java:17` faz o access token passar de 2 h para 15 min. O `/auth/refresh` agora só aceita o cookie `fh_refresh` (`AuthController.java`, método `refresh`). Esse cookie é `SameSite=Strict` e não acompanha a chamada cross-site para `run.app`. O refresh volta 401 e o interceptor manda o usuário para `/login`. Antes, o refresh aceitava o JWT expirado e a sessão continuava. Se o usuário estiver no meio de um formulário, perde o que digitou.
2. **Cadastro e edição de SELLER passam a responder 400.** `CodVendedorCompativelComCargoValidator.java:21` torna `codVendedor` obrigatório para SELLER em `RegisterReq` e em `UserReq`. O admin atual (`admin.component.ts`, `UserReq.interface.ts`) não envia esse campo. Com isso, editar qualquer vendedor já cadastrado ou criar um novo falha até a Fase 2 sair.

As duas mudanças são exigidas pelo plano (P-505 e P-508), então o código está certo. O que falta é a **restrição de release**. O ADR-006 (`ADR-006-sessao-cookie-rs256.md:37`) cita só a dependência do domínio `api.` e não diz que o frontend atual quebra.

**Correção (só documentação, sem código):**
- Em `.agents/docs/adr/ADR-006-sessao-cookie-rs256.md` §4 (Pontos Negativos), acrescentar um **"Gate de release"**. A Fase 1 só pode ir para QA ou produção **junto** com a Fase 0 (`api.`/`api-qa.` mapeados, chaves RS256 de prod **e de QA** no Secret Manager) e a Fase 2 do frontend (já apontando para `api.` e enviando `X-Requested-With` e `codVendedor`). Registrar também os dois efeitos acima caso o backend saia sozinho.
- Repetir o gate no `.agents/docs/business_rules/hub.md` (P-503 e P-508) e na descrição do PR.
- Commit `docs(auth): [P-503] registra gate de release da Fase 1`.

Se o usuário preferir publicar o backend antes, a alternativa é uma mudança de código que ele precisa aprovar, porque contraria P-505 e P-508. Essa mudança manteria, só nesta release, a validação de `codVendedor` apenas no cadastro e um TTL de 2 h para o token devolvido no corpo do `LoginRes`.

---

## 3. Desvios declarados pelo developer

| # | Desvio | Parecer |
|---|---|---|
| 1 | QA também exige a chave privada (`application-qa.properties`, `AUTH_JWT_REQUIRE_KEY=true`) | **Aceito.** Com várias instâncias no Cloud Run, um par efêmero por instância invalida tokens de forma aleatória. É mais rígido que o contrato e mais seguro. Fica um saque de emergência. Consequência: a Fase 0 precisa provisionar também a chave de QA (entra no gate do B1). |
| 2 | Requisição com `Authorization` isenta de CSRF nesta release | **Aceito.** `Authorization` não está na lista de headers CORS-safelisted. Por isso força preflight e só sai de origem permitida, o mesmo argumento que vale para `X-Requested-With`. É indispensável para o cliente atual, que manda Bearer em tudo. Precisa ser removido junto com o Bearer na próxima release (pendência já registrada no ADR). |
| 3 | Refresh dura no máximo 12 h sem "lembrar-me" | **Aceito.** O contrato diz "cookie de sessão", e esse cookie pode durar indefinidamente quando o navegador restaura sessões. A expiração absoluta da família no servidor é mais restritiva e está documentada em P-504 e no ADR. |
| 4 | O cookie `fitoherb_jwt` deixou de autenticar | **Aceito.** O cliente atual autentica por Bearer (`fitoherb_token`). Além disso, `fitoherb_jwt` sem `SameSite` não acompanhava a chamada cross-site no Chrome. O cookie é apagado no login e no logout, como pede o contrato §3. |
| 5 | `ddl-auto=update` + DDL aditiva com trava | **Aceito.** O repo não usa Flyway e segue o padrão já existente (`initializeErpCatalogSchema`). As DDLs são idempotentes (`IF NOT EXISTS`), o `CHECK ... NOT VALID` não reprocessa linhas antigas, o índice único é parcial e o `role = 2` confere com o `ORDINAL` de `UserRole.SELLER`. A trava tem teste. Ressalva no N2. |

---

## 4. Achados não bloqueantes (11)

| # | Arquivo:linha | Achado | Sugestão |
|---|---|---|---|
| N1 | `SecurityConfigurations.java:35-39`, `SecurityFilter.java:66-67` | O nome dos cookies aparece em três lugares (`@Value` duplicado e `AuthProperties`), o que viola DRY. | Injetar `AuthProperties` ou `AuthCookieService`. |
| N2 | `DatabaseConstraintInitializer.java:68` | `catch (Exception)` com `log.warn` engole falhas: se o índice único parcial ou o CHECK não for criado, a aplicação sobe sem a garantia no banco. | Logar em `error` com o identificador do comando e cobrir com teste de que o índice existe. |
| N3 | `AuthorizationService.java:113`, `UserService.java:57` | A sequência check-then-insert do `cod_vendedor` tem condição de corrida. A violação do índice único vira `DatabaseOperationException` (500) em vez de 409. | Tratar `DataIntegrityViolationException` da constraint `uk_users_cod_vendedor` como 409. |
| N4 | `TokenService.java:109` | O `JWTVerifier` RS256 é reconstruído a cada requisição. | Guardar em um campo `final` no construtor. |
| N5 | `application.properties:10` | O HS256 legado aceita tokens assinados com o segredo default `default-secret-do-not-use-in-prod` se `JWT_SECRET` faltar. O problema já existia, mas o caminho legado continua aberto. | Em `TokenService.legacyEnabled()`, recusar quando o segredo for o default; em prod, `AUTH_ACCEPT_LEGACY_HS256=false` assim que passarem 2 h do deploy. |
| N6 | `HubPermissions.java:42` | `permite(...)` não tem caller em produção, só nos testes (YAGNI). | Remover ou usar quando houver consumidor. |
| N7 | `HubPermissions.java`, `CodVendedorCompativelComCargoValidator.java`, `CargoComCodVendedor.java` | Mistura de nomes em PT (`servicosPara`, `permite`, `MATRIZ`, `normalizar`) com o código em EN. | Alinhar com o idioma do código (EN). Os IDs do contrato (`servicos`, `codVendedor`) ficam como estão. |
| N8 | `AuthController.java` (`/auth/me`, `LoginRes`) | Respostas fora do envelope `data`/`meta` de `backend-api-contract-rules.md`. É coerente com o contrato compartilhado e com os endpoints de auth existentes. | Registrar a exceção no ADR-006. |
| N9 | `.agents/docs/db/user.md` e `.agents/docs/db/users.md`; `.agents/docs/api-contracts/` | Mesma tabela documentada em dois arquivos, e a pasta não canônica `api-contracts` continua existindo (agora marcada como desatualizada). | Consolidar em `db/users.md` e remover a pasta legada numa tarefa de docs. |
| N10 | `../../../.agents/docs/api_contracts/auth-hub.md` | O contrato compartilhado (fonte única dos 5 repos) não traz os desvios 1 a 3. | Atualizar §2 (chave obrigatória em QA), §3 (12 h) e §5 (isenção de `Authorization`). |
| N11 | `SecurityFilter.java` (`recoverToken`) | Um `fh_access` inválido tem precedência sobre um Bearer válido e resulta em 401, sem fallback. É um caso de borda na transição. | Documentar ou tentar o Bearer quando o cookie falhar. |

---

## 5. Pontos fortes
- Refresh opaco guardado só como hash SHA-256, com rotação de uso único, revogação da família no reuso, `noRollbackFor` correto, `PESSIMISTIC_WRITE` contra renovação concorrente e expiração absoluta.
- Não há confusão de algoritmo: RS256 é verificado só com a chave pública e o HS256 legado com um segredo separado. O JWKS não expõe parâmetros privados, e a chave privada nunca é logada (inclusive na exceção do parse).
- Corrigiu um vazamento antigo: o `SecurityFilter` devolvia `e.getMessage()` na resposta 401.
- Os CORS `allowedHeaders` saíram de `*` para uma lista explícita, sem quebrar o cliente atual (que só usa `Authorization`, `Content-Type` e `Accept`).
- Bean Validation condicional no nível da classe, com o erro apontado no campo `codVendedor`, e 409 na duplicidade.
- Testes de integração cobrem os 3 cargos, CSRF, refresh, reuso, logout e `/auth/me`.

## 6. Próximo passo
Devolver ao **Desenvolvedor** para corrigir o B1 (commit `docs`). Depois disso, a aprovação depende só desse ajuste. Os achados N1 a N11 podem ir para o backlog da release seguinte, que também vai remover o Bearer, o HS256 e o `LoginRes.token`.

---

## Rodada 2 (Reavaliação Final pós-Auto-Healer 1)

> **Data:** 2026-12-11 · **HEAD avaliado:** `abc3504` (branch `feat/hub-por-cargo`) · **Build:** `./gradlew build` — 388 testes, 0 falhas
> **Escopo:** reavaliação de `B1` e das correções do Auto-Healer 1 (`S-01`, `S-02`, `S-03`, `S-05`, `S-06`, `S-07`)

### Veredito: APROVADO

O bloqueante **B1** da Rodada 1 foi integralmente resolvido e todas as alterações de código do Auto-Healer 1 seguem os padrões de Clean Code, SOLID, baixa complexidade cognitiva e conformidade com `.agents/rules/`, `ADR-006` e `business_rules/hub.md` (`P-500`..`P-510`).

### 1. Verificação do bloqueante e das correções do Auto-Healer 1

| Item | Status | Evidência verificada |
|---|---|---|
| **B1** (Gate de release) | **Resolvido** | `.agents/docs/adr/ADR-006-sessao-cookie-rs256.md` (§4.1) e `.agents/docs/business_rules/hub.md` (`P-503` e `P-508`) registram explicitamente a proibição de deploy isolado da Fase 1 em prod/QA, listando Fase 0 (`api.`/`api-qa.`, chaves RS256 de prod e QA) + Fase 2 do frontend e os dois efeitos de quebra. |
| **S-01** (`PATCH /users/update-password/{email}`) | **Resolvido (autorização)** | `UserController.java:124` aplica `@PreAuthorize("@authorizationService.isAdmin() or @authorizationService.isSelf(#email)")`. `AuthorizationService.isSelf` (linhas 88–95) usa early return e exige `principal instanceof User` (barra credencial de serviço e anônimo). Coberto por `AuthSessionIntegrationTest$PasswordChangeTests`. *Nota:* `PasswordUpdateReq` não adicionou `currentPassword` (registrado como dívida em `hub-seguranca-dividas.md`). |
| **S-02** (`GET /users/{email}`) | **Resolvido** | `UserController.java:46` reutiliza `isAdmin() or isSelf(#email)` (DRY). Coberto por `AuthSessionIntegrationTest$GetUserTests`. |
| **S-03** (Revogação de sessões) | **Resolvido** | `RefreshTokenRepository.revokeAllByUser` (JPQL parametrizada com `AND r.revokedAt IS NULL`), `RefreshTokenService.revokeAllByUser` (transacional, log sem PII) e chamadas em `UserService.updatePasswordByEmail` e `UserService.updateUserByEmail` (quando `role` ou `codVendedor` mudam). Coberto por `UserServiceTest$SessionRevocationTests` e `AuthSessionIntegrationTest$PasswordChangeTests.passwordChangeRevokesRefresh`. |
| **S-05** (`cod_vendedor` case-insensitive) | **Resolvido** | `CodVendedorCompativelComCargoValidator.normalizar` usa `strip().toUpperCase(Locale.ROOT)` (aplicado nos setters de `RegisterReq` e `UserReq`) + índice único parcial `uk_users_cod_vendedor_upper` em `DatabaseConstraintInitializer.java:26` (aditivo, protegido por `assertAdditive`). Coberto por `DatabaseConstraintInitializerTest` e `AuthSessionIntegrationTest$RoleAuthorizationTests` (`"v100"` → 409). |
| **S-06** (CSRF + `Authorization`) | **Resolvido** | `CsrfHeaderFilter.java:49-59` removeu a isenção de `Authorization` quando há cookie de sessão (`fh_access`/`fh_refresh`), mantendo isenção apenas para Bearer sem cookie, `/auth/login`, `X-API-Key` e `X-Sync-Scheduler-Token`. Alinhado em `ADR-006`, `hub.md` (`P-507`) e `api_contracts/auth.md` (§5). Coberto por `CsrfHeaderFilterTest` e `AuthSessionIntegrationTest$CsrfCorsTests`. |
| **S-07** / **N5** (Fail-closed de chaves e HS256) | **Resolvido** | `auth.jwt.require-configured-key=true` como padrão em `application.properties` e `AuthProperties`; override removido de `application-qa.properties`; `application-dev.properties` criado com `false`; segredo público padrão removido de `application.properties` e bloqueado em `TokenService.legacyEnabled()` junto com segredos `< 32` bytes. Coberto por `TokenServiceTest$LegacyTests`. |

### 2. Clean Code, SOLID e Governança
- **Arquitetura e Clean Code:** controllers sem regra de negócio; funções curtas e coesas com early return e no máximo 2 níveis de aninhamento; constantes explícitas (`MIN_LEGACY_SECRET_BYTES`, `TOKEN_BYTES`, `MIN_KEY_BITS`); zero vazamento de entidades JPA, tokens, chaves ou stacktraces.
- **Governança de documentação:** artefatos canônicos mantidos em `.agents/docs/` (`adr/`, `business_rules/`, `api_contracts/`, `reviews/`), sincronizados entre si após o Auto-Healer 1.
- **Backlog não bloqueante (release seguinte):** permanecem N1–N4 e N6–N11 da Rodada 1 (N5 fechado em S-07), acrescido de um detalhe cosmético no Swagger de `UserController` (adicionar `@ApiResponse(responseCode = "403")` em `getUserByEmail` e `updatePasswordByEmail`).
