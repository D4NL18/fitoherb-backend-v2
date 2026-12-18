package com.fitoherb.fitoherb_backend_v2.services;

import com.fitoherb.fitoherb_backend_v2.dtos.requests.CampaignReq;
import com.fitoherb.fitoherb_backend_v2.dtos.responses.CampaignRes;
import com.fitoherb.fitoherb_backend_v2.entities.Campaign;
import com.fitoherb.fitoherb_backend_v2.exceptions.ResourceNotFoundException;
import com.fitoherb.fitoherb_backend_v2.mappers.CampaignMapper;
import com.fitoherb.fitoherb_backend_v2.repositories.CampaignRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CampaignServiceTest {

    @Mock private CampaignRepository campaignRepository;
    @Mock private CampaignMapper campaignMapper;
    @Mock private FileStorageService fileStorageService;
    @Mock private AuthorizationService authorizationService;
    @Mock private MultipartFile image;

    @InjectMocks
    private CampaignService campaignService;

    private CampaignReq buildValidReq() {
        CampaignReq req = new CampaignReq();
        req.setTitle("Campanha Verão");
        req.setDescription("Meta de proteína");
        req.setStartDate(LocalDate.of(2026, 1, 1));
        req.setEndDate(LocalDate.of(2026, 1, 31));
        req.setActive(true);
        req.setTargetRevenue(new BigDecimal("10000.00"));
        req.setTargetPositivation(20);
        req.setTargetUnits(100);
        req.setSuppliers(List.of("BLACK SKULL", "MAX TITANIUM"));
        return req;
    }

    @Test
    @DisplayName("Vendedor lista apenas campanhas ativas")
    void listCampaignsSellerOnlyActive() {
        Campaign c = new Campaign();
        c.setId("1");
        CampaignRes res = new CampaignRes();
        res.setId("1");

        when(authorizationService.isAdminOrManager()).thenReturn(false);
        when(campaignRepository.findAllByActiveTrueOrderByStartDateDesc()).thenReturn(List.of(c));
        when(campaignMapper.entityToRes(c)).thenReturn(res);

        List<CampaignRes> result = campaignService.listCampaigns(null);

        assertEquals(1, result.size());
        verify(campaignRepository).findAllByActiveTrueOrderByStartDateDesc();
        verify(campaignRepository, never()).findAllByOrderByStartDateDesc();
    }

    @Test
    @DisplayName("Admin/Gerente lista todas as campanhas ordenadas por startDate DESC")
    void listCampaignsAdminAll() {
        Campaign c = new Campaign();
        c.setId("1");
        CampaignRes res = new CampaignRes();
        res.setId("1");

        when(authorizationService.isAdminOrManager()).thenReturn(true);
        when(campaignRepository.findAllByOrderByStartDateDesc()).thenReturn(List.of(c));
        when(campaignMapper.entityToRes(c)).thenReturn(res);

        List<CampaignRes> result = campaignService.listCampaigns(null);

        assertEquals(1, result.size());
        verify(campaignRepository).findAllByOrderByStartDateDesc();
    }

    @Test
    @DisplayName("Cria campanha com imagem e fornecedores normalizados")
    void createCampaignSuccessWithImage() {
        CampaignReq req = buildValidReq();
        Campaign entity = new Campaign();
        Campaign saved = new Campaign();
        saved.setId("c-1");
        CampaignRes res = new CampaignRes();
        res.setId("c-1");

        when(campaignMapper.reqToEntity(req)).thenReturn(entity);
        when(image.isEmpty()).thenReturn(false);
        when(fileStorageService.storeCampaignImage(image)).thenReturn("img.jpg");
        when(campaignRepository.save(entity)).thenReturn(saved);
        when(campaignMapper.entityToRes(saved)).thenReturn(res);

        CampaignRes result = campaignService.createCampaign(req, image);

        assertEquals("c-1", result.getId());
        assertEquals("img.jpg", entity.getImagePath());
        verify(fileStorageService).storeCampaignImage(image);
    }

    @Test
    @DisplayName("Rejeita campanha quando endDate < startDate")
    void createCampaignRejectsInvalidDateRange() {
        CampaignReq req = buildValidReq();
        req.setEndDate(LocalDate.of(2025, 12, 31));

        assertThrows(IllegalArgumentException.class, () -> campaignService.createCampaign(req, null));
        verify(campaignRepository, never()).save(any());
    }

    @Test
    @DisplayName("Rejeita campanha sem fornecedores")
    void createCampaignRejectsEmptySuppliers() {
        CampaignReq req = buildValidReq();
        req.setSuppliers(List.of());

        assertThrows(IllegalArgumentException.class, () -> campaignService.createCampaign(req, null));
        verify(campaignRepository, never()).save(any());
    }

    @Test
    @DisplayName("Atualiza campanha e substitui imagem antiga")
    void updateCampaignReplacesOldImage() {
        CampaignReq req = buildValidReq();
        Campaign existing = new Campaign();
        existing.setId("c-1");
        existing.setImagePath("old.jpg");
        CampaignRes res = new CampaignRes();
        res.setId("c-1");

        when(campaignRepository.findById("c-1")).thenReturn(Optional.of(existing));
        when(image.isEmpty()).thenReturn(false);
        when(fileStorageService.storeCampaignImage(image)).thenReturn("new.jpg");
        when(campaignRepository.save(existing)).thenReturn(existing);
        when(campaignMapper.entityToRes(existing)).thenReturn(res);

        CampaignRes result = campaignService.updateCampaign("c-1", req, image);

        assertEquals("c-1", result.getId());
        verify(fileStorageService).deleteCampaignImage("old.jpg");
        verify(fileStorageService).storeCampaignImage(image);
        assertEquals("new.jpg", existing.getImagePath());
    }

    @Test
    @DisplayName("Atualiza status da campanha")
    void updateStatusSuccess() {
        Campaign existing = new Campaign();
        existing.setId("c-1");
        existing.setActive(true);
        CampaignRes res = new CampaignRes();
        res.setActive(false);

        when(campaignRepository.findById("c-1")).thenReturn(Optional.of(existing));
        when(campaignRepository.save(existing)).thenReturn(existing);
        when(campaignMapper.entityToRes(existing)).thenReturn(res);

        CampaignRes result = campaignService.updateStatus("c-1", false);

        assertFalse(existing.isActive());
        assertFalse(result.isActive());
    }

    @Test
    @DisplayName("Remove campanha e imagem do storage")
    void deleteCampaignSuccess() {
        Campaign existing = new Campaign();
        existing.setId("c-1");
        existing.setImagePath("banner.jpg");

        when(campaignRepository.findById("c-1")).thenReturn(Optional.of(existing));

        campaignService.deleteCampaign("c-1");

        verify(fileStorageService).deleteCampaignImage("banner.jpg");
        verify(campaignRepository).delete(existing);
    }

    @Test
    @DisplayName("Lança ResourceNotFoundException ao buscar campanha inexistente")
    void deleteCampaignNotFound() {
        when(campaignRepository.findById("missing")).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> campaignService.deleteCampaign("missing"));
    }
}
