package com.fitoherb.fitoherb_backend_v2.infra.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * P-507: com sessao por cookie, POST/PUT/PATCH/DELETE exigem X-Requested-With: XMLHttpRequest.
 */
class CsrfHeaderFilterTest {

    private final CsrfHeaderFilter filter = new CsrfHeaderFilter("fh_access", "fh_refresh");

    private MockHttpServletResponse run(MockHttpServletRequest request, FilterChain chain) throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, chain);
        return response;
    }

    private static MockHttpServletRequest withSession(String method, String path) {
        MockHttpServletRequest request = new MockHttpServletRequest(method, path);
        request.setCookies(new Cookie("fh_access", "jwt"));
        return request;
    }

    @ParameterizedTest
    @ValueSource(strings = {"POST", "PUT", "PATCH", "DELETE"})
    @DisplayName("Metodo que altera estado com cookie de sessao e sem o header: 403")
    void blocksWithoutHeader(String method) throws Exception {
        FilterChain chain = mock(FilterChain.class);
        MockHttpServletResponse response = run(withSession(method, "/products"), chain);

        assertEquals(403, response.getStatus());
        assertTrue(response.getContentAsString().contains("CSRF_HEADER_REQUIRED"));
        verifyNoInteractions(chain);
    }

    @Test
    @DisplayName("Cookie fh_refresh tambem conta como sessao por cookie (/auth/refresh e /auth/logout)")
    void refreshCookieCounts() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/auth/refresh");
        request.setCookies(new Cookie("fh_refresh", "rt"));
        assertEquals(403, run(request, mock(FilterChain.class)).getStatus());
    }

    @Test
    @DisplayName("Com X-Requested-With: XMLHttpRequest segue a cadeia")
    void passesWithHeader() throws Exception {
        FilterChain chain = mock(FilterChain.class);
        MockHttpServletRequest request = withSession("DELETE", "/products/x");
        request.addHeader("X-Requested-With", "XMLHttpRequest");
        run(request, chain);
        verify(chain).doFilter(any(), any());
    }

    @Test
    @DisplayName("Valor diferente de XMLHttpRequest nao vale")
    void wrongHeaderValueBlocks() throws Exception {
        MockHttpServletRequest request = withSession("POST", "/products");
        request.addHeader("X-Requested-With", "fetch");
        assertEquals(403, run(request, mock(FilterChain.class)).getStatus());
    }

    @ParameterizedTest
    @ValueSource(strings = {"GET", "HEAD", "OPTIONS"})
    @DisplayName("Metodos seguros nao exigem o header")
    void safeMethodsPass(String method) throws Exception {
        FilterChain chain = mock(FilterChain.class);
        run(withSession(method, "/products"), chain);
        verify(chain).doFilter(any(), any());
    }

    @Test
    @DisplayName("Isento: /auth/login")
    void loginIsExempt() throws Exception {
        FilterChain chain = mock(FilterChain.class);
        run(withSession("POST", "/auth/login"), chain);
        verify(chain).doFilter(any(), any());
    }

    @Test
    @DisplayName("Isento: chamada com X-API-Key")
    void apiKeyIsExempt() throws Exception {
        FilterChain chain = mock(FilterChain.class);
        MockHttpServletRequest request = withSession("POST", "/products");
        request.addHeader("X-API-Key", "chave");
        run(request, chain);
        verify(chain).doFilter(any(), any());
    }

    @Test
    @DisplayName("Isento: Cloud Scheduler (X-Sync-Scheduler-Token)")
    void schedulerIsExempt() throws Exception {
        FilterChain chain = mock(FilterChain.class);
        MockHttpServletRequest request = withSession("POST", "/erp-products/sync/daily");
        request.addHeader("X-Sync-Scheduler-Token", "t");
        run(request, chain);
        verify(chain).doFilter(any(), any());
    }

    @Test
    @DisplayName("S-06: cookie de sessao + Authorization (Bearer ou lixo) continua exigindo o header")
    void authorizationWithSessionCookieStillRequiresHeader() throws Exception {
        for (String authorization : java.util.List.of("Bearer jwt", "x")) {
            MockHttpServletRequest request = withSession("POST", "/products");
            request.addHeader("Authorization", authorization);
            assertEquals(403, run(request, mock(FilterChain.class)).getStatus(), authorization);
        }
    }

    @Test
    @DisplayName("S-06: Bearer sem cookie de sessao (servidor-a-servidor) nao exige o header")
    void bearerWithoutCookiePasses() throws Exception {
        FilterChain chain = mock(FilterChain.class);
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/products");
        request.addHeader("Authorization", "Bearer jwt");
        run(request, chain);
        verify(chain).doFilter(any(), any());
    }

    @Test
    @DisplayName("Sem cookie de sessao (formulario publico, anonimo) nao exige o header")
    void noSessionCookiePasses() throws Exception {
        FilterChain chain = mock(FilterChain.class);
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/mail");
        request.setCookies(new Cookie("outro", "x"));
        run(request, chain);
        verify(chain).doFilter(any(), any());
    }
}
