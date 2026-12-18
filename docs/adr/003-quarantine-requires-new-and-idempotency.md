# ADR 003: Cuarentena con `Propagation.REQUIRES_NEW` e Idempotencia

## Contexto
Durante el procesamiento por chunks en Spring Batch, una falla de validación o un duplicado intra-archivo dispara el rollback de la transacción del chunk actual. Además, las APIs deben evitar reprocesar archivos idénticos o correr lotes simultáneos sobre períodos solapados.

## Decisión
1. `QuarantineService.saveQuarantineRecord(...)` se ejecuta con `@Transactional(propagation = Propagation.REQUIRES_NEW)`.
2. `batch_runs` posee un índice único parcial (`uq_batch_runs_active_file_hash`) sobre `file_hash_sha256` para estados activos/completados y `BatchIngestionService` valida solapamiento de `[periodFrom, periodTo]` en lotes `QUEUED`/`RUNNING`.

## Justificación y Consecuencias
- **Supervivencia al rollback:** Aunque el chunk de `ingestInvoicesStep` haga rollback por un `DataIntegrityViolationException`, la inserción en `quarantine_records` desde `QuarantineSkipListener` se confirma en una transacción independiente y nunca se pierde.
- **Idempotencia fuerte:** El índice único parcial en PostgreSQL respalda la validación de aplicación ante concurrencia, permitiendo reintentar solo si el lote previo terminó en `FAILED`.
- **Trade-off:** `REQUIRES_NEW` abre una segunda conexión JDBC brevemente cuando ocurre un skip; por eso `InvoiceIngestionSkipPolicy` restringe los skips exclusivamente a errores de formato/negocio/duplicado y deja fallar inmediatamente cualquier caída de infraestructura.
