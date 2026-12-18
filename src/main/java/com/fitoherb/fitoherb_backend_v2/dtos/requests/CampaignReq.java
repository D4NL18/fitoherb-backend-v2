package com.fitoherb.fitoherb_backend_v2.dtos.requests;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static com.fitoherb.fitoherb_backend_v2.utils.validations.ValidationConstants.MSG_REQUIRED_FIELD;

@Data
@Schema(description = "Request object for creating or updating a supplier campaign")
public class CampaignReq {

    @Schema(description = "Title of the campaign", example = "Campanha Black Skull Verão")
    @NotBlank(message = MSG_REQUIRED_FIELD)
    @Size(max = 150, message = "O título deve ter no máximo 150 caracteres")
    private String title;

    @Schema(description = "Detailed description of the campaign", example = "Foco em linha Whey e Creatina")
    private String description;

    @Schema(description = "Campaign start date", example = "2026-01-01")
    @NotNull(message = MSG_REQUIRED_FIELD)
    private LocalDate startDate;

    @Schema(description = "Campaign end date", example = "2026-01-31")
    @NotNull(message = MSG_REQUIRED_FIELD)
    private LocalDate endDate;

    @Schema(description = "Indicates whether the campaign is active", example = "true")
    private boolean active = true;

    @Schema(description = "Optional revenue target", example = "50000.00")
    @PositiveOrZero(message = "A meta de faturamento deve ser maior ou igual a zero")
    private BigDecimal targetRevenue;

    @Schema(description = "Optional positivation target (distinct clients)", example = "25")
    @PositiveOrZero(message = "A meta de positivação deve ser maior ou igual a zero")
    private Integer targetPositivation;

    @Schema(description = "Optional units target", example = "300")
    @PositiveOrZero(message = "A meta de unidades deve ser maior ou igual a zero")
    private Integer targetUnits;

    @Schema(description = "Exact supplier names linked to this campaign")
    @NotEmpty(message = "Informe ao menos um fornecedor para a campanha")
    private List<@NotBlank(message = MSG_REQUIRED_FIELD) String> suppliers;
}
