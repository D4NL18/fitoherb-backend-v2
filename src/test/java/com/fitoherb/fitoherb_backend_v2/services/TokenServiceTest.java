package com.fitoherb.fitoherb_backend_v2.services;

import com.auth0.jwt.JWT;
import com.auth0.jwt.algorithms.Algorithm;
import com.auth0.jwt.interfaces.DecodedJWT;
import com.fitoherb.fitoherb_backend_v2.entities.User;
import com.fitoherb.fitoherb_backend_v2.enums.UserRole;
import com.fitoherb.fitoherb_backend_v2.exceptions.InvalidTokenException;
import com.fitoherb.fitoherb_backend_v2.infra.security.JwtKeyProvider;
import com.fitoherb.fitoherb_backend_v2.support.AuthFixtures;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;

import static com.fitoherb.fitoherb_backend_v2.support.AuthFixtures.ISSUER;
import static com.fitoherb.fitoherb_backend_v2.support.AuthFixtures.LEGACY_SECRET;
import static org.junit.jupiter.api.Assertions.*;

/**
 * P-500 (RS256 + claims), P-502 (HS256 legado ainda valido por 1 release).
 */
class TokenServiceTest {

    private static final JwtKeyProvider KEYS = JwtKeyProvider.ephemeral();

    private TokenService tokenService;
    private User user;

    @BeforeEach
    void setup() {
        tokenService = new TokenService(KEYS, AuthFixtures.properties(), LEGACY_SECRET, Clock.systemUTC());

        user = new User();
        user.setEmail("daniel@fitoherb.com");
        user.setName("Daniel");
        user.setRole(UserRole.ADMIN);
    }

    private static String legacyHs256(String secret, Instant expiresAt) {
        return JWT.create()
                .withIssuer("auth-api")
                .withSubject("daniel@fitoherb.com")
                .withClaim("role", "ADMIN")
                .withExpiresAt(expiresAt)
                .sign(Algorithm.HMAC256(secret));
    }

    @Nested
    @DisplayName("Geracao RS256")
    class GenerationTests {

        @Test
        @DisplayName("P-500: header RS256 com kid da chave atual")
        void headerHasRs256AndKid() {
            DecodedJWT jwt = JWT.decode(tokenService.generateToken(user));
            assertEquals("RS256", jwt.getAlgorithm());
            assertEquals(KEYS.getKeyId(), jwt.getKeyId());
            assertEquals(3, jwt.getToken().split("\\.").length);
        }

        @Test
        @DisplayName("P-500: claims iss, aud=fitoherb, sub, name, role, iat e exp = iat + 30 dias")
        void claimsFollowContract() {
            DecodedJWT jwt = JWT.decode(tokenService.generateToken(user));
            assertEquals(ISSUER, jwt.getIssuer());
            assertEquals(java.util.List.of("fitoherb"), jwt.getAudience());
            assertEquals("daniel@fitoherb.com", jwt.getSubject());
            assertEquals("Daniel", jwt.getClaim("name").asString());
            assertEquals("ADMIN", jwt.getClaim("role").asString());
            assertEquals(Duration.ofDays(30),
                    Duration.between(jwt.getIssuedAtAsInstant(), jwt.getExpiresAtAsInstant()));
        }

        @ParameterizedTest
        @EnumSource(value = UserRole.class, names = {"ADMIN", "USUARIO", "GERENTE"})
        @DisplayName("P-500: cod_vendedor ausente fora de VENDEDOR")
        void codVendedorAbsentForNonSeller(UserRole role) {
            user.setRole(role);
            user.setCodVendedor("V1");
            DecodedJWT jwt = JWT.decode(tokenService.generateToken(user));
            assertEquals(role.name(), jwt.getClaim("role").asString());
            assertTrue(jwt.getClaim("cod_vendedor").isMissing());
        }

        @Test
        @DisplayName("P-500: cod_vendedor presente para VENDEDOR")
        void codVendedorPresentForSeller() {
            user.setRole(UserRole.VENDEDOR);
            user.setCodVendedor("V0123");
            DecodedJWT jwt = JWT.decode(tokenService.generateToken(user));
            assertEquals("VENDEDOR", jwt.getClaim("role").asString());
            assertEquals("V0123", jwt.getClaim("cod_vendedor").asString());
        }

        @Test
        @DisplayName("Token verificavel so com a chave publica (o que os outros servicos farao via JWKS)")
        void verifiableWithPublicKeyOnly() {
            String token = tokenService.generateToken(user);
            DecodedJWT jwt = JWT.require(Algorithm.RSA256(KEYS.getPublicKey(), null))
                    .withIssuer(ISSUER).withAudience("fitoherb").build().verify(token);
            assertEquals("daniel@fitoherb.com", jwt.getSubject());
        }
    }

    @Nested
    @DisplayName("Validacao")
    class ValidationTests {

        @Test
        void validateTokenSuccess() {
            assertEquals(user.getEmail(), tokenService.validateToken(tokenService.generateToken(user)));
        }

        @Test
        void validateEmptyToken() {
            assertThrows(InvalidTokenException.class, () -> tokenService.validateToken(""));
            assertThrows(InvalidTokenException.class, () -> tokenService.validateToken(null));
        }

        @Test
        void validateMalformedToken() {
            assertThrows(InvalidTokenException.class, () -> tokenService.validateToken("token.invalido.aqui"));
        }

        @Test
        @DisplayName("RS256 assinado por outra chave e rejeitado")
        void invalidSignature() {
            TokenService attacker = new TokenService(JwtKeyProvider.ephemeral(), AuthFixtures.properties(), LEGACY_SECRET, Clock.systemUTC());
            String forged = attacker.generateToken(user);
            assertThrows(InvalidTokenException.class, () -> tokenService.validateToken(forged));
        }

