package com.fitoherb.fitoherb_backend_v2.infra.security;

import com.fitoherb.fitoherb_backend_v2.support.AuthFixtures;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

/**
 * P-503: atributos dos cookies fh_access e fh_refresh; P-506: logout apaga novos e antigos.
 */
class AuthCookieServiceTest {

    private static String find(List<String> headers, String name) {
        return headers.stream().filter(h -> h.startsWith(name + "=")).findFirst().orElseThrow(
                () -> new AssertionError("Set-Cookie ausente: " + name));
    }

    @Test
    @DisplayName("fh_access: HttpOnly, Secure, SameSite=Lax, Path=/, Max-Age=900, host-only quando sem dominio")
    void accessCookieHostOnly() {
        AuthCookieService cookies = new AuthCookieService(AuthFixtures.properties());
        MockHttpServletResponse response = new MockHttpServletResponse();

        cookies.writeSession(response, "jwt-value", "refresh-value", false, Duration.ofMinutes(15), Duration.ofHours(12));

        String access = find(response.getHeaders("Set-Cookie"), "fh_access");
        assertTrue(access.startsWith("fh_access=jwt-value"));
        assertTrue(access.contains("Path=/;") || access.contains("Path=/ ") || access.endsWith("Path=/"));
        assertTrue(access.contains("Max-Age=900"));
        assertTrue(access.contains("Secure"));
        assertTrue(access.contains("HttpOnly"));
        assertTrue(access.contains("SameSite=Lax"));
        assertFalse(access.contains("Domain="));
    }

    @Test
    @DisplayName("fh_access com AUTH_COOKIE_DOMAIN: Domain=fitoherb.com.br")
    void accessCookieWithDomain() {
        AuthCookieService cookies = new AuthCookieService(AuthFixtures.properties(true, "fitoherb.com.br"));
        MockHttpServletResponse response = new MockHttpServletResponse();

        cookies.writeSession(response, "jwt", "rt", true, Duration.ofMinutes(15), Duration.ofDays(30));

        assertTrue(find(response.getHeaders("Set-Cookie"), "fh_access").contains("Domain=fitoherb.com.br"));
        assertFalse(find(response.getHeaders("Set-Cookie"), "fh_refresh").contains("Domain="),
                "fh_refresh e sempre host-only da API");
    }

    @Test
    @DisplayName("fh_refresh: host-only, Path=/auth, SameSite=Strict, Secure, HttpOnly; 30 dias com lembrar-me")
    void refreshCookieRememberMe() {
        AuthCookieService cookies = new AuthCookieService(AuthFixtures.properties());
        MockHttpServletResponse response = new MockHttpServletResponse();

        cookies.writeSession(response, "jwt", "rt-value", true, Duration.ofMinutes(15), Duration.ofDays(30));

        String refresh = find(response.getHeaders("Set-Cookie"), "fh_refresh");
        assertTrue(refresh.startsWith("fh_refresh=rt-value"));
        assertTrue(refresh.contains("Path=/auth"));
        assertTrue(refresh.contains("SameSite=Strict"));
        assertTrue(refresh.contains("Secure"));
        assertTrue(refresh.contains("HttpOnly"));
        assertTrue(refresh.contains("Max-Age=" + Duration.ofDays(30).toSeconds()));
    }

    @Test
    @DisplayName("fh_refresh sem lembrar-me: cookie de sessao (sem Max-Age)")
    void refreshCookieSession() {
        AuthCookieService cookies = new AuthCookieService(AuthFixtures.properties());
        MockHttpServletResponse response = new MockHttpServletResponse();

        cookies.writeSession(response, "jwt", "rt", false, Duration.ofMinutes(15), Duration.ofHours(12));

        String refresh = find(response.getHeaders("Set-Cookie"), "fh_refresh");
        assertFalse(refresh.contains("Max-Age"));
        assertFalse(refresh.contains("Expires"));
    }

    @Test
    @DisplayName("Apagar sessao: fh_access, fh_refresh e os cookies antigos com Max-Age=0")
    void clearRemovesNewAndLegacyCookies() {
        AuthCookieService cookies = new AuthCookieService(AuthFixtures.properties(true, "fitoherb.com.br"));
        MockHttpServletResponse response = new MockHttpServletResponse();

        cookies.clearSession(response);

        List<String> headers = response.getHeaders("Set-Cookie");
        for (String name : List.of("fh_access", "fh_refresh", "fitoherb_jwt", "fitoherb_token", "fitoherb_user_email", "fitoherb_user_role")) {
            String header = find(headers, name);
            assertTrue(header.contains("Max-Age=0"), name);
        }
        assertTrue(headers.stream().anyMatch(h -> h.startsWith("fh_access=") && h.contains("Domain=fitoherb.com.br")));
        assertTrue(find(headers, "fh_refresh").contains("Path=/auth"));
    }

    @Test
    @DisplayName("Login apaga so os cookies antigos")
    void clearLegacyOnly() {
        AuthCookieService cookies = new AuthCookieService(AuthFixtures.properties());
        MockHttpServletResponse response = new MockHttpServletResponse();

        cookies.clearLegacy(response);

        List<String> headers = response.getHeaders("Set-Cookie");
        assertTrue(headers.stream().noneMatch(h -> h.startsWith("fh_")));
        assertEquals(4, headers.size());
    }

    @Test
    @DisplayName("Le o fh_refresh da requisicao")
    void readsRefreshCookie() {
        AuthCookieService cookies = new AuthCookieService(AuthFixtures.properties());
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setCookies(new Cookie("outro", "x"), new Cookie("fh_refresh", "rt"));

        assertEquals(Optional.of("rt"), cookies.readRefresh(request));
        assertEquals(Optional.empty(), cookies.readRefresh(new MockHttpServletRequest()));
    }
}
