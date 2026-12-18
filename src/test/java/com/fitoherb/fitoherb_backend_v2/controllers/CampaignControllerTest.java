package com.fitoherb.fitoherb_backend_v2.controllers;

import com.fitoherb.fitoherb_backend_v2.dtos.responses.CampaignRes;
import com.fitoherb.fitoherb_backend_v2.infra.exceptions.RestExceptionHandler;
import com.fitoherb.fitoherb_backend_v2.infra.security.SecurityConfigurations;
import com.fitoherb.fitoherb_backend_v2.infra.security.SecurityFilter;
import com.fitoherb.fitoherb_backend_v2.infra.security.SyncSchedulerAuthFilter;
import com.fitoherb.fitoherb_backend_v2.repositories.UserRepository;
import com.fitoherb.fitoherb_backend_v2.services.ApiKeyService;
import com.fitoherb.fitoherb_backend_v2.services.AuthorizationService;
import com.fitoherb.fitoherb_backend_v2.services.CampaignService;
import com.fitoherb.fitoherb_backend_v2.services.TokenService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(CampaignController.class)
@Import({SecurityConfigurations.class, SecurityFilter.class, SyncSchedulerAuthFilter.class, RestExceptionHandler.class})
@TestPropertySource(properties = {
        "app.erp.sync.scheduler-token=test-scheduler-secret-token"
})
class CampaignControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean private CampaignService campaignService;
    @MockitoBean private TokenService tokenService;
    @MockitoBean private UserRepository userRepository;
    @MockitoBean private ApiKeyService apiKeyService;
    @MockitoBean(name = "authorizationService") private AuthorizationService authorizationService;

    private MockMultipartFile validDataPart() {
        String json = """
                {
                  "title": "Campanha Verão",
                  "description": "Foco Whey",
                  "startDate": "2026-01-01",
                  "endDate": "2026-01-31",
                  "active": true,
                  "suppliers": ["BLACK SKULL"]
                }
                """;
        return new MockMultipartFile("data", "data.json", MediaType.APPLICATION_JSON_VALUE,
                json.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    @WithMockUser(roles = "VENDEDOR")
    @DisplayName("VENDEDOR pode listar campanhas")
    void listCampaignsAllowedForSeller() throws Exception {
        when(authorizationService.isAdminOrSeller()).thenReturn(true);
        CampaignRes res = new CampaignRes();
        res.setId("c-1");
        res.setTitle("Campanha Verão");
        res.setActive(true);
        when(campaignService.listCampaigns(null)).thenReturn(List.of(res));

        mockMvc.perform(get("/campaigns"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value("c-1"));
    }

    @Test
    @WithMockUser(roles = "USUARIO")
    @DisplayName("USUARIO recebe 403 ao listar ou criar campanhas")
    void campaignsForbiddenForUser() throws Exception {
        when(authorizationService.isAdminOrSeller()).thenReturn(false);
        when(authorizationService.isAdminOrManager()).thenReturn(false);

        mockMvc.perform(get("/campaigns"))
                .andExpect(status().isForbidden());

        mockMvc.perform(multipart("/campaigns").file(validDataPart()))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "VENDEDOR")
    @DisplayName("VENDEDOR recebe 403 ao tentar criar, editar, alterar status ou excluir campanha")
    void mutationsForbiddenForSeller() throws Exception {
        when(authorizationService.isAdminOrManager()).thenReturn(false);

        mockMvc.perform(multipart("/campaigns").file(validDataPart()))
                .andExpect(status().isForbidden());

        mockMvc.perform(multipart("/campaigns/c-1").file(validDataPart())
                        .with(req -> { req.setMethod("PUT"); return req; }))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/campaigns/c-1/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\": false}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/campaigns/c-1"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "GERENTE")
    @DisplayName("GERENTE pode criar, atualizar, alterar status e excluir campanha")
    void fullCrudAllowedForManager() throws Exception {
        when(authorizationService.isAdminOrManager()).thenReturn(true);
        CampaignRes res = new CampaignRes();
        res.setId("c-1");
        res.setTitle("Campanha Verão");
        res.setActive(true);

        when(campaignService.createCampaign(any(), any())).thenReturn(res);
        when(campaignService.updateCampaign(eq("c-1"), any(), any())).thenReturn(res);
        when(campaignService.updateStatus("c-1", false)).thenReturn(res);

        mockMvc.perform(multipart("/campaigns").file(validDataPart()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value("c-1"));

        mockMvc.perform(multipart("/campaigns/c-1").file(validDataPart())
                        .with(req -> { req.setMethod("PUT"); return req; }))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value("c-1"));

        mockMvc.perform(patch("/campaigns/c-1/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\": false}"))
                .andExpect(status().isOk());

        mockMvc.perform(delete("/campaigns/c-1"))
                .andExpect(status().isNoContent());
    }
}
