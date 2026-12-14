# STATE_AI — Fase 3 (fitoherb-ai)

> Worktree: `hub-por-cargo/fitoherb-ai` · branch `feat/hub-por-cargo` (de origin/develop) · sem push/PR
> Status: concluída

## Feito
- Módulo de auth (`app/core/auth.py`, `app/core/auth_dependencies.py`), settings `AUTH_*`, `PyJWT[crypto]==2.13.0`.
- `/routing/*` protegido por `AUTH_ENFORCED` (padrão `false`); `/health` e `/chat/*` inalterados.
- CORS: sem `"*"`, + `vendedor.` e `qa.` (allow_credentials=True).
- Testes: `pytest` 129 passando (83 anteriores + 46 novos em `test_hub_auth.py`, `test_hub_auth_routing.py`, `test_hub_cors.py`).
- Docs: `adr/ADR-006-autenticacao-hub-jwt-rs256-jwks.md`, `business_rules/hub.md` (P-500–P-505), `.agents/docs/.env.example`.

## Pendente (fora do escopo deste repo)
- Ligar `AUTH_ENFORCED` só depois de: IA em `ai.fitoherb.com.br` (Fase 0), frontend chamando `/routing/*` com `withCredentials` (hoje o navegador chama direto, não o backend), `AUTH_JWKS_URL`/`AUTH_ISSUER`/`SERVICE_API_KEYS` nos workflows de deploy.
- Rate limit do chat público (dívida registrada).

## Commits
- `be3089e` feat(auth): [P-500] [P-501] [P-502] valida sessao do hub via JWT RS256 e JWKS
- `d212444` feat(routing): [P-503] [P-504] protege /routing/* com cargo ou credencial de servico
- `35937f1` fix(cors): [P-505] restringe origens com credenciais e inclui vendedor.fitoherb.com.br
- `240d2a7` docs(auth): [P-500] documenta autenticacao do hub (ADR-006, regras P-500 a P-505 e .env.example)
