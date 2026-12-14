# Plano de Implementação — Hub de Serviços Fitoherb (ADMIN / USER / SELLER)

> **Status:** v3 — todas as perguntas respondidas (2026-12-10). **Nenhum código foi escrito.** Pronto para execução após o aceite.
> **Escopo do hub:** `fitoherb-backend-v2`, `fitoherb-frontend-v2` e `fitoherb-ai`. Painel `/admin` de `fitoherb.com.br`, após o login.
> **Escopo da adoção do login:** `fitoherb-sales-predictor` (`dashboard.`) e `fitoherb-catalogo-promocoes` (`catalogo.`) passam a usar **só** o login vindo do hub (Fase 4, nesta entrega).
> **Restrição do usuário:** **não alterar as funcionalidades que já existem no painel de admin** (abas Produtos, Categorias, Fornecedores, Banners, Usuários, Rotas, Alterar Senha). O hub é **acrescentado**, não substitui nada.

---

## 1. Decisões fechadas (respostas de 2026-12-10)

| # | Pergunta | Decisão |
|---|---|---|
| 1 | Domínios | Tudo sob `fitoherb.com.br`. Hub dentro de `fitoherb.com.br/admin`. Serviços em subdomínios: `dashboard.` (Sales Predictor), `catalogo.` e **`vendedor.` (novo, outro repositório)**. |
| 2 | Vínculo vendedor ↔ ERP | Decidido pelo plano: **campo `cod_vendedor` no cadastro do usuário** (seção 4). |
| 3 | Permissões | **ADMIN:** tudo. **USER:** os CRUDs que já existem no admin, menos Usuários. **SELLER:** acesso a `vendedor.fitoherb.com.br` (rotas e demais funções do vendedor, em repositório novo). |
| 4 | Home do catálogo pública | Sim, continua aberta para as farmácias. |
| 5 | Vendedor perde "anteriores" no catálogo | Sim. |
| 6 | Edição do catálogo | **Só ADMIN.** |
| 7 | Abertura e token | Nova aba. Token migra para cookie `HttpOnly`. |
| 8 | Domínios da API e da IA | `api.fitoherb.com.br` (+ `api-qa.`) e `ai.fitoherb.com.br` aprovados. |
| 9 | USER no catálogo | **Não** vê anteriores nem futuros: só ADMIN. USER fica igual ao SELLER no catálogo (mês atual). |
| 10 | Login de `dashboard.` e `catalogo.` | **Usam o login vindo do hub.** Basic do Sales Predictor e `MENU_SENHA` do catálogo saem após a transição. |
| 11 | Acesso direto pela URL do serviço | Sem sessão → login do site → volta à página originalmente pedida, **tudo na mesma aba** (seção 3.1). Vale também para `vendedor.`. |

### 1.1 Matriz de permissões final

| Área | ADMIN | USER | SELLER |
|---|---|---|---|
| Admin: Produtos, Categorias, Fornecedores, Banners (CRUD existente) | ✅ | ✅ | ❌ |
| Admin: Usuários (CRUD) | ✅ | ❌ | ❌ |
| Admin: Rotas e Alterar Senha (abas existentes) | ✅ | como hoje | como hoje (não mexer) |
| `dashboard.` — Sales Predictor (todos os vendedores) | ✅ | ❌ | ❌ |
| `catalogo.` — mês atual | ✅ | ✅ | ✅ |
| `catalogo.` — anteriores e futuros (leitura) | ✅ | ❌ | ❌ |
| `catalogo.` — definir edição ativa / editar | ✅ | ❌ | ❌ |
| `vendedor.` — app do vendedor (próprias vendas, rotas…) | ✅ (vê tudo) | ❌ | ✅ só o próprio `cod_vendedor` |
| Hub (`/admin`, nova aba "Serviços") | ✅ todos os cards | cards permitidos | cards permitidos |

---

## 2. O que o código mostra (Passo 0, resumo)

