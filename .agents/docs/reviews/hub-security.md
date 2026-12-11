# Parecer de Segurança — Hub por cargo, Fase 1 (backend-v2)

- **Etapa:** 4 (Auditoria de Segurança / Red Team)
- **Branch:** `feat/hub-por-cargo` (`origin/main..HEAD`, 7 commits, 51cfd27)
- **Contrato:** `hub-por-cargo/.agents/docs/api_contracts/auth-hub.md`
- **Data:** 2026-12-11
- **Veredito:** **BLOQUEADO**

O bloqueio vem de **S-01**: a escalada de privilégio em `PATCH /users/update-password/{email}`. O endpoint já existia, mas esta release faz dele a aba `ALTERAR_SENHA` do hub para os 3 cargos, e o escopo da auditoria cobre esse endpoint. Todo o núcleo novo (RS256, JWKS, refresh rotativo, cookies e CSRF) resistiu aos ataques.

---

## 1. Testes ofensivos executados

Os testes ficaram fora do repositório. Para rodá-los, criei uma cópia por `git archive HEAD` em `C:\Users\danie\AppData\Local\Temp\claude\s\649076314409\scratchpad\redteam-backend\repo`. A classe é `src/test/java/com/fitoherb/fitoherb_backend_v2/redteam/RedTeamHubTest.java`. Eles rodaram com MockMvc e `@SpringBootTest` no perfil `test`, contra o Postgres local (`fitoherb_v2_test`). Resultado: 23 testes, 17 defesas confirmadas e 6 achados (5 vulnerabilidades e 1 só de defesa em profundidade).

| ID | Ataque | Resultado |
|---|---|---|
| A1 | Confusão de algoritmo: HS256 assinado com a chave pública (DER, PEM, PEM sem `\n`, módulo) × issuer novo e legado, via cookie e Bearer | **Bloqueado** (0/16 aceitos) |
| A2 | `alg=none` (com e sem o ponto final) | **Bloqueado** (401) |
| A3 | RS256 assinado com chave RSA do atacante e o mesmo `kid` | **Bloqueado** (401) |
| A4 | `aud` errado, `iss` errado, expirado, sem `exp`; JWT expirado em `/auth/refresh` (cookie e Bearer), que era a falha antiga | **Bloqueado** (6× 401) |
| A5 | JWKS com parâmetros privados (`d`, `p`, `q`, `dp`, `qi`) | **Só a parte pública** (`kty, kid, use, alg, n, e`) |
| A6 | Claims por cargo | `cod_vendedor` só em SELLER; `exp = iat + 900`; `kid` presente |
| R1 | Reuso de refresh | O reuso dá 401 e revoga a família (o R2 legítimo também cai). O banco guarda só o hash |
| R2 | 8 renovações simultâneas com o mesmo refresh | **1×200, 7×401** (lock `PESSIMISTIC_WRITE` funciona) |
| R3 | Refresh forjado ou com SQLi | 401 |
| R4 | Refresh antigo depois da troca de senha | **VULN**: 200 (S-03) |
| C1 | Atributos dos cookies | `fh_access`: HttpOnly; Secure; SameSite=Lax; Path=/. `fh_refresh`: HttpOnly; Secure; SameSite=Strict; Path=/auth, sem `Domain`, 43 caracteres (32 bytes) |
| X1 | Escrita com cookie e sem `X-Requested-With` | 403 |
| X2 | Escrita com cookie e `Authorization: x` (lixo) | **Aceita (200)** no servidor (S-06) |
| X3 | Preflight CORS de `https://evil.example` e de um domínio parecido | Rejeitado, sem `Access-Control-Allow-Origin` |
| Z1 | USER troca a senha do ADMIN; SELLER troca a senha do USER | **VULN**: 200/200 e login do ADMIN com a senha nova (S-01) |
| Z2 | USER lê `GET /users/{email do seller}` | **VULN**: 200, vaza `codVendedor` (S-02) |
| Z3 | USER faz `PUT /users/{self}` com role ADMIN; SELLER altera o próprio `cod_vendedor`; USER chama `/auth/register`; login com `role`/`codVendedor` extras | Bloqueado (403/403/403; a claim continua USER) |
| Z4 | `/auth/me` | Sem hash nem senha; `codVendedor:null` fora de SELLER; anônimo dá 401 |
| Z5 | ADMIN pela matriz | Recebe todos os serviços (`role`, não authorities) |
| V1 | `cod_vendedor` com `' OR '1'='1`, `<script>`, `../../etc/passwd`, `;DROP`, 21 caracteres, espaço, dígitos fullwidth | 400. A exceção, `V\u0000`, foi normalizada para `V` pelo `trim()`: inofensivo |
| V2 | Unicidade de `cod_vendedor` | `V100` duplicado dá 409. `v100` com outro caso é **aceito** (S-05). ADMIN com código dá 400 |
| V3 | SQLi no login e enumeração | 400. Respostas idênticas para e-mail inexistente e senha errada. `text/plain` dá 500 genérico, sem stacktrace |
| V4 | 30 senhas erradas seguidas | **0× 429**, e o login continua liberado (S-04) |

