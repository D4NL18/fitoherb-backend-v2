package com.fitoherb.fitoherb_backend_v2.dtos.responses;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@NoArgsConstructor
@AllArgsConstructor
@Getter
@Setter
@Schema(description = "Response object containing the authentication token")
public class LoginRes {

    /**
     * @deprecated a sessao trafega no cookie HttpOnly fh_access. O token no corpo existe so nesta
     * release de transicao e sera removido na proxima (P-503).
     */
    @Deprecated(since = "hub-por-cargo", forRemoval = true)
    @Schema(description = "DEPRECIADO: use o cookie HttpOnly fh_access. Mantido só nesta release de transição.",
            example = "eyJhbGciOiJSUzI1NiIsImtpZCI6Ii4uLiJ9...", deprecated = true)
    private String token;
}
