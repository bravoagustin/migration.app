# Motor de Ingesta y Conciliación de Facturas (`invoice-reconciliation-engine`)

Servicio backend + Dashboard Web en **Java 21**, **Spring Boot 3.4.5**, **Spring Batch 5**, **Flyway** y **PostgreSQL 16** para la ingesta asíncrona de comprobantes externos (CSV), validación de reglas de negocio (incluido dígito verificador de CUIT argentino módulo 11), aislamiento de registros inválidos en cuarentena, conciliación set-based por período y reprocesamiento idempotente.

---

## Arquitectura y Flujo de Procesamiento

```mermaid
flowchart LR
    UI["Dashboard Web / Swagger UI"] -->|POST /api/v1/batches| API["BatchController"]
    API -->|SHA-256 streaming + checks| DB[("PostgreSQL 16")]
    API -->|store| Storage["FileStoragePort (Local)"]
    API -->|202 Accepted + Location| UI
    API -->|ThreadPoolTaskExecutor| Job["invoiceReconciliationJob"]

    subgraph Batch["Spring Batch 5"]
        Job --> Step1["Step 1: ingestInvoicesStep<br/>FlatFileItemReader -> Validator -> JdbcBatchItemWriter (500)"]
        Step1 -->|Válidos| DB
        Step1 -->|SkipListener REQUIRES_NEW| Quarantine["quarantine_records (PENDING)"]
        Step1 --> Step2["Step 2: reconcileInvoicesStep<br/>FULL OUTER JOIN SQL set-based"]
        Step2 --> Results["reconciliation_results"]
        Step2 --> Listener["BatchRunJobExecutionListener"]
    end

    UI -->|PATCH /api/v1/quarantine/recordId| Fix["quarantine_records (FIXED)"]
    UI -->|POST /api/v1/batches/batchId/quarantine/reprocess| Reprocess["reprocessQuarantineJob"]
    Reprocess --> Step2
```

---

## Cómo Levantar el Proyecto

### Requisitos previos
- **Java 21** (JDK 21+)
- **PostgreSQL 16** (vía Docker Compose o instalación local)

### Opción A: Con Docker Compose (recomendada)
1. Iniciar PostgreSQL 16 en segundo plano:
   ```bash
   docker compose up -d
   ```
2. Verificar que el contenedor esté healthy (`postgres:16-alpine` en puerto `5432`, base `invoice_reconciliation`, usuario/password `postgres`).
3. Arrancar la aplicación con Maven Wrapper:
   - En Linux/macOS:
     ```bash
     ./mvnw spring-boot:run
     ```
   - En Windows PowerShell:
     ```powershell
     .\mvnw.cmd spring-boot:run
     ```

### Opción B: Con PostgreSQL local (sin Docker)
1. Crear la base de datos `invoice_reconciliation` en tu instancia local de PostgreSQL 16 (`localhost:5432`).
2. Si tus credenciales no son `postgres`/`postgres`, exportar las variables de entorno:
   ```powershell
   $env:DB_URL="jdbc:postgresql://localhost:5432/invoice_reconciliation"
   $env:DB_USERNAME="tu_usuario"
   $env:DB_PASSWORD="tu_password"
   ```
3. Ejecutar la aplicación:
   ```powershell
   .\mvnw.cmd spring-boot:run
   ```

Al iniciar, **Flyway** aplica automáticamente `V1__init_schema.sql`, `V2__seed_internal_invoices.sql` (16 facturas internas de prueba para `2026-11-01` al `2026-11-30`) y `V3__quarantine_idempotency.sql`.

---

## Interfaces Disponibles

Una vez levantado el servidor en `http://localhost:8080`:

