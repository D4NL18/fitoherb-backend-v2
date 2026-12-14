# Fase 0 — Infraestrutura (executar manualmente; ação de produção)

> Não executada por agentes. Bloqueia o **deploy**, não o desenvolvimento local.

1. **Domain mapping no Cloud Run** (projeto GCP do backend/IA; ou Load Balancer se o projeto já usar um):
   - `api.fitoherb.com.br` → serviço do backend-v2 (prod)
   - `api-qa.fitoherb.com.br` → backend-v2 QA
   - `ai.fitoherb.com.br` → fitoherb-ai (prod)
   - reservar `vendedor.fitoherb.com.br` para o repo novo
   - criar os registros CNAME/A/AAAA indicados pelo Cloud Run no DNS de `fitoherb.com.br` e aguardar o certificado gerenciado.
2. **Chaves RS256** (uma por ambiente; nunca a mesma em QA e prod):
   ```
   openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out fh-prod.pem
   ```
   Guardar no Secret Manager como `AUTH_JWT_PRIVATE_KEY` (+ `AUTH_JWT_KEY_ID`, ex. `prod-2026-12`) e montar só no serviço do backend-v2. Apagar o arquivo local depois.
3. **Variáveis por serviço** (ver contrato `api_contracts/auth-hub.md`):
   - backend-v2: `AUTH_ISSUER=https://api.fitoherb.com.br`, `AUTH_COOKIE_DOMAIN=fitoherb.com.br`, `AUTH_COOKIE_NAME=fh_access` (QA: `fh_access_qa`), `AUTH_REFRESH_COOKIE_NAME=fh_refresh` (QA: `fh_refresh_qa`)
   - IA, dashboard, catálogo: `AUTH_JWKS_URL=https://api.fitoherb.com.br/.well-known/jwks.json`, `AUTH_ISSUER`, `AUTH_COOKIE_NAME`, `AUTH_LOGIN_URL=https://fitoherb.com.br/login`, `PUBLIC_BASE_URL` (dashboard/catálogo)
   - IA: `SERVICE_API_KEYS` (gerar chave para o backend-v2) e, quando o backend já enviar a chave, `AUTH_ENFORCED=true`.
4. **Ordem de deploy:** backend-v2 → frontend-v2 → IA/dashboard/catálogo → (release seguinte) remover Bearer e `LoginRes.token`.