## 2. Vulnerabilidades

### S-01 — CRÍTICA — Tomada de conta e escalada de privilégio: qualquer cargo troca a senha de qualquer usuário
- **Onde:** `src/main/java/com/fitoherb/fitoherb_backend_v2/controllers/UserController.java:124-133`, com `@PreAuthorize("@authorizationService.isAuthenticated()")` em `PATCH /users/update-password/{email}`. Em `services/UserService.java:71-83` não há verificação de dono nem da senha atual.
- **Prova:** Z1. Um USER definiu a senha do ADMIN, e o login do ADMIN com a senha nova deu 200. É o caminho mais curto de qualquer SELLER/USER até ADMIN, e dali até todos os serviços do hub.
- **Correção:**
  1. Trocar por `@PreAuthorize("@authorizationService.isAdmin() or #email == authentication.principal.username")`, ou criar `PATCH /users/me/password` derivando o e-mail do principal.
  2. Para o próprio usuário, exigir `currentPassword` em `PasswordUpdateReq`, conferida com `passwordEncoder.matches`.
  3. Se a troca for feita para outra pessoa, permitir só a ADMIN.
  4. Adicionar testes de autorização: USER→ADMIN e SELLER→USER devem dar 403.

### S-02 — MÉDIA — IDOR em `GET /users/{email}`, agravado pelo novo `codVendedor`
- **Onde:** `controllers/UserController.java:46-52` (`isAuthenticated()`). Esta branch acrescentou `codVendedor` a `dtos/responses/UserRes.java:28-29`.
- **Prova:** Z2. Um USER lê nome, e-mail, cargo, data de criação e o código ERP de qualquer vendedor; e-mails válidos dão para enumerar.
- **Correção:** `@PreAuthorize("@authorizationService.isAdmin() or #email == authentication.principal.username")`. O frontend já tem `/auth/me` para os próprios dados.

### S-03 — MÉDIA — A troca de senha não revoga as sessões (refresh de 30 dias continua válido)
- **Onde:** `services/UserService.java:71-83` não chama `RefreshTokenService`.
- **Prova:** R4. Depois da troca de senha, o refresh antigo ainda renovou (200). Uma sessão roubada sobrevive até 30 dias à troca de senha, que é justamente a reação natural da vítima.
- **Correção:** criar `RefreshTokenRepository.revokeAllByUser(userId, now)` e chamá-lo em `updatePasswordByEmail`. Opcionalmente, também em `updateUserByEmail` quando `role` ou `codVendedor` mudarem. Teste: o refresh anterior à troca deve dar 401.

### S-04 — MÉDIA (já existia; agravada por sessão de 30 dias) — Sem limite de tentativas no login
- **Onde:** `controllers/AuthController.java:57-64` e `services/AuthorizationService.java:99-105`. Não existe rate limit nem lockout no projeto.
- **Prova:** V4. 30 senhas erradas seguidas sem nenhum 429, e o login continuou aceito. A enumeração está mitigada: as respostas são idênticas e o `DaoAuthenticationProvider` trata o tempo de resposta.
- **Correção:** limitar por IP e por e-mail (por exemplo, Bucket4j ou um contador em memória/Redis): 5 falhas a cada 15 min por e-mail, com 429 e `Retry-After`, e um backoff exponencial curto. No log, registrar o hash do e-mail, nunca o e-mail.

### S-05 — BAIXA — Unicidade de `cod_vendedor` sensível a maiúsculas e minúsculas
- **Onde:** o índice em `infra/config/DatabaseConstraintInitializer.java:24`, `ValidationConstants.COD_VENDEDOR_REGEX` (linha 27) e `CodVendedorCompativelComCargoValidator.normalizar` (linhas 36-41).
- **Prova:** V2. `v100` foi aceito para outro usuário enquanto `V100` já existia. Se o ERP não diferencia o caso, dois vendedores enxergam a mesma carteira no `vendedor.` (o filtro por `cod_vendedor` vaza dados de clientes).
- **Correção:** em `normalizar`, aplicar `trim().toUpperCase(Locale.ROOT)`, ou restringir a regex a `^[A-Z0-9]{1,20}$`. Criar também um índice único em `UPPER(cod_vendedor)`.

