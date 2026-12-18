package com.reconciliation.engine.domain;

import java.io.InputStream;
import java.util.UUID;
import org.springframework.core.io.Resource;

public interface FileStoragePort {

    /**
     * Almacena el contenido del archivo asociado a un lote y retorna la ruta/identificador de almacenamiento.
     */
    String store(UUID batchId, String originalFilename, InputStream content);

    /**
     * Carga un archivo previamente almacenado como {@link Resource} para su procesamiento.
     */
    Resource loadAsResource(String storagePath);
}
