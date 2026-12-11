# Regras de Negócio: Hub por cargo — sessão, cargos e vendedor

> **Localização:** `.agents/docs/business_rules/hub.md`
> **Plano:** `hub-por-cargo/.agents/docs/tasks/hub-fitoherb.md` (Fase 1) · **ADR:** `adr/ADR-006-sessao-cookie-rs256.md` · **Contrato:** `api_contracts/auth.md`

---

## 1. Contexto e Objetivo
- **Objetivo:** permitir que o hub em `fitoherb.com.br/admin` mostre e abra só os serviços permitidos a cada cargo, com uma sessão única, segura e validável pelos subdomínios (`dashboard.`, `catalogo.`, `vendedor.`).
- **Atores:** Administrador (ADMIN), Usuário interno (USER), Vendedor (SELLER), serviços consumidores do token.
- **Substitui:** `auth.md` P-001 (validade 2 h) e P-003 (HMAC256); `business-rules-master.md` AUTH-004 a AUTH-008.

---

## 2. Catálogo de Regras (P-500 a P-510)

### `P-500`: Token de acesso RS256
- **Declaração:** O sistema DEVE emitir o token de acesso como JWT RS256 com `kid`, `iss` = `AUTH_ISSUER`, `aud` = `fitoherb`, `sub` = e-mail, `name`, `role`, e `cod_vendedor` **somente** quando o cargo for SELLER; validade de 15 minutos.
- **Exceção:** token com assinatura, emissor, audiência ou algoritmo diferentes, ou expirado → `401` `SESSION_INVALID`.
- **Testes:** `TokenServiceTest`, `AuthSessionIntegrationTest.LoginTests`.