        @Test
        void tamperedPayload() {
            String token = tokenService.generateToken(user);
            String[] parts = token.split("\\.");
            String payload = new String(Base64.getUrlDecoder().decode(parts[1])).replace("ADMIN", "USUARIO");
            String tampered = parts[0] + "." + Base64.getUrlEncoder().withoutPadding().encodeToString(payload.getBytes()) + "." + parts[2];
            assertThrows(InvalidTokenException.class, () -> tokenService.validateToken(tampered));
        }

        @Test
        @DisplayName("P-500: RS256 expirado e rejeitado")
        void expiredRs256IsRejected() {
            Clock past = Clock.fixed(Instant.now().minus(Duration.ofDays(31)), ZoneOffset.UTC);
            String expired = new TokenService(KEYS, AuthFixtures.properties(), LEGACY_SECRET, past).generateToken(user);
            assertThrows(InvalidTokenException.class, () -> tokenService.validateToken(expired));
        }

        @Test
        @DisplayName("Issuer de outro ambiente (ex.: QA em producao) e rejeitado")
        void otherIssuerIsRejected() {
            String other = JWT.create().withKeyId(KEYS.getKeyId()).withIssuer("https://api-qa.fitoherb.com.br")
                    .withAudience("fitoherb").withSubject("x@fitoherb.com").withExpiresAt(Instant.now().plusSeconds(60))
                    .sign(Algorithm.RSA256(KEYS.getPublicKey(), KEYS.getPrivateKey()));
            assertThrows(InvalidTokenException.class, () -> tokenService.validateToken(other));
        }

        @Test
        @DisplayName("Audience diferente de fitoherb e rejeitada")
        void otherAudienceIsRejected() {
            String other = JWT.create().withKeyId(KEYS.getKeyId()).withIssuer(ISSUER)
                    .withAudience("outro").withSubject("x@fitoherb.com").withExpiresAt(Instant.now().plusSeconds(60))
                    .sign(Algorithm.RSA256(KEYS.getPublicKey(), KEYS.getPrivateKey()));
            assertThrows(InvalidTokenException.class, () -> tokenService.validateToken(other));
        }

        @Test
        @DisplayName("alg=none e rejeitado")
        void algNoneIsRejected() {
            String none = JWT.create().withIssuer(ISSUER).withAudience("fitoherb").withSubject("x@fitoherb.com")
                    .withExpiresAt(Instant.now().plusSeconds(60)).sign(Algorithm.none());
            assertThrows(InvalidTokenException.class, () -> tokenService.validateToken(none));
        }
    }

    @Nested
    @DisplayName("P-502: transicao HS256")
    class LegacyTests {

        @Test
        @DisplayName("HS256 antigo ainda valido e aceito nesta release")
        void validLegacyIsAccepted() {
            String legacy = legacyHs256(LEGACY_SECRET, Instant.now().plus(Duration.ofHours(1)));
            assertEquals("daniel@fitoherb.com", tokenService.validateToken(legacy));
        }

        @Test
        @DisplayName("HS256 antigo expirado e rejeitado")
        void expiredLegacyIsRejected() {
            String legacy = legacyHs256(LEGACY_SECRET, Instant.now().minusSeconds(5));
            assertThrows(InvalidTokenException.class, () -> tokenService.validateToken(legacy));
        }

        @Test
        @DisplayName("HS256 com outro segredo e rejeitado")
        void legacyWrongSecretIsRejected() {
            String legacy = legacyHs256("wrong-secret-wrong-secret-wrong-secret", Instant.now().plusSeconds(60));
            assertThrows(InvalidTokenException.class, () -> tokenService.validateToken(legacy));
        }

        @Test
        @DisplayName("Com a transicao desligada, HS256 e rejeitado")
        void legacyDisabledRejects() {
            TokenService strict = new TokenService(KEYS, AuthFixtures.properties(false, ""), LEGACY_SECRET, Clock.systemUTC());
            String legacy = legacyHs256(LEGACY_SECRET, Instant.now().plusSeconds(60));
            assertThrows(InvalidTokenException.class, () -> strict.validateToken(legacy));
        }

        @Test
        @DisplayName("S-07: o valor padrao publico do segredo nunca habilita HS256")
        void publicDefaultSecretRejects() {
            String publicDefault = "default-secret-do-not-use-in-prod";
            TokenService unsafe = new TokenService(KEYS, AuthFixtures.properties(), publicDefault, Clock.systemUTC());
            String forged = legacyHs256(publicDefault, Instant.now().plusSeconds(60));
            assertThrows(InvalidTokenException.class, () -> unsafe.validateToken(forged));
        }

        @Test
        @DisplayName("S-07: segredo com menos de 32 bytes nao habilita HS256")
        void shortSecretRejects() {
            String shortSecret = "curto-demais-123";
            TokenService weak = new TokenService(KEYS, AuthFixtures.properties(), shortSecret, Clock.systemUTC());
            String forged = legacyHs256(shortSecret, Instant.now().plusSeconds(60));
            assertThrows(InvalidTokenException.class, () -> weak.validateToken(forged));
        }

        @Test
        @DisplayName("Segredo legado vazio nunca valida HS256")
        void emptyLegacySecretRejects() {
            TokenService noSecret = new TokenService(KEYS, AuthFixtures.properties(), "", Clock.systemUTC());
            String legacy = legacyHs256(LEGACY_SECRET, Instant.now().plusSeconds(60));
            assertThrows(InvalidTokenException.class, () -> noSecret.validateToken(legacy));
        }
    }
}
