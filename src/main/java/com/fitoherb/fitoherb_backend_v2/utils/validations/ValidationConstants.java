package com.fitoherb.fitoherb_backend_v2.utils.validations;

public class ValidationConstants {

    private ValidationConstants() {
        throw new IllegalStateException("Utility class");
    }

    private static final String CARACTERES_SUFIXO = " caracteres";
    private static final String E = " e ";

    // TAMANHOS (LENGTHS)
    public static final int MAX_STRING_LENGTH = 255;
    public static final int MAX_TEXT_LENGTH = 5000;
    public static final int MIN_STRING_LENGTH = 3;
    public static final int MIN_PASSWORD_LENGTH = 8;
    public static final int MAX_ARRAY_SIZE = 20;
    public static final int MAX_SKUS_PER_PRODUCT = 100;
    public static final int MAX_VARIANT_LENGTH = 120;

    // EXPRESSÕES REGULARES (REGEX)
    @SuppressWarnings("java:S2068")
    public static final String PASSWORD_VALIDATION_REGEX = "^(?=.*[A-Z])(?=.*[a-z])(?=.*\\d)(?=.*[@$!%*?&#]).*$";
    public static final String DATE_FORMAT = "dd-MM-yyyy";
    public static final String SLUG_REGEX = "^[a-z0-9-]+$";
    public static final int MAX_COD_VENDEDOR_LENGTH = 20;
    public static final String COD_VENDEDOR_REGEX = "^[A-Za-z0-9]{1,20}$";


    // MENSAGENS PADRONIZADAS (MESSAGES)

    // Obrigatório (NotNull / NotBlank)
    public static final String MSG_REQUIRED_FIELD = "Este campo não pode estar vazio ou nulo";

    // E-mail
    public static final String MSG_EMAIL_INVALID = "O e-mail deve ser válido";

    // Tamanhos (Sizes)
    public static final String MSG_STRING_SIZE = "Este campo deve ter entre " + MIN_STRING_LENGTH + E + MAX_STRING_LENGTH + CARACTERES_SUFIXO;
    public static final String MSG_TEXT_SIZE = "Este campo deve ter entre " + MIN_STRING_LENGTH + E + MAX_TEXT_LENGTH + CARACTERES_SUFIXO;
    public static final String MSG_PASSWORD_SIZE = "A senha deve ter entre " + MIN_PASSWORD_LENGTH + E + MAX_STRING_LENGTH + CARACTERES_SUFIXO;
    public static final String MSG_ARRAY_SIZE = "O tamanho máximo da lista é " + MAX_ARRAY_SIZE;

    // Datas (Past)
    public static final String MSG_DATE_PAST = "A data deve estar no passado";

    // Senha
    public static final String MSG_PASSWORD_INVALID = "A senha deve conter pelo menos uma letra maiúscula, uma letra minúscula, um número e um caractere especial";

    // SLUG
    public static final String MSG_SLUG_INVALID = "O slug deve conter apenas letras minúsculas, números e hífens";

    // ERP & SKUS
    public static final String MSG_ERP_CODE_REQUIRED = "O código do produto no ERP (Id_Pro) é obrigatório e deve ser um número inteiro positivo.";
    // CODIGO DO VENDEDOR (ERP)
    public static final String MSG_COD_VENDEDOR_INVALID = "O código do vendedor deve ter de 1 a " + MAX_COD_VENDEDOR_LENGTH + " letras ou números, sem espaços ou símbolos.";
    public static final String MSG_COD_VENDEDOR_REQUIRED = "O código do vendedor (ERP) é obrigatório para o cargo Vendedor.";
    public static final String MSG_COD_VENDEDOR_NOT_ALLOWED = "O código do vendedor só pode ser informado para o cargo Vendedor.";
    public static final String MSG_COD_VENDEDOR_IN_USE = "Este código de vendedor já está vinculado a outro usuário.";

    public static final String MSG_VARIANT_INVALID = "O nome do sabor ou apresentação não pode ser vazio ou conter apenas pontuação.";
}