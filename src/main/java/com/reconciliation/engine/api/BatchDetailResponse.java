package com.reconciliation.engine.api;

import com.reconciliation.engine.domain.BatchRun;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record BatchDetailResponse(
        UUID batchId,
        Long jobExecutionId,
        String filename,
        LocalDate periodFrom,
        LocalDate periodTo,
        String status,
        int totalRecords,
        int validRecords,
        int quarantineRecords,
        int matchedRecords,
        int discrepancyRecords,
        String errorMessage,
        Instant startedAt,
        Instant finishedAt,
        Instant createdAt
) {
    public static BatchDetailResponse from(BatchRun run) {
        return new BatchDetailResponse(
                run.getId(),
                run.getJobExecutionId(),
                run.getFilename(),
                run.getPeriodFrom(),
                run.getPeriodTo(),
                run.getStatus().name(),
                run.getTotalRecords(),
                run.getValidRecords(),
                run.getQuarantineRecords(),
                run.getMatchedRecords(),
                run.getDiscrepancyRecords(),
                run.getErrorMessage(),
                run.getStartedAt(),
                run.getFinishedAt(),
                run.getCreatedAt()
        );
    }
}
