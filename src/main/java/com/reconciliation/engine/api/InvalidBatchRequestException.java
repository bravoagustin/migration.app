package com.reconciliation.engine.api;

public class InvalidBatchRequestException extends RuntimeException {

    public InvalidBatchRequestException(String message) {
        super(message);
    }
}
