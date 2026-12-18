package com.reconciliation.engine.api;

import com.reconciliation.engine.domain.QuarantineRecord;
import java.time.Instant;
import java.util.UUID;

public record QuarantineRecordResponse(
        Long id,
        UUID batchId,
        Long lineNumber,
        String rawRecord,
        String parsedPayload,
        String errorCode,
        String errorMessage,
        String status,
        Instant createdAt,
        Instant updatedAt
) {
    public static QuarantineRecordResponse from(QuarantineRecord entity) {
        return new QuarantineRecordResponse(
                entity.getId(),
                entity.getBatchId(),
                entity.getLineNumber(),
                entity.getRawRecord(),
                entity.getParsedPayload(),
                entity.getErrorCode(),
                entity.getErrorMessage(),
                entity.getStatus().name(),
                entity.getCreatedAt(),
                entity.getUpdatedAt()
        );
    }
}
