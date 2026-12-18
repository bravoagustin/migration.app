package com.reconciliation.engine.domain;

public enum ReconciliationStatus {
    MATCHED,
    AMOUNT_MISMATCH,
    CURRENCY_MISMATCH,
    MISSING_IN_INTERNAL,
    MISSING_IN_EXTERNAL
}
