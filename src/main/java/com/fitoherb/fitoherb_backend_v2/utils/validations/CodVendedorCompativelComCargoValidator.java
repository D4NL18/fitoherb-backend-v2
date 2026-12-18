package com.fitoherb.fitoherb_backend_v2.utils.validations;

import com.fitoherb.fitoherb_backend_v2.enums.UserRole;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

import java.util.Locale;

public class CodVendedorCompativelComCargoValidator
        implements ConstraintValidator<CodVendedorCompativelComCargo, CargoComCodVendedor> {

    private static final String CAMPO = "codVendedor";

    @Override
    public boolean isValid(CargoComCodVendedor value, ConstraintValidatorContext context) {
        if (value == null || value.getRole() == null) {
            return true; // o @NotNull de role reporta a ausencia do cargo
        }

        boolean temCodigo = value.getCodVendedor() != null;
        boolean ehVendedor = value.getRole() == UserRole.VENDEDOR;

        if (ehVendedor == temCodigo) {
            return true;
        }

        String mensagem = ehVendedor
                ? ValidationConstants.MSG_COD_VENDEDOR_REQUIRED
                : ValidationConstants.MSG_COD_VENDEDOR_NOT_ALLOWED;
        context.disableDefaultConstraintViolation();
        context.buildConstraintViolationWithTemplate(mensagem)
                .addPropertyNode(CAMPO)
                .addConstraintViolation();
        return false;
    }

    /**
     * Campo escondido no formulario chega como "" — tratado como ausente.
     * S-05: strip (so espacos Unicode; caracteres de controle ficam e falham na regex) + maiusculas,
     * para que "v100" e "V100" sejam o mesmo vendedor.
     */
    public static String normalizar(String codVendedor) {
        if (codVendedor == null || codVendedor.isBlank()) {
            return null;
        }
        return codVendedor.strip().toUpperCase(Locale.ROOT);
    }
}
