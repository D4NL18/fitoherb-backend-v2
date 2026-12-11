# STATE_Frontend — Fase 2 (fitoherb-frontend-v2)

> Worktree: `hub-por-cargo/fitoherb-frontend-v2` · branch `feat/hub-por-cargo` (de origin/master). Sem push/PR.
> Status: concluída

## Itens
| # | Item | Status | Commit |
|---|---|---|---|
| 2a | SessionService (`GET /auth/me`, Signals, validação defensiva) | feito | 2d30696 |
| 2b | AdminComponent/admin-nav leem o cargo do SessionService (abas iguais às de hoje) | feito | 4426301 |
| 1 | `refactor(auth)!` sem JWT em JS; interceptor com withCredentials + X-Requested-With (backend); refresh em 401; guard via sessão | feito | 8953a4d |
| 1c | (extra Fase 3) `withCredentials` nas chamadas `/routing/*` da IA; teste | feito | b1655c6 |
| 1d | (extra Fase 3, revisão) `X-Requested-With` também nas chamadas `/routing/*` da IA; teste | feito | 4824ac0 |
| 1b | `feat(config)!` environments (api./api-qa./ai.; IA de QA a confirmar) | feito | 080dea2 |
| 3 | Cadastro de usuário com SELLER + codVendedor | feito | 33f64fc |
| 4 | Aba "Serviços" (hub), primeira e inicial | feito | f4bd301 |
| 5 | Login com `?voltar=` + `validarRetorno()` + aviso no hub | feito | 04558db |
| 6 | roleGuard em /admin (3 cargos) | feito | bf9f443 |
| 7 | Build e testes finais | feito | - |
| 8 | Docs (`business_rules/hub.md` P-500..P-506, `design/plans/hub.md`) | feito | fe42810 |

## Validação (2026-12-10)
- `npm run build` (production): ok. `ng build --configuration qa`: ok. Nenhum aviso de budget; os avisos existentes de CommonJS (canvg) não vieram desta entrega.
- `ng test --watch=false --browsers=ChromeHeadless`: **240/240 SUCCESS** (baseline 166).

## Notas e desvios
- Ordem dos commits: o SessionService veio antes do `refactor(auth)!` para cada commit compilar sozinho.
- O interceptor injeta o header CSRF só no backend-v2 (`apiUrl`). As chamadas `/routing/*` à IA enviam o header por conta própria (`CommercialRoutingService`). Chat público e terceiros (Photon/Nominatim) ficam sem o header.
- `imagesBaseUrl` continua no run.app (fora do escopo pedido).
- Nova aba inicial "Serviços": SELLER deixa de abrir direto em "Rotas" (agora "Rotas" é um card/aba ao lado). Todas as outras abas ficaram iguais.
- O `TokenService` só limpa os cookies legados. `LoginRes.token` está depreciado e é ignorado.

## Pendências
- Regex do `codVendedor` (`^[A-Za-z0-9-]{1,20}$`, aparado): alinhar com o backend-v2.
- Hosts de QA dos serviços e da IA: a confirmar. A allowlist do `?voltar=` em QA está vazia e os cards de QA apontam para produção.
- Portas de dev do catálogo (4202) e do vendedor (4203): a confirmar. A do dashboard (4201) vem do launch.json do sales-predictor.
- Depende do backend da Fase 1 (`/auth/me`, cookies, CORS aceitando `X-Requested-With`) e do DNS da Fase 0 para o deploy.