- **Cargos:** `UserRole` já tem `ADMIN, USER, SELLER`; a claim `role` já vai no JWT; `/users` e `/auth/register` já exigem ADMIN; produtos, categorias e fornecedores já exigem `isAdminOrUser()`. **A regra de USER já está pronta no backend** — o trabalho é não quebrá-la.
- **ADMIN herda `ROLE_USER` e `ROLE_SELLER`** em `User.getAuthorities()`. Regras "só seller" devem olhar a claim `role`, não a authority.
- **Token no frontend:** cookie `fitoherb_token` gravado por JavaScript (legível, viola `security-anti-patterns`). O backend também grava `fitoherb_jwt` `HttpOnly`, sem `Secure`/`SameSite`.
- **Backend e IA não estão em `fitoherb.com.br`:** `environment.ts` aponta para `*.run.app`. `api.fitoherb.com.br` e `ai.fitoherb.com.br` **não resolvem no DNS hoje**. `dashboard.` e `catalogo.` resolvem; `vendedor.` ainda não. CORS do backend e da IA já liberam `fitoherb.com.br`, `www.` e `qa.`.
- **Falha no refresh atual:** `POST /auth/refresh` aceita **JWT expirado de qualquer idade** (`validateAndGetSubjectEvenIfExpired`), e o cookie dura 30 dias com "lembrar-me". Um token vazado pode ser renovado para sempre. Corrigir junto com a migração.
- **Fitoherb AI:** nenhuma autenticação; é chamado pelo backend (aba Rotas) e pelo chat público do site.
- **Sales Predictor:** HTTP Basic global com usuário/senha únicos. **Catálogo:** senha única `MENU_SENHA` + cookie próprio `__Host-fh_sessao`; bloqueio por mês feito no servidor.

---

## 3. Arquitetura de login entre serviços (revista)

Com todos os serviços sob `fitoherb.com.br`, o ticket de uso único da v1 deixa de ser necessário. **Recomendação: um cookie de sessão no domínio-pai, com JWT assinado em RS256 e chave pública publicada (JWKS).**

```
login em fitoherb.com.br ──► api.fitoherb.com.br/auth/login
   Set-Cookie: fh_access=<JWT RS256, 15 min>; Domain=fitoherb.com.br; HttpOnly; Secure; SameSite=Lax; Path=/
   Set-Cookie: fh_refresh=<opaco, rotativo>;   (host-only em api.fitoherb.com.br) HttpOnly; Secure; SameSite=Strict; Path=/auth

card do hub ──nova aba──► https://dashboard.fitoherb.com.br   (o navegador envia fh_access sozinho)
   serviço valida a assinatura com a chave pública de api.fitoherb.com.br/.well-known/jwks.json
   e autoriza pela claim role (e cod_vendedor no vendedor.)
   token expirado ──► redireciona para fitoherb.com.br/login?voltar=<subdomínio da allowlist>
```

Por que assim:

- **Nenhum token na URL**, nenhum segredo copiado: os serviços só têm a **chave pública**. Com o HS256 atual, quem valida também consegue emitir tokens de ADMIN.
- O `fh_refresh` **nunca chega aos subdomínios** (cookie host-only da API, `Path=/auth`): um subdomínio comprometido não consegue renovar a sessão.
- Access token curto (15 min) limita o estrago de um vazamento; refresh rotativo, guardado com hash no banco e revogável (logout de verdade).
- **CSRF:** `SameSite=Lax` + exigir header `X-Requested-With` (ou token double-submit) em POST/PUT/PATCH/DELETE no backend. Hoje, com Bearer, o CSRF não importava; com cookie passa a importar.
- **QA isolado:** `qa.fitoherb.com.br` está no mesmo domínio-pai. QA usa outro nome de cookie (`fh_access_qa`) e **outro par de chaves**, para um token de QA nunca valer em produção.

### 3.1 Acesso direto pela URL do serviço (decisão do usuário de 2026-12-10)

Dois caminhos de entrada, com comportamento diferente de aba:

| Entrada | Aba |
|---|---|
| Card do hub (`/admin` → Serviços) | **nova aba** (decisão 7) |
| URL do serviço digitada, favorito ou link recebido, sem sessão | **mesma aba** em todo o percurso: serviço → login do site → serviço |

