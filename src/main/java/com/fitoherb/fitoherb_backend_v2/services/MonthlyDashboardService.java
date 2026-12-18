package com.fitoherb.fitoherb_backend_v2.services;

import com.fitoherb.fitoherb_backend_v2.dtos.requests.PublishMonthlyDashboardReq;
import com.fitoherb.fitoherb_backend_v2.dtos.requests.SellerMonthlyDashboardReq;
import com.fitoherb.fitoherb_backend_v2.dtos.responses.*;
import com.fitoherb.fitoherb_backend_v2.entities.MonthlyDashboardPublication;
import com.fitoherb.fitoherb_backend_v2.entities.SellerMonthlyDashboard;
import com.fitoherb.fitoherb_backend_v2.entities.User;
import com.fitoherb.fitoherb_backend_v2.exceptions.ResourceNotFoundException;
import com.fitoherb.fitoherb_backend_v2.exceptions.UnauthorizedAccessException;
import com.fitoherb.fitoherb_backend_v2.repositories.MonthlyDashboardPublicationRepository;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class MonthlyDashboardService {

    private final MonthlyDashboardPublicationRepository publicationRepository;
    private final AuthorizationService authorizationService;

    @Transactional
    public MonthlyDashboardMonthRes publish(PublishMonthlyDashboardReq req, User authenticatedUser) {
        String generatedBy = resolveActorEmail(authenticatedUser);
        Instant now = Instant.now();

        MonthlyDashboardPublication publication = publicationRepository.findByMonth(req.getMonth())
                .orElseGet(MonthlyDashboardPublication::new);

        publication.setMonth(req.getMonth());
        publication.setConfigJson(req.getConfigJson());
        publication.setTeamSummaryJson(req.getTeamSummaryJson());
        publication.setGeneratedAt(now);
        publication.setGeneratedBy(generatedBy);

        if (publication.getSellers() == null) {
            publication.setSellers(new ArrayList<>());
        } else {
            publication.getSellers().clear();
        }

        for (SellerMonthlyDashboardReq sellerReq : req.getSellers()) {
            SellerMonthlyDashboard seller = new SellerMonthlyDashboard();
            seller.setPublication(publication);
            seller.setSellerCode(sellerReq.getSellerCode().trim());
            seller.setSellerName(sellerReq.getSellerName().trim());
            seller.setHasIndividualDashboard(sellerReq.isHasIndividualDashboard());
            seller.setPayloadJson(sellerReq.getPayloadJson());
            publication.getSellers().add(seller);
        }

        MonthlyDashboardPublication saved = publicationRepository.save(publication);
        return MonthlyDashboardMonthRes.builder()
                .month(saved.getMonth())
                .generatedAt(saved.getGeneratedAt())
                .generatedBy(saved.getGeneratedBy())
                .build();
    }

    public List<MonthlyDashboardMonthRes> listMonths() {
        return publicationRepository.findAllByOrderByMonthDesc().stream()
                .map(p -> MonthlyDashboardMonthRes.builder()
                        .month(p.getMonth())
                        .generatedAt(p.getGeneratedAt())
                        .generatedBy(p.getGeneratedBy())
                        .build())
                .toList();
    }

    public MonthlyDashboardLastConfigRes getLastConfig(String year) {
        MonthlyDashboardPublication publication = null;
        if (year != null && !year.isBlank()) {
            publication = publicationRepository
                    .findFirstByMonthStartingWithOrderByMonthDesc(year.trim() + "-")
                    .orElse(null);
        }
        if (publication == null) {
            publication = publicationRepository.findFirstByOrderByMonthDesc()
                    .orElseThrow(() -> new ResourceNotFoundException("Nenhuma publicação de dashboard encontrada."));
        }
        return MonthlyDashboardLastConfigRes.builder()
                .month(publication.getMonth())
                .configJson(publication.getConfigJson())
                .build();
    }

    @Transactional
    public Object getDashboardByMonth(String month, User authenticatedUser) {
        MonthlyDashboardPublication publication = publicationRepository.findByMonth(month)
                .orElseThrow(() -> new ResourceNotFoundException("Dashboard não publicado para o mês: " + month));

        if (!authorizationService.isAdminOrManager()) {
            String codVendedor = authenticatedUser != null ? authenticatedUser.getCodVendedor() : null;
            if (codVendedor == null || codVendedor.isBlank()) {
                throw new UnauthorizedAccessException("Vendedor não possui código ERP vinculado.");
            }
            String normalizedCode = codVendedor.trim();
            SellerMonthlyDashboard seller = publication.getSellers().stream()
                    .filter(s -> normalizedCode.equals(s.getSellerCode()))
                    .findFirst()
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Snapshot não encontrado para o vendedor no mês: " + month));

            return MonthlyDashboardSellerViewRes.builder()
                    .month(publication.getMonth())
                    .generatedAt(publication.getGeneratedAt())
                    .configJson(publication.getConfigJson())
                    .seller(toSellerRes(seller))
                    .build();
        }

        List<SellerMonthlyDashboardRes> sellers = publication.getSellers().stream()
                .map(this::toSellerRes)
                .toList();

        return MonthlyDashboardManagerViewRes.builder()
                .month(publication.getMonth())
                .generatedAt(publication.getGeneratedAt())
                .generatedBy(publication.getGeneratedBy())
                .configJson(publication.getConfigJson())
                .teamSummaryJson(publication.getTeamSummaryJson())
                .sellers(sellers)
                .build();
    }

    private SellerMonthlyDashboardRes toSellerRes(SellerMonthlyDashboard seller) {
        return SellerMonthlyDashboardRes.builder()
                .sellerCode(seller.getSellerCode())
                .sellerName(seller.getSellerName())
                .hasIndividualDashboard(seller.isHasIndividualDashboard())
                .payloadJson(seller.getPayloadJson())
                .build();
    }

    private String resolveActorEmail(User authenticatedUser) {
        if (authenticatedUser != null && authenticatedUser.getEmail() != null) {
            return authenticatedUser.getEmail();
        }
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getName() != null) {
            return auth.getName();
        }
        return "system";
    }
}
