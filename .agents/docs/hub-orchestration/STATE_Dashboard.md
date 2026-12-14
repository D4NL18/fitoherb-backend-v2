# STATE — Fase 4a: dashboard.fitoherb.com.br (fitoherb-sales-predictor)

Worktree: `fitoherb-sales-predictor` · branch `feat/hub-por-cargo` (de origin/main `3610369`) · sem push/PR.

**Status:** concluída (correções do auto-healer, tentativa 1 de 3, aplicadas; aguardando reavaliação do reviewer e do security)

## Baseline (antes de qualquer mudança)
- `pytest`: 1632 passed, 10 failed, 2 errors. Falhas pré-existentes, todas por falta de `DB_*` no worktree sem `.env`: `tests/test_api.py` (5), `tests/test_database.py` (3), `tests/test_dynamic_sku_pricing.py` (2), `tests/test_meta_tuner.py` (2 errors).
- Karma: 576 passed, 6 failed (pré-existentes). `ng build`: OK com aviso de budget inicial (593,86 kB > 512 kB) já existente.

## Feito (commits)
- `ef89b5e` test(auth): `tests/test_hub_session.py` (42 testes)
- `24c49a3` feat(auth)!: `src/core/hub_session.py` + `AuthASGIMiddleware`/`HubSessionASGIMiddleware` (`src/core/auth.py`); `AUTH_MODE` (hub padrão, basic por flag); `.env.example`; `PyJWT[crypto]==2.13.0`; testes do Basic passam a ligar `AUTH_MODE=basic`
- `45a0aef` feat(dashboard): `identity.py` usa o `sub` validado em `updatedBy`
- `9ee41bf` ci(deploy): variáveis públicas do hub no Cloud Run (`--set-env-vars` substitui tudo, então precisavam estar no workflow)
- `79d29ba` feat(frontend): interceptor (`withCredentials`, 401 → login com `voltar`, 403 AUT-002 → "Sem acesso")
- `e3d0d18` docs(auth): `ADR-012-sessao-do-hub-fitoherb.md` + `business_rules/hub.md` (P-200..P-209)
- `e6cef55` docs(state): STATE.md do repo

## Resultado
- pytest: 1674 passed; mesmas 10 falhas + 2 erros de DB do baseline (o `test_performance` de sales_trend oscilou 1 vez sob carga e passa isolado).
- Karma: 583 passed (+7 novos), as mesmas 6 falhas do baseline. `ng build` OK (600,78 kB inicial, +6,9 kB).

## Auto-healer (tentativa 1): correções feitas
Pareceres: `fitoherb-sales-predictor/.agents/docs/reviews/hub-reviewer.md` e `hub-security.md` (não versionados por mim).
- `b9b30d7` S-01: PyJWT 2.15.1; ValueError/TypeError/RecursionError/OverflowError no header e no decode viram 401 (teste com header aninhado)
- `ee24612` B2+S-02: no máximo 1 tentativa de fetch do JWKS a cada 30 s (teste concorrente com 20 chamadas exige `calls == 1`); cache vale no máximo 24 h, depois 503
- `17b80e2` S-03: `except` por JWK, `keys` precisa ser lista, parse vazio mantém as chaves anteriores
- `548e05c` S-04: JWKS e issuer só https (http só localhost)
- `e1dc897` S-05: CORS por allowlist `CORS_ORIGINS` (`src/core/cors.py`), config inválida derruba a inicialização
- `9d1d78d` S-06: escrita com cookie exige `X-Requested-With: XMLHttpRequest` (403 AUT-004; Bearer isento); interceptor envia o header
- `4550259` S-08: lockout do Basic pelo par direto ou último IP do XFF com proxy confiável (`PROXIES_CONFIAVEIS` aceita CIDR); `PUBLIC_BASE_URL` passa a ter prioridade no `voltar`
- `72f9a98` B1: `AUTH_MODE` padrão `basic` no deploy + passo que cancela o job se o modo não for basic e o JWKS não responder 200 com chaves; CI roda os testes novos
- `590afdf` S-07: `.agents/docs/tasks/hub-corte-basic.md`
- `2430643` docs: ADR-012 e `business_rules/hub.md` atualizados

Resultados: pytest 1756 passed + as 12 falhas/erros de DB do baseline · red team 66/66 (rodado do repo, arquivo no scratchpad) · Karma 1022 SUCCESS, 6 FAILED (as mesmas specs do baseline: 5 Churn, 1 NewProduct) · `ng build` OK (600,84 kB; aviso de budget pré-existente).

## Pendências
- Corte para `hub`: commit separado após Fases 0/1/2 (`tasks/hub-corte-basic.md`).
- `PROXIES_CONFIAVEIS` em produção (faixa do par direto do Cloud Run) a confirmar pelo DevOps; sem ela, o lockout do Basic é por par compartilhado.
- Não bloqueantes do reviewer em aberto: SRP de `auth.py`, `_caller_identifier` da F7 ainda decodifica Basic não validado, fixtures em `tests/conftest.py`, GLOSSARY, estado do redirect em signal.