### `P-501`: Chave privada e JWKS
- **Declaração:** A chave privada DEVE vir de `AUTH_JWT_PRIVATE_KEY` (RSA ≥ 2048, PKCS#8) e NÃO DEVE aparecer em log ou mensagem de erro. Em todos os perfis, exceto `dev` e `test`, a ausência da chave DEVE impedir a inicialização (padrão `true`, sem override em QA — S-07); em `dev`/`test` o sistema gera um par efêmero e registra aviso. A chave pública DEVE ser servida em `GET /.well-known/jwks.json` (público, cache 300 s), sem parâmetros privados.
- **Testes:** `JwtKeyProviderTest`, `JwksControllerTest`.

### `P-502`: Transição HS256
- **Declaração:** Durante uma release, o sistema DEVE aceitar JWT HS256 antigo (issuer `auth-api`) **ainda não expirado**; desligável por `AUTH_ACCEPT_LEGACY_HS256=false`. O segredo DEVE vir de `JWT_SECRET` (sem padrão no `properties`), ter ≥ 32 bytes e não ser o antigo valor padrão público; caso contrário a transição fica desligada (S-07). Na release seguinte a aceitação DEVE ser removida.
- **Testes:** `TokenServiceTest.LegacyTests`.

### `P-503`: Cookies da sessão
- **Declaração:** O login DEVE gravar `fh_access` (`HttpOnly; Secure; SameSite=Lax; Path=/; Max-Age=900; Domain=AUTH_COOKIE_DOMAIN` ou host-only) e `fh_refresh` (host-only, `HttpOnly; Secure; SameSite=Strict; Path=/auth`; 30 dias com lembrar-me, senão cookie de sessão) e apagar os cookies antigos. O filtro DEVE autenticar pelo `fh_access` e, nesta release, também por `Authorization: Bearer`. O cookie `fitoherb_jwt` NÃO DEVE mais autenticar. `LoginRes.token` permanece só nesta release (depreciado).
- **Gate de release:** esta regra só entra em produção ou QA junto com a Fase 0 (`api.` e `api-qa.fitoherb.com.br` mapeados, chaves RS256 de prod e QA) e com a Fase 2 do frontend-v2, nunca sozinha. Com o cliente atual (cross-site em `*.run.app`), o `fh_refresh` não é enviado e a sessão cai a cada 15 min (ADR-006 §4.1).
- **Testes:** `AuthCookieServiceTest`, `SecurityFilterTest`, `AuthSessionIntegrationTest.LoginTests`.

### `P-504`: Refresh rotativo de uso único
- **Declaração:** O refresh DEVE ser um valor opaco de 32 bytes, gravado só como hash SHA-256, válido uma única vez. Cada uso revoga o atual e emite outro da mesma família, sem estender a expiração absoluta da família (30 dias com lembrar-me, 12 h sem). Reapresentar um refresh já usado DEVE revogar a família inteira.
- **Exceção:** `401` `"Sessão expirada ou inválida. Faça login novamente."` e cookies apagados.
- **Testes:** `RefreshTokenServiceTest`, `AuthSessionIntegrationTest.RefreshTests`.

### `P-505`: JWT nunca renova a sessão
- **Declaração:** `POST /auth/refresh` DEVE usar exclusivamente o cookie `fh_refresh`. JWT (expirado ou não, em cookie ou Bearer) NÃO DEVE renovar a sessão.
- **Testes:** `AuthSessionIntegrationTest.RefreshTests.expiredJwtDoesNotRefresh`.

### `P-506`: Logout revoga
- **Declaração:** O logout DEVE revogar a família do refresh apresentado e apagar `fh_access`, `fh_refresh`, `fitoherb_jwt`, `fitoherb_token`, `fitoherb_user_email` e `fitoherb_user_role`. Excluir um usuário DEVE excluir os refresh tokens dele (FK `ON DELETE CASCADE`).
- **Testes:** `AuthSessionIntegrationTest.LogoutTests`.

### `P-507`: CSRF por header
- **Declaração:** Requisições `POST/PUT/PATCH/DELETE` que levam cookie de sessão DEVEM trazer `X-Requested-With: XMLHttpRequest`. Isentos: `/auth/login`, `X-API-Key` e `X-Sync-Scheduler-Token`. Com cookie de sessão presente, `Authorization` (Bearer ou outro) NÃO dispensa o header (S-06). CORS DEVE liberar `dashboard.`, `catalogo.` e `vendedor.fitoherb.com.br` e listar `X-Requested-With`.
- **Exceção:** `403` `CSRF_HEADER_REQUIRED`.
- **Testes:** `CsrfHeaderFilterTest`, `AuthSessionIntegrationTest.CsrfCorsTests`.

### `P-508`: Código do vendedor (`cod_vendedor`)
- **Declaração:** O cadastro e a edição de usuário DEVEM exigir `codVendedor` quando o cargo for SELLER e rejeitá-lo nos demais; formato `^[A-Za-z0-9]{1,20}$`; único entre usuários; valor em branco = ausente.
- **Exceções:** `400` em `errors.codVendedor`: `"O código do vendedor (ERP) é obrigatório para o cargo Vendedor."`, `"O código do vendedor só pode ser informado para o cargo Vendedor."` ou `"O código do vendedor deve ter de 1 a 20 letras ou números, sem espaços ou símbolos."`; `409` `"Este código de vendedor já está vinculado a outro usuário."`.
- **Gate de release:** só publicar junto com a Fase 2 do frontend-v2 (campo **Código do vendedor (ERP)** no formulário). Sem ela, criar ou editar um SELLER responde 400 (ADR-006 §4.1).
- **Regra para consumidores (repo `vendedor.`):** o código usado em consultas vem **somente** do token validado, nunca de query, body ou path.
- **Testes:** `CodVendedorValidationTest`, `UserServiceTest`, `AuthorizationServiceTest`, `DatabaseConstraintInitializerTest`, `AuthSessionIntegrationTest.RoleAuthorizationTests`.

### `P-509`: Sessão atual e matriz do hub
- **Declaração:** `GET /auth/me` DEVE devolver `name`, `email`, `role`, `codVendedor` (`null` fora de SELLER) e `servicos`, calculados exclusivamente pela matriz `HubPermissions` (contrato, seção 4). Sem sessão → `401`; credencial de serviço → `403`.
- **Testes:** `HubPermissionsTest`, `AuthSessionServiceTest`, `AuthSessionIntegrationTest.MeTests`.

### `P-510`: Autorização pelo cargo, sem afrouxar o existente
- **Declaração:** Regras novas DEVEM decidir pelo campo `role` (o ADMIN herda `ROLE_USER`/`ROLE_SELLER` nas authorities). As regras `@PreAuthorize` existentes NÃO DEVEM ser afrouxadas: USER segue sem acesso a `/users` e `/auth/register`; SELLER segue sem acesso a produtos, categorias, fornecedores e banners.
- **Testes:** `AuthSessionIntegrationTest.RoleAuthorizationTests`.
