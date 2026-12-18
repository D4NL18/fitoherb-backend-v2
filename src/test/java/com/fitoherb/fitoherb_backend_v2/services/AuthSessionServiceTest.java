package com.fitoherb.fitoherb_backend_v2.services;

import com.fitoherb.fitoherb_backend_v2.dtos.responses.MeRes;
import com.fitoherb.fitoherb_backend_v2.entities.User;
import com.fitoherb.fitoherb_backend_v2.enums.HubService;
import com.fitoherb.fitoherb_backend_v2.enums.UserRole;
import com.fitoherb.fitoherb_backend_v2.exceptions.InvalidTokenException;
import com.fitoherb.fitoherb_backend_v2.exceptions.UnauthorizedAccessException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * P-509: GET /auth/me.
 */
@ExtendWith(MockitoExtension.class)
class AuthSessionServiceTest {

    @Mock private AuthorizationService authorizationService;
    @Mock private TokenService tokenService;
    @Mock private RefreshTokenService refreshTokenService;

    @InjectMocks private AuthSessionService service;

    private static UsernamePasswordAuthenticationToken auth(User user) {
        return new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities());
    }

    private static User user(UserRole role, String codVendedor) {
        User user = new User("maria@fitoherb.com.br", "hash", "Maria", role);
        user.setCodVendedor(codVendedor);
        return user;
    }

    @Test
    @DisplayName("VENDEDOR: devolve codVendedor e os servicos do cargo")
    void sellerMe() {
        MeRes me = service.me(auth(user(UserRole.VENDEDOR, "V100")));
        assertEquals("Maria", me.name());
        assertEquals("maria@fitoherb.com.br", me.email());
        assertEquals(UserRole.VENDEDOR, me.role());
        assertEquals("V100", me.codVendedor());
        assertEquals(HubPermissions.servicosPara(UserRole.VENDEDOR), me.servicos());
    }

    @Test
    @DisplayName("GERENTE: codVendedor null e servicos do gerente no hub")
    void gerenteMe() {
        MeRes me = service.me(auth(user(UserRole.GERENTE, "LIXO")));
        assertEquals(UserRole.GERENTE, me.role());
        assertNull(me.codVendedor());
        assertEquals(HubPermissions.servicosPara(UserRole.GERENTE), me.servicos());
    }

    @Test
    @DisplayName("Fora de VENDEDOR, codVendedor e sempre null (mesmo com dado antigo no banco)")
    void nonSellerHasNullCode() {
        MeRes me = service.me(auth(user(UserRole.ADMIN, "LIXO")));
        assertNull(me.codVendedor());
        assertTrue(me.servicos().contains(HubService.DASHBOARD));
    }

    @Test
    @DisplayName("Sem autenticacao ou anonimo: 401")
    void anonymousIsUnauthorized() {
        assertThrows(InvalidTokenException.class, () -> service.me(null));
        var anonymous = new AnonymousAuthenticationToken("k", "anonymousUser", List.of(new SimpleGrantedAuthority("ROLE_ANONYMOUS")));
        assertThrows(InvalidTokenException.class, () -> service.me(anonymous));
    }

    @Test
    @DisplayName("Credencial de servico (API key) nao tem sessao de usuario: 403")
    void apiKeyIsForbidden() {
        var apiKey = new UsernamePasswordAuthenticationToken("api-key:rotas", null, List.of(new SimpleGrantedAuthority("ROLE_ADMIN")));
        assertThrows(UnauthorizedAccessException.class, () -> service.me(apiKey));
    }
}
