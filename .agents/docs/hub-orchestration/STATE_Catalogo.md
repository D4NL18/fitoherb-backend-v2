# STATE — Fase 4b (catalogo. = fitoherb-catalogo-promocoes)

Repo: `fitoherb-catalogo-promocoes`, branch `feat/hub-por-cargo` (sem push/PR).
Status: em andamento

## Linha de base (antes de qualquer mudança)
- `test:servidor`: 78 arquivos, 1795 passaram, 2 pulados.
- `test:site`: 55 arquivos, 984 passaram.
- `test:scripts`: 1 falha pré-existente (`importar-cli.spec.ts` "sem o id da edição", timeout ~5,9 s; não relacionada), 726 passaram.
- `typecheck:servidor`: ok.

## Feito
- Leitura do plano, contrato `auth-hub.md`, ADR-005/006/007, ARCHITECTURE, regras e código.
- `servidor/seguranca/sso.ts`: JWT RS256 via JWKS só com `node:crypto` (cache 5 min, refetch por kid ≤ 1/30 s, retry após falha ≤ 1/30 s, chave boa vale ≤ 24 h, set vazio não apaga chaves, entrada malformada = INVÁLIDO).
- Domínio: `exigeCargo`, `baixavel(id, ativa, admin)`, erros AUT-001/002/003.
- Servidor: gates ADMIN (edições, listas, edição futura, edição ativa, downloads, upload), 302 com `voltar` de `PUBLIC_BASE_URL`, 401/403/503, `GET /api/v1/sessao` = `{cargo}`, senha/sessão/limite removidos; config https (http só localhost).
- Anti-CSRF: Origin (inalterado) + `X-Requested-With: XMLHttpRequest` obrigatório com cookie; testes de CORS.
- `test:servidor`: 68 arquivos, 1650 passaram, 2 pulados; `typecheck:servidor` ok.

## Pendente
- SPA (AcessoService, interceptor 401 → login, Sem acesso 403, menu só ADMIN, X-Requested-With, remoção do desbloqueio).
- Docs (ADR-010, ARCHITECTURE, api_contracts/sso.md, business_rules, .env.example).
- Rodar `test:site`, `test:scripts`, `ng build`.

## Commits
- `2a25898` feat(seguranca): [P-135] valida o token do hub (RS256 via JWKS) com node:crypto
- `7d4378a` feat(dominio)!: [P-130] [P-131] [P-136] cargo exigido por edição e download por cargo
- `a41375c` feat(servidor)!: [P-131..P-134] área restrita exige ADMIN do hub e remove a senha única
- (próximo) fix(seguranca): JWKS endurecido
- `58c33f4` feat(seguranca)!: [P-132] X-Requested-With nos métodos que alteram estado
