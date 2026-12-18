# AGENTS.md — Motor de Ingesta y Conciliación de Facturas

## Stack obligatorio
- Java 21, Spring Boot 3.x, Spring Batch 5, Spring Web, Spring Data JPA, Spring JDBC, Flyway, PostgreSQL, MapStruct, Lombok (solo si simplifica, preferir Java records para DTOs).
- Testing: JUnit 5, Mockito, MockMvc, Instancio, Spring Batch Test (`JobLauncherTestUtils`), Testcontainers (PostgreSQL).

## Invariantes de arquitectura y código
- NUNCA usar `spring.jpa.hibernate.ddl-auto=update` ni `create`. Todo cambio de esquema va en migraciones Flyway (`src/main/resources/db/migration/V{n}__*.sql`).
- NUNCA usar `Double` o `Float` para dinero. Usar siempre `BigDecimal` en Java y `NUMERIC(19,2)` en PostgreSQL.
- NUNCA usar `SimpleAsyncTaskExecutor` para lanzar jobs desde la API. Usar un `ThreadPoolTaskExecutor` acotado.
- Usar `JdbcBatchItemWriter` (no `JpaItemWriter`) para escritura masiva en Spring Batch.
- Todo guardado en `quarantine_records` desde un `SkipListener` debe ejecutarse en una transacción independiente (`Propagation.REQUIRES_NEW`) para sobrevivir al rollback del chunk.
- Respuestas de error HTTP siempre con RFC 7807 (`ProblemDetail`) desde un `@RestControllerAdvice` centralizado.
- Separar el almacenamiento de archivos detrás de un puerto `FileStoragePort` (implementación local para MVP).
- No inventar librerías ni agregar Kafka, Kubernetes ni microservicios fuera del alcance.

## Definición de hecho por tarea
- Antes de reportar éxito, ejecutar `./mvnw test` y confirmar que compila y pasan todos los tests sin warnings críticos.
