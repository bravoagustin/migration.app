package com.reconciliation.engine.api;

import java.time.LocalDate;
import java.util.UUID;
import lombok.Getter;

@Getter
public class OverlappingPeriodException extends RuntimeException {

    private final UUID conflictingBatchId;
    private final LocalDate existingPeriodFrom;
    private final LocalDate existingPeriodTo;

    public OverlappingPeriodException(
            UUID conflictingBatchId,
            LocalDate existingPeriodFrom,
            LocalDate existingPeriodTo
    ) {
        super(String.format(
                "Period overlaps with in-progress batch %s (%s to %s)",
                conflictingBatchId, existingPeriodFrom, existingPeriodTo
        ));
        this.conflictingBatchId = conflictingBatchId;
        this.existingPeriodFrom = existingPeriodFrom;
        this.existingPeriodTo = existingPeriodTo;
    }
}
