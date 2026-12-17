package com.fitoherb.fitoherb_backend_v2.services;

import com.fitoherb.fitoherb_backend_v2.enums.HubService;
import com.fitoherb.fitoherb_backend_v2.enums.UserRole;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static com.fitoherb.fitoherb_backend_v2.enums.HubService.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * P-509: matriz central de servicos do hub (contrato auth-hub, secao 4).
 */
class HubPermissionsTest {

    @Test
    @DisplayName("ADMIN ve todos os servicos, na ordem estavel do enum")
    void adminSeesEverything() {
        assertEquals(Arrays.asList(HubService.values()), HubPermissions.servicosPara(UserRole.ADMIN));
    }

    @Test
    @DisplayName("USUARIO: CRUDs existentes sem Usuarios, Alterar Senha e Catalogo (mes atual)")
    void userServices() {
        assertEquals(List.of(PRODUTOS, CATEGORIAS, FORNECEDORES, BANNERS, ALTERAR_SENHA, CATALOGO),
                HubPermissions.servicosPara(UserRole.USUARIO));
    }

    @Test
    @DisplayName("VENDEDOR: Rotas, Alterar Senha, Catalogo (mes atual) e Area do Vendedor")
    void sellerServices() {
        assertEquals(List.of(ROTAS, ALTERAR_SENHA, CATALOGO, LISTA_PRECOS, VENDEDOR),
                HubPermissions.servicosPara(UserRole.VENDEDOR));
    }

    @Test
    @DisplayName("GERENTE: role vazia por enquanto, sem nenhum servico permitido")
    void gerenteHasNoServices() {
        assertTrue(HubPermissions.servicosPara(UserRole.GERENTE).isEmpty());
        for (HubService service : HubService.values()) {
            assertFalse(HubPermissions.permite(UserRole.GERENTE, service), service.name());
        }
    }

    @Test
    @DisplayName("So ADMIN acessa DASHBOARD, USUARIOS e CATALOGO_ADMIN")
    void adminOnlyServices() {
        for (HubService service : List.of(DASHBOARD, USUARIOS, CATALOGO_ADMIN)) {
            assertTrue(HubPermissions.permite(UserRole.ADMIN, service));
            assertFalse(HubPermissions.permite(UserRole.USUARIO, service), service.name());
            assertFalse(HubPermissions.permite(UserRole.VENDEDOR, service), service.name());
            assertFalse(HubPermissions.permite(UserRole.GERENTE, service), service.name());
        }
    }

    @Test
    @DisplayName("Cargo nulo nao recebe nenhum servico")
    void nullRoleGetsNothing() {
        assertTrue(HubPermissions.servicosPara(null).isEmpty());
        assertFalse(HubPermissions.permite(null, CATALOGO));
    }

    @Test
    @DisplayName("IDs estaveis do contrato")
    void stableIds() {
        assertEquals(List.of("PRODUTOS", "CATEGORIAS", "FORNECEDORES", "BANNERS", "USUARIOS", "ROTAS",
                        "ALTERAR_SENHA", "DASHBOARD", "CATALOGO", "CATALOGO_ADMIN", "LISTA_PRECOS", "VENDEDOR"),
                Arrays.stream(HubService.values()).map(Enum::name).toList());
    }

    @Test
    @DisplayName("A lista devolvida e imutavel")
    void immutable() {
        assertThrows(UnsupportedOperationException.class, () -> HubPermissions.servicosPara(UserRole.USUARIO).add(DASHBOARD));
    }
}
