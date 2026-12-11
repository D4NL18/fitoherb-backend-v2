package com.fitoherb.fitoherb_backend_v2.infra.security;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

import java.io.InputStream;
import java.util.Map;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.*;

/**
 * S-07: configuracao que falha fechada.
 */
class AuthPropertiesTest {

    private static Properties load(String file) throws Exception {
        Properties properties = new Properties();
        try (InputStream in = AuthPropertiesTest.class.getResourceAsStream("/" + file)) {
            if (in != null) {
                properties.load(in);
            }
        }
        return properties;
    }

    @Test
    @DisplayName("Sem nenhuma propriedade, a chave RS256 configurada e obrigatoria")
    void requireKeyDefaultsToTrue() {
        AuthProperties properties = new Binder(new MapConfigurationPropertySource(Map.of()))
                .bindOrCreate("auth", AuthProperties.class);
        assertTrue(properties.jwt().requireConfiguredKey());
    }

    @Test
    @DisplayName("application.properties exige a chave; so dev e test desligam")
    void onlyDevAndTestDisableRequiredKey() throws Exception {
        assertEquals("true", load("application.properties").getProperty("auth.jwt.require-configured-key"));
        assertEquals("false", load("application-dev.properties").getProperty("auth.jwt.require-configured-key"));
        assertEquals("false", load("application-test.properties").getProperty("auth.jwt.require-configured-key"));
        for (String profile : new String[]{"application-qa.properties", "application-prod.properties"}) {
            String value = load(profile).getProperty("auth.jwt.require-configured-key");
            assertTrue(value == null || value.equals("true"), profile + " nao pode desligar a chave obrigatoria");
        }
    }

    @Test
    @DisplayName("O segredo HS256 legado nao tem valor padrao publico")
    void legacySecretHasNoPublicDefault() throws Exception {
        assertEquals("${JWT_SECRET:}", load("application.properties").getProperty("api.security.token.secret"));
    }
}
