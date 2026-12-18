package com.fitoherb.fitoherb_backend_v2.dtos.requests;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

import static com.fitoherb.fitoherb_backend_v2.utils.validations.ValidationConstants.MSG_REQUIRED_FIELD;

@Data
public class SellerMonthlyDashboardReq {

    @NotBlank(message = MSG_REQUIRED_FIELD)
    private String sellerCode;

    @NotBlank(message = MSG_REQUIRED_FIELD)
    private String sellerName;

    private boolean hasIndividualDashboard;

    @NotBlank(message = MSG_REQUIRED_FIELD)
    private String payloadJson;
}
