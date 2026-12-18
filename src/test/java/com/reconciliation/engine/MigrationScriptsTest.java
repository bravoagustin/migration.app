package com.reconciliation.engine;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

class MigrationScriptsTest {

    @Test
    void flywayMigrationsExistAndUseNumericForMoney() throws IOException {
        ClassPathResource v1 = new ClassPathResource("db/migration/V1__init_schema.sql");
        ClassPathResource v2 = new ClassPathResource("db/migration/V2__seed_internal_invoices.sql");

        assertThat(v1.exists()).isTrue();
        assertThat(v2.exists()).isTrue();

        String v1Sql = v1.getContentAsString(StandardCharsets.UTF_8).toUpperCase();
        assertThat(v1Sql)
                .contains("NUMERIC(19,2)")
                .doesNotContain("DOUBLE PRECISION")
                .doesNotContain("REAL")
                .doesNotContain("FLOAT");
    }
}
