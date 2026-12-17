package com.fitoherb.fitoherb_backend_v2.entities;

import com.fitoherb.fitoherb_backend_v2.enums.UserRole;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class UserRoleAuthoritiesTest {

    @Test
    @DisplayName("Preserva ordinals exatos no banco: ADMIN=0, USUARIO=1, VENDEDOR=2, GERENTE=3")
    void ordinalsArePreserved() {
        assertEquals(0, UserRole.ADMIN.ordinal());
        assertEquals(1, UserRole.USUARIO.ordinal());
        assertEquals(2, UserRole.VENDEDOR.ordinal());
        assertEquals(3, UserRole.GERENTE.ordinal());
        assertEquals(4, UserRole.values().length);
    }

    @Test
    @DisplayName("ADMIN recebe ROLE_ADMIN, ROLE_USUARIO e ROLE_VENDEDOR")
    void adminAuthorities() {
        User admin = new User("admin@fitoherb.com", "hash", "Admin", UserRole.ADMIN);
        List<String> authorities = admin.getAuthorities().stream().map(GrantedAuthority::getAuthority).toList();
        assertEquals(List.of("ROLE_ADMIN", "ROLE_USUARIO", "ROLE_VENDEDOR"), authorities);
    }

    @Test
    @DisplayName("USUARIO recebe apenas ROLE_USUARIO")
    void usuarioAuthorities() {
        User usuario = new User("usuario@fitoherb.com", "hash", "Usuario", UserRole.USUARIO);
        List<String> authorities = usuario.getAuthorities().stream().map(GrantedAuthority::getAuthority).toList();
        assertEquals(List.of("ROLE_USUARIO"), authorities);
    }

    @Test
    @DisplayName("VENDEDOR recebe apenas ROLE_VENDEDOR")
    void vendedorAuthorities() {
        User vendedor = new User("vendedor@fitoherb.com", "hash", "Vendedor", UserRole.VENDEDOR);
        List<String> authorities = vendedor.getAuthorities().stream().map(GrantedAuthority::getAuthority).toList();
        assertEquals(List.of("ROLE_VENDEDOR"), authorities);
    }

    @Test
    @DisplayName("GERENTE recebe apenas ROLE_GERENTE e nunca cai em ROLE_USUARIO")
    void gerenteAuthorities() {
        User gerente = new User("gerente@fitoherb.com", "hash", "Gerente", UserRole.GERENTE);
        List<String> authorities = gerente.getAuthorities().stream().map(GrantedAuthority::getAuthority).toList();
        assertEquals(List.of("ROLE_GERENTE"), authorities);
        assertFalse(authorities.contains("ROLE_USUARIO"));
        assertFalse(authorities.contains("ROLE_VENDEDOR"));
        assertFalse(authorities.contains("ROLE_ADMIN"));
    }
}
