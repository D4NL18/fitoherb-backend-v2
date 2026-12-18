package com.fitoherb.fitoherb_backend_v2.services;

import com.auth0.jwt.JWT;
import com.auth0.jwt.JWTVerifier;
import com.auth0.jwt.algorithms.Algorithm;
import com.auth0.jwt.exceptions.JWTCreationException;
import com.auth0.jwt.exceptions.JWTVerificationException;
import com.auth0.jwt.interfaces.DecodedJWT;
import com.fitoherb.fitoherb_backend_v2.entities.User;
import com.fitoherb.fitoherb_backend_v2.enums.UserRole;
import com.fitoherb.fitoherb_backend_v2.exceptions.InvalidTokenException;
import com.fitoherb.fitoherb_backend_v2.infra.security.AuthProperties;
import com.fitoherb.fitoherb_backend_v2.infra.security.JwtKeyProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;

/**
 * Emite e valida o token de acesso do hub.
 * <ul>
 *   <li>P-500: RS256 com {@code kid}, claims iss/aud/sub/name/role/cod_vendedor, validade de 15 min.</li>
 *   <li>P-502: aceita, por uma release, JWT HS256 antigo (issuer {@code auth-api}) ainda nao expirado.</li>
 * </ul>
 */
@Service
public class TokenService {

    public static final String CLAIM_NAME = "name";
    public static final String CLAIM_ROLE = "role";
    public static final String CLAIM_COD_VENDEDOR = "cod_vendedor";

    private static final String LEGACY_ISSUER = "auth-api";
    /** S-07: valor que ja foi padrao publico em application.properties; nunca pode validar token. */
    private static final String PUBLIC_DEFAULT_SECRET = "default-secret-do-not-use-in-prod";
    private static final int MIN_LEGACY_SECRET_BYTES = 32;
    private static final String MSG_INVALID = "Token JWT inválido ou expirado";

    private final JwtKeyProvider keys;
    private final AuthProperties properties;
    private final String legacySecret;
    private final Clock clock;
    private final Algorithm rs256;

    @Autowired
    public TokenService(JwtKeyProvider keys,
                        AuthProperties properties,
                        @Value("${api.security.token.secret:}") String legacySecret,
                        Clock clock) {
        this.keys = keys;
        this.properties = properties;
        this.legacySecret = legacySecret;
        this.clock = clock;
        this.rs256 = Algorithm.RSA256(keys.getPublicKey(), keys.getPrivateKey());
    }

    public String generateToken(User user) {
        Instant now = clock.instant();
        try {
            var builder = JWT.create()
                    .withKeyId(keys.getKeyId())
                    .withIssuer(properties.issuer())
                    .withAudience(properties.audience())
                    .withSubject(user.getEmail())
                    .withIssuedAt(now)
                    .withExpiresAt(now.plus(properties.accessTokenTtl()));

            if (user.getName() != null) {
                builder.withClaim(CLAIM_NAME, user.getName());
            }
            if (user.getRole() != null) {
                builder.withClaim(CLAIM_ROLE, user.getRole().name());
            }
            if (user.getRole() == UserRole.VENDEDOR && user.getCodVendedor() != null) {
                builder.withClaim(CLAIM_COD_VENDEDOR, user.getCodVendedor());
            }
            return builder.sign(rs256);
        } catch (JWTCreationException e) {
            throw new InvalidTokenException("Erro ao gerar token JWT");
        }
    }

    /**
     * Valida assinatura, emissor, audiencia e expiracao. Retorna o e-mail (subject).
     * Token expirado nunca e aceito, nem para renovar a sessao (P-505).
     */
    public String validateToken(String token) {
        if (token == null || token.isBlank()) {
            throw new InvalidTokenException(MSG_INVALID);
        }
        try {
            String algorithm = JWT.decode(token).getAlgorithm();
            DecodedJWT verified;
            if ("RS256".equals(algorithm)) {
                verified = currentVerifier().verify(token);
            } else if ("HS256".equals(algorithm) && legacyEnabled()) {
                verified = legacyVerifier().verify(token);
            } else {
                throw new InvalidTokenException(MSG_INVALID);
            }
            if (verified.getSubject() == null || verified.getExpiresAtAsInstant() == null) {
                throw new InvalidTokenException(MSG_INVALID);
            }
            return verified.getSubject();
        } catch (JWTVerificationException e) {
            throw new InvalidTokenException(MSG_INVALID);
        }
    }

    private JWTVerifier currentVerifier() {
        return JWT.require(Algorithm.RSA256(keys.getPublicKey(), null))
                .withIssuer(properties.issuer())
                .withAudience(properties.audience())
                .build();
    }

    private JWTVerifier legacyVerifier() {
        return JWT.require(Algorithm.HMAC256(legacySecret))
                .withIssuer(LEGACY_ISSUER)
                .build();
    }

    private boolean legacyEnabled() {
        return properties.jwt().acceptLegacyHs256()
                && legacySecret != null
                && !PUBLIC_DEFAULT_SECRET.equals(legacySecret)
                && legacySecret.getBytes(java.nio.charset.StandardCharsets.UTF_8).length >= MIN_LEGACY_SECRET_BYTES;
    }
}
