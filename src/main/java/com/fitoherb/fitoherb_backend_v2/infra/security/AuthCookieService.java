package com.fitoherb.fitoherb_backend_v2.infra.security;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * Escreve e apaga os cookies da sessao do hub (P-503, P-506).
 * <ul>
 *   <li>fh_access: JWT, HttpOnly, Secure, SameSite=Lax, Path=/, Domain=AUTH_COOKIE_DOMAIN (vazio = host-only).</li>
 *   <li>fh_refresh: opaco, sempre host-only da API, HttpOnly, Secure, SameSite=Strict, Path=/auth.</li>
 * </ul>
 */
@Component
public class AuthCookieService {

    public static final String REFRESH_PATH = "/auth";
    static final List<String> LEGACY_COOKIES = List.of(
            "fitoherb_jwt", "fitoherb_token", "fitoherb_user_email", "fitoherb_user_role");

    private final AuthProperties properties;

    public AuthCookieService(AuthProperties properties) {
        this.properties = properties;
    }

    public String accessCookieName() {
        return properties.cookie().accessName();
    }

    public String refreshCookieName() {
        return properties.cookie().refreshName();
    }

    public void writeSession(HttpServletResponse response, String accessToken, String refreshToken,
                             boolean rememberMe, Duration accessTtl, Duration refreshTtl) {
        var access = ResponseCookie.from(accessCookieName(), accessToken)
                .httpOnly(true).secure(true).sameSite("Lax").path("/")
                .maxAge(accessTtl);
        domain().ifPresent(access::domain);
        add(response, access.build());

        var refresh = ResponseCookie.from(refreshCookieName(), refreshToken)
                .httpOnly(true).secure(true).sameSite("Strict").path(REFRESH_PATH);
        if (rememberMe) {
            refresh.maxAge(refreshTtl);
        }
        add(response, refresh.build());
    }

    /** Logout e falha de refresh: apaga os cookies novos e os antigos. */
    public void clearSession(HttpServletResponse response) {
        var access = expired(accessCookieName(), "/").sameSite("Lax");
        domain().ifPresent(access::domain);
        add(response, access.build());
        if (domain().isPresent()) {
            add(response, expired(accessCookieName(), "/").sameSite("Lax").build());
        }
        add(response, expired(refreshCookieName(), REFRESH_PATH).sameSite("Strict").build());
        clearLegacy(response);
    }

    /** Cookies da sessao antiga (antes do hub): apagados no login e no logout. */
    public void clearLegacy(HttpServletResponse response) {
        LEGACY_COOKIES.forEach(name -> add(response, expired(name, "/").sameSite("Lax").build()));
    }

    public Optional<String> readRefresh(HttpServletRequest request) {
        return read(request, refreshCookieName());
    }

    public static Optional<String> read(HttpServletRequest request, String name) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return Optional.empty();
        }
        return Arrays.stream(cookies)
                .filter(cookie -> name.equals(cookie.getName()))
                .map(Cookie::getValue)
                .filter(value -> value != null && !value.isBlank())
                .findFirst();
    }

    private Optional<String> domain() {
        String domain = properties.cookie().domain();
        return domain == null || domain.isBlank() ? Optional.empty() : Optional.of(domain.trim());
    }

    private static ResponseCookie.ResponseCookieBuilder expired(String name, String path) {
        return ResponseCookie.from(name, "").httpOnly(true).secure(true).path(path).maxAge(0);
    }

    private static void add(HttpServletResponse response, ResponseCookie cookie) {
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }
}
