package com.reconciliation.engine.batch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.instancio.Select.field;

import com.reconciliation.engine.domain.InvoiceDomainValidator;
import com.reconciliation.engine.domain.InvoiceValidationException;
import java.math.BigDecimal;
import org.instancio.Instancio;
import org.instancio.Model;
import org.junit.jupiter.api.Test;

class InvoiceValidationProcessorTest {

    private final InvoiceValidationProcessor processor =
            new InvoiceValidationProcessor(new InvoiceDomainValidator());

    private Model<CsvInvoiceItem> validItemModel() {
        return Instancio.of(CsvInvoiceItem.class)
                .set(field(CsvInvoiceItem::cuitEmisor), "30-50001091-2")
                .set(field(CsvInvoiceItem::tipoComprobante), "fa")
                .generate(field(CsvInvoiceItem::puntoVenta), gen -> gen.ints().range(1, 999))
                .generate(field(CsvInvoiceItem::numeroComprobante), gen -> gen.longs().range(1L, 99999999L))
                .set(field(CsvInvoiceItem::moneda), "ars")
                .generate(field(CsvInvoiceItem::montoTotal),
                        gen -> gen.math().bigDecimal().range(new BigDecimal("1.00"), new BigDecimal("500000.00")))
                .toModel();
    }

    @Test
    void normalizesAndAcceptsValidInvoiceItem() {
        CsvInvoiceItem item = Instancio.create(validItemModel());

        IngestedInvoiceRow result = processor.process(item);

        assertThat(result.cuitEmisor()).isEqualTo("30500010912");
        assertThat(result.tipoComprobante()).isEqualTo("FA");
        assertThat(result.moneda()).isEqualTo("ARS");
        assertThat(result.montoTotal()).isPositive();
    }

    @Test
    void rejectsInvalidCuit() {
        CsvInvoiceItem item = Instancio.of(validItemModel())
                .set(field(CsvInvoiceItem::cuitEmisor), "30-50001091-9")
                .create();

        assertThatThrownBy(() -> processor.process(item))
                .isInstanceOf(InvoiceValidationException.class)
                .extracting("errorCode")
                .isEqualTo("INVALID_CUIT");
    }

    @Test
    void rejectsNegativeAmount() {
        CsvInvoiceItem item = Instancio.of(validItemModel())
                .set(field(CsvInvoiceItem::montoTotal), new BigDecimal("-100.00"))
                .create();

        assertThatThrownBy(() -> processor.process(item))
                .isInstanceOf(InvoiceValidationException.class)
                .extracting("errorCode")
                .isEqualTo("INVALID_AMOUNT");
    }

    @Test
    void rejectsUnsupportedCurrencyAndComprobanteType() {
        CsvInvoiceItem badCurrency = Instancio.of(validItemModel())
                .set(field(CsvInvoiceItem::moneda), "EUR")
                .create();
        assertThatThrownBy(() -> processor.process(badCurrency))
                .isInstanceOf(InvoiceValidationException.class)
                .extracting("errorCode")
                .isEqualTo("INVALID_CURRENCY");

        CsvInvoiceItem badType = Instancio.of(validItemModel())
                .set(field(CsvInvoiceItem::tipoComprobante), "XX")
                .create();
        assertThatThrownBy(() -> processor.process(badType))
                .isInstanceOf(InvoiceValidationException.class)
                .extracting("errorCode")
                .isEqualTo("INVALID_COMPROBANTE_TYPE");
    }
}