```
1. Usuário abre https://dashboard.fitoherb.com.br/financeiro?mes=2026-11   (sem cookie ou com fh_access expirado)
2. Servidor do serviço tenta renovar? Não: o refresh é host-only da API. Ele responde 302 para
   https://fitoherb.com.br/login?voltar=https%3A%2F%2Fdashboard.fitoherb.com.br%2Ffinanceiro%3Fmes%3D2026-11
   (chamadas de API do SPA recebem 401 e o interceptor faz o mesmo redirect com window.location.href atual)
3. Login do site: se já houver sessão válida (ou renovável via /auth/refresh), pula o formulário.
   Senão, o usuário entra com e-mail e senha.
4. Após o login: validarRetorno(voltar) ──ok──► window.location.assign(voltar)   (mesma aba, mesmo caminho e query)
                                       └─inválido─► /admin (hub)
5. Serviço recebe o cookie fh_access, valida e confere o cargo:
   permitido ► abre a página originalmente pedida
   não permitido ► tela "Sem acesso a este serviço" com link para o hub (nenhum dado é enviado)
```

Regras de segurança do `voltar` (função pura `validarRetorno`, testada):
- só `https:` (em dev, `http://localhost:<porta>` dos serviços, via `environment`);
- host **exatamente** em uma allowlist fixa por ambiente: `dashboard.fitoherb.com.br`, `catalogo.fitoherb.com.br`, `vendedor.fitoherb.com.br` (e equivalentes de QA). Nada de sufixo/curinga, nada de `fitoherb.com.br.evil.com`, `//evil.com`, `javascript:`, userinfo (`user@host`) ou porta não prevista;
- caminho e query preservados; fragmento (`#...`) é descartado;
- tamanho máximo de 2.048 caracteres;
- o `voltar` nunca é logado com query (pode conter filtros de negócio).

Antes do redirect, cada serviço guarda só a URL atual; nenhum estado sensível vai na URL. Se o cargo não tiver acesso ao serviço de origem, o login **não** devolve para lá: vai ao hub com o aviso "Seu cargo não tem acesso a <serviço>" (evita loop login ↔ serviço). Para isso o login consulta os `servicos[]` de `GET /auth/me` antes de redirecionar.

**Pré-requisito de infraestrutura (bloqueante):** mapear o backend para **`api.fitoherb.com.br`** (e `api-qa.`) e a IA para **`ai.fitoherb.com.br`**. Sem isso o cookie da API é cookie de terceiro para o site (Safari bloqueia), e foi provavelmente por isso que o token foi parar num cookie legível por JS.

---

## 4. Vínculo do vendedor (decisão da pergunta 2)

**Campo `cod_vendedor` na tabela `users`**, preenchido pelo ADMIN no cadastro.

| Alternativa | Por que não |
|---|---|
| Vínculo por e-mail | O e-mail do login pode não existir no ERP ou ser diferente (pessoal × corporativo); troca de e-mail quebraria o filtro silenciosamente. |
| Tabela de mapeamento N:N | Só vale se um vendedor responder por vários códigos do ERP. Ninguém citou esse caso; dá para evoluir depois sem migração destrutiva. |

Regras: `VARCHAR` nullable; **obrigatório quando `role = SELLER`** e proibido para os demais (Bean Validation condicional); **único** (índice parcial `WHERE cod_vendedor IS NOT NULL`); formato validado por regex do código do ERP; mudança registrada na auditoria (`updated_by` já existe). Vai no JWT como claim `cod_vendedor` **só para SELLER**. Fase seguinte opcional: o campo vira um select alimentado pela lista de vendedores do ERP.

> **Regra de segurança para o repositório `vendedor.`:** o `cod_vendedor` usado em qualquer consulta vem **somente do token validado**, nunca de query, body ou path. Teste de contrato: vendedor A nunca recebe linha de vendedor B.

---

## 5. Plano de execução

Uma branch por repositório (`feat/hub-por-cargo`), commits atômicos em Conventional Commits, regras novas `P-XXX` em `.agents/docs/business_rules/hub.md` e ADR da autenticação em `.agents/docs/adr/` de cada repo.

### Fase 0 — Infraestrutura (você ou o `devops`)
1. Domain mapping no Cloud Run: `api.fitoherb.com.br`, `api-qa.fitoherb.com.br`, `ai.fitoherb.com.br` (e reservar `vendedor.`).
2. Par de chaves RS256 por ambiente no Secret Manager (privada só no backend).

