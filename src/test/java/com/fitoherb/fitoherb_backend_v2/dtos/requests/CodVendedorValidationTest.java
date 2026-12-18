package com.fitoherb.fitoherb_backend_v2.dtos.requests;

import com.fitoherb.fitoherb_backend_v2.enums.UserRole;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Set;
import java.util.stream.Collectors;

import static com.fitoherb.fitoherb_backend_v2.utils.validations.ValidationConstants.MSG_COD_VENDEDOR_INVALID;
import static com.fitoherb.fitoherb_backend_v2.utils.validations.ValidationConstants.MSG_COD_VENDEDOR_NOT_ALLOWED;
import static com.fitoherb.fitoherb_backend_v2.utils.validations.ValidationConstants.MSG_COD_VENDEDOR_REQUIRED;
import static org.junit.jupiter.api.Assertions.*;

/**
 * P-508: cod_vendedor obrigatorio para VENDEDOR, proibido para os demais cargos, formato alfanumerico 1-20.
 */
class CodVendedorValidationTest {

    private static ValidatorFactory factory;
    private static Validator validator;

    @BeforeAll
    static void init() {
        factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    @AfterAll
    static void close() {
        factory.close();
    }

    private static RegisterReq register(UserRole role, String codVendedor) {
        RegisterReq req = new RegisterReq();
        req.setEmail("vendedor@fitoherb.com.br");
        req.setName("Vendedor Teste");
        req.setRole(role);
        req.setCodVendedor(codVendedor);
        return req;
    }

    private static UserReq update(UserRole role, String codVendedor) {
        UserReq req = new UserReq();
        req.setName("Vendedor Teste");
        req.setRole(role);
        req.setCodVendedor(codVendedor);
        return req;
    }

    private static Set<String> codVendedorMessages(Set<? extends ConstraintViolation<?>> violations) {
        return violations.stream()
                .filter(v -> "codVendedor".equals(v.getPropertyPath().toString()))
                .map(ConstraintViolation::getMessage)
                .collect(Collectors.toSet());
    }

    @Nested
    @DisplayName("RegisterReq")
    class RegisterTests {

        @Test
        @DisplayName("P-508: VENDEDOR sem codigo do vendedor e rejeitado no campo codVendedor")
        void sellerWithoutCodeIsRejected() {
            var violations = validator.validate(register(UserRole.VENDEDOR, null));
            assertEquals(Set.of(MSG_COD_VENDEDOR_REQUIRED), codVendedorMessages(violations));
        }

        @Test
        @DisplayName("P-508: VENDEDOR com codigo valido passa")
        void sellerWithCodeIsAccepted() {
            assertTrue(validator.validate(register(UserRole.VENDEDOR, "V0123")).isEmpty());
        }

        @Test
        @DisplayName("P-508: USUARIO com codigo do vendedor e rejeitado")
        void userWithCodeIsRejected() {
            var violations = validator.validate(register(UserRole.USUARIO, "V0123"));
            assertEquals(Set.of(MSG_COD_VENDEDOR_NOT_ALLOWED), codVendedorMessages(violations));
        }

        @Test
        @DisplayName("P-508: ADMIN com codigo do vendedor e rejeitado")
        void adminWithCodeIsRejected() {
            var violations = validator.validate(register(UserRole.ADMIN, "123"));
            assertEquals(Set.of(MSG_COD_VENDEDOR_NOT_ALLOWED), codVendedorMessages(violations));
        }

        @Test
        @DisplayName("P-508: GERENTE com codigo do vendedor e rejeitado")
        void gerenteWithCodeIsRejected() {
            var violations = validator.validate(register(UserRole.GERENTE, "V0123"));
            assertEquals(Set.of(MSG_COD_VENDEDOR_NOT_ALLOWED), codVendedorMessages(violations));
        }

        @Test
        @DisplayName("P-508: ADMIN, USUARIO e GERENTE sem codigo passam")
        void nonSellerWithoutCodeIsAccepted() {
            assertTrue(validator.validate(register(UserRole.ADMIN, null)).isEmpty());
            assertTrue(validator.validate(register(UserRole.USUARIO, null)).isEmpty());
            assertTrue(validator.validate(register(UserRole.GERENTE, null)).isEmpty());
        }

        @Test
        @DisplayName("P-508: codigo em branco vira ausente (campo escondido no formulario envia \"\")")
        void blankCodeIsTreatedAsAbsent() {
            RegisterReq req = register(UserRole.USUARIO, "   ");
            assertNull(req.getCodVendedor());
            assertTrue(validator.validate(req).isEmpty());
        }

        @Test
        @DisplayName("S-05: codigo normalizado com strip + maiusculas (v100 e V100 sao o mesmo vendedor)")
        void codeIsUppercased() {
            assertEquals("V100", register(UserRole.VENDEDOR, "v100").getCodVendedor());
            assertEquals("AB1", register(UserRole.VENDEDOR, "  ab1 ").getCodVendedor());
            assertEquals("V1", update(UserRole.VENDEDOR, "v1").getCodVendedor());
        }

        @Test
        @DisplayName("S-05: caractere de controle nao e removido pela normalizacao e continua invalido")
        void controlCharStaysInvalid() {
            var violations = validator.validate(register(UserRole.VENDEDOR, "V\u0000"));
            assertTrue(codVendedorMessages(violations).contains(MSG_COD_VENDEDOR_INVALID));
        }

        @ParameterizedTest
        @ValueSource(strings = {"AB-12", "12 34", "123456789012345678901", "<script>", "1;DROP", "ção1"})
        @DisplayName("P-508: formatos fora de [A-Za-z0-9]{1,20} sao rejeitados")
        void invalidFormatIsRejected(String code) {
            var violations = validator.validate(register(UserRole.VENDEDOR, code));
            assertTrue(codVendedorMessages(violations).contains(MSG_COD_VENDEDOR_INVALID),
                    "esperava mensagem de formato para " + code);
        }

        @ParameterizedTest
        @ValueSource(strings = {"1", "V1", "ABCdef0123", "12345678901234567890"})
        @DisplayName("P-508: formatos alfanumericos de 1 a 20 caracteres sao aceitos")
        void validFormatIsAccepted(String code) {
            assertTrue(validator.validate(register(UserRole.VENDEDOR, code)).isEmpty());
        }
    }

    @Nested
    @DisplayName("UserReq")
    class UpdateTests {

        @Test
        @DisplayName("P-508: mudar para VENDEDOR exige codigo")
        void changingToSellerRequiresCode() {
            var violations = validator.validate(update(UserRole.VENDEDOR, null));
            assertEquals(Set.of(MSG_COD_VENDEDOR_REQUIRED), codVendedorMessages(violations));
        }

        @Test
        @DisplayName("P-508: USUARIO com codigo e rejeitado na edicao")
        void userWithCodeIsRejected() {
            var violations = validator.validate(update(UserRole.USUARIO, "V1"));
            assertEquals(Set.of(MSG_COD_VENDEDOR_NOT_ALLOWED), codVendedorMessages(violations));
        }

        @Test
        @DisplayName("P-508: GERENTE com codigo e rejeitado na edicao e sem codigo passa")
        void gerenteValidationOnUpdate() {
            var violations = validator.validate(update(UserRole.GERENTE, "V1"));
            assertEquals(Set.of(MSG_COD_VENDEDOR_NOT_ALLOWED), codVendedorMessages(violations));
            assertTrue(validator.validate(update(UserRole.GERENTE, null)).isEmpty());
        }

        @Test
        @DisplayName("P-508: VENDEDOR com codigo valido passa na edicao")
        void sellerWithCodeIsAccepted() {
            assertTrue(validator.validate(update(UserRole.VENDEDOR, "V1")).isEmpty());
        }

        @Test
        @DisplayName("Cargo nulo continua reportado so pelo @NotNull do campo role")
        void nullRoleOnlyReportsRole() {
            var violations = validator.validate(update(null, null));
            assertTrue(codVendedorMessages(violations).isEmpty());
            assertTrue(violations.stream().anyMatch(v -> "role".equals(v.getPropertyPath().toString())));
        }
    }
}
