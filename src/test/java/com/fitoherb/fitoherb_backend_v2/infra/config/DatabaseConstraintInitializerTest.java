package com.fitoherb.fitoherb_backend_v2.infra.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DatabaseConstraintInitializerTest {

    @Mock
    private JdbcTemplate jdbcTemplate;

    @InjectMocks
    private DatabaseConstraintInitializer initializer;

    @Test
    @DisplayName("Deve executar os comandos SQL para atualizar constraint users_role_check com sucesso")
    void shouldExecuteConstraintUpdateSuccessfully() {
        assertDoesNotThrow(() -> initializer.run(new DefaultApplicationArguments()));

        verify(jdbcTemplate).execute("ALTER TABLE users DROP CONSTRAINT IF EXISTS users_role_check");
        verify(jdbcTemplate).execute("ALTER TABLE users ADD CONSTRAINT users_role_check CHECK (role >= 0 AND role <= 2)");
    }

    @Test
    @DisplayName("Não deve lançar exceção se comando SQL falhar")
    void shouldHandleExceptionGracefully() {
        doThrow(new RuntimeException("DB offline")).when(jdbcTemplate).execute(anyString());

        assertDoesNotThrow(() -> initializer.run(new DefaultApplicationArguments()));
    }

    @Test
    @DisplayName("P-508: aplica DDL de cod_vendedor (coluna nullable + indice unico parcial + check NOT VALID)")
    void shouldApplyCodVendedorSchema() {
        initializer.run(new DefaultApplicationArguments());

        for (String statement : DatabaseConstraintInitializer.HUB_SCHEMA_STATEMENTS) {
            verify(jdbcTemplate).execute(statement);
        }
        org.junit.jupiter.api.Assertions.assertTrue(DatabaseConstraintInitializer.HUB_SCHEMA_STATEMENTS.stream()
                .anyMatch(sql -> sql.contains("ADD COLUMN IF NOT EXISTS cod_vendedor VARCHAR(20)")));
        org.junit.jupiter.api.Assertions.assertTrue(DatabaseConstraintInitializer.HUB_SCHEMA_STATEMENTS.stream()
                .anyMatch(sql -> sql.contains("CREATE UNIQUE INDEX IF NOT EXISTS uk_users_cod_vendedor") && sql.contains("WHERE cod_vendedor IS NOT NULL")));
        org.junit.jupiter.api.Assertions.assertTrue(DatabaseConstraintInitializer.HUB_SCHEMA_STATEMENTS.stream()
                .anyMatch(sql -> sql.contains("uk_users_cod_vendedor_upper") && sql.contains("(UPPER(cod_vendedor))")),
                "S-05: unicidade sem diferenciar maiusculas");
    }

    @Test
    @DisplayName("Trava anti-perda: nenhum comando do schema do hub pode apagar ou reescrever dados")
    void hubSchemaStatementsAreAdditiveOnly() {
        for (String statement : DatabaseConstraintInitializer.HUB_SCHEMA_STATEMENTS) {
            assertDoesNotThrow(() -> DatabaseConstraintInitializer.assertAdditive(statement));
        }
    }

    @Test
    @DisplayName("Trava anti-perda: comandos destrutivos sao barrados antes de chegar ao banco")
    void destructiveStatementsAreRejected() {
        for (String destructive : java.util.List.of(
                "ALTER TABLE users DROP COLUMN cod_vendedor",
                "DROP TABLE refresh_tokens",
                "TRUNCATE users",
                "DELETE FROM users",
                "UPDATE users SET cod_vendedor = NULL",
                "ALTER TABLE users ALTER COLUMN cod_vendedor TYPE VARCHAR(5)")) {
            org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class,
                    () -> DatabaseConstraintInitializer.assertAdditive(destructive), destructive);
        }
    }
}
