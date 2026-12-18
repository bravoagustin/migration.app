# ADR 001: Uso de `JdbcBatchItemWriter` sobre `JpaItemWriter`

## Contexto
El Step 1 (`ingestInvoicesStep`) debe insertar lotes potencialmente grandes de comprobantes validados en `ingested_invoices` en chunks de 500 filas.

## Decisión
Se eligió `JdbcBatchItemWriter` con `BeanPropertyItemSqlParameterSourceProvider` ejecutando `INSERT` batch directo sobre JDBC, en lugar de `JpaItemWriter`.

## Justificación y Consecuencias
- **Rendimiento:** `JpaItemWriter` mantiene cada entidad en el `EntityManager` (dirty checking, caché de primer nivel, generación individual o reordenada de SQL), lo cual degrada memoria y throughput en ingesta masiva. `JdbcBatchItemWriter` envía sentencias parametrizadas en batch JDBC puro.
- **Manejo de duplicados:** Ante un duplicado intra-archivo (`SQLState 23505`), Spring Batch puede hacer rollback del chunk y reintentar ítem por ítem para aislar la fila conflictiva en `QuarantineSkipListener` sin contaminar el estado de un contexto de persistencia Hibernate.
- **Trade-off:** El mapeo SQL en `IngestInvoicesWriterConfig` debe mantenerse sincronizado manualmente con las migraciones Flyway de `ingested_invoices`.
