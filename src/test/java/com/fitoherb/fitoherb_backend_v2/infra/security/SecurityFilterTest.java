package com.fitoherb.fitoherb_backend_v2.infra.security;

import com.fitoherb.fitoherb_backend_v2.entities.User;
import com.fitoherb.fitoherb_backend_v2.enums.UserRole;
import com.fitoherb.fitoherb_backend_v2.repositories.UserRepository;
import com.fitoherb.fitoherb_backend_v2.services.TokenService;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SecurityFilterTest {

    @Mock private TokenService tokenService;
    @Mock private UserRepository userRepository;
    @Mock private FilterChain filterChain;

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Nested
    @DisplayName("Segurança / LGPD: SecurityFilter não pode logar username/email/PII")
    class PiiLoggingTests {

        @Test
        @DisplayName("Não deve imprimir nem logar e-mail/username do usuário autenticado em stdout durante validação de JWT")
        void shouldNotLogUserEmailOrPiiOnStdout() throws Exception {
            // Arrange
            String secretEmail = "operador.privado@fitoherb.com";
            User user = new User();
            user.setEmail(secretEmail);
            user.setRole(UserRole.ADMIN);

            when(tokenService.validateToken("valid-jwt")).thenReturn(secretEmail);
            when(userRepository.findByEmail(secretEmail)).thenReturn(Optional.of(user));

            SecurityFilter filter = new SecurityFilter(tokenService, userRepository);
            MockHttpServletRequest request = new MockHttpServletRequest("GET", "/products");
            request.addHeader("Authorization", "Bearer valid-jwt");
            MockHttpServletResponse response = new MockHttpServletResponse();

            PrintStream originalOut = System.out;
            ByteArrayOutputStream capturedOut = new ByteArrayOutputStream();
            System.setOut(new PrintStream(capturedOut));

            try {
                // Act
                filter.doFilter(request, response, filterChain);
            } finally {
                System.setOut(originalOut);
            }

            // Assert
            assertNotNull(SecurityContextHolder.getContext().getAuthentication());
            String stdout = capturedOut.toString();
            assertFalse(stdout.contains(secretEmail), "SecurityFilter vazou e-mail (PII) em System.out: " + stdout);
            assertFalse(stdout.toLowerCase().contains("email:"), "SecurityFilter não deve logar campo email em stdout");
            verify(filterChain).doFilter(request, response);
        }
    }

    @Nested
    @DisplayName("M2M Fail-Closed: SyncSchedulerAuthFilter (X-Sync-Scheduler-Token)")
    class SyncSchedulerAuthFilterTests {

        @Test
        @DisplayName("Fail-closed: Deve retornar 503 quando SYNC_SCHEDULER_TOKEN não estiver configurado")
        void shouldReturn503FailClosedWhenTokenNotConfigured() throws Exception {
            // Arrange
            SyncSchedulerAuthFilter filter = new SyncSchedulerAuthFilter("");
            MockHttpServletRequest request = new MockHttpServletRequest("POST", "/erp-products/sync/daily");
            request.addHeader("X-Sync-Scheduler-Token", "any-token");
            MockHttpServletResponse response = new MockHttpServletResponse();

            // Act
            filter.doFilter(request, response, filterChain);

            // Assert
            assertEquals(503, response.getStatus());
            assertNull(SecurityContextHolder.getContext().getAuthentication());
            verifyNoInteractions(filterChain);
        }

        @Test
        @DisplayName("Deve retornar 401 quando header X-Sync-Scheduler-Token for inválido")
        void shouldReturn401WhenHeaderTokenInvalid() throws Exception {
            // Arrange
            SyncSchedulerAuthFilter filter = new SyncSchedulerAuthFilter("expected-secret-token");
            MockHttpServletRequest request = new MockHttpServletRequest("POST", "/erp-products/sync/daily");
            request.addHeader("X-Sync-Scheduler-Token", "wrong-token");
            MockHttpServletResponse response = new MockHttpServletResponse();

            // Act
            filter.doFilter(request, response, filterChain);

            // Assert
            assertEquals(401, response.getStatus());
            assertNull(SecurityContextHolder.getContext().getAuthentication());
            verifyNoInteractions(filterChain);
        }

        @Test
        @DisplayName("Deve autenticar ROLE_SYNC_SCHEDULER quando header X-Sync-Scheduler-Token coincidir em tempo constante")
        void shouldAuthenticateRoleSyncSchedulerWhenTokenMatches() throws Exception {
            // Arrange
            SyncSchedulerAuthFilter filter = new SyncSchedulerAuthFilter("expected-secret-token");
            MockHttpServletRequest request = new MockHttpServletRequest("POST", "/erp-products/sync/daily");
            request.addHeader("X-Sync-Scheduler-Token", "expected-secret-token");
            MockHttpServletResponse response = new MockHttpServletResponse();

            // Act
            filter.doFilter(request, response, filterChain);

            // Assert
            assertNotNull(SecurityContextHolder.getContext().getAuthentication());
            assertTrue(SecurityContextHolder.getContext().getAuthentication().getAuthorities().stream()
                    .anyMatch(a -> "ROLE_SYNC_SCHEDULER".equals(a.getAuthority())));
            verify(filterChain).doFilter(request, response);
        }
    }

    @Nested
    @DisplayName("P-503: SecurityFilter le o cookie fh_access e, nesta release, o Bearer")
    class CookieAndBearerTests {

        private User admin() {
            User user = new User();
            user.setEmail("admin@fitoherb.com");
            user.setRole(UserRole.ADMIN);
            return user;
        }

        @Test
        @DisplayName("Autentica pelo cookie fh_access")
        void authenticatesFromAccessCookie() throws Exception {
            when(tokenService.validateToken("cookie-jwt")).thenReturn("admin@fitoherb.com");
            when(userRepository.findByEmail("admin@fitoherb.com")).thenReturn(Optional.of(admin()));

            MockHttpServletRequest request = new MockHttpServletRequest("GET", "/users");
            request.setCookies(new jakarta.servlet.http.Cookie("fh_access", "cookie-jwt"));
            new SecurityFilter(tokenService, userRepository).doFilter(request, new MockHttpServletResponse(), filterChain);

            assertNotNull(SecurityContextHolder.getContext().getAuthentication());
        }

        @Test
        @DisplayName("Sem cookie, autentica pelo Authorization: Bearer")
        void authenticatesFromBearer() throws Exception {
            when(tokenService.validateToken("bearer-jwt")).thenReturn("admin@fitoherb.com");
            when(userRepository.findByEmail("admin@fitoherb.com")).thenReturn(Optional.of(admin()));

            MockHttpServletRequest request = new MockHttpServletRequest("GET", "/users");
            request.addHeader("Authorization", "Bearer bearer-jwt");
            new SecurityFilter(tokenService, userRepository).doFilter(request, new MockHttpServletResponse(), filterChain);

            assertNotNull(SecurityContextHolder.getContext().getAuthentication());
        }

        @Test
        @DisplayName("O cookie antigo fitoherb_jwt nao autentica mais")
        void legacyCookieIsIgnored() throws Exception {
            MockHttpServletRequest request = new MockHttpServletRequest("GET", "/users");
            request.setCookies(new jakarta.servlet.http.Cookie("fitoherb_jwt", "old"));
            new SecurityFilter(tokenService, userRepository).doFilter(request, new MockHttpServletResponse(), filterChain);

            assertNull(SecurityContextHolder.getContext().getAuthentication());
            verifyNoInteractions(tokenService);
        }

        @Test
        @DisplayName("Rotas de sessao (/auth/refresh, /auth/logout, /auth/login) e JWKS ignoram o access expirado")
        void sessionEndpointsSkipAccessToken() throws Exception {
            for (String path : java.util.List.of("/auth/refresh", "/auth/logout", "/auth/login", "/.well-known/jwks.json")) {
                MockHttpServletRequest request = new MockHttpServletRequest("POST", path);
                request.setCookies(new jakarta.servlet.http.Cookie("fh_access", "expired"));
                MockHttpServletResponse response = new MockHttpServletResponse();
                new SecurityFilter(tokenService, userRepository).doFilter(request, response, filterChain);
                assertEquals(200, response.getStatus(), path);
            }
            verifyNoInteractions(tokenService);
        }

        @Test
        @DisplayName("Token invalido: 401 JSON sem ecoar o token")
        void invalidTokenReturns401WithoutEcho() throws Exception {
            when(tokenService.validateToken("bad-jwt-value"))
                    .thenThrow(new com.fitoherb.fitoherb_backend_v2.exceptions.InvalidTokenException("Token JWT inválido ou expirado"));

            MockHttpServletRequest request = new MockHttpServletRequest("GET", "/users");
            request.setCookies(new jakarta.servlet.http.Cookie("fh_access", "bad-jwt-value"));
            MockHttpServletResponse response = new MockHttpServletResponse();
            new SecurityFilter(tokenService, userRepository).doFilter(request, response, filterChain);

            assertEquals(401, response.getStatus());
            assertFalse(response.getContentAsString().contains("bad-jwt-value"));
            verifyNoInteractions(filterChain);
        }
    }
}
