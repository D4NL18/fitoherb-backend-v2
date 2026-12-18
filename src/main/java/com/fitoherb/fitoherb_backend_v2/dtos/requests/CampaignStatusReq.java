package com.fitoherb.fitoherb_backend_v2.dtos.requests;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import static com.fitoherb.fitoherb_backend_v2.utils.validations.ValidationConstants.MSG_REQUIRED_FIELD;

@Data
@Schema(description = "Request object for toggling campaign active status")
public class CampaignStatusReq {

    @Schema(description = "New active status", example = "false")
    @NotNull(message = MSG_REQUIRED_FIELD)
    private Boolean active;
}
