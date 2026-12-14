package com.fitoherb.fitoherb_backend_v2.enums;

/**
 * Servicos do hub por cargo. Os nomes sao IDs estaveis do contrato (GET /auth/me → servicos[]).
 * A ordem define a ordem dos cards.
 */
public enum HubService {
    PRODUTOS,
    CATEGORIAS,
    FORNECEDORES,
    BANNERS,
    USUARIOS,
    ROTAS,
    ALTERAR_SENHA,
    /** dashboard.fitoherb.com.br (Sales Predictor). */
    DASHBOARD,
    /** catalogo.fitoherb.com.br, mes atual. */
    CATALOGO,
    /** catalogo.: anteriores, futuros e definir edicao ativa. */
    CATALOGO_ADMIN,
    /** catalogo.: Lista de Precos do mes (/menu/lista-precos). */
    LISTA_PRECOS,
    /** vendedor.fitoherb.com.br. */
    VENDEDOR
}
