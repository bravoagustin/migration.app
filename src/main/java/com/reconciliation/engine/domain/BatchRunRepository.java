package com.reconciliation.engine.domain;

import java.time.LocalDate;
import java.util.Collection;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BatchRunRepository extends JpaRepository<BatchRun, UUID> {

    Optional<BatchRun> findFirstByFileHashSha256AndStatusIn(
            String fileHashSha256,
            Collection<BatchStatus> statuses
    );

    Optional<BatchRun> findFirstByStatusInAndPeriodFromLessThanEqualAndPeriodToGreaterThanEqual(
            Collection<BatchStatus> statuses,
            LocalDate periodTo,
            LocalDate periodFrom
    );
}