### S-06 — BAIXA (defesa em profundidade) — A isenção de CSRF depende só da presença do header `Authorization`
- **Onde:** `infra/security/CsrfHeaderFilter.java:53-56`, junto com `SecurityFilter.java:67-78`, que dá preferência ao cookie sobre o Bearer.
- **Prova:** X2. Um cookie válido com `Authorization: x` (lixo) passa pelo filtro, e a requisição é autenticada pelo cookie (200).
- **Exploração cross-site:** não é viável hoje. `Authorization` não está na lista de headers seguros do CORS, então força um preflight, e o preflight só libera a allowlist (X3). A proteção, porém, fica dependente apenas da configuração de CORS. (Com `X-API-Key` lixo a requisição dá 401, porque o filtro de API key rejeita.)
- **Correção:** isentar só quando o header começar com `Bearer ` **e** não houver cookie de sessão na requisição. Alternativa: fazer o `SecurityFilter` dar preferência ao Bearer quando os dois vierem juntos.

### S-07 — BAIXA — Configuração que falha aberta
1. **Par efêmero:**
   - `application.properties:19` define `auth.jwt.require-configured-key=false` como padrão. Se o perfil não for ativado, o par efêmero é usado sem erro.
   - Em QA, `application-qa.properties:17` aceita `AUTH_JWT_REQUIRE_KEY=false`, o que permite par efêmero em QA.
   - **Correção:** inverter o padrão para `true` e deixar `false` só em `application-dev`/`application-test`. Remover o override de QA, ou registrar no log em nível ERROR quando ele for usado.
2. **Fallback HS256 legado:**
   - `application.properties:9` mantém o padrão `default-secret-do-not-use-in-prod`. Se `JWT_SECRET` faltar, qualquer pessoa forja um token HS256 de ADMIN, que `TokenService.java:95-96` aceita.
   - Hoje os workflows definem `JWT_SECRET`, mas a regra não está garantida no código.
   - **Correção:** em `legacyEnabled()` (`TokenService.java:122-124`), recusar o valor padrão e segredos com menos de 32 bytes, e retirar o padrão do `properties`.
3. **Variáveis de deploy:** `.github/workflows/deploy-prod.yml` e `deploy-qa.yml` ainda não passam `AUTH_JWT_PRIVATE_KEY`, `AUTH_JWT_KEY_ID`, `AUTH_ISSUER` nem `AUTH_COOKIE_DOMAIN`. Em produção, a aplicação não sobe (falha fechada, correto). Sem `AUTH_ISSUER`, emitiria `iss=http://localhost:8080`. Isso é da Fase 0 (Secret Manager): conferir antes do deploy.

## 3. Itens verificados sem achado

- **Chave RS256:**
  - PEM PKCS#8 vindo de env, com mínimo de 2048 bits e chave pública derivada da CRT.
  - Mensagem de erro sem trecho da chave (`JwtKeyProvider.java:97-100`).
  - O log do par efêmero mostra só o `kid`.
  - `kid` configurável, com o thumbprint RFC 7638 como padrão.
- **Verificação:**
  - O caminho é escolhido pelo `alg` do header, mas cada caminho tem algoritmo e chave fixos.
  - O caminho HS256 usa o segredo legado, nunca a chave pública, então a confusão de algoritmo é impossível (A1).
  - `none` e outros algoritmos são recusados.
  - `iss`, `aud` e `exp` são exigidos.
- **Refresh:**
  - `SecureRandom` de 32 bytes em base64url, guardado só como SHA-256 (o hash simples basta: a entropia é de 256 bits).
  - Uso único, com a família revogada no reuso (`noRollbackFor` mantém a revogação).
  - A expiração absoluta da família não é estendida na rotação.
  - O lock pessimista resolve a corrida (R2).
  - A antiga renovação por JWT expirado (`validateAndGetSubjectEvenIfExpired`) foi removida (A4).
  - O papel é sempre relido do banco na renovação e no filtro.
- **Cookies:** conformes ao contrato (C1). O logout apaga cookies novos e antigos, inclusive a variante host-only do access.
- **CORS:** allowlist explícita com credenciais e headers enumerados (não `*`).
- **Autorização:**
  - `HubPermissions` decide por `role`. ADMIN herda `ROLE_SELLER` e `ROLE_USER` só nas authorities, sem afetar a matriz.
  - `/auth/me` não vaza dados.
  - Promoção e alteração do próprio `cod_vendedor` são bloqueadas (Z3).
  - O mapper ignora `email`.
