package com.fitoherb.fitoherb_backend_v2.services;

import com.fitoherb.fitoherb_backend_v2.dtos.requests.PublishMonthlyDashboardReq;
import com.fitoherb.fitoherb_backend_v2.dtos.requests.SellerMonthlyDashboardReq;
import com.fitoherb.fitoherb_backend_v2.dtos.responses.MonthlyDashboardLastConfigRes;
import com.fitoherb.fitoherb_backend_v2.dtos.responses.MonthlyDashboardManagerViewRes;
import com.fitoherb.fitoherb_backend_v2.dtos.responses.MonthlyDashboardMonthRes;
import com.fitoherb.fitoherb_backend_v2.dtos.responses.MonthlyDashboardSellerViewRes;
import com.fitoherb.fitoherb_backend_v2.entities.MonthlyDashboardPublication;
import com.fitoherb.fitoherb_backend_v2.entities.SellerMonthlyDashboard;
import com.fitoherb.fitoherb_backend_v2.entities.User;
import com.fitoherb.fitoherb_backend_v2.enums.UserRole;
import com.fitoherb.fitoherb_backend_v2.exceptions.ResourceNotFoundException;
import com.fitoherb.fitoherb_backend_v2.exceptions.UnauthorizedAccessException;
import com.fitoherb.fitoherb_backend_v2.repositories.MonthlyDashboardPublicationRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MonthlyDashboardServiceTest {

    @Mock private MonthlyDashboardPublicationRepository publicationRepository;
    @Mock private AuthorizationService authorizationService;

    @InjectMocks
    private MonthlyDashboardService monthlyDashboardService;

    private User buildUser(UserRole role, String codVendedor) {
        User u = new User();
        u.setId("u-1");
        u.setEmail("user@fitoherb.com.br");
        u.setRole(role);
        u.setCodVendedor(codVendedor);
        return u;
    }

    private PublishMonthlyDashboardReq buildPublishReq(String month, String sellerCode) {
        SellerMonthlyDashboardReq seller = new SellerMonthlyDashboardReq();
        seller.setSellerCode(sellerCode);
        seller.setSellerName("João Silva");
        seller.setHasIndividualDashboard(true);
        seller.setPayloadJson("{\"revenue\":15000}");

        PublishMonthlyDashboardReq req = new PublishMonthlyDashboardReq();
        req.setMonth(month);
        req.setConfigJson("{\"goal\":100000}");
        req.setTeamSummaryJson("{\"total\":120000}");
        req.setSellers(List.of(seller));
        return req;
    }

    @Test
    @DisplayName("Substitui atomicamente publicação existente para o mesmo mês")
    void publishReplacesExistingMonthAtomically() {
        MonthlyDashboardPublication existing = new MonthlyDashboardPublication();
        existing.setId("pub-1");
        existing.setMonth("2026-04");
        existing.setConfigJson("{\"old\":1}");
        SellerMonthlyDashboard oldSeller = new SellerMonthlyDashboard();
        oldSeller.setSellerCode("001");
        existing.setSellers(new ArrayList<>(List.of(oldSeller)));

        when(publicationRepository.findByMonth("2026-04")).thenReturn(Optional.of(existing));
        when(publicationRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        User manager = buildUser(UserRole.GERENTE, null);
        MonthlyDashboardMonthRes res = monthlyDashboardService.publish(buildPublishReq("2026-04", "002"), manager);

        assertEquals("2026-04", res.getMonth());
        assertEquals("user@fitoherb.com.br", res.getGeneratedBy());
        assertEquals("{\"goal\":100000}", existing.getConfigJson());
        assertEquals(1, existing.getSellers().size());
        assertEquals("002", existing.getSellers().get(0).getSellerCode());
        verify(publicationRepository).save(existing);
    }

    @Test
    @DisplayName("getLastConfig retorna config do ano ou faz fallback para mais recente geral")
    void getLastConfigFallback() {
        MonthlyDashboardPublication pub = new MonthlyDashboardPublication();
        pub.setMonth("2025-12");
        pub.setConfigJson("{\"year\":2025}");

        when(publicationRepository.findFirstByMonthStartingWithOrderByMonthDesc("2026-"))
                .thenReturn(Optional.empty());
        when(publicationRepository.findFirstByOrderByMonthDesc())
                .thenReturn(Optional.of(pub));

        MonthlyDashboardLastConfigRes res = monthlyDashboardService.getLastConfig("2026");

        assertEquals("2025-12", res.getMonth());
        assertEquals("{\"year\":2025}", res.getConfigJson());
    }

    @Test
    @DisplayName("Anti-IDOR: VENDEDOR recebe apenas seu próprio snapshot pelo codVendedor")
    void getDashboardSellerScopedByCodVendedor() {
        MonthlyDashboardPublication pub = new MonthlyDashboardPublication();
        pub.setMonth("2026-04");
        pub.setGeneratedAt(Instant.now());
        SellerMonthlyDashboard s1 = new SellerMonthlyDashboard();
        s1.setSellerCode("101");
        s1.setSellerName("Ana");
        s1.setHasIndividualDashboard(true);
        s1.setPayloadJson("{\"total\":10}");
        SellerMonthlyDashboard s2 = new SellerMonthlyDashboard();
        s2.setSellerCode("202");
        s2.setSellerName("Beto");
        s2.setHasIndividualDashboard(true);
        s2.setPayloadJson("{\"total\":20}");
        pub.setSellers(List.of(s1, s2));

        when(publicationRepository.findByMonth("2026-04")).thenReturn(Optional.of(pub));
        when(authorizationService.isAdminOrManager()).thenReturn(false);

        User seller = buildUser(UserRole.VENDEDOR, "101");
        Object result = monthlyDashboardService.getDashboardByMonth("2026-04", seller);

        assertInstanceOf(MonthlyDashboardSellerViewRes.class, result);
        MonthlyDashboardSellerViewRes view = (MonthlyDashboardSellerViewRes) result;
        assertEquals("101", view.getSeller().getSellerCode());
        assertEquals("{\"total\":10}", view.getSeller().getPayloadJson());
    }

    @Test
    @DisplayName("Anti-IDOR: VENDEDOR sem codVendedor recebe 403 UnauthorizedAccessException")
    void getDashboardSellerWithoutCodVendedorThrows403() {
        MonthlyDashboardPublication pub = new MonthlyDashboardPublication();
        pub.setMonth("2026-04");
        pub.setSellers(List.of());

        when(publicationRepository.findByMonth("2026-04")).thenReturn(Optional.of(pub));
        when(authorizationService.isAdminOrManager()).thenReturn(false);

        User seller = buildUser(UserRole.VENDEDOR, null);
        assertThrows(UnauthorizedAccessException.class,
                () -> monthlyDashboardService.getDashboardByMonth("2026-04", seller));
    }

    @Test
    @DisplayName("Anti-IDOR: VENDEDOR sem snapshot no mês recebe 404 ResourceNotFoundException")
    void getDashboardSellerMissingSnapshotThrows404() {
        MonthlyDashboardPublication pub = new MonthlyDashboardPublication();
        pub.setMonth("2026-04");
        pub.setSellers(List.of());

        when(publicationRepository.findByMonth("2026-04")).thenReturn(Optional.of(pub));
        when(authorizationService.isAdminOrManager()).thenReturn(false);

        User seller = buildUser(UserRole.VENDEDOR, "999");
        assertThrows(ResourceNotFoundException.class,
                () -> monthlyDashboardService.getDashboardByMonth("2026-04", seller));
    }

    @Test
    @DisplayName("ADMIN/GERENTE recebe visão completa da equipe e todos os vendedores")
    void getDashboardManagerFullView() {
        MonthlyDashboardPublication pub = new MonthlyDashboardPublication();
        pub.setMonth("2026-04");
        pub.setGeneratedAt(Instant.now());
        pub.setGeneratedBy("gerente@fitoherb.com.br");
        pub.setConfigJson("{}");
        pub.setTeamSummaryJson("{\"team\":true}");
        pub.setSellers(List.of());

        when(publicationRepository.findByMonth("2026-04")).thenReturn(Optional.of(pub));
        when(authorizationService.isAdminOrManager()).thenReturn(true);

        User manager = buildUser(UserRole.GERENTE, null);
        Object result = monthlyDashboardService.getDashboardByMonth("2026-04", manager);

        assertInstanceOf(MonthlyDashboardManagerViewRes.class, result);
        MonthlyDashboardManagerViewRes view = (MonthlyDashboardManagerViewRes) result;
        assertEquals("{\"team\":true}", view.getTeamSummaryJson());
    }
}
