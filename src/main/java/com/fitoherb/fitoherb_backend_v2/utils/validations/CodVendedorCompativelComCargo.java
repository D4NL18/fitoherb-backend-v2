package com.fitoherb.fitoherb_backend_v2.utils.validations;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * P-508: o codigo do vendedor (ERP) e obrigatorio quando o cargo e VENDEDOR e proibido nos demais.
 * A violacao e reportada no campo {@code codVendedor}, para o envelope de validacao listar o campo certo.
 */
@Documented
@Constraint(validatedBy = CodVendedorCompativelComCargoValidator.class)
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
public @interface CodVendedorCompativelComCargo {

    String message() default ValidationConstants.MSG_COD_VENDEDOR_REQUIRED;

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
