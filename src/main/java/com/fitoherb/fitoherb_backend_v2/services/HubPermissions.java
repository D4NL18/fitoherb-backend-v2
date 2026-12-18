package com.fitoherb.fitoherb_backend_v2.services;

import com.fitoherb.fitoherb_backend_v2.enums.HubService;
import com.fitoherb.fitoherb_backend_v2.enums.UserRole;

import java.util.Arrays;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.fitoherb.fitoherb_backend_v2.enums.HubService.*;

/**
 * P-509: matriz central de permissoes do hub (fonte unica para GET /auth/me).
 * Decide pelo cargo (campo role), nunca pelas authorities herdadas do ADMIN (P-510).
 * As linhas das abas internas espelham o que o admin-nav mostra hoje; nao alteram as regras
 * de @PreAuthorize dos endpoints existentes.
 */
public final class HubPermissions {

    private static final Map<UserRole, Set<HubService>> MATRIZ = new EnumMap<>(UserRole.class);

    static {
        MATRIZ.put(UserRole.ADMIN, EnumSet.allOf(HubService.class));
        MATRIZ.put(UserRole.USUARIO, EnumSet.of(PRODUTOS, CATEGORIAS, FORNECEDORES, BANNERS, ALTERAR_SENHA, CATALOGO));
        MATRIZ.put(UserRole.VENDEDOR, EnumSet.of(ROTAS, ALTERAR_SENHA, CATALOGO, LISTA_PRECOS, VENDEDOR));
        MATRIZ.put(UserRole.GERENTE, EnumSet.of(ROTAS, ALTERAR_SENHA, CATALOGO, LISTA_PRECOS, VENDEDOR));
    }

    private HubPermissions() {
    }

    public static List<HubService> servicosPara(UserRole role) {
        if (role == null) {
            return List.of();
        }
        Set<HubService> permitidos = MATRIZ.getOrDefault(role, EnumSet.noneOf(HubService.class));
        return Arrays.stream(HubService.values()).filter(permitidos::contains).toList();
    }

    public static boolean permite(UserRole role, HubService service) {
        return role != null && MATRIZ.getOrDefault(role, EnumSet.noneOf(HubService.class)).contains(service);
    }
}
