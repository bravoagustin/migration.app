package com.reconciliation.engine.batch;

import com.reconciliation.engine.domain.InvoiceValidationException;
import java.util.UUID;
import org.springframework.batch.core.SkipListener;
import org.springframework.batch.core.configuration.annotation.StepScope;
import org.springframework.batch.item.file.FlatFileParseException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

@Component
@StepScope
public class QuarantineSkipListener implements SkipListener<CsvInvoiceItem, IngestedInvoiceRow> {

    private final QuarantineService quarantineService;
    private final UUID batchId;

    public QuarantineSkipListener(
            QuarantineService quarantineService,
            @Value("#{jobParameters['batchId']}") String batchIdStr
    ) {
        this.quarantineService = quarantineService;
        this.batchId = UUID.fromString(batchIdStr);
    }

    @Override
    public void onSkipInRead(Throwable t) {
        if (t instanceof FlatFileParseException parseEx) {
            quarantineService.saveQuarantineRecord(
                    batchId,
                    (long) parseEx.getLineNumber(),
                    parseEx.getInput(),
                    "PARSE_ERROR",
                    parseEx.getMessage()
            );
        } else {
            quarantineService.saveQuarantineRecord(
                    batchId,
                    null,
                    "",
                    "READ_ERROR",
                    t.getMessage()
            );
        }
    }

    @Override
    public void onSkipInProcess(CsvInvoiceItem item, Throwable t) {
        String errorCode = t instanceof InvoiceValidationException valEx
                ? valEx.getErrorCode()
                : "VALIDATION_ERROR";
        quarantineService.saveQuarantineRecord(
                batchId,
                item.lineNumber(),
                item.rawLine(),
                errorCode,
                t.getMessage()
        );
    }

    @Override
    public void onSkipInWrite(IngestedInvoiceRow item, Throwable t) {
        String errorCode = t instanceof DataIntegrityViolationException
                ? "DUPLICATE_INVOICE_IN_BATCH"
                : "WRITE_ERROR";
        String message = t instanceof DataIntegrityViolationException
                ? "Duplicate invoice in batch: " + item.cuitEmisor() + "-" + item.tipoComprobante()
                        + "-" + item.puntoVenta() + "-" + item.numeroComprobante()
                : t.getMessage();
        quarantineService.saveQuarantineRecord(
                batchId,
                item.lineNumber(),
                item.rawPayload(),
                errorCode,
                message
        );
    }
}
