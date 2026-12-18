package com.reconciliation.engine.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.Resource;

class LocalFileStorageAdapterTest {

    @TempDir
    Path tempDir;

    @Test
    void storesAndLoadsFileAsResourceWithSanitizedFilename() throws Exception {
        LocalFileStorageAdapter adapter = new LocalFileStorageAdapter(tempDir.toString());
        UUID batchId = UUID.randomUUID();
        byte[] content = "cuit_emisor,tipo_comprobante\n".getBytes(StandardCharsets.UTF_8);

        String storedPath = adapter.store(batchId, "../../evil name.csv", new ByteArrayInputStream(content));

        assertThat(Path.of(storedPath)).exists().hasParent(tempDir.resolve(batchId.toString()));
        Resource resource = adapter.loadAsResource(storedPath);
        assertThat(resource.exists()).isTrue();
        assertThat(resource.getContentAsByteArray()).isEqualTo(content);
    }
}
