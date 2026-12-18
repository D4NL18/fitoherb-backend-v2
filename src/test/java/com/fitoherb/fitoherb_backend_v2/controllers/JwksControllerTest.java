package com.fitoherb.fitoherb_backend_v2.controllers;

import com.auth0.jwt.JWT;
import com.auth0.jwt.algorithms.Algorithm;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fitoherb.fitoherb_backend_v2.entities.User;
import com.fitoherb.fitoherb_backend_v2.enums.UserRole;
import com.fitoherb.fitoherb_backend_v2.infra.security.JwtKeyProvider;
import com.fitoherb.fitoherb_backend_v2.services.TokenService;
import com.fitoherb.fitoherb_backend_v2.support.AuthFixtures;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigInteger;
import java.security.KeyFactory;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.RSAPublicKeySpec;
import java.time.Clock;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * P-501: JWKS publico com a chave atual, verificavel por quem so tem a chave publica.
 */
class JwksControllerTest {

    private final JwtKeyProvider keys = JwtKeyProvider.ephemeral();
    private final MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new JwksController(keys)).build();

    @Test
    @DisplayName("GET /.well-known/jwks.json devolve a chave atual com Cache-Control public, max-age=300")
    void servesCurrentKey() throws Exception {
        String body = mockMvc.perform(get("/.well-known/jwks.json"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "max-age=300, public"))
                .andReturn().getResponse().getContentAsString();

        JsonNode key = new ObjectMapper().readTree(body).get("keys").get(0);
        assertEquals("RSA", key.get("kty").asText());
        assertEquals(keys.getKeyId(), key.get("kid").asText());
        assertEquals("sig", key.get("use").asText());
        assertEquals("RS256", key.get("alg").asText());
        assertEquals(6, key.size(), "nenhum parametro privado (d, p, q...) pode aparecer");
    }

    @Test
    @DisplayName("Token emitido pelo backend verifica com a chave reconstruida do JWKS")
    void tokenVerifiesWithJwks() throws Exception {
        String body = mockMvc.perform(get("/.well-known/jwks.json")).andReturn().getResponse().getContentAsString();
        JsonNode key = new ObjectMapper().readTree(body).get("keys").get(0);
        Base64.Decoder dec = Base64.getUrlDecoder();
        RSAPublicKey publicKey = (RSAPublicKey) KeyFactory.getInstance("RSA").generatePublic(new RSAPublicKeySpec(
                new BigInteger(1, dec.decode(key.get("n").asText())),
                new BigInteger(1, dec.decode(key.get("e").asText()))));

        User user = new User();
        user.setEmail("seller@fitoherb.com");
        user.setRole(UserRole.VENDEDOR);
        user.setCodVendedor("V7");
        String token = new TokenService(keys, AuthFixtures.properties(), "", Clock.systemUTC()).generateToken(user);

        var jwt = JWT.require(Algorithm.RSA256(publicKey, null)).withAudience("fitoherb").build().verify(token);
        assertEquals(key.get("kid").asText(), jwt.getKeyId());
        assertEquals("V7", jwt.getClaim("cod_vendedor").asString());
    }
}
