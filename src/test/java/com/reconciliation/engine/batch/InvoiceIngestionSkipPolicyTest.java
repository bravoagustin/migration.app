package com.reconciliation.engine.batch;

import static org.assertj.core.api.Assertions.assertThat;

import com.reconciliation.engine.domain.InvoiceValidationException;
import java.sql.SQLException;
import org.junit.jupiter.api.Test;
import org.springframework.batch.item.file.FlatFileParseException;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DataIntegrityViolationException;

class InvoiceIngestionSkipPolicyTest {

    private final InvoiceIngestionSkipPolicy skipPolicy = new InvoiceIngestionSkipPolicy();

    @Test
    void skipsParseValidationAndUniqueConstraintViolations() {
        assertThat(skipPolicy.shouldSkip(new FlatFileParseException("bad", "raw", 2), 0)).isTrue();
        assertThat(skipPolicy.shouldSkip(new InvoiceValidationException("INVALID_CUIT", "bad cuit"), 0)).isTrue();

        SQLException uniqueSqlEx = new SQLException("duplicate key", "23505");
        DataIntegrityViolationException dupEx = new DataIntegrityViolationException("dup", uniqueSqlEx);
        assertThat(skipPolicy.shouldSkip(dupEx, 0)).isTrue();
    }

    @Test
    void doesNotSkipDatabaseConnectionOrUnexpectedErrors() {
        assertThat(skipPolicy.shouldSkip(new DataAccessResourceFailureException("DB down"), 0)).isFalse();
        assertThat(skipPolicy.shouldSkip(new IllegalStateException("unexpected"), 0)).isFalse();
    }
}
