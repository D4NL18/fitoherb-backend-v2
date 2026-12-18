package com.fitoherb.fitoherb_backend_v2.dtos.responses;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MonthlyDashboardLastConfigRes {
    private String month;
    private String configJson;
}
