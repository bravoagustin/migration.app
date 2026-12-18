package com.reconciliation.engine.domain;

public enum BatchStatus {
    QUEUED,
    RUNNING,
    COMPLETED,
    COMPLETED_WITH_ERRORS,
    FAILED
}
