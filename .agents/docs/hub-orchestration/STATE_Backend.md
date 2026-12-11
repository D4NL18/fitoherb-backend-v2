# STATE — Frente Backend (Fase 1, fitoherb-backend-v2)

> Worktree: `hub-por-cargo/fitoherb-backend-v2` · branch `feat/hub-por-cargo` · sem push/PR.
> Baseline antes das mudanças: `./gradlew test` → 247 testes, 0 falhas (Postgres local em 5432).

## Ordem de execução (commits)
| # | Item | Status | Commit |
|---|---|---|---|
| 4 | `cod_vendedor` em `users` (+ validação condicional, docs db) | feito | `1a71618` |
| 1 | RS256 + `kid` + JWKS (+ HS256 legado) | feito (294 testes ok) | `25abf89` |
| 2 | Cookies `fh_access`/`fh_refresh` + tabela `refresh_tokens` (breaking) | feito (325 testes ok) | `4917b4c` |
| 3 | CSRF `X-Requested-With` + CORS | feito (345 testes ok) | `567392b` |
| 5 | `GET /auth/me` + `HubPermissions` | feito (360 testes ok) | `05cb5d2` |
| 6 | Testes de integração dos 3 cargos | feito (26 casos de integração) | `68a8864` |
| 7 | Docs (ADR-006, contrato, P-500…P-510) | feito | `51cfd27` |
| 8 | `./gradlew build` | feito: BUILD SUCCESSFUL, 366 testes, 0 falhas | — |

## Decisões
- Numeração nova de regras: série **P-500** (repo usa P-0XX…P-4XX).
- Schema: o repo usa `ddl-auto=update` + DDL idempotente em `DatabaseConstraintInitializer` (sem Flyway/Liquibase). Seguido esse padrão.
- QA também exige chave (`AUTH_JWT_REQUIRE_KEY`, padrão true): par efêmero quebra com várias instâncias no Cloud Run.
- Integração em `src/test/.../integration/AuthSessionIntegrationTest.java` (Postgres de teste); itens 3, 5 e 6 acrescentam casos nela.
- Refresh sem lembrar-me: família expira em 12 h (`auth.refresh.session-ttl`); com lembrar-me, 30 dias absolutos (rotação não estende).
- CSRF: requisição com `Authorization` também é isenta nesta release (o frontend antigo manda Bearer sem X-Requested-With; header customizado já força preflight CORS).

## Pendências / atenção
- **Regex de `cod_vendedor` diverge do frontend:** backend `^[A-Za-z0-9]{1,20}$` (alfanumérico, conforme a tarefa); frontend `^[A-Za-z0-9-]{1,20}$` (aceita hífen). Decidir qual vale e alinhar um dos dois (backend: `ValidationConstants.COD_VENDEDOR_REGEX` + teste `CodVendedorValidationTest` que hoje rejeita `AB-12`).
- Release seguinte: remover Bearer, HS256 legado (`AUTH_ACCEPT_LEGACY_HS256`), `LoginRes.token` e a isenção de CSRF por `Authorization`.
- ADMIN precisa preencher `cod_vendedor` dos SELLER já cadastrados (sem ele o JWT sai sem a claim).
- Fase 0 (bloqueia deploy): `api.fitoherb.com.br` + chaves RS256 no Secret Manager; envs `AUTH_ISSUER`, `AUTH_JWT_PRIVATE_KEY`, `AUTH_JWT_KEY_ID`, `AUTH_COOKIE_DOMAIN=fitoherb.com.br` (prod e QA, QA com outro par).
- JWKS publica só a chave atual (rotação de chave sem corte fica para depois).
- Sem push/PR (aguarda o usuário).


## Auto-healer — tentativa 1 (revisões `reviews/hub-reviewer.md` e `hub-security.md`)
| Item | Correção | Commit |
|---|---|---|
| S-01 | `PATCH /users/update-password/{email}` → `isAdmin() or isSelf(#email)`. **Sem** exigir senha atual (a tela envia só `{password}`); dívida em `tasks/hub-seguranca-dividas.md` | `eb85968` |
| S-02 | `GET /users/{email}` → mesma regra (o frontend não chama para outro e-mail) | `872fb00` |
| S-03 | troca de senha (e de cargo/código) → `revokeAllByUser` | `676225c` |
| S-05 | `cod_vendedor` com `strip` + `toUpperCase`, índice único em `UPPER(cod_vendedor)` | `e121232` |
| S-06 | com cookie de sessão, `Authorization` não dispensa o `X-Requested-With` | `c9faae3` |
| S-07 | chave RS256 obrigatória por padrão (só `dev`/`test` desligam; novo `application-dev.properties`); HS256 legado só com `JWT_SECRET` de env, com ≥ 32 bytes e diferente do padrão público | `37ca977` |
| B1 | gate de release no ADR-006 §4.1 e em P-503/P-508 | `a90923a` |
| S-04 | dívida registrada (rate limit do login) | `8445b87` |

- `./gradlew build`: BUILD SUCCESSFUL, 388 testes, 0 falhas.
- Red team (`scratchpad/redteam-backend`, fora do repo): 23/23 passam (Z1, Z2, R4 e V1 incluídos). Só a V4 (brute force) continua VULN no log, como dívida S-04.
- `isSelf(#email)` é usado no lugar de `#email == authentication.principal.username` porque o principal de API key/anônimo é uma String e quebraria o SpEL.
- Atenção no deploy: se o `JWT_SECRET` atual tiver menos de 32 bytes, a transição HS256 fica desligada e os usuários com token antigo precisam logar de novo.
- Rodar localmente sem chave exige `--spring.profiles.active=dev`.
- A regex de `cod_vendedor` continua `^[A-Za-z0-9]{1,20}$` (com normalização para maiúsculas); o frontend usa `^[A-Za-z0-9-]{1,20}$`. A divergência ainda precisa de decisão.

Status: concluída
