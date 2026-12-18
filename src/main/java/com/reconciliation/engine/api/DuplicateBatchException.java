package com.reconciliation.engine.api;

import java.util.UUID;
import lombok.Getter;

@Getter
public class DuplicateBatchException extends RuntimeException {

    private final UUID existingBatchId;

    public DuplicateBatchException(UUID existingBatchId) {
        super("A batch with the same file SHA-256 hash already exists: " + existingBatchId);
        this.existingBatchId = existingBatchId;
    }
}
