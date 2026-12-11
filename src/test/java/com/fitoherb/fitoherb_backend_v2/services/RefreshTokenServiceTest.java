package com.fitoherb.fitoherb_backend_v2.services;

import com.fitoherb.fitoherb_backend_v2.entities.RefreshToken;
import com.fitoherb.fitoherb_backend_v2.entities.User;
import com.fitoherb.fitoherb_backend_v2.exceptions.InvalidTokenException;
import com.fitoherb.fitoherb_backend_v2.repositories.RefreshTokenRepository;
import com.fitoherb.fitoherb_backend_v2.support.AuthFixtures;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * P-504: refresh opaco, guardado so como hash SHA-256, rotativo de uso unico, reuso revoga a familia.
 */
@ExtendWith(MockitoExtension.class)
class RefreshTokenServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-10T12:00:00Z");

    @Mock private RefreshTokenRepository repository;

    private RefreshTokenService service;
    private User user;

    @BeforeEach
    void setup() {
        service = new RefreshTokenService(repository, AuthFixtures.properties(), Clock.fixed(NOW, ZoneOffset.UTC));
        user = new User();
        user.setId("user-1");
        user.setEmail("seller@fitoherb.com");
        lenient().when(repository.save(any(RefreshToken.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private RefreshToken stored(String raw, Instant expiresAt, Instant revokedAt) {
        RefreshToken token = new RefreshToken();
        token.setId("rt-1");
        token.setUser(user);
        token.setFamilyId("family-1");
        token.setTokenHash(RefreshTokenService.hash(raw));
        token.setRememberMe(true);
        token.setCreatedAt(NOW.minus(Duration.ofDays(1)));
        token.setExpiresAt(expiresAt);
        token.setRevokedAt(revokedAt);
        return token;
    }

    @Test
    @DisplayName("Emissao: valor opaco de 32 bytes base64url; o banco guarda so o hash SHA-256")
    void issueStoresOnlyHash() {
        RefreshTokenService.Issued issued = service.issue(user, true);

        assertEquals(43, issued.rawToken().length());
        assertTrue(issued.rawToken().matches("^[A-Za-z0-9_-]+$"));

        ArgumentCaptor<RefreshToken> captor = ArgumentCaptor.forClass(RefreshToken.class);
        verify(repository).save(captor.capture());
        RefreshToken saved = captor.getValue();
        assertEquals(RefreshTokenService.hash(issued.rawToken()), saved.getTokenHash());
        assertNotEquals(issued.rawToken(), saved.getTokenHash());
        assertEquals(64, saved.getTokenHash().length());
        assertNotNull(saved.getFamilyId());
        assertEquals(NOW.plus(Duration.ofDays(30)), saved.getExpiresAt());
        assertNull(saved.getRevokedAt());
    }

    @Test
    @DisplayName("Sem lembrar-me: familia tambem expira em 30 dias")
    void sessionWithoutRememberMeExpiresSooner() {
        service.issue(user, false);
        ArgumentCaptor<RefreshToken> captor = ArgumentCaptor.forClass(RefreshToken.class);
        verify(repository).save(captor.capture());
        assertEquals(NOW.plus(Duration.ofDays(30)), captor.getValue().getExpiresAt());
        assertFalse(captor.getValue().isRememberMe());
    }

    @Test
    @DisplayName("Rotacao: revoga o atual e emite outro na mesma familia, sem estender a expiracao")
    void rotateRevokesAndReissues() {
        Instant familyExpiry = NOW.plus(Duration.ofDays(10));
        RefreshToken current = stored("raw-atual", familyExpiry, null);
        when(repository.findByTokenHash(RefreshTokenService.hash("raw-atual"))).thenReturn(Optional.of(current));

        RefreshTokenService.Rotation rotation = service.rotate("raw-atual");

        assertEquals(NOW, current.getRevokedAt());
        assertSame(user, rotation.user());
        assertTrue(rotation.rememberMe());
        assertNotEquals("raw-atual", rotation.rawToken());

        ArgumentCaptor<RefreshToken> captor = ArgumentCaptor.forClass(RefreshToken.class);
        verify(repository, atLeastOnce()).save(captor.capture());
        RefreshToken next = captor.getAllValues().stream().filter(t -> t != current).findFirst().orElseThrow();
        assertEquals("family-1", next.getFamilyId());
        assertEquals(familyExpiry, next.getExpiresAt());
        assertEquals(RefreshTokenService.hash(rotation.rawToken()), next.getTokenHash());
    }

    @Test
    @DisplayName("Reuso de refresh ja usado: revoga a familia inteira e responde 401")
    void reuseRevokesFamily() {
        RefreshToken used = stored("raw-usado", NOW.plus(Duration.ofDays(10)), NOW.minusSeconds(30));
        when(repository.findByTokenHash(RefreshTokenService.hash("raw-usado"))).thenReturn(Optional.of(used));

        assertThrows(InvalidTokenException.class, () -> service.rotate("raw-usado"));

        verify(repository).revokeFamily(eq("family-1"), eq(NOW));
        verify(repository, never()).save(any());
    }

    @Test
    @DisplayName("Refresh expirado: 401 sem emitir outro")
    void expiredIsRejected() {
        RefreshToken expired = stored("raw-velho", NOW.minusSeconds(1), null);
        when(repository.findByTokenHash(RefreshTokenService.hash("raw-velho"))).thenReturn(Optional.of(expired));

        assertThrows(InvalidTokenException.class, () -> service.rotate("raw-velho"));
        verify(repository, never()).save(any());
    }

    @Test
    @DisplayName("Refresh desconhecido, vazio ou nulo: 401")
    void unknownIsRejected() {
        when(repository.findByTokenHash(anyString())).thenReturn(Optional.empty());
        assertThrows(InvalidTokenException.class, () -> service.rotate("inexistente"));
        assertThrows(InvalidTokenException.class, () -> service.rotate(""));
        assertThrows(InvalidTokenException.class, () -> service.rotate(null));
    }

    @Test
    @DisplayName("Logout: revoga a familia do refresh apresentado")
    void revokeRevokesFamily() {
        RefreshToken current = stored("raw-atual", NOW.plus(Duration.ofDays(1)), null);
        when(repository.findByTokenHash(RefreshTokenService.hash("raw-atual"))).thenReturn(Optional.of(current));

        service.revoke("raw-atual");

        verify(repository).revokeFamily("family-1", NOW);
    }

    @Test
    @DisplayName("Logout com refresh desconhecido nao falha")
    void revokeUnknownIsNoop() {
        when(repository.findByTokenHash(anyString())).thenReturn(Optional.empty());
        assertDoesNotThrow(() -> service.revoke("x"));
        assertDoesNotThrow(() -> service.revoke(null));
        verify(repository, never()).revokeFamily(anyString(), any());
    }

    @Test
    @DisplayName("S-03: revoga todas as familias ativas do usuario")
    void revokeAllByUser() {
        when(repository.revokeAllByUser("user-1", NOW)).thenReturn(2);
        service.revokeAllByUser("user-1");
        verify(repository).revokeAllByUser("user-1", NOW);
    }
}