- **`cod_vendedor`:**
  - Regex `^[A-Za-z0-9]{1,20}$` e regra cargo ↔ código (DTO e `CHECK ... role = 2`).
  - 409 em duplicata exata.
  - O índice parcial único garante a unicidade contra corrida.
- **Logs:**
  - Nenhum log novo com token, refresh, chave ou e-mail.
  - Os logs com e-mail em `AuthorizationService.register` (`:128-139`) já existiam. Recomendo mascará-los em outra tarefa.
- **Dependências:** nenhuma nova (`java-jwt 4.4.0` já existia).
- **Erros:** o handler genérico devolve uma mensagem amigável, sem stacktrace. `text/plain` no login dá 500 em vez de 415; é cosmético e não abre CSRF de login.

## 4. Condição para aprovar

1. Corrigir **S-01** (obrigatório) e **S-02** e **S-03** (obrigatórios: ambos estão na superfície desta release).
2. **S-04** a **S-07** podem virar dívida registrada, com prazo para a próxima release. S-07.2 é barato e recomendado agora.
3. Rodar de novo `RedTeamHubTest` (no scratchpad) depois do auto-healer: Z1, Z2 e R4 precisam passar.

---

## 5. Rodada 2 (Reauditoria Final pós-Auto-Healer 1)

- **Branch / HEAD:** `feat/hub-por-cargo` (`abc3504`)
- **Suíte / Red Team:** `./gradlew build` (388 testes, 0 falhas); `RedTeamHubTest` 22/23 passando (única exceção esperada: V4 / S-04, registrada como dívida)
- **Data:** 2026-12-11
- **Veredito:** **APROVADO COM RESSALVAS**

Todos os bloqueantes da Rodada 1 (**S-01**, **S-02**, **S-03**) e os itens de defesa em profundidade / fail-closed (**S-05**, **S-06**, **S-07**, **B1**) foram validados diretamente no código-fonte, sem introdução de regressões em JWT/JWKS, cookies, CORS, CSRF ou vazamento de PII em logs.

### Checklist de verificação

| ID | Item | Status | Evidência |
|---|---|---|---|
| **S-01** | `PATCH /users/update-password/{email}` restrito a `isAdmin() or isSelf(#email)` | **Corrigido** *(ressalva: Tarefa 2)* | `UserController.java:124` + `AuthorizationService.java:88-95` (`isSelf` rejeita anônimo, `null` e credenciais de serviço) |
| **S-02** | `GET /users/{email}` restrito a `isAdmin() or isSelf(#email)` | **Corrigido** | `UserController.java:46` |
| **S-03** | Troca de senha, cargo ou `cod_vendedor` revoga todos os refresh tokens | **Corrigido** | `RefreshTokenRepository.java:24-26`, `RefreshTokenService.java:103-107`, `UserService.java:77-79,96-97` |
| **S-04** | Limite de tentativas no login (V4) | **Dívida registrada** | `.agents/docs/tasks/hub-seguranca-dividas.md` (Tarefa 1, prazo: release seguinte) |
| **S-05** | `cod_vendedor` normalizado (`strip` + `toUpperCase`) + índice `UPPER(cod_vendedor)` | **Corrigido** | `CodVendedorCompativelComCargoValidator.java:42-47`, `RegisterReq.java:42`, `UserReq.java:36`, `DatabaseConstraintInitializer.java:26` |
| **S-06** | `Authorization` não dispensa CSRF com cookie de sessão presente | **Corrigido** | `CsrfHeaderFilter.java:49-59` |
| **S-07** | Fail-closed RS256 (`require-configured-key=true`) + HS256 legado sem default público e ≥ 32 bytes | **Corrigido** | `application.properties:11,20`, `AuthProperties.java:32`, `application-dev.properties:3`, `application-qa.properties:16`, `TokenService.java:37-38,125-130` |
| **B1** | Gate de release bloqueante documentado | **Conforme** | `.agents/docs/adr/ADR-006-sessao-cookie-rs256.md` (§4.1) |

### Ressalvas (não bloqueantes para merge da Fase 1)
1. **Gate de release (ADR-006 §4.1):** a Fase 1 só pode subir para QA/Produção junto com a Fase 0 (domain mapping + segredos RS256 distintos prod/QA + `AUTH_ISSUER` + `AUTH_COOKIE_DOMAIN`) e a Fase 2 do `frontend-v2` (`withCredentials`, `X-Requested-With`, `codVendedor`).
2. **Dívidas registradas para a release seguinte** (`.agents/docs/tasks/hub-seguranca-dividas.md`):
   - **Tarefa 1 (S-04):** rate limit / lockout em `POST /auth/login`.
   - **Tarefa 2 (complemento S-01):** exigir `currentPassword` na troca da própria senha em coordenação com o frontend.
