package com.fitoherb.fitoherb_backend_v2.controllers;

import com.fitoherb.fitoherb_backend_v2.dtos.responses.*;
import com.fitoherb.fitoherb_backend_v2.entities.User;
import com.fitoherb.fitoherb_backend_v2.enums.UserRole;
import com.fitoherb.fitoherb_backend_v2.infra.exceptions.RestExceptionHandler;
import com.fitoherb.fitoherb_backend_v2.infra.security.SecurityConfigurations;
import com.fitoherb.fitoherb_backend_v2.infra.security.SecurityFilter;
import com.fitoherb.fitoherb_backend_v2.infra.security.SyncSchedulerAuthFilter;
import com.fitoherb.fitoherb_backend_v2.repositories.UserRepository;
import com.fitoherb.fitoherb_backend_v2.services.ApiKeyService;
import com.fitoherb.fitoherb_backend_v2.services.AuthorizationService;
import com.fitoherb.fitoherb_backend_v2.services.MonthlyDashboardService;
import com.fitoherb.fitoherb_backend_v2.services.TokenService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(MonthlyDashboardController.class)
@Import({SecurityConfigurations.class, SecurityFilter.class, SyncSchedulerAuthFilter.class, RestExceptionHandler.class})
@TestPropertySource(properties = {
        "app.erp.sync.scheduler-token=test-scheduler-secret-token"
})
class MonthlyDashboardControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean private MonthlyDashboardService monthlyDashboardService;
    @MockitoBean private TokenService tokenService;
    @MockitoBean private UserRepository userRepository;
    @MockitoBean private ApiKeyService apiKeyService;
    @MockitoBean(name = "authorizationService") private AuthorizationService authorizationService;

    private String publishPayload() {
        return """
                {
                  "month": "2026-04",
                  "configJson": "{\\"goal\\":1000}",
                  "teamSummaryJson": "{\\"total\\":2000}",
                  "sellers": [
                    {
                      "sellerCode": "101",
                      "sellerName": "Ana",
                      "hasIndividualDashboard": true,
                      "payloadJson": "{\\"sales\\":500}"
                    }
                  ]
                }
                """;
    }

    @Test
    @WithMockUser(roles = "USUARIO")
    @DisplayName("USUARIO recebe 403 em todos os endpoints de monthly-dashboards")
    void allEndpointsForbiddenForUser() throws Exception {
        when(authorizationService.isAdminOrSeller()).thenReturn(false);
        when(authorizationService.isAdminOrManager()).thenReturn(false);

        mockMvc.perform(get("/monthly-dashboards/months"))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/monthly-dashboards/2026-04"))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/monthly-dashboards/last-config"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/monthly-dashboards/publish")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(publishPayload()))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "VENDEDOR")
    @DisplayName("VENDEDOR recebe 403 ao publicar ou buscar last-config")
    void publishAndLastConfigForbiddenForSeller() throws Exception {
        when(authorizationService.isAdminOrManager()).thenReturn(false);

        mockMvc.perform(post("/monthly-dashboards/publish")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(publishPayload()))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/monthly-dashboards/last-config"))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("VENDEDOR acessa seu próprio dashboard e ignora ?sellerCode=")
    void sellerGetsOnlyOwnDashboard() throws Exception {
        User seller = new User("ana@fitoherb.com.br", "pass", "Ana", UserRole.VENDEDOR);
        seller.setCodVendedor("101");
        var auth = new UsernamePasswordAuthenticationToken(seller, null, seller.getAuthorities());

        when(authorizationService.isAdminOrSeller()).thenReturn(true);
        MonthlyDashboardSellerViewRes view = MonthlyDashboardSellerViewRes.builder()
                .month("2026-04")
                .generatedAt(Instant.now())
                .seller(SellerMonthlyDashboardRes.builder()
                        .sellerCode("101")
                        .sellerName("Ana")
                        .hasIndividualDashboard(true)
                        .payloadJson("{\"sales\":500}")
                        .build())
                .build();
        when(monthlyDashboardService.getDashboardByMonth(eq("2026-04"), eq(seller))).thenReturn(view);

        mockMvc.perform(get("/monthly-dashboards/2026-04")
                        .param("sellerCode", "999")
                        .with(authentication(auth)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.seller.sellerCode").value("101"))
                .andExpect(jsonPath("$.teamSummaryJson").doesNotExist());
    }

    @Test
    @WithMockUser(roles = "GERENTE")
    @DisplayName("GERENTE publica, lista meses, busca last-config e acessa dashboard completo")
    void managerHasFullAccess() throws Exception {
        when(authorizationService.isAdminOrManager()).thenReturn(true);
        when(authorizationService.isAdminOrSeller()).thenReturn(true);

        MonthlyDashboardMonthRes monthRes = MonthlyDashboardMonthRes.builder()
                .month("2026-04")
                .generatedAt(Instant.now())
                .generatedBy("gerente@fitoherb.com.br")
                .build();
        when(monthlyDashboardService.publish(any(), any())).thenReturn(monthRes);
        when(monthlyDashboardService.listMonths()).thenReturn(List.of(monthRes));
        when(monthlyDashboardService.getLastConfig("2026"))
                .thenReturn(new MonthlyDashboardLastConfigRes("2026-04", "{\"goal\":1000}"));
        when(monthlyDashboardService.getDashboardByMonth(eq("2026-04"), any()))
                .thenReturn(MonthlyDashboardManagerViewRes.builder()
                        .month("2026-04")
                        .generatedAt(Instant.now())
                        .generatedBy("gerente@fitoherb.com.br")
                        .configJson("{}")
                        .teamSummaryJson("{\"total\":2000}")
                        .sellers(List.of())
                        .build());

        mockMvc.perform(post("/monthly-dashboards/publish")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(publishPayload()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.month").value("2026-04"));

        mockMvc.perform(get("/monthly-dashboards/months"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].month").value("2026-04"));

        mockMvc.perform(get("/monthly-dashboards/last-config").param("year", "2026"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.month").value("2026-04"));

        mockMvc.perform(get("/monthly-dashboards/2026-04"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.teamSummaryJson").value("{\"total\":2000}"));
    }
}