### Fase 1 — fitoherb-backend-v2
1. `feat(auth)`: emissão RS256 com `kid` + `GET /.well-known/jwks.json`. Durante a transição, aceitar também tokens HS256 ainda válidos (máx. 2 h) para ninguém ser deslogado no deploy.
2. `feat(auth)!`: cookies `fh_access` (domínio-pai) e `fh_refresh` (host-only, rotativo, tabela `refresh_tokens` com hash, expiração e revogação). `/auth/refresh` deixa de aceitar JWT expirado. O filtro lê o cookie e, por 1 release, ainda aceita `Authorization: Bearer`. `LoginRes` mantém o token no corpo só nesse release (marcado como depreciado). Rodapé do commit descrevendo a migração.
3. `feat(security)`: proteção CSRF para métodos que alteram estado; `Secure`/`SameSite` explícitos; CORS incluindo os subdomínios necessários.
4. `feat(users)`: coluna `cod_vendedor` (migration com trava anti-perda) + validação condicional em `RegisterReq`/`UserReq` + claim no JWT.
5. `feat(auth)`: `GET /auth/me` → `{nome, email, role, codVendedor, servicos[]}`, com os serviços calculados por uma **matriz de permissões central** (`HubPermissions`) testada — fonte única para o hub e para as claims.
6. Testes: login dos 3 cargos; refresh rotativo, reuso de refresh revogado, refresh com JWT expirado → 401; USER 403 em `/users`; SELLER 403 em produtos/categorias/fornecedores/banners; CSRF sem header → 403; JWKS servindo a chave atual.

### Fase 2 — fitoherb-frontend-v2
1. `refactor(auth)`: `TokenService` deixa de gravar/ler `fitoherb_token` e `fitoherb_user_role`; interceptor só com `withCredentials` + header CSRF; refresh em 401 continua. `environment.ts` → `https://api.fitoherb.com.br`.
2. `feat(admin)`: `SessionService` (Signals) alimentado por `GET /auth/me`, usado pelo `admin-nav` para escolher as abas — **mesmas abas e mesmo comportamento de hoje** por cargo.
3. `feat(users)`: o select de cargo ganha `SELLER` (`RegisterReq` aceita os 3) e o campo **Código do vendedor (ERP)** aparece só para SELLER. Resto do formulário intacto.
4. `feat(admin)`: **nova aba "Serviços" (hub)**, primeira da lista e tela inicial após o login, com cards de `servicos[]`: Dashboard, Catálogo, Área do Vendedor (externos, `target="_blank"` + `rel="noopener noreferrer"`) e atalhos para as abas internas existentes. Nenhuma aba existente é removida ou alterada.
5. `feat(login)`: retorno ao serviço de origem (fluxo completo na seção 3.1). `LoginComponent` lê `?voltar=`, valida com `validarRetorno()` e, após o login, faz `window.location.assign(voltar)` **na mesma aba**; se o usuário já estiver logado ao abrir `/login?voltar=`, redireciona direto, sem mostrar o formulário. `voltar` inválido é ignorado e o login segue para o hub.
6. `feat(auth)`: `roleGuard` (`CanActivateFn`) para a rota do hub e para rotas futuras. As abas atuais continuam como estão (o backend já nega o acesso).
7. Validação: `npm run build`; testes do `SessionService`, do hub por cargo e de `validarRetorno` (casos válidos com caminho/query; inválidos: outro host, sufixo enganoso, `//host`, `javascript:`, userinfo, `http:` em produção, URL longa).

### Fase 3 — fitoherb-ai
1. `feat(auth)`: dependência FastAPI que valida o JWT RS256 pelo JWKS (cookie `fh_access` ou `Authorization: Bearer`) e expõe `{email, role, cod_vendedor}`.
2. `feat(auth)`: credencial de serviço (`X-API-Key` própria) para as chamadas do backend-v2 (aba Rotas) e do futuro `vendedor.`.
3. Rotas de roteirização (`/routing/*`) exigem ADMIN, SELLER ou a credencial de serviço; **ligado por flag `AUTH_ENFORCED`**, desligado até o backend enviar a credencial, para não quebrar a aba Rotas.
4. Chat público do site: **sem mudança de acesso** nesta versão (registrar rate limit como dívida).
5. Testes: token válido de cada cargo, token de QA em produção → 401, assinatura forjada → 401, flag desligada mantém o comportamento atual.

