package com.fitoherb.fitoherb_backend_v2.dtos.responses;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MonthlyDashboardManagerViewRes {
    private String month;
    private Instant generatedAt;
    private String generatedBy;
    private String configJson;
    private String teamSummaryJson;
    private List<SellerMonthlyDashboardRes> sellers;
}
