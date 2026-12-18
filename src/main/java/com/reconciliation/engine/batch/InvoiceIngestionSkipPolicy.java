package com.reconciliation.engine.batch;

import com.reconciliation.engine.domain.InvoiceValidationException;
import java.sql.SQLException;
import org.springframework.batch.core.step.skip.SkipLimitExceededException;
import org.springframework.batch.core.step.skip.SkipPolicy;
import org.springframework.batch.item.file.FlatFileParseException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

@Component
public class InvoiceIngestionSkipPolicy implements SkipPolicy {

    private static final String POSTGRES_UNIQUE_VIOLATION_SQL_STATE = "23505";

    @Override
    public boolean shouldSkip(Throwable t, long skipCount) throws SkipLimitExceededException {
        if (t instanceof FlatFileParseException || t instanceof InvoiceValidationException) {
            return true;
        }
        if (t instanceof DataIntegrityViolationException) {
            return isUniqueConstraintViolation(t);
        }
        return false;
    }

    private boolean isUniqueConstraintViolation(Throwable throwable) {
        Throwable current = throwable;
        while (current != null) {
            if (current instanceof SQLException sqlEx
                    && POSTGRES_UNIQUE_VIOLATION_SQL_STATE.equals(sqlEx.getSQLState())) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }
}
