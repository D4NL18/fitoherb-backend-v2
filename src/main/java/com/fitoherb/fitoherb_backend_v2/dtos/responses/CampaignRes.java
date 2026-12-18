package com.fitoherb.fitoherb_backend_v2.dtos.responses;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Data
@Schema(description = "Response object representing a supplier campaign")
public class CampaignRes {

    private String id;
    private String title;
    private String description;
    private LocalDate startDate;
    private LocalDate endDate;
    private boolean active;
    private String imagePath;
    private String imageUrl;
    private BigDecimal targetRevenue;
    private Integer targetPositivation;
    private Integer targetUnits;
    private List<String> suppliers;
    private String createdAt;
    private String updatedAt;
}
