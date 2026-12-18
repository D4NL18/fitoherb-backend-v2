package com.fitoherb.fitoherb_backend_v2.integration;

import com.auth0.jwt.JWT;
import com.auth0.jwt.interfaces.DecodedJWT;
import com.fitoherb.fitoherb_backend_v2.entities.User;
import com.fitoherb.fitoherb_backend_v2.enums.UserRole;
import com.fitoherb.fitoherb_backend_v2.infra.security.AuthProperties;
import com.fitoherb.fitoherb_backend_v2.infra.security.JwtKeyProvider;
import com.fitoherb.fitoherb_backend_v2.repositories.RefreshTokenRepository;
import com.fitoherb.fitoherb_backend_v2.repositories.UserRepository;
import com.fitoherb.fitoherb_backend_v2.services.TokenService;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Fluxo completo da sessao do hub contra o Postgres de teste (P-500 a P-507).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthSessionIntegrationTest {

    static final String PASSWORD = "Senha@Forte123";
    static final String ADMIN = "admin.hub@fitoherb.com.br";
    static final String USUARIO = "usuario.hub@fitoherb.com.br";
    static final String VENDEDOR = "vendedor.hub@fitoherb.com.br";
    static final String GERENTE = "gerente.hub@fitoherb.com.br";
    static final String XRW = "X-Requested-With";
    static final String XHR = "XMLHttpRequest";

    @Autowired MockMvc mockMvc;
    @Autowired UserRepository userRepository;
    @Autowired RefreshTokenRepository refreshTokenRepository;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired JwtKeyProvider keyProvider;
    @Autowired AuthProperties authProperties;

    record Session(String access, String refresh, List<String> setCookies) {
    }

    @BeforeEach
    void seed() {
        refreshTokenRepository.deleteAll();
        userRepository.deleteAll();
        save(ADMIN, "Admin Hub", UserRole.ADMIN, null);
        save(USUARIO, "Usuario Hub", UserRole.USUARIO, null);
        save(VENDEDOR, "Vendedor Hub", UserRole.VENDEDOR, "V100");
        save(GERENTE, "Gerente Hub", UserRole.GERENTE, null);
    }

    private void save(String email, String name, UserRole role, String codVendedor) {
        User user = new User(email, passwordEncoder.encode(PASSWORD), name, role);
        user.setCodVendedor(codVendedor);
        userRepository.save(user);
    }

    static String cookieValue(List<String> setCookies, String name) {
        return setCookies.stream()
                .filter(h -> h.startsWith(name + "="))
                .map(h -> h.substring(name.length() + 1, h.indexOf(';')))
                .findFirst().orElse(null);
    }

    static String header(List<String> setCookies, String name) {
        return setCookies.stream().filter(h -> h.startsWith(name + "=")).findFirst()
                .orElseThrow(() -> new AssertionError("Set-Cookie ausente: " + name));
    }

    Session login(String email, boolean rememberMe) throws Exception {
        MvcResult result = mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\",\"rememberMe\":" + rememberMe + "}"))
                .andExpect(status().isOk())
                .andReturn();
        return session(result);
    }

    static Session session(MvcResult result) {
        List<String> setCookies = result.getResponse().getHeaders("Set-Cookie");
        return new Session(cookieValue(setCookies, "fh_access"), cookieValue(setCookies, "fh_refresh"), setCookies);
    }

    MockHttpServletRequestBuilder refreshWith(String refresh) {
        return post("/auth/refresh").cookie(new Cookie("fh_refresh", refresh)).header(XRW, XHR);
    }

    @Nested
    @DisplayName("Login dos 4 cargos (P-503)")
    class LoginTests {

        @ParameterizedTest
        @EnumSource(UserRole.class)
        @DisplayName("Grava fh_access e fh_refresh com os atributos do contrato e apaga os cookies antigos")
        void loginSetsCookies(UserRole role) throws Exception {
            String email = switch (role) {
                case ADMIN -> ADMIN;
                case USUARIO -> USUARIO;
                case VENDEDOR -> VENDEDOR;
                case GERENTE -> GERENTE;
            };
            Session session = login(email, true);

            String access = header(session.setCookies(), "fh_access");
            assertTrue(access.contains("Path=/"));
            assertTrue(access.contains("Max-Age=" + java.time.Duration.ofDays(30).toSeconds()));
            assertTrue(access.contains("HttpOnly"));
            assertTrue(access.contains("Secure"));
            assertTrue(access.contains("SameSite=Lax"));

            String refresh = header(session.setCookies(), "fh_refresh");
            assertTrue(refresh.contains("Path=/auth"));
            assertTrue(refresh.contains("HttpOnly"));
            assertTrue(refresh.contains("Secure"));
            assertTrue(refresh.contains("SameSite=Strict"));
            assertFalse(refresh.contains("Domain="));
            assertEquals(43, session.refresh().length());

            for (String legacy : List.of("fitoherb_jwt", "fitoherb_token", "fitoherb_user_email", "fitoherb_user_role")) {
                assertTrue(header(session.setCookies(), legacy).contains("Max-Age=0"), legacy);
            }

            DecodedJWT jwt = JWT.decode(session.access());
            assertEquals("RS256", jwt.getAlgorithm());
            assertEquals(keyProvider.getKeyId(), jwt.getKeyId());
            assertEquals(role.name(), jwt.getClaim("role").asString());
            assertEquals(email, jwt.getSubject());
            if (role == UserRole.VENDEDOR) {
                assertEquals("V100", jwt.getClaim("cod_vendedor").asString());
            } else {
                assertTrue(jwt.getClaim("cod_vendedor").isMissing());
            }
        }

        @Test
        @DisplayName("Corpo mantem o token depreciado igual ao cookie (transicao)")
        void bodyKeepsDeprecatedToken() throws Exception {
            MvcResult result = mockMvc.perform(post("/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\":\"" + ADMIN + "\",\"password\":\"" + PASSWORD + "\"}"))
                    .andExpect(status().isOk()).andReturn();
            Session session = session(result);
            assertTrue(result.getResponse().getContentAsString().contains(session.access()));
            assertTrue(header(session.setCookies(), "fh_refresh").contains("Max-Age=" + java.time.Duration.ofDays(30).toSeconds()),
                    "refresh tambem persiste por 30 dias");
        }

        @Test
        @DisplayName("Senha errada: 401 sem cookies de sessao")
        void wrongPasswordIsRejected() throws Exception {
            MvcResult result = mockMvc.perform(post("/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\":\"" + ADMIN + "\",\"password\":\"errada\"}"))
                    .andExpect(status().isUnauthorized()).andReturn();
            assertNull(cookieValue(result.getResponse().getHeaders("Set-Cookie"), "fh_access"));
        }

        @Test
        @DisplayName("Cookie fh_access autentica; Bearer ainda autentica nesta release")
        void cookieAndBearerAuthenticate() throws Exception {
            Session session = login(USUARIO, false);
            mockMvc.perform(get("/users/" + USUARIO).cookie(new Cookie("fh_access", session.access())))
                    .andExpect(status().isOk());
            mockMvc.perform(get("/users/" + USUARIO).header("Authorization", "Bearer " + session.access()))
                    .andExpect(status().isOk());
        }
    }

    @Nested
    @DisplayName("Refresh rotativo (P-504, P-505)")
    class RefreshTests {

        @Test
        @DisplayName("Refresh rotaciona os dois cookies; o novo access autentica")
        void refreshRotates() throws Exception {
            Session first = login(ADMIN, true);

            Session second = session(mockMvc.perform(refreshWith(first.refresh()))
                    .andExpect(status().isOk()).andReturn());

            assertNotNull(second.access());
            assertNotNull(second.refresh());
            assertNotEquals(first.refresh(), second.refresh());
            assertTrue(header(second.setCookies(), "fh_refresh").contains("Max-Age="), "lembrar-me preservado");
            mockMvc.perform(get("/users").cookie(new Cookie("fh_access", second.access())))
                    .andExpect(status().isOk());
        }

        @Test
        @DisplayName("Reuso de refresh ja usado: 401, apaga cookies e revoga a familia (o refresh novo tambem morre)")
        void reuseRevokesFamily() throws Exception {
            Session first = login(VENDEDOR, true);
            Session second = session(mockMvc.perform(refreshWith(first.refresh())).andExpect(status().isOk()).andReturn());

            MvcResult reuse = mockMvc.perform(refreshWith(first.refresh()))
                    .andExpect(status().isUnauthorized()).andReturn();
            assertTrue(header(reuse.getResponse().getHeaders("Set-Cookie"), "fh_refresh").contains("Max-Age=0"));

            mockMvc.perform(refreshWith(second.refresh())).andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("JWT expirado (cookie ou Bearer) nao renova a sessao")
        void expiredJwtDoesNotRefresh() throws Exception {
            User admin = userRepository.findByEmail(ADMIN).map(User.class::cast).orElseThrow();
            Clock past = Clock.fixed(Instant.now().minus(Duration.ofDays(31)), ZoneOffset.UTC);
            String expired = new TokenService(keyProvider, authProperties, "", past).generateToken(admin);

            mockMvc.perform(post("/auth/refresh").header(XRW, XHR).cookie(new Cookie("fh_access", expired)))
                    .andExpect(status().isUnauthorized());
            mockMvc.perform(post("/auth/refresh").header(XRW, XHR).header("Authorization", "Bearer " + expired))
                    .andExpect(status().isUnauthorized());
            mockMvc.perform(get("/users").cookie(new Cookie("fh_access", expired)))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("Refresh desconhecido: 401")
        void unknownRefreshIsRejected() throws Exception {
            mockMvc.perform(refreshWith("nao-existe")).andExpect(status().isUnauthorized());
        }
    }

    @Nested
    @DisplayName("Logout (P-506)")
    class LogoutTests {

        @Test
        @DisplayName("Revoga o refresh e apaga cookies novos e antigos")
        void logoutRevokesAndClears() throws Exception {
            Session session = login(USUARIO, true);

            MvcResult result = mockMvc.perform(post("/auth/logout").header(XRW, XHR)
                            .cookie(new Cookie("fh_refresh", session.refresh()), new Cookie("fh_access", session.access())))
                    .andExpect(status().isOk()).andReturn();

            List<String> cleared = result.getResponse().getHeaders("Set-Cookie");
            for (String name : List.of("fh_access", "fh_refresh", "fitoherb_jwt", "fitoherb_token", "fitoherb_user_email", "fitoherb_user_role")) {
                assertTrue(header(cleared, name).contains("Max-Age=0"), name);
            }
            mockMvc.perform(refreshWith(session.refresh())).andExpect(status().isUnauthorized());
        }
    }

    @Nested
    @DisplayName("CSRF e CORS (P-507)")
    class CsrfCorsTests {

        @Test
        @DisplayName("POST autenticado por cookie sem X-Requested-With: 403 CSRF_HEADER_REQUIRED")
        void cookiePostWithoutHeaderIsForbidden() throws Exception {
            Session session = login(ADMIN, false);
            MvcResult result = mockMvc.perform(post("/products").cookie(new Cookie("fh_access", session.access())))
                    .andExpect(status().isForbidden()).andReturn();
            assertTrue(result.getResponse().getContentAsString().contains("CSRF_HEADER_REQUIRED"));
        }

        @Test
        @DisplayName("S-06: cookie valido + Authorization lixo sem X-Requested-With: 403")
        void junkAuthorizationDoesNotBypassCsrf() throws Exception {
            Session session = login(ADMIN, false);
            mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/users/" + USUARIO)
                            .cookie(new Cookie("fh_access", session.access())).header("Authorization", "x"))
                    .andExpect(status().isForbidden());
            assertTrue(userRepository.findByEmail(USUARIO).isPresent());
        }

        @Test
        @DisplayName("Logout por cookie sem X-Requested-With: 403 e o refresh continua valido")
        void logoutWithoutHeaderIsForbidden() throws Exception {
            Session session = login(USUARIO, false);
            mockMvc.perform(post("/auth/logout").cookie(new Cookie("fh_refresh", session.refresh())))
                    .andExpect(status().isForbidden());
            mockMvc.perform(refreshWith(session.refresh())).andExpect(status().isOk());
        }

        @Test
        @DisplayName("Login nao exige o header")
        void loginIsExempt() throws Exception {
            mockMvc.perform(post("/auth/login").cookie(new Cookie("fh_access", "antigo"))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\":\"" + USUARIO + "\",\"password\":\"" + PASSWORD + "\"}"))
                    .andExpect(status().isOk());
        }

        @Test
        @DisplayName("Preflight de vendedor.fitoherb.com.br libera credenciais e X-Requested-With")
        void corsAllowsHubSubdomains() throws Exception {
            for (String origin : List.of("https://vendedor.fitoherb.com.br", "https://dashboard.fitoherb.com.br", "https://catalogo.fitoherb.com.br")) {
                MvcResult result = mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options("/auth/me")
                                .header("Origin", origin)
                                .header("Access-Control-Request-Method", "GET")
                                .header("Access-Control-Request-Headers", "x-requested-with"))
                        .andExpect(status().isOk()).andReturn();
                assertEquals(origin, result.getResponse().getHeader("Access-Control-Allow-Origin"));
                assertEquals("true", result.getResponse().getHeader("Access-Control-Allow-Credentials"));
                assertTrue(result.getResponse().getHeader("Access-Control-Allow-Headers").toLowerCase().contains("x-requested-with"));
            }
        }

        @Test
        @DisplayName("Preflight de origem fora da allowlist e recusado")
        void corsRejectsUnknownOrigin() throws Exception {
            mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options("/auth/me")
                            .header("Origin", "https://fitoherb.com.br.evil.com")
                            .header("Access-Control-Request-Method", "POST"))
                    .andExpect(status().isForbidden());
        }
    }

    @Nested
    @DisplayName("GET /auth/me (P-509)")
    class MeTests {

        @Test
        @DisplayName("ADMIN: todos os servicos, codVendedor null")
        void adminMe() throws Exception {
            Session session = login(ADMIN, false);
            mockMvc.perform(get("/auth/me").cookie(new Cookie("fh_access", session.access())))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.name").value("Admin Hub"))
                    .andExpect(jsonPath("$.email").value(ADMIN))
                    .andExpect(jsonPath("$.role").value("ADMIN"))
                    .andExpect(jsonPath("$.codVendedor").isEmpty())
                    .andExpect(jsonPath("$.servicos.length()").value(12));
        }

        @Test
        @DisplayName("USUARIO: CRUDs sem Usuarios e sem Dashboard")
        void userMe() throws Exception {
            Session session = login(USUARIO, false);
            mockMvc.perform(get("/auth/me").cookie(new Cookie("fh_access", session.access())))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.role").value("USUARIO"))
                    .andExpect(jsonPath("$.servicos").value(org.hamcrest.Matchers.contains(
                            "PRODUTOS", "CATEGORIAS", "FORNECEDORES", "BANNERS", "ALTERAR_SENHA", "CATALOGO")));
        }

        @Test
        @DisplayName("VENDEDOR: codVendedor e servicos de vendedor")
        void sellerMe() throws Exception {
            Session session = login(VENDEDOR, false);
            mockMvc.perform(get("/auth/me").cookie(new Cookie("fh_access", session.access())))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.role").value("VENDEDOR"))
                    .andExpect(jsonPath("$.codVendedor").value("V100"))
                    .andExpect(jsonPath("$.servicos").value(org.hamcrest.Matchers.contains(
                            "ROTAS", "ALTERAR_SENHA", "CATALOGO", "LISTA_PRECOS", "VENDEDOR")));
        }

        @Test
        @DisplayName("GERENTE: codVendedor null e servicos do gerente no hub")
        void gerenteMe() throws Exception {
            Session session = login(GERENTE, false);
            mockMvc.perform(get("/auth/me").cookie(new Cookie("fh_access", session.access())))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.role").value("GERENTE"))
                    .andExpect(jsonPath("$.codVendedor").isEmpty())
                    .andExpect(jsonPath("$.servicos").value(org.hamcrest.Matchers.contains(
                            "ROTAS", "ALTERAR_SENHA", "CATALOGO", "LISTA_PRECOS", "VENDEDOR")));
        }

        @Test
        @DisplayName("Sem sessao: 401")
        void withoutSessionIsUnauthorized() throws Exception {
            mockMvc.perform(get("/auth/me")).andExpect(status().isUnauthorized());
        }
    }

    @Nested
    @DisplayName("Autorizacao por cargo com a sessao por cookie (sem afrouxar o que ja existia)")
    class RoleAuthorizationTests {

        @Test
        @DisplayName("USUARIO: 403 em /users (listar, editar, excluir) e em /auth/register")
        void userIsForbiddenOnUsers() throws Exception {
            Cookie access = new Cookie("fh_access", login(USUARIO, false).access());
            mockMvc.perform(get("/users").cookie(access)).andExpect(status().isForbidden());
            mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/users/" + VENDEDOR)
                            .cookie(access).header(XRW, XHR).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"name\":\"Outro Nome\",\"role\":\"ADMIN\"}"))
                    .andExpect(status().isForbidden());
            mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/users/" + VENDEDOR)
                            .cookie(access).header(XRW, XHR))
                    .andExpect(status().isForbidden());
            mockMvc.perform(post("/auth/register").cookie(access).header(XRW, XHR).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\":\"novo@fitoherb.com.br\",\"name\":\"Novo\",\"role\":\"ADMIN\"}"))
                    .andExpect(status().isForbidden());
        }

        @Test
        @DisplayName("USUARIO continua com acesso aos CRUDs de produtos, categorias, fornecedores e banners")
        void userKeepsCrudAccess() throws Exception {
            Cookie access = new Cookie("fh_access", login(USUARIO, false).access());
            for (String path : List.of("/products", "/product_categories", "/suppliers", "/banners")) {
                mockMvc.perform(get(path).cookie(access)).andExpect(status().isOk());
            }
        }

        @Test
        @DisplayName("VENDEDOR: 403 em produtos, categorias, fornecedores e banners (leitura e escrita)")
        void sellerIsForbiddenOnCruds() throws Exception {
            Cookie access = new Cookie("fh_access", login(VENDEDOR, false).access());
            for (String path : List.of("/products", "/product_categories", "/suppliers", "/banners")) {
                mockMvc.perform(get(path).cookie(access)).andExpect(status().isForbidden());
            }
            for (String path : List.of("/products/qualquer", "/product_categories/qualquer", "/suppliers/qualquer", "/banners/qualquer")) {
                mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete(path)
                                .cookie(access).header(XRW, XHR))
                        .andExpect(status().isForbidden());
            }
            mockMvc.perform(get("/users").cookie(access)).andExpect(status().isForbidden());
        }

        @Test
        @DisplayName("GERENTE: 403 em /users e CRUDs administrativos, mas acessa rotas comerciais (/scheduled-routes e /saved-locations)")
        void gerenteAuthorizationChecks() throws Exception {
            Cookie access = new Cookie("fh_access", login(GERENTE, false).access());
            for (String path : List.of("/users", "/products", "/product_categories", "/suppliers", "/banners")) {
                mockMvc.perform(get(path).cookie(access)).andExpect(status().isForbidden());
            }
            for (String path : List.of("/scheduled-routes", "/saved-locations")) {
                mockMvc.perform(get(path).cookie(access))
                        .andExpect(result -> assertNotEquals(403, result.getResponse().getStatus()));
            }
        }

        @Test
        @DisplayName("VENDEDOR mantem a aba Rotas (locais salvos)")
        void sellerKeepsRoutes() throws Exception {
            Cookie access = new Cookie("fh_access", login(VENDEDOR, false).access());
            mockMvc.perform(get("/scheduled-routes").cookie(access))
                    .andExpect(result -> assertNotEquals(403, result.getResponse().getStatus()));
        }

        @Test
        @DisplayName("ADMIN: lista usuarios com codVendedor")
        void adminListsUsers() throws Exception {
            Cookie access = new Cookie("fh_access", login(ADMIN, false).access());
            mockMvc.perform(get("/users/" + VENDEDOR).cookie(access))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.codVendedor").value("V100"));
        }

        @Test
        @DisplayName("P-508: cadastro de VENDEDOR sem codigo → 400 no campo codVendedor; codigo repetido → 409")
        void registerSellerValidation() throws Exception {
            Cookie access = new Cookie("fh_access", login(ADMIN, false).access());
            mockMvc.perform(post("/auth/register").cookie(access).header(XRW, XHR).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\":\"novo.vendedor@fitoherb.com.br\",\"name\":\"Novo Vendedor\",\"role\":\"VENDEDOR\"}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors.codVendedor").value(
                            com.fitoherb.fitoherb_backend_v2.utils.validations.ValidationConstants.MSG_COD_VENDEDOR_REQUIRED));
            mockMvc.perform(post("/auth/register").cookie(access).header(XRW, XHR).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\":\"novo.vendedor@fitoherb.com.br\",\"name\":\"Novo Vendedor\",\"role\":\"VENDEDOR\",\"codVendedor\":\"V100\"}"))
                    .andExpect(status().isConflict());
            mockMvc.perform(post("/auth/register").cookie(access).header(XRW, XHR).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\":\"novo.vendedor@fitoherb.com.br\",\"name\":\"Novo Vendedor\",\"role\":\"VENDEDOR\",\"codVendedor\":\"v100\"}"))
                    .andExpect(status().isConflict());
            mockMvc.perform(post("/auth/register").cookie(access).header(XRW, XHR).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\":\"novo.usuario@fitoherb.com.br\",\"name\":\"Novo Usuario\",\"role\":\"USUARIO\",\"codVendedor\":\"V200\"}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors.codVendedor").value(
                            com.fitoherb.fitoherb_backend_v2.utils.validations.ValidationConstants.MSG_COD_VENDEDOR_NOT_ALLOWED));
        }
    }

    @Nested
    @DisplayName("S-01: troca de senha so do proprio usuario (ou pelo ADMIN)")
    class PasswordChangeTests {

        private int changePassword(String sessionEmail, String targetEmail) throws Exception {
            Cookie access = new Cookie("fh_access", login(sessionEmail, false).access());
            return mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch("/users/update-password/" + targetEmail)
                            .cookie(access).header(XRW, XHR).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"password\":\"Nova@Senha123\"}"))
                    .andReturn().getResponse().getStatus();
        }

        @Test
        @DisplayName("USUARIO trocando a senha do ADMIN: 403 e a senha do ADMIN nao muda")
        void userCannotChangeAdminPassword() throws Exception {
            assertEquals(403, changePassword(USUARIO, ADMIN));
            login(ADMIN, false);
        }

        @Test
        @DisplayName("VENDEDOR trocando a senha do USUARIO: 403")
        void sellerCannotChangeUserPassword() throws Exception {
            assertEquals(403, changePassword(VENDEDOR, USUARIO));
        }

        @Test
        @DisplayName("USUARIO trocando a propria senha: 200")
        void userChangesOwnPassword() throws Exception {
            assertEquals(200, changePassword(USUARIO, USUARIO));
        }

        @Test
        @DisplayName("S-03: refresh emitido antes da troca de senha deixa de valer (401)")
        void passwordChangeRevokesRefresh() throws Exception {
            Session victim = login(USUARIO, true);
            assertEquals(200, changePassword(ADMIN, USUARIO));
            mockMvc.perform(refreshWith(victim.refresh())).andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("ADMIN troca a senha de outro usuario: 200")
        void adminChangesOtherPassword() throws Exception {
            assertEquals(200, changePassword(ADMIN, VENDEDOR));
        }
    }

    @Nested
    @DisplayName("S-02: GET /users/{email} so do proprio usuario (ou pelo ADMIN)")
    class GetUserTests {

        @Test
        @DisplayName("USUARIO lendo o VENDEDOR: 403 sem vazar dados")
        void userCannotReadOtherUser() throws Exception {
            Cookie access = new Cookie("fh_access", login(USUARIO, false).access());
            MvcResult result = mockMvc.perform(get("/users/" + VENDEDOR).cookie(access))
                    .andExpect(status().isForbidden()).andReturn();
            assertFalse(result.getResponse().getContentAsString().contains("V100"));
        }

        @Test
        @DisplayName("VENDEDOR lendo o ADMIN: 403; lendo a si mesmo: 200")
        void sellerReadsOnlyItself() throws Exception {
            Cookie access = new Cookie("fh_access", login(VENDEDOR, false).access());
            mockMvc.perform(get("/users/" + ADMIN).cookie(access)).andExpect(status().isForbidden());
            mockMvc.perform(get("/users/" + VENDEDOR).cookie(access)).andExpect(status().isOk());
        }
    }
}
