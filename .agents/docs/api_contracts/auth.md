# API Contracts: Auth (sessão do Hub por cargo)

> **Fonte:** adaptado do contrato compartilhado `hub-por-cargo/.agents/docs/api_contracts/auth-hub.md` (v1), lado emissor (backend-v2).
> **ADR:** `adr/ADR-006-sessao-cookie-rs256.md` · **Regras:** `business_rules/hub.md` (P-500 a P-510)
> Mudança aqui = mudança coordenada com frontend-v2, fitoherb-ai, sales-predictor, catálogo e vendedor.

---

## 1. Token de acesso (JWT)

- **RS256**, header com `kid`.

| Claim | Tipo | Observação |
|---|---|---|
| `iss` | string | env `AUTH_ISSUER` (prod `https://api.fitoherb.com.br`; dev `http://localhost:8080`) |
| `aud` | string | fixo `fitoherb` |
| `sub` | string | e-mail do usuário |
| `name` | string | nome |
| `role` | `ADMIN` \| `USER` \| `SELLER` | autorizar sempre pela claim `role`, nunca por authority herdada |
| `cod_vendedor` | string | **só quando `role = SELLER`**; ausente nos demais |
| `iat`, `exp` | number | `exp = iat + 30 dias` |

- **Transição (esta release):** o backend aceita JWT HS256 antigo (issuer `auth-api`) ainda não expirado, via `Authorization: Bearer`. Desligável com `AUTH_ACCEPT_LEGACY_HS256=false`; só fica ativo se `JWT_SECRET` vier do ambiente, com ≥ 32 bytes e diferente do antigo valor padrão público (S-07). Consumidores novos aceitam **só RS256**.

## 2. Chaves públicas

`GET /.well-known/jwks.json` — público, `Cache-Control: max-age=300, public`.

```json
{ "keys": [ { "kty": "RSA", "kid": "fh-2026-12", "use": "sig", "alg": "RS256", "n": "<base64url>", "e": "AQAB" } ] }
```

| Env (backend) | Uso |
|---|---|
| `AUTH_JWT_PRIVATE_KEY` | PEM PKCS#8 (aceita `\n` literal). RSA ≥ 2048 bits. **Obrigatória em todos os perfis, exceto `dev` e `test`** (S-07), que geram par efêmero com aviso no log (sem a chave). |
| `AUTH_JWT_KEY_ID` | `kid` publicado. Vazio = thumbprint RFC 7638 da chave. |
| `AUTH_ISSUER` | `iss` emitido e exigido. |

## 3. Cookies

| Cookie | Valor | Atributos |
|---|---|---|
| `fh_access` (env `AUTH_COOKIE_NAME`; QA padrão `fh_access_qa`) | JWT da seção 1 | `HttpOnly; Secure; SameSite=Lax; Path=/; Max-Age=2592000; Domain=<AUTH_COOKIE_DOMAIN>` (vazio = host-only) |
| `fh_refresh` (env `AUTH_REFRESH_COOKIE_NAME`; QA padrão `fh_refresh_qa`) | opaco, 32 bytes aleatórios base64url | **host-only da API**, `HttpOnly; Secure; SameSite=Strict; Path=/auth`. `Max-Age` 30 dias com `rememberMe`, senão cookie de sessão |

- Autenticação nas demais rotas: cookie `fh_access`; nesta release também `Authorization: Bearer`.
- Os cookies antigos `fitoherb_jwt`, `fitoherb_token`, `fitoherb_user_email`, `fitoherb_user_role` são apagados (`Max-Age=0`) no login e no logout. `fitoherb_jwt` não autentica mais.

## 4. Endpoints

### `POST /auth/login` 🔓
Request: `{"email","password","rememberMe"}`. `200` grava `fh_access` + `fh_refresh` e apaga os cookies antigos.
Corpo: `{"token":"<JWT>"}` — **depreciado**, só nesta release. `401` credenciais inválidas; `400` validação.

### `POST /auth/refresh` 🍪 `fh_refresh`
Rotaciona os dois cookies (uso único). Corpo `{"token"}` depreciado.
`401` (e cookies apagados) quando: sem cookie, desconhecido, expirado, ou **reusado** (neste caso a família inteira é revogada). JWT, expirado ou não, **nunca** renova.

### `POST /auth/logout` 🍪
Revoga a família do `fh_refresh` apresentado e apaga cookies novos e antigos. `200` sem corpo.

### `GET /auth/me` 🔑 `fh_access`
```json
{ "name": "Maria", "email": "maria@fitoherb.com.br", "role": "SELLER", "codVendedor": "V0123",
  "servicos": ["ROTAS", "ALTERAR_SENHA", "CATALOGO", "VENDEDOR"] }
```
`codVendedor` é `null` fora de SELLER. `401` sem sessão; `403` para credencial de serviço (API key).

`servicos` (IDs estáveis, ordem fixa), pela matriz `HubPermissions`:

| ID | ADMIN | USER | SELLER |
|---|---|---|---|
| `PRODUTOS`, `CATEGORIAS`, `FORNECEDORES`, `BANNERS` | ✓ | ✓ | |
| `USUARIOS` | ✓ | | |
| `ROTAS` | ✓ | | ✓ |
| `ALTERAR_SENHA` | ✓ | ✓ | ✓ |
| `DASHBOARD` | ✓ | | |
| `CATALOGO` | ✓ | ✓ | ✓ |
| `CATALOGO_ADMIN` | ✓ | | |
| `VENDEDOR` | ✓ | | ✓ |

### `POST /auth/register` 🛡️ Admin
Request: `{"email","name","role","codVendedor"}`. `codVendedor` (`^[A-Za-z0-9]{1,20}$`) é obrigatório para `SELLER` e proibido para os demais; `""` é tratado como ausente.
`400` → `errors.codVendedor` com `"O código do vendedor (ERP) é obrigatório para o cargo Vendedor."` ou `"O código do vendedor só pode ser informado para o cargo Vendedor."`; `409` e-mail ou código já em uso.
`PUT /users/{email}` segue as mesmas regras; `UserRes` passa a ter `codVendedor`.

## 5. CSRF

Com sessão por cookie (`fh_access` ou `fh_refresh` presentes), `POST/PUT/PATCH/DELETE` exigem `X-Requested-With: XMLHttpRequest`; ausente → `403`:
```json
{"status":"FORBIDDEN","message":"Requisição bloqueada: header X-Requested-With ausente.","code":"CSRF_HEADER_REQUIRED"}
```
Isentos: `/auth/login`, `X-API-Key` e `X-Sync-Scheduler-Token`. `Authorization: Bearer` **não** dispensa o header quando há cookie de sessão (S-06); sem cookie, não há exigência.

## 6. CORS

Origens com credenciais: `localhost:4100/4200/4201`, `fitoherb.com.br`, `www.`, `qa.`, `dashboard.`, `catalogo.`, `vendedor.fitoherb.com.br`, Firebase e Cloud Run do frontend. Headers permitidos: `Authorization`, `Content-Type`, `Accept`, `X-Requested-With`, `X-API-Key`.

## 7. Erros de sessão
`401` do filtro: `{"status":"UNAUTHORIZED","message":"Sessão inválida ou expirada.","code":"SESSION_INVALID"}` (nunca ecoa o token).
