# STATE — Hub por cargo (orquestração multi-repo)

> Atualizado: 2026-12-10 16:20 · Orquestrador (sessão principal)

## Demanda
Executar todas as fases do plano `tasks/hub-fitoherb.md` (v3), em paralelo onde possível. Contrato comum: `api_contracts/auth-hub.md`.

## Triagem
- Categoria A, **T1 Full Feature** multi-repo (auth/cripto → `security` obrigatório).
- Etapa 1 (PO/Analista) e Etapa 2 (Arquiteto): **puladas** — plano v3 aprovado pelo usuário em conversa faz as vezes de especificação/arquitetura; contrato já escrito. Checkpoint dispensado: usuário ordenou execução direta.
- `designer`/`ux-reviewer`: só para a aba "Serviços" e a tela "Sem acesso"; o `developer` segue o design system existente de cada repo (sem Design Plan separado, para economizar tokens).
- `dba`: embutido no developer do backend (1 coluna + 1 tabela, migration com trava).
- `privacy-officer`: pulado — dado novo é só `cod_vendedor` (código interno, não PII sensível); revisado pelo `security`.
- Fase 0 (DNS/Cloud Run/Secret Manager) **não executada**: ação de produção, fica com o usuário (runbook em `tasks/fase0-infra.md`).
- Nada é enviado ao GitHub (push/PR) sem confirmação do usuário.

## Worktrees (branch `feat/hub-por-cargo` em todos)
| Repo | Caminho | Base | Frente | Status |
|---|---|---|---|---|
| backend-v2 | `hub-por-cargo/fitoherb-backend-v2` | origin/main | Fase 1 | em andamento |
| frontend-v2 | `hub-por-cargo/fitoherb-frontend-v2` | origin/master | Fase 2 | em andamento |
| fitoherb-ai | `hub-por-cargo/fitoherb-ai` | origin/develop | Fase 3 | em andamento |
| sales-predictor | `hub-por-cargo/fitoherb-sales-predictor` | origin/main | Fase 4a | em andamento |
| catalogo-promocoes | `hub-por-cargo/fitoherb-catalogo-promocoes` (clone novo) | origin/main | Fase 4b | em andamento |

Cada agente registra o próprio progresso em `hub-por-cargo/.agents/docs/STATE_<Frente>.md` (Backend, Frontend, AI, Dashboard, Catalogo).

## Log
- 16:20 — 5 developers lançados em paralelo.
- ~16:50 — todos interrompidos pelo limite de uso (sem commits; mudanças locais em backend 3, frontend 11, IA 7 arquivos).
- 19:04 — retomada automática: os 5 agentes foram continuados do ponto onde pararam.
- IA (Fase 3): concluída. Reviewer APROVADO; security BLOQUEADO (S-01 PyJWT) → auto-healer 1 → APROVADO (171/171 testes, 94/94 red team). Dívida: /routing, /docs e /chat abertos enquanto AUTH_ENFORCED=false.
- Dashboard (Fase 4a): developer concluído (7 commits); reviewer REPROVADO (B1 deploy padrão hub, B2 refetch JWKS) + security BLOQUEADO (S-01 PyJWT, S-05 CORS *, S-06 CSRF, S-02/03/04/07/08) → auto-healer 1.
- Frontend (Fase 2): concluído (11 commits, 240/240 testes); reviewer + security em andamento.
- ~23h — 2º limite de uso: backend (docs+build), catálogo (1 commit + 64 arquivos), auto-healer do dashboard e as revisões do frontend pararam.
- 11/12 08:30 — todos retomados.
- Frontend: reviewer APROVADO; security APROVADO c/ ressalvas (F-01..F-05) → ajustes finais + regex cod_vendedor sem hífen.
- Backend: concluído (7 commits, 366 testes). Reviewer REPROVADO (B1: falta gate de release — backend não pode sair sem Fase 0 + frontend). Security BLOQUEADO: **S-01 CRÍTICA já em produção** (qualquer logado troca a senha de qualquer conta), S-02 IDOR GET /users/{email}, S-03 troca de senha não revoga refresh; S-04..S-07 menores → auto-healer 1.

## Próximos passos
1. Developers (TDD) nos 5 repos — paralelo.
2. Quality gate: `reviewer` + `security` por repo; auto-healer até 3 tentativas.
3. Fase 6: builds/testes de todos + relatório ao usuário.

## Retomada
Se a sessão parar por limite de uso: retomar às 19h lendo este arquivo e os `STATE_<Frente>.md`, relançando só as frentes que não estão "concluída".
