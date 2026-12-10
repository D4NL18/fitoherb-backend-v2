package com.fitoherb.fitoherb_backend_v2.infra.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Set;

/**
 * P-507: protecao CSRF da sessao por cookie. POST/PUT/PATCH/DELETE que levam o cookie de sessao
 * exigem {@code X-Requested-With: XMLHttpRequest} (header customizado = preflight CORS, que so libera
 * origens da allowlist). Isentos: /auth/login, X-API-Key, Cloud Scheduler e, nesta release de
 * transicao, requisicoes com {@code Authorization} (tambem so enviavel por script de origem permitida).
 * Nao e bean: instanciado so na SecurityFilterChain, como o ApiKeyAuthenticationFilter.
 */
public class CsrfHeaderFilter extends OncePerRequestFilter {

    public static final String HEADER = "X-Requested-With";
    public static final String EXPECTED_VALUE = "XMLHttpRequest";

    private static final Set<String> STATE_CHANGING = Set.of("POST", "PUT", "PATCH", "DELETE");
    private static final Set<String> EXEMPT_PATHS = Set.of("/auth/login");

    private final String accessCookieName;
    private final String refreshCookieName;

    public CsrfHeaderFilter(String accessCookieName, String refreshCookieName) {
        this.accessCookieName = accessCookieName;
        this.refreshCookieName = refreshCookieName;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        if (requiresHeader(request) && !EXPECTED_VALUE.equals(request.getHeader(HEADER))) {
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            response.setCharacterEncoding("UTF-8");
            response.setContentType("application/json");
            response.getWriter().write(
                    "{\"status\":\"FORBIDDEN\",\"message\":\"Requisição bloqueada: header X-Requested-With ausente.\",\"code\":\"CSRF_HEADER_REQUIRED\"}");
            return;
        }
        filterChain.doFilter(request, response);
    }

    private boolean requiresHeader(HttpServletRequest request) {
        if (!STATE_CHANGING.contains(request.getMethod()) || EXEMPT_PATHS.contains(request.getRequestURI())) {
            return false;
        }
        if (request.getHeader(ApiKeyAuthenticationFilter.HEADER) != null
                || request.getHeader(SyncSchedulerAuthFilter.HEADER_SCHEDULER_TOKEN) != null
                || request.getHeader("Authorization") != null) {
            return false;
        }
        return AuthCookieService.read(request, accessCookieName).isPresent()
                || AuthCookieService.read(request, refreshCookieName).isPresent();
    }
}
