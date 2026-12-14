package com.fitoherb.fitoherb_backend_v2.services;

import com.fitoherb.fitoherb_backend_v2.entities.RefreshToken;
import com.fitoherb.fitoherb_backend_v2.entities.User;
import com.fitoherb.fitoherb_backend_v2.exceptions.InvalidTokenException;
import com.fitoherb.fitoherb_backend_v2.infra.security.AuthProperties;
import com.fitoherb.fitoherb_backend_v2.repositories.RefreshTokenRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;

/**
 * P-504: refresh token opaco (32 bytes), guardado so como hash SHA-256, rotativo de uso unico.
 * Reapresentar um refresh ja usado revoga a familia inteira (sinal de roubo).
 */
@Slf4j
@Service
public class RefreshTokenService {

    public record Issued(String rawToken, boolean rememberMe) {
    }

    public record Rotation(User user, String rawToken, boolean rememberMe) {
    }

    private static final int TOKEN_BYTES = 32;
    private static final Duration RETENTION_AFTER_EXPIRY = Duration.ofDays(7);
    private static final String MSG_SESSION_INVALID = "Sessão expirada ou inválida. Faça login novamente.";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final RefreshTokenRepository repository;
    private final AuthProperties properties;
    private final Clock clock;

    public RefreshTokenService(RefreshTokenRepository repository, AuthProperties properties, Clock clock) {
        this.repository = repository;
        this.properties = properties;
        this.clock = clock;
    }

    @Transactional
    public Issued issue(User user, boolean rememberMe) {
        Instant now = clock.instant();
        Duration ttl = rememberMe ? properties.refresh().rememberMeTtl() : properties.refresh().sessionTtl();
        String raw = newRawToken();
        repository.save(newToken(user, UUID.randomUUID().toString(), rememberMe, now, now.plus(ttl), raw));
        return new Issued(raw, rememberMe);
    }

    /**
     * Troca o refresh apresentado por um novo da mesma familia. A expiracao da familia nao e estendida.
     * {@code noRollbackFor}: a revogacao da familia no reuso precisa persistir mesmo com o 401.
     */
    @Transactional(noRollbackFor = InvalidTokenException.class)
    public Rotation rotate(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            throw new InvalidTokenException(MSG_SESSION_INVALID);
        }
        Instant now = clock.instant();
        RefreshToken current = repository.findByTokenHash(hash(rawToken))
                .orElseThrow(() -> new InvalidTokenException(MSG_SESSION_INVALID));

        if (current.getRevokedAt() != null) {
            int revoked = repository.revokeFamily(current.getFamilyId(), now);
            log.warn("Reuso de refresh token detectado: familia revogada ({} tokens ativos).", revoked);
            throw new InvalidTokenException(MSG_SESSION_INVALID);
        }
        if (!current.getExpiresAt().isAfter(now)) {
            throw new InvalidTokenException(MSG_SESSION_INVALID);
        }

        current.setRevokedAt(now);
        repository.save(current);

        String raw = newRawToken();
        repository.save(newToken(current.getUser(), current.getFamilyId(), current.isRememberMe(), now, current.getExpiresAt(), raw));
        return new Rotation(current.getUser(), raw, current.isRememberMe());
    }

    /** Logout: revoga a familia do refresh apresentado. Valor desconhecido e ignorado. */
    @Transactional
    public void revoke(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            return;
        }
        repository.findByTokenHash(hash(rawToken))
                .ifPresent(token -> repository.revokeFamily(token.getFamilyId(), clock.instant()));
    }

    /** S-03: encerra todas as sessoes do usuario (troca de senha, mudanca de cargo ou de codigo). */
    @Transactional
    public void revokeAllByUser(String userId) {
        int revoked = repository.revokeAllByUser(userId, clock.instant());
        log.info("Sessoes revogadas apos alteracao de credencial ou cargo: {}", revoked);
    }

    /** Limpeza diaria de refresh tokens expirados ha mais de 7 dias. */
    @Scheduled(cron = "${auth.refresh.cleanup-cron:0 30 3 * * *}")
    @Transactional
    public void deleteExpired() {
        int deleted = repository.deleteExpiredBefore(clock.instant().minus(RETENTION_AFTER_EXPIRY));
        if (deleted > 0) {
            log.info("Refresh tokens expirados removidos: {}", deleted);
        }
    }

    static String hash(String rawToken) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(rawToken.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 indisponivel.");
        }
    }

    private static String newRawToken() {
        byte[] bytes = new byte[TOKEN_BYTES];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static RefreshToken newToken(User user, String familyId, boolean rememberMe, Instant now, Instant expiresAt, String raw) {
        RefreshToken token = new RefreshToken();
        token.setUser(user);
        token.setFamilyId(familyId);
        token.setRememberMe(rememberMe);
        token.setCreatedAt(now);
        token.setExpiresAt(expiresAt);
        token.setTokenHash(hash(raw));
        return token;
    }
}
