package com.fitoherb.fitoherb_backend_v2.utils.validations;

import com.fitoherb.fitoherb_backend_v2.enums.UserRole;

/**
 * Contrato dos DTOs que recebem cargo e codigo do vendedor juntos (P-508).
 */
public interface CargoComCodVendedor {

    UserRole getRole();

    String getCodVendedor();
}
