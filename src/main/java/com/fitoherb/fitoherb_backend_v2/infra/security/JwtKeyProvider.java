package com.fitoherb.fitoherb_backend_v2.infra.security;

import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.RSAPublicKeySpec;
import java.util.Arrays;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Par de chaves RS256 que assina o token de acesso (P-501).
 * A chave privada vem de AUTH_JWT_PRIVATE_KEY (PEM PKCS#8) e nunca e logada.
 */
@Slf4j
@Getter
@Component
public class JwtKeyProvider {

    private static final int MIN_KEY_BITS = 2048;
    private static final Base64.Encoder B64URL = Base64.getUrlEncoder().withoutPadding();

    private final RSAPrivateKey privateKey;
    private final RSAPublicKey publicKey;
    private final String keyId;

    @Autowired
    public JwtKeyProvider(AuthProperties properties) {
        this(properties.jwt().privateKey(), properties.jwt().keyId(), properties.jwt().requireConfiguredKey());
    }

    JwtKeyProvider(String privateKeyPem, String configuredKeyId, boolean requireConfiguredKey) {
        if (isBlank(privateKeyPem)) {
            if (requireConfiguredKey) {
                throw new IllegalStateException(
                        "AUTH_JWT_PRIVATE_KEY nao configurada: obrigatoria neste ambiente para assinar tokens RS256.");
            }
            KeyPair pair = generateEphemeral();
            this.privateKey = (RSAPrivateKey) pair.getPrivate();
            this.publicKey = (RSAPublicKey) pair.getPublic();
            this.keyId = "efemera-" + thumbprint(publicKey).substring(0, 12);
            log.warn("AUTH_JWT_PRIVATE_KEY ausente: usando par RSA efemero (kid={}). Sessoes caem a cada reinicio.", keyId);
            return;
        }

        RSAPrivateCrtKey crt = parsePkcs8(privateKeyPem);
        if (crt.getModulus().bitLength() < MIN_KEY_BITS) {
            throw new IllegalStateException("AUTH_JWT_PRIVATE_KEY deve ter pelo menos " + MIN_KEY_BITS + " bits.");
        }
        this.privateKey = crt;
        this.publicKey = derivePublic(crt);
        this.keyId = isBlank(configuredKeyId) ? thumbprint(publicKey) : configuredKeyId.trim();
    }

    /** Par efemero para testes e desenvolvimento local. */
    public static JwtKeyProvider ephemeral() {
        return new JwtKeyProvider(null, null, false);
    }

    /** JWK publico (RFC 7517) da chave atual; nunca inclui parametros privados. */
    public Map<String, Object> publicJwk() {
        Map<String, Object> jwk = new LinkedHashMap<>();
        jwk.put("kty", "RSA");
        jwk.put("kid", keyId);
        jwk.put("use", "sig");
        jwk.put("alg", "RS256");
        jwk.put("n", unsignedBase64Url(publicKey.getModulus()));
        jwk.put("e", unsignedBase64Url(publicKey.getPublicExponent()));
        return jwk;
    }

    private static RSAPrivateCrtKey parsePkcs8(String pem) {
        try {
            String body = pem.replace("\\n", "\n")
                    .replace("-----BEGIN PRIVATE KEY-----", "")
                    .replace("-----END PRIVATE KEY-----", "")
                    .replaceAll("\\s", "");
            byte[] der = Base64.getDecoder().decode(body);
            var key = KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(der));
            if (key instanceof RSAPrivateCrtKey crt) {
                return crt;
            }
        } catch (IllegalArgumentException | GeneralSecurityException e) {
            // A mensagem original pode conter trechos da chave: nao propagar.
        }
        throw new IllegalStateException("AUTH_JWT_PRIVATE_KEY invalida: esperado PEM PKCS#8 de uma chave RSA.");
    }

    private static RSAPublicKey derivePublic(RSAPrivateCrtKey crt) {
        try {
            return (RSAPublicKey) KeyFactory.getInstance("RSA")
                    .generatePublic(new RSAPublicKeySpec(crt.getModulus(), crt.getPublicExponent()));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Nao foi possivel derivar a chave publica RS256.");
        }
    }

    private static KeyPair generateEphemeral() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(MIN_KEY_BITS);
            return generator.generateKeyPair();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Nao foi possivel gerar o par RSA efemero.");
        }
    }

    /** Thumbprint RFC 7638 (SHA-256, base64url). */
    private static String thumbprint(RSAPublicKey key) {
        String canonical = "{\"e\":\"" + unsignedBase64Url(key.getPublicExponent())
                + "\",\"kty\":\"RSA\",\"n\":\"" + unsignedBase64Url(key.getModulus()) + "\"}";
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(canonical.getBytes(StandardCharsets.UTF_8));
            return B64URL.encodeToString(digest);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("SHA-256 indisponivel.");
        }
    }

    private static String unsignedBase64Url(BigInteger value) {
        byte[] bytes = value.toByteArray();
        if (bytes.length > 1 && bytes[0] == 0) {
            bytes = Arrays.copyOfRange(bytes, 1, bytes.length);
        }
        return B64URL.encodeToString(bytes);
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
