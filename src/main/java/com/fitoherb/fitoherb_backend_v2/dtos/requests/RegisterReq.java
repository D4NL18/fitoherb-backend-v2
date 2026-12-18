package com.fitoherb.fitoherb_backend_v2.dtos.requests;

import com.fitoherb.fitoherb_backend_v2.enums.UserRole;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;
import lombok.Getter;
import lombok.Setter;
import com.fitoherb.fitoherb_backend_v2.utils.validations.CargoComCodVendedor;
import com.fitoherb.fitoherb_backend_v2.utils.validations.CodVendedorCompativelComCargo;
import com.fitoherb.fitoherb_backend_v2.utils.validations.CodVendedorCompativelComCargoValidator;

import static com.fitoherb.fitoherb_backend_v2.utils.validations.ValidationConstants.*;

@Getter
@Setter
@Schema(description = "Request object for new user registration")
@CodVendedorCompativelComCargo
public class RegisterReq implements CargoComCodVendedor {

    @Schema(description = "Unique email address for the account", example = "daniel.marinho@example.com")
    @Email(message = MSG_EMAIL_INVALID)
    @Size(min = MIN_STRING_LENGTH, max = MAX_STRING_LENGTH, message = MSG_STRING_SIZE)
    @NotBlank(message = MSG_REQUIRED_FIELD)
    private String email;

    @Schema(description = "Full name of the user", example = "Daniel Marinho")
    @Size(min = MIN_STRING_LENGTH, max = MAX_STRING_LENGTH, message = MSG_STRING_SIZE)
    @NotBlank(message = MSG_REQUIRED_FIELD)
    private String name;

    @Schema(description = "User access level within the system", example = "USUARIO")
    @NotNull(message = MSG_REQUIRED_FIELD)
    private UserRole role;

    @Schema(description = "Código do vendedor no ERP. Obrigatório para VENDEDOR e proibido para os demais cargos",
            example = "V0123", nullable = true)
    @Size(max = MAX_COD_VENDEDOR_LENGTH, message = MSG_COD_VENDEDOR_INVALID)
    @Pattern(regexp = COD_VENDEDOR_REGEX, message = MSG_COD_VENDEDOR_INVALID)
    private String codVendedor;

    public void setCodVendedor(String codVendedor) {
        this.codVendedor = CodVendedorCompativelComCargoValidator.normalizar(codVendedor);
    }
}
