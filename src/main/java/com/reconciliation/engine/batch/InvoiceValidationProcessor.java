package com.reconciliation.engine.batch;

import com.reconciliation.engine.domain.InvoiceDomainValidator;
import com.reconciliation.engine.domain.NormalizedInvoiceData;
import org.springframework.batch.item.ItemProcessor;
import org.springframework.stereotype.Component;

@Component
public class InvoiceValidationProcessor implements ItemProcessor<CsvInvoiceItem, IngestedInvoiceRow> {

    private final InvoiceDomainValidator validator;

    public InvoiceValidationProcessor(InvoiceDomainValidator validator) {
        this.validator = validator;
    }

    @Override
    public IngestedInvoiceRow process(CsvInvoiceItem item) {
        NormalizedInvoiceData normalized = validator.validateAndNormalize(
                item.cuitEmisor(),
                item.tipoComprobante(),
                item.puntoVenta(),
                item.numeroComprobante(),
                item.moneda(),
                item.montoTotal(),
                item.fechaEmision()
        );

        return new IngestedInvoiceRow(
                item.batchId(),
                item.lineNumber(),
                normalized.cuitEmisor(),
                normalized.tipoComprobante(),
                normalized.puntoVenta(),
                normalized.numeroComprobante(),
                normalized.moneda(),
                normalized.montoTotal(),
                normalized.fechaEmision(),
                item.rawLine()
        );
    }
}
