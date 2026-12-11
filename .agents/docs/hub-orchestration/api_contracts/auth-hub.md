# Contrato compartilhado — Sessão do Hub Fitoherb (v1)

> Fonte única para os 5 repositórios (backend-v2 emite; frontend-v2, fitoherb-ai, sales-predictor e catálogo consomem).
> Plano: `../tasks/hub-fitoherb.md`. Mudança neste contrato = mudança coordenada nos 5 repos.

## 1. Token de acesso (JWT)

- Algoritmo **RS256**, header com `kid`.
- Claims:
  | Claim | Tipo | Observação |
  |---|---|---|
  | `iss` | string | env `AUTH_ISSUER` (prod `https://api.fitoherb.com.br`; dev `http://localhost:8080`) |
  | `aud` | string | fixo `fitoherb` |
  | `sub` | string | e-mail do usuário |
  | `name` | string | nome |
  | `role` | `ADMIN` \| `USER` \| `SELLER` | **autorização sempre pela claim `role`**, nunca por authority herdada |
  | `cod_vendedor` | string | **só quando `role = SELLER`**; ausente nos demais |
  | `iat`, `exp` | number | `exp = iat + 15 min` |
- Transição: o backend aceita, por 1 release, JWT HS256 antigo ainda válido (Bearer). Consumidores novos aceitam **só RS256**.

## 2. Chaves públicas

- `GET {API}/.well-known/jwks.json` → JWKS padrão (`kty`, `kid`, `use=sig`, `alg=RS256`, `n`, `e`). Público, `Cache-Control: public, max-age=300`.
- Consumidores: env `AUTH_JWKS_URL`; cache em memória por 5 min; em `kid` desconhecido, refazem o fetch uma vez.
- Backend: chave privada em env `AUTH_JWT_PRIVATE_KEY` (PEM PKCS#8) + `AUTH_JWT_KEY_ID`. Sem a env fora de produção: gera par efêmero na inicialização (log de aviso, sem a chave). Em produção, ausência = falha na inicialização.

## 3. Cookies

| Cookie | Valor | Atributos |
|---|---|---|
| `fh_access` (env `AUTH_COOKIE_NAME`; QA: `fh_access_qa`) | JWT da seção 1 | `HttpOnly; Secure; SameSite=Lax; Path=/; Domain=<AUTH_COOKIE_DOMAIN>` (prod `fitoherb.com.br`; dev: sem `Domain`, host-only em `localhost`). `Max-Age` = 15 min |
| `fh_refresh` (QA: `fh_refresh_qa`) | opaco, 32 bytes aleatórios base64url | **host-only da API** (sem `Domain`), `HttpOnly; Secure; SameSite=Strict; Path=/auth`. 30 dias com "lembrar-me", senão cookie de sessão. Guardado no banco **só como hash SHA-256**, rotativo (uso único), revogável |

- Consumidores leem o JWT do cookie `AUTH_COOKIE_NAME`; aceitar também `Authorization: Bearer` (chamadas servidor-a-servidor e testes).
- Os cookies antigos `fitoherb_jwt`, `fitoherb_token`, `fitoherb_user_email`, `fitoherb_user_role` são apagados no login/logout novos.

## 4. Endpoints do backend-v2

| Método e caminho | Auth | Resposta |
|---|---|---|
| `POST /auth/login` | — | seta `fh_access` + `fh_refresh`; corpo `LoginRes` mantém `token` **só nesta release** (depreciado) |
| `POST /auth/refresh` | cookie `fh_refresh` | rotaciona os dois cookies; refresh inválido/reusado → 401 e revoga a família |
| `POST /auth/logout` | — | revoga o refresh, apaga todos os cookies (novos e antigos) |
| `GET /auth/me` | `fh_access` | `200 {"name","email","role","codVendedor","servicos":[...]}` (codVendedor `null` fora de SELLER) |
| `GET /.well-known/jwks.json` | — | seção 2 |

`servicos` (IDs estáveis), calculados pela matriz central `HubPermissions`:

| ID | ADMIN | USER | SELLER |
|---|---|---|---|
| `PRODUTOS`, `CATEGORIAS`, `FORNECEDORES`, `BANNERS` | ✓ | ✓ | |
| `USUARIOS` | ✓ | | |
| `ROTAS` | ✓ | | ✓ |
| `ALTERAR_SENHA` | ✓ | ✓ | ✓ |
| `DASHBOARD` (dashboard.fitoherb.com.br) | ✓ | | |
| `CATALOGO` (catalogo.fitoherb.com.br, mês atual) | ✓ | ✓ | ✓ |
| `CATALOGO_ADMIN` (anteriores, futuros, definir ativa) | ✓ | | |
| `VENDEDOR` (vendedor.fitoherb.com.br) | ✓ | | ✓ |

As linhas de abas internas refletem exatamente o que o `admin-nav` mostra **hoje** por cargo (não alterar o comportamento existente).

## 5. CSRF (backend-v2)

Com autenticação por cookie, `POST/PUT/PATCH/DELETE` exigem o header `X-Requested-With: XMLHttpRequest`; ausente → 403. Isentos: `/auth/login`, chamadas com `X-API-Key`, filtro OIDC do Scheduler. O frontend envia o header em todas as chamadas.

## 6. Redirect de login (todos os consumidores)

- Sem token válido em **navegação** → `302` para `{AUTH_LOGIN_URL}?voltar=<encodeURIComponent(URL completa pedida)>`; em **chamada de API** → `401` JSON e o SPA faz `window.location.assign(...)` com a URL atual. Mesma aba.
- `AUTH_LOGIN_URL`: prod `https://fitoherb.com.br/login`; dev `http://localhost:4200/login`.
- Token válido, cargo sem permissão → `403` / página "Sem acesso a este serviço" com link para `https://fitoherb.com.br/admin` (sem dados).
- Frontend: `validarRetorno(voltar)` — só `https:` (dev: `http://localhost:<porta listada>`), host **exatamente** na allowlist do ambiente (`dashboard.fitoherb.com.br`, `catalogo.fitoherb.com.br`, `vendedor.fitoherb.com.br`; QA: a confirmar, configurável no `environment`), sem userinfo, sem porta fora da lista, ≤ 2048 chars, fragmento descartado. Inválido → `/admin`. Se `servicos` do usuário não incluir o serviço de destino → `/admin` com aviso "Seu cargo não tem acesso a <serviço>".

## 7. Portas locais de desenvolvimento

frontend-v2 `4200` · backend-v2 `8080` · fitoherb-ai `8000` · sales-predictor: ver repo · catálogo: ver repo. Cookies em `localhost` são compartilhados entre portas, então o fluxo funciona localmente sem `Domain`.