- **Dashboard Web Visual:** [http://localhost:8080/](http://localhost:8080/)
  - Subida de CSV y selección de período (`periodFrom` / `periodTo`)
  - Historial de lotes recientes y métricas en tiempo real (`Total`, `Válidas`, `Matched`, `Discrepancias`, `Cuarentena Activa`)
  - Tabla de conciliaciones filtrable por estado y CUIT con paginación
  - Pestaña de cuarentena con modal para corregir registros `PENDING` -> `FIXED` y botón para lanzar `Reprocesar FIXED`
- **Swagger UI / OpenAPI:** [http://localhost:8080/swagger-ui.html](http://localhost:8080/swagger-ui.html)

---

## Guía Paso a Paso para Probar el Funcionamiento

### Prueba visual en 1 clic desde el Dashboard (`http://localhost:8080/`)
Pensado para que cualquier recruiter o revisor pueda evaluar todo el ciclo en menos de 1 minuto sin preparar archivos ni calcular CUITs manualmente:
1. Abre `http://localhost:8080/` en tu navegador.
2. En el panel **⚡ Prueba Rápida (1 Clic)**, haz clic en **▶ Ejecutar Lote Demo** (carga automáticamente `sample_invoices.csv` para el período `2026-11-01`..`2026-11-30` contra las 16 facturas semilla de `V2`).
3. El stepper superior y las tarjetas KPI se actualizan automáticamente hasta `COMPLETED_WITH_ERRORS`:
   - Usa los **chips de filtro** en **Resultados de Conciliación** para inspeccionar `MATCHED`, `AMOUNT_MISMATCH`, `CURRENCY_MISMATCH`, `MISSING_IN_INTERNAL` y `MISSING_IN_EXTERNAL`.
4. Haz clic en el banner de alerta **Ir a Cuarentena →** (o en la pestaña **Cuarentena & Reprocesamiento**):
   - Verás 1 registro `PENDING` (`INVALID_CUIT`).
   - Presiona **Corregir**, haz clic en **✨ Sugerir Corrección Válida** (calcula automáticamente el dígito verificador módulo 11 válido `30500010912`) y luego **Guardar como FIXED**.
   - Haz clic en **↻ Reprocesar Registros FIXED**: el lote pasa a `COMPLETED`, `Cuarentena Activa` baja a `0` y el comprobante aparece conciliado sin duplicar filas.
5. **Probar idempotencia y nuevas corridas:**
   - **Probar 409 Duplicado:** reenvía el mismo archivo para ver la respuesta RFC 7807 `409 Conflict` con acceso directo al lote original.
   - **+ Nuevo Lote Único:** genera un CSV con un comprobante distinto al instante para ejecutar nuevas corridas limpias.

### Prueba por línea de comandos (`curl`)

```bash
# 1. Subir CSV y disparar conciliación asíncrona (202 Accepted)
curl -i -X POST http://localhost:8080/api/v1/batches \
  -F "file=@samples/sample_invoices.csv" \
  -F "periodFrom=2026-11-01" \
  -F "periodTo=2026-11-30"

# 2. Listar lotes / consultar estado y métricas de un lote
curl http://localhost:8080/api/v1/batches
curl http://localhost:8080/api/v1/batches/{batchId}

# 3. Resultados de conciliación filtrados y paginados
curl "http://localhost:8080/api/v1/batches/{batchId}/reconciliations?status=AMOUNT_MISMATCH&page=0&size=20"

# 4. Consultar cuarentena, corregir un registro PENDING y reprocesar
curl "http://localhost:8080/api/v1/batches/{batchId}/quarantine?status=PENDING"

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
El workflow de GitHub Actions ([.github/workflows/ci.yml](.github/workflows/ci.yml)) ejecuta `./mvnw verify` automáticamente en cada `push` o `pull_request` sobre `main`.

---

## Decisiones de Arquitectura (ADRs)

- [001 — JdbcBatchItemWriter sobre JpaItemWriter](docs/adr/001-jdbc-batch-writer-over-jpa.md)
- [002 — Conciliación set-based en SQL vs procesamiento en memoria](docs/adr/002-set-based-sql-reconciliation.md)
- [003 — Cuarentena con REQUIRES_NEW e idempotencia por hash y período](docs/adr/003-quarantine-requires-new-and-idempotency.md)
