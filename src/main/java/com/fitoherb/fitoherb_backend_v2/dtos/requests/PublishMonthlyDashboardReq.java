package com.fitoherb.fitoherb_backend_v2.dtos.requests;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

import java.util.List;

import static com.fitoherb.fitoherb_backend_v2.utils.validations.ValidationConstants.MSG_REQUIRED_FIELD;

@Data
@Schema(description = "Request object for publishing a monthly dashboard snapshot")
public class PublishMonthlyDashboardReq {

    @Schema(description = "Reference month in YYYY-MM format", example = "2026-04")
    @NotBlank(message = MSG_REQUIRED_FIELD)
    @Pattern(regexp = "\\d{4}-\\d{2}", message = "O mês deve estar no formato YYYY-MM")
    private String month;

    @Schema(description = "Serialized JSON configuration used to generate the dashboard")
    @NotBlank(message = MSG_REQUIRED_FIELD)
    private String configJson;

    @Schema(description = "Serialized JSON summary for the whole team")
    @NotBlank(message = MSG_REQUIRED_FIELD)
    private String teamSummaryJson;

    @Schema(description = "Individual seller snapshots")
    @NotNull(message = MSG_REQUIRED_FIELD)
    @Valid
    private List<SellerMonthlyDashboardReq> sellers;
}
