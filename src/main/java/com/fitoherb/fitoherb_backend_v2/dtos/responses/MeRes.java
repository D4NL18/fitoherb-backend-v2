package com.fitoherb.fitoherb_backend_v2.dtos.responses;

import com.fitoherb.fitoherb_backend_v2.enums.HubService;
import com.fitoherb.fitoherb_backend_v2.enums.UserRole;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

@Schema(description = "Sessão atual do hub: identidade, cargo e serviços permitidos")
public record MeRes(
        @Schema(description = "Nome do usuário", example = "Maria Vendedora")
        String name,
        @Schema(description = "E-mail do usuário", example = "maria@fitoherb.com.br")
        String email,
        @Schema(description = "Cargo", example = "VENDEDOR")
        UserRole role,
        @Schema(description = "Código do vendedor no ERP; null fora de VENDEDOR", example = "V0123", nullable = true)
        String codVendedor,
        @Schema(description = "Serviços do hub permitidos ao cargo (IDs estáveis)", example = "[\"ROTAS\",\"ALTERAR_SENHA\",\"CATALOGO\",\"VENDEDOR\"]")
        List<HubService> servicos
) {
}