### Fase 4 — dashboard. e catalogo. passam a usar o login do hub (nesta entrega, 1 PR por repo)
Os dois serviços deixam de ter login próprio e seguem o fluxo da seção 3.1: sem cookie válido → `302` (navegação) ou `401` + redirect pelo interceptor (chamada de API) para `fitoherb.com.br/login?voltar=<URL completa pedida>`, na mesma aba; com cookie de cargo sem permissão → página "sem acesso" com link de volta ao hub (nunca os dados). No catálogo, o redirect só acontece nas áreas restritas: a home e o mês atual seguem públicos, sem login.

**dashboard. (sales-predictor):**
1. `feat(auth)`: middleware ASGI que valida o `fh_access` via JWKS (cache da chave, respeitando o `kid`) no lugar do `HTTPBasicAuthASGIMiddleware`; **só ADMIN** em toda a API e no SPA.
2. Mantém as isenções atuais: `OPTIONS` de CORS e a rota interna do Cloud Scheduler com OIDC (`/internal/v1/affinity-index/sync`).
3. `identity.py` passa a usar o e-mail do token em `updatedBy` (hoje usa o usuário Basic).
4. Basic fica só atrás de flag para desenvolvimento local; removido de produção ao fim da transição.
5. SPA Angular: interceptor trata 401 redirecionando para o login do hub.
6. Testes: ADMIN 200; USER e SELLER 403; sem cookie 401/redirect; token de QA em produção 401; Scheduler OIDC continua passando.

**catalogo.:**
1. `feat(seguranca)`: `servidor/seguranca/sso.ts` (sem dependências novas, `node:crypto` para RS256 + JWKS) lendo o `fh_access`.
2. `feat(dominio)`: `exigeCargo(id, mesAtual, ativaId) → PUBLICO | ADMIN`, função pura com TSDoc e testes `P-0XX`:
   - `/`, a edição ativa e o mês atual: **públicos** (farmácias, USER e SELLER);
   - anteriores e futuros (leitura e download): **só ADMIN**;
   - definir edição ativa e demais ações do menu restrito: **só ADMIN**.
3. Aplicar no gate de `/edicoes/<id>/**`, nas listas (`/api/v1/edicoes`, `edicao-futura`, `edicao-ativa/opcoes`) e em `/api/v1/downloads`.
4. Remover `MENU_SENHA`, o formulário de senha e o cookie `__Host-fh_sessao` (ADR novo substituindo o ADR-007). O exportador local continua funcionando como hoje (sob `ng serve` o gate não se aplica).
5. Menu do catálogo mostra as subtelas de anteriores/futuras/ativa só para ADMIN (o servidor é quem protege).

### Fase 5 — vendedor.fitoherb.com.br (repositório novo, fora deste plano)
Entregar ao novo repo: o contrato da sessão (cookie, JWKS, claims `role` e `cod_vendedor`), o fluxo de redirect da seção 3.1, a regra de filtro por token e o teste de isolamento entre vendedores. As funções de rota do vendedor que hoje estão na aba Rotas do admin **continuam lá** até você decidir migrá-las.

### Fase 6 — Validação
`./gradlew build` + testes (backend), `npm run build` (frontend), `pytest` (IA). Roteiro manual com 3 contas de teste (seed em `.agents/docs/db/seeds/`): admin vê todos os cards e abas; user vê os CRUDs sem Usuários e não vê Dashboard; seller vê só Área do Vendedor + Catálogo e as abas de hoje; tentativa direta às APIs com cookie de seller → 403. Relatório do que foi e do que não foi testado.

---

## 6. Ordem e dependências

```
Fase 0 (DNS + chaves) ─► Fase 1 (backend) ─┬─► Fase 2 (frontend)
                                            ├─► Fase 3 (IA)
                                            └─► Fase 4 (dashboard / catálogo) ─► Fase 5 (vendedor.)
                                                                                Fase 6 no fim de cada entrega
```

Deploy: backend primeiro (aceitando cookie **e** Bearer), depois frontend, depois remover o Bearer e o token do corpo num release seguinte.

---

## 7. Pendências

Nenhuma pergunta de negócio em aberto. Resta só a execução da **Fase 0** (domain mapping de `api.`, `api-qa.` e `ai.` no Cloud Run + chaves RS256 no Secret Manager), que bloqueia o deploy, mas não o desenvolvimento local.
