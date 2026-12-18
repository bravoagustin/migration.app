package com.reconciliation.engine.infrastructure;

import com.reconciliation.engine.domain.FileStoragePort;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;

@Component
public class LocalFileStorageAdapter implements FileStoragePort {

    private final Path baseDirectory;

    public LocalFileStorageAdapter(
            @Value("${app.storage.local-dir:${java.io.tmpdir}/invoice-reconciliation/batches}") String localDir
    ) {
        this.baseDirectory = Path.of(localDir).toAbsolutePath().normalize();
    }

    @Override
    public String store(UUID batchId, String originalFilename, InputStream content) {
        String safeName = sanitizeFilename(originalFilename);
        Path batchDir = baseDirectory.resolve(batchId.toString()).normalize();
        Path targetPath = batchDir.resolve(safeName).normalize();
        if (!targetPath.startsWith(batchDir)) {
            throw new IllegalArgumentException("Invalid file path: " + originalFilename);
        }
        try {
            Files.createDirectories(batchDir);
            Files.copy(content, targetPath, StandardCopyOption.REPLACE_EXISTING);
            return targetPath.toString();
        } catch (IOException ex) {
            throw new UncheckedIOException("Failed to store file for batch " + batchId, ex);
        }
    }

    @Override
    public Resource loadAsResource(String storagePath) {
        Path path = Path.of(storagePath).toAbsolutePath().normalize();
        if (!Files.exists(path) || !Files.isRegularFile(path)) {
            throw new IllegalArgumentException("Stored file not found: " + storagePath);
        }
        return new FileSystemResource(path);
    }

    private String sanitizeFilename(String originalFilename) {
        if (originalFilename == null || originalFilename.isBlank()) {
            return "invoices.csv";
        }
        String fileNameOnly = Path.of(originalFilename).getFileName().toString();
        return fileNameOnly.replaceAll("[^a-zA-Z0-9._-]", "_");
    }
}
