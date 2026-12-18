# Motor de Ingesta y Conciliación de Facturas (`invoice-reconciliation-engine`)

Servicio backend en **Java 21**, **Spring Boot 3.4.5**, **Spring Batch 5**, **Flyway** y **PostgreSQL 16** para la ingesta asíncrona de comprobantes externos (CSV), validación de reglas de negocio (incluido dígito verificador de CUIT argentino módulo 11), aislamiento de registros inválidos en cuarentena, conciliación set-based por período y reprocesamiento idempotente.

---

## Arquitectura y Flujo de Procesamiento

```mermaid
flowchart LR
    Client["Cliente / ERP"] -->|POST /api/v1/batches| API["BatchController"]
    API -->|SHA-256 streaming + checks| DB[("PostgreSQL 16")]
    API -->|store| Storage["FileStoragePort (Local)"]
    API -->|202 Accepted + Location| Client
    API -->|ThreadPoolTaskExecutor| Job["invoiceReconciliationJob"]

    subgraph Batch["Spring Batch 5"]
        Job --> Step1["Step 1: ingestInvoicesStep<br/>FlatFileItemReader -> Validator -> JdbcBatchItemWriter (500)"]
        Step1 -->|Válidos| DB
        Step1 -->|SkipListener REQUIRES_NEW| Quarantine["quarantine_records (PENDING)"]
        Step1 --> Step2["Step 2: reconcileInvoicesStep<br/>FULL OUTER JOIN SQL set-based"]
        Step2 --> Results["reconciliation_results"]
        Step2 --> Listener["BatchRunJobExecutionListener"]
    end

    Client -->|PATCH /api/v1/quarantine/recordId| Fix["quarantine_records (FIXED)"]
    Client -->|POST /api/v1/batches/batchId/quarantine/reprocess| Reprocess["reprocessQuarantineJob"]
    Reprocess --> Step2
```

---

## Levantar con Docker Compose

1. Iniciar PostgreSQL 16:
   ```bash
   docker compose up -d
   ```
2. Ejecutar la aplicación (Flyway aplicará `V1__init_schema.sql` y `V2__seed_internal_invoices.sql` con 16 facturas internas de prueba para `2026-11-01`..`2026-11-30`):
   ```bash
   ./mvnw spring-boot:run
   ```
   *(En Windows PowerShell: `.\mvnw.cmd spring-boot:run`)*

3. **Swagger UI / OpenAPI:**
   - [http://localhost:8080/swagger-ui.html](http://localhost:8080/swagger-ui.html)

---

## Ejemplo de uso (`curl` + CSV de muestra)

Subir [samples/sample_invoices.csv](samples/sample_invoices.csv):

```bash
curl -i -X POST http://localhost:8080/api/v1/batches \
  -F "file=@samples/sample_invoices.csv" \
  -F "periodFrom=2026-11-01" \
  -F "periodTo=2026-11-30"
```

Consultar estado, conciliaciones y cuarentena:

```bash
# Estado y métricas del lote
curl http://localhost:8080/api/v1/batches/{batchId}

# Resultados de conciliación filtrados y paginados
curl "http://localhost:8080/api/v1/batches/{batchId}/reconciliations?status=AMOUNT_MISMATCH&page=0&size=20"

# Registros en cuarentena
curl "http://localhost:8080/api/v1/batches/{batchId}/quarantine?status=PENDING"

# Corregir un registro en cuarentena y reprocesar
curl -X PATCH http://localhost:8080/api/v1/quarantine/{recordId} \
  -H "Content-Type: application/json" \
  -d '{"cuitEmisor":"30500010912","tipoComprobante":"FA","puntoVenta":1,"numeroComprobante":88888,"moneda":"ARS","montoTotal":1000.00,"fechaEmision":"2026-11-06"}'

curl -X POST http://localhost:8080/api/v1/batches/{batchId}/quarantine/reprocess
```

---

## Tests y CI

- **Tests unitarios y MockMvc (sin Docker):**
  ```bash
  ./mvnw test
  ```
- **Suite completa con Testcontainers PostgreSQL (requiere Docker activo):**
  ```bash
  ./mvnw verify
  ```

---

## Decisiones de Arquitectura (ADRs)

- [001 — JdbcBatchItemWriter sobre JpaItemWriter](docs/adr/001-jdbc-batch-writer-over-jpa.md)
- [002 — Conciliación set-based en SQL vs procesamiento en memoria](docs/adr/002-set-based-sql-reconciliation.md)
- [003 — Cuarentena con REQUIRES_NEW e idempotencia por hash y período](docs/adr/003-quarantine-requires-new-and-idempotency.md)
