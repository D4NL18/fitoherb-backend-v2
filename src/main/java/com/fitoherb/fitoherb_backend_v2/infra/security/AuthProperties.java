package com.fitoherb.fitoherb_backend_v2.infra.security;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

/**
 * Configuracao da sessao do hub (contrato {@code api_contracts/auth.md}).
 * Valores vem de env: AUTH_ISSUER, AUTH_JWT_PRIVATE_KEY, AUTH_JWT_KEY_ID, AUTH_COOKIE_DOMAIN,
 * AUTH_COOKIE_NAME e AUTH_REFRESH_COOKIE_NAME.
 */
@ConfigurationProperties(prefix = "auth")
public record AuthProperties(
        @DefaultValue("http://localhost:8080") String issuer,
        @DefaultValue("fitoherb") String audience,
        @DefaultValue("15m") Duration accessTokenTtl,
        @DefaultValue Jwt jwt,
        @DefaultValue Cookie cookie,
        @DefaultValue Refresh refresh
) {

    /**
     * @param privateKey           PEM PKCS#8 da chave RSA (segredo; nunca logar)
     * @param keyId                kid publicado no JWKS; vazio = thumbprint RFC 7638
     * @param requireConfiguredKey padrao true (falha fechada): sem chave a aplicacao nao sobe; so dev/test desligam
     * @param acceptLegacyHs256    transicao: aceita JWT HS256 antigo ainda valido (1 release)
     */
    public record Jwt(
            String privateKey,
            String keyId,
            @DefaultValue("true") boolean requireConfiguredKey,
            @DefaultValue("true") boolean acceptLegacyHs256
    ) {
    }

    /**
     * @param domain      Domain do cookie de acesso; vazio = host-only
     * @param accessName  nome do cookie do JWT (prod fh_access, QA fh_access_qa)
     * @param refreshName nome do cookie de refresh (prod fh_refresh, QA fh_refresh_qa)
     */
    public record Cookie(
            String domain,
            @DefaultValue("fh_access") String accessName,
            @DefaultValue("fh_refresh") String refreshName
    ) {
    }

    /**
     * @param rememberMeTtl validade absoluta da familia de refresh com "lembrar-me"
     * @param sessionTtl    validade absoluta da familia de refresh sem "lembrar-me" (cookie de sessao)
     */
    public record Refresh(
            @DefaultValue("30d") Duration rememberMeTtl,
            @DefaultValue("12h") Duration sessionTtl
    ) {
    }
}
