package com.fitoherb.fitoherb_backend_v2.controllers;

import com.fitoherb.fitoherb_backend_v2.infra.security.JwtKeyProvider;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.util.List;
import java.util.Map;

/**
 * P-501: publica a chave publica RS256 para os servicos do hub validarem o fh_access.
 */
@RestController
@RequiredArgsConstructor
@Tag(name = "Auth", description = "Chaves publicas da sessao do hub")
public class JwksController {

    public static final String PATH = "/.well-known/jwks.json";

    private final JwtKeyProvider keyProvider;

    @Operation(summary = "JWKS publico", description = "Chave publica RS256 (kid atual) usada para validar o cookie fh_access. Endpoint publico.")
    @ApiResponse(responseCode = "200", description = "JWK Set com a chave atual")
    @GetMapping(PATH)
    public ResponseEntity<Map<String, List<Map<String, Object>>>> jwks() {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.maxAge(Duration.ofSeconds(300)).cachePublic())
                .body(Map.of("keys", List.of(keyProvider.publicJwk())));
    }
}
