package com.fitoherb.fitoherb_backend_v2.support;

import com.fitoherb.fitoherb_backend_v2.infra.security.AuthProperties;

import java.time.Duration;

public final class AuthFixtures {

    public static final String ISSUER = "https://api.teste.fitoherb.com.br";
    public static final String LEGACY_SECRET = "minha-chave-secreta-para-testes-fitoherb-123";

    private AuthFixtures() {
    }

    public static AuthProperties properties() {
        return properties(true, "");
    }

    public static AuthProperties properties(boolean acceptLegacyHs256, String cookieDomain) {
        return new AuthProperties(
                ISSUER,
                "fitoherb",
                Duration.ofMinutes(15),
                new AuthProperties.Jwt("", "", false, acceptLegacyHs256),
                new AuthProperties.Cookie(cookieDomain, "fh_access", "fh_refresh"),
                new AuthProperties.Refresh(Duration.ofDays(30), Duration.ofHours(12)));
    }
}
