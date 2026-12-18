package com.reconciliation.engine.domain;

import lombok.Getter;

@Getter
public class InvoiceValidationException extends RuntimeException {

    private final String errorCode;

    public InvoiceValidationException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }
}
