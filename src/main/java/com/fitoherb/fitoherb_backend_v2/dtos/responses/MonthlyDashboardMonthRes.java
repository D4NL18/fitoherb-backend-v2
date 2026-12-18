package com.fitoherb.fitoherb_backend_v2.dtos.responses;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MonthlyDashboardMonthRes {
    private String month;
    private Instant generatedAt;
    private String generatedBy;
}
