package com.fitoherb.fitoherb_backend_v2.services;

import com.fitoherb.fitoherb_backend_v2.dtos.requests.CampaignReq;
import com.fitoherb.fitoherb_backend_v2.dtos.responses.CampaignRes;
import com.fitoherb.fitoherb_backend_v2.entities.Campaign;
import com.fitoherb.fitoherb_backend_v2.exceptions.ResourceNotFoundException;
import com.fitoherb.fitoherb_backend_v2.mappers.CampaignMapper;
import com.fitoherb.fitoherb_backend_v2.repositories.CampaignRepository;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class CampaignService {

    private static final String NOT_FOUND_MSG = "Campanha não encontrada com id: ";
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("America/Sao_Paulo");

    private final CampaignRepository campaignRepository;
    private final CampaignMapper campaignMapper;
    private final FileStorageService fileStorageService;
    private final AuthorizationService authorizationService;

    @Transactional
    public List<CampaignRes> listCampaigns(Boolean active) {
        campaignRepository.deactivateExpiredCampaigns(LocalDate.now(BUSINESS_ZONE));
        List<Campaign> campaigns;
        if (!authorizationService.isAdminOrManager()) {
            campaigns = campaignRepository.findAllByActiveTrueOrderByStartDateDesc();
        } else if (Boolean.TRUE.equals(active)) {
            campaigns = campaignRepository.findAllByActiveTrueOrderByStartDateDesc();
        } else {
            campaigns = campaignRepository.findAllByOrderByStartDateDesc();
            if (Boolean.FALSE.equals(active)) {
                campaigns = campaigns.stream().filter(c -> !c.isActive()).toList();
            }
        }
        return campaigns.stream().map(campaignMapper::entityToRes).toList();
    }

    @Transactional
    public CampaignRes createCampaign(CampaignReq req, MultipartFile image) {
        List<String> normalizedSuppliers = validateAndNormalize(req);

        Campaign campaign = campaignMapper.reqToEntity(req);
        campaign.setSuppliers(normalizedSuppliers);
        if (campaign.getEndDate() != null && campaign.getEndDate().isBefore(LocalDate.now(BUSINESS_ZONE))) {
            campaign.setActive(false);
        }

        if (image != null && !image.isEmpty()) {
            String fileName = fileStorageService.storeCampaignImage(image);
            campaign.setImagePath(fileName);
        }

        Campaign saved = campaignRepository.save(campaign);
        return campaignMapper.entityToRes(saved);
    }

    @Transactional
    public CampaignRes updateCampaign(String id, CampaignReq req, MultipartFile image) {
        Campaign campaign = campaignRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(NOT_FOUND_MSG + id));

        List<String> normalizedSuppliers = validateAndNormalize(req);

        if (image != null && !image.isEmpty()) {
            if (campaign.getImagePath() != null && !campaign.getImagePath().isBlank()) {
                fileStorageService.deleteCampaignImage(campaign.getImagePath());
            }
            String newFileName = fileStorageService.storeCampaignImage(image);
            campaign.setImagePath(newFileName);
        }

        campaignMapper.updateEntityFromReq(req, campaign);
        campaign.setSuppliers(normalizedSuppliers);
        if (campaign.getEndDate() != null && campaign.getEndDate().isBefore(LocalDate.now(BUSINESS_ZONE))) {
            campaign.setActive(false);
        }

        Campaign saved = campaignRepository.save(campaign);
        return campaignMapper.entityToRes(saved);
    }

    @Transactional
    public CampaignRes updateStatus(String id, boolean active) {
        Campaign campaign = campaignRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(NOT_FOUND_MSG + id));
        boolean nextActive = active && (campaign.getEndDate() == null
                || !campaign.getEndDate().isBefore(LocalDate.now(BUSINESS_ZONE)));
        campaign.setActive(nextActive);
        Campaign saved = campaignRepository.save(campaign);
        return campaignMapper.entityToRes(saved);
    }

    @Transactional
    public void deleteCampaign(String id) {
        Campaign campaign = campaignRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(NOT_FOUND_MSG + id));
        if (campaign.getImagePath() != null && !campaign.getImagePath().isBlank()) {
            fileStorageService.deleteCampaignImage(campaign.getImagePath());
        }
        campaignRepository.delete(campaign);
    }

    private List<String> validateAndNormalize(CampaignReq req) {
        if (req.getStartDate() != null && req.getEndDate() != null
                && req.getEndDate().isBefore(req.getStartDate())) {
            throw new IllegalArgumentException("A data de término não pode ser anterior à data de início.");
        }

        if (req.getSuppliers() == null || req.getSuppliers().isEmpty()) {
            throw new IllegalArgumentException("Informe ao menos um fornecedor para a campanha.");
        }

        List<String> normalized = new ArrayList<>(
                req.getSuppliers().stream()
                        .filter(s -> s != null && !s.isBlank())
                        .map(String::trim)
                        .distinct()
                        .toList()
        );
        if (normalized.isEmpty()) {
            throw new IllegalArgumentException("Informe ao menos um fornecedor válido para a campanha.");
        }
        return normalized;
    }
}
