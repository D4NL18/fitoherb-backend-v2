# Entidade / Feature: Hub por cargo — dívidas de segurança (backend-v2)

Dívidas registradas na revisão de segurança da Fase 1 (`reviews/hub-security.md`, tentativa 1 do auto-healer). Prazo: **release seguinte à do hub** (a mesma que remove Bearer, HS256 legado e `LoginRes.token`).

## 1. Dúvidas Resolvidas (Especificação)
- **Dúvida:** A correção de S-01 deve exigir a senha atual na troca da própria senha?
  - **Decisão:** Não nesta release. A tela "Alterar Senha" (`fitoherb-frontend-v2/src/app/views/admin/admin.component.ts`) tem o campo `currentPassword` no formulário, mas envia só `{ password }` para `PATCH /users/update-password/{email}`. Exigir agora quebraria a tela existente. A S-01 foi corrigida pela autorização (`isAdmin() or isSelf(#email)`); a senha atual fica como a Tarefa 2 abaixo.

---

## 2. Tarefas e Etapas de Desenvolvimento

### Tarefa 1: Limite de tentativas no login (S-04, MÉDIA)

**Problema:** `POST /auth/login` não tem rate limit nem bloqueio temporário. O red team (V4) fez 30 tentativas de senha errada seguidas sem nenhum 429, e o login continuou liberado. Com refresh de até 30 dias, uma senha adivinhada vale por muito tempo.

**Correção sugerida:**
- Limitar por e-mail e por IP (`X-Forwarded-For` do Cloud Run, só o primeiro salto confiável), por exemplo com Bucket4j em memória (uma instância) ou Redis/Postgres (várias instâncias). Regra: 5 falhas a cada 15 min por e-mail e 20 por IP.
- Ao estourar o limite: `429` com `Retry-After` e corpo `RestErrorMessage` `code=LOGIN_RATE_LIMITED`, com a mesma resposta para e-mail existente e inexistente (sem enumeração). Backoff exponencial curto entre falhas.
- Zerar o contador do e-mail após um login bem-sucedido.
- No log, registrar o hash SHA-256 do e-mail, nunca o e-mail nem a senha.

**Critérios de Aceite:**
- [ ] A 6ª falha em 15 min para o mesmo e-mail responde 429 com `Retry-After`.
- [ ] Um e-mail inexistente recebe exatamente a mesma resposta.
- [ ] Um login correto após o bloqueio expirar funciona e zera o contador.
- [ ] Nenhum log contém o e-mail ou a senha.

### Tarefa 2: Exigir a senha atual na troca da própria senha (complemento da S-01)

**Problema:** um access token roubado (válido por até 15 min) basta para trocar a senha da própria conta e tomá-la.

**Correção sugerida (coordenada com o frontend):**
- `PasswordUpdateReq` ganha `currentPassword`. Quando `isSelf(email)` e o usuário não é ADMIN trocando a senha de outra conta, o backend confere `passwordEncoder.matches(currentPassword, user.getPassword())`.
- Senha atual errada: `400`, com `errors.currentPassword = "A senha atual está incorreta."`.
- Frontend: enviar `currentPassword` (o campo já existe no formulário). Publicar o frontend antes de passar a exigir, ou aceitar a ausência do campo por uma release, com log de aviso sem dados.

**Critérios de Aceite:**
- [ ] Trocar a própria senha sem `currentPassword`, ou com ele errado, responde 400.
- [ ] Trocar a própria senha com `currentPassword` correto responde 200 e revoga as sessões (S-03, já implementado).
- [ ] ADMIN trocando a senha de outra conta não precisa da senha atual.
