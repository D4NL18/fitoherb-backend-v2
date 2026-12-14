package com.fitoherb.fitoherb_backend_v2.infra.security;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigInteger;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * P-501: chave privada RS256 vinda do ambiente; par efemero fora de producao; falha ao subir em producao sem chave.
 */
class JwtKeyProviderTest {

    static KeyPair rsa(int bits) throws NoSuchAlgorithmException {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(bits);
        return generator.generateKeyPair();
    }

    static String pkcs8Pem(KeyPair pair) {
        String body = Base64.getMimeEncoder(64, "\n".getBytes()).encodeToString(pair.getPrivate().getEncoded());
        return "-----BEGIN PRIVATE KEY-----\n" + body + "\n-----END PRIVATE KEY-----\n";
    }

    @Test
    @DisplayName("Sem chave e com chave obrigatoria (producao): falha na inicializacao")
    void missingKeyFailsWhenRequired() {
        IllegalStateException ex = assertThrows(IllegalStateException.class, () -> new JwtKeyProvider("", "", true));
        assertTrue(ex.getMessage().contains("AUTH_JWT_PRIVATE_KEY"));
    }

    @Test
    @DisplayName("Sem chave fora de producao: gera par efemero RSA 2048 com kid")
    void missingKeyGeneratesEphemeralPair() {
        JwtKeyProvider provider = new JwtKeyProvider(null, null, false);
        assertNotNull(provider.getPrivateKey());
        assertNotNull(provider.getPublicKey());
        assertTrue(provider.getPublicKey().getModulus().bitLength() >= 2048);
        assertFalse(provider.getKeyId().isBlank());
    }

    @Test
    @DisplayName("Carrega PEM PKCS#8 (inclusive com \\n literal vindo de env) e deriva a chave publica")
    void loadsPemAndDerivesPublicKey() throws Exception {
        KeyPair pair = rsa(2048);
        String envStyle = pkcs8Pem(pair).replace("\n", "\\n");

        JwtKeyProvider provider = new JwtKeyProvider(envStyle, "chave-2026-12", true);

        assertEquals("chave-2026-12", provider.getKeyId());
        assertEquals(pair.getPublic(), provider.getPublicKey());
    }

    @Test
    @DisplayName("Sem AUTH_JWT_KEY_ID: kid = thumbprint RFC 7638 estavel")
    void kidDefaultsToThumbprint() throws Exception {
        String pem = pkcs8Pem(rsa(2048));
        JwtKeyProvider a = new JwtKeyProvider(pem, "", true);
        JwtKeyProvider b = new JwtKeyProvider(pem, null, true);
        assertEquals(a.getKeyId(), b.getKeyId());
        assertEquals(43, a.getKeyId().length(), "SHA-256 em base64url sem padding");
    }

    @Test
    @DisplayName("PEM invalido falha sem expor o conteudo da chave na mensagem")
    void invalidPemFailsWithoutLeakingKey() {
        String garbage = "-----BEGIN PRIVATE KEY-----\nSEGREDO-NAO-PODE-VAZAR\n-----END PRIVATE KEY-----";
        IllegalStateException ex = assertThrows(IllegalStateException.class, () -> new JwtKeyProvider(garbage, "k", true));
        assertFalse(ex.getMessage().contains("SEGREDO"));
    }

    @Test
    @DisplayName("Chave RSA menor que 2048 bits e rejeitada")
    void weakKeyIsRejected() throws Exception {
        String pem = pkcs8Pem(rsa(1024));
        assertThrows(IllegalStateException.class, () -> new JwtKeyProvider(pem, "k", true));
    }

    @Test
    @DisplayName("JWK publico: kty, kid, use=sig, alg=RS256, n e e em base64url; nenhum campo privado")
    void publicJwkHasOnlyPublicFields() {
        JwtKeyProvider provider = JwtKeyProvider.ephemeral();
        Map<String, Object> jwk = provider.publicJwk();

        assertEquals(Map.of(
                "kty", "RSA",
                "kid", provider.getKeyId(),
                "use", "sig",
                "alg", "RS256",
                "n", jwk.get("n"),
                "e", jwk.get("e")), jwk);
        assertEquals(provider.getPublicKey().getModulus(), new BigInteger(1, Base64.getUrlDecoder().decode((String) jwk.get("n"))));
        assertEquals("AQAB", jwk.get("e"));
        assertFalse(((String) jwk.get("n")).contains("="));
    }
}
