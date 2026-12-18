package com.fitoherb.fitoherb_backend_v2.controllers;

import com.fitoherb.fitoherb_backend_v2.dtos.requests.PublishMonthlyDashboardReq;
import com.fitoherb.fitoherb_backend_v2.dtos.responses.MonthlyDashboardLastConfigRes;
import com.fitoherb.fitoherb_backend_v2.dtos.responses.MonthlyDashboardMonthRes;
import com.fitoherb.fitoherb_backend_v2.entities.User;
import com.fitoherb.fitoherb_backend_v2.services.MonthlyDashboardService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/monthly-dashboards")
@Tag(name = "Monthly Dashboards", description = "Publication and role-scoped access to monthly sales dashboards.")
public class MonthlyDashboardController {

    private final MonthlyDashboardService monthlyDashboardService;

    @Operation(summary = "Publish monthly dashboard", description = "Publishes or atomically replaces the monthly dashboard snapshot for the given month.")
    @PreAuthorize("@authorizationService.isAdminOrManager()")
    @PostMapping("/publish")
    public ResponseEntity<MonthlyDashboardMonthRes> publish(
            @RequestBody @Valid PublishMonthlyDashboardReq req,
            @AuthenticationPrincipal User authenticatedUser
    ) {
        return ResponseEntity.ok(monthlyDashboardService.publish(req, authenticatedUser));
    }

    @Operation(summary = "List published months", description = "Lists all published dashboard months ordered descending.")
    @PreAuthorize("@authorizationService.isAdminOrSeller()")
    @GetMapping("/months")
    public ResponseEntity<List<MonthlyDashboardMonthRes>> listMonths() {
        return ResponseEntity.ok(monthlyDashboardService.listMonths());
    }

    @Operation(summary = "Get last configuration", description = "Returns the most recent configJson for the given year, or overall if none exists in the year.")
    @PreAuthorize("@authorizationService.isAdminOrManager()")
    @GetMapping("/last-config")
    public ResponseEntity<MonthlyDashboardLastConfigRes> getLastConfig(@RequestParam(required = false) String year) {
        return ResponseEntity.ok(monthlyDashboardService.getLastConfig(year));
    }

    @Operation(summary = "Get monthly dashboard", description = "Returns the full publication for ADMIN/GERENTE, or only the authenticated seller's snapshot for VENDEDOR.")
    @PreAuthorize("@authorizationService.isAdminOrSeller()")
    @GetMapping("/{month}")
    public ResponseEntity<Object> getDashboardByMonth(
            @PathVariable String month,
            @AuthenticationPrincipal User authenticatedUser
    ) {
        return ResponseEntity.ok(monthlyDashboardService.getDashboardByMonth(month, authenticatedUser));
    }
}
