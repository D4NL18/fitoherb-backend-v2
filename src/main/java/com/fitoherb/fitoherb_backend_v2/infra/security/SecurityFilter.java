package com.fitoherb.fitoherb_backend_v2.infra.security;

import com.fitoherb.fitoherb_backend_v2.exceptions.InvalidTokenException;
import com.fitoherb.fitoherb_backend_v2.repositories.UserRepository;
import com.fitoherb.fitoherb_backend_v2.services.TokenService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Set;

/**
 * Autentica pelo cookie de acesso (fh_access) e, nesta release de transicao, pelo
 * {@code Authorization: Bearer} (P-503). O papel efetivo vem sempre do banco (campo role).
 */
@RequiredArgsConstructor
@Component
public class SecurityFilter extends OncePerRequestFilter {

    /** Rotas de sessao nao dependem do access token: um access expirado nao pode bloquear refresh/logout. */
    private static final Set<String> SKIPPED_PATHS = Set.of(
            "/auth/login", "/auth/refresh", "/auth/logout", "/.well-known/jwks.json");
    private static final String BEARER_PREFIX = "Bearer ";

    private final TokenService tokenService;

    private final UserRepository userRepository;

    @Value("${auth.cookie.access-name:fh_access}")
    private String accessCookieName = "fh_access";

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        try {
            if (SecurityContextHolder.getContext().getAuthentication() == null
                    && !SKIPPED_PATHS.contains(request.getRequestURI())) {
                var token = this.recoverToken(request);
                if (token != null) {
                    var email = tokenService.validateToken(token);
                    userRepository.findByEmail(email).ifPresent(user -> {
                        var authentication = new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities());
                        SecurityContextHolder.getContext().setAuthentication(authentication);
                    });
                }
            }
            filterChain.doFilter(request, response);
        } catch (InvalidTokenException e) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setCharacterEncoding("UTF-8");
            response.setContentType("application/json");
            response.getWriter().write("{\"status\":\"UNAUTHORIZED\",\"message\":\"Sessão inválida ou expirada.\",\"code\":\"SESSION_INVALID\"}");
        }
    }

    private String recoverToken(HttpServletRequest request) {
        var cookie = AuthCookieService.read(request, accessCookieName);
        if (cookie.isPresent()) {
            return cookie.get();
        }

        var authHeader = request.getHeader("Authorization");
        if (authHeader != null && authHeader.startsWith(BEARER_PREFIX)) {
            return authHeader.substring(BEARER_PREFIX.length()).trim();
        }

        return null;
    }
}
