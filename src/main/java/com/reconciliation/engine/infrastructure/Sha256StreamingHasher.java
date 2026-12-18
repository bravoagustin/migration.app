package com.reconciliation.engine.infrastructure;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import org.springframework.stereotype.Component;

@Component
public class Sha256StreamingHasher {

    private static final int BUFFER_SIZE = 8192;

    /**
     * Calcula el hash SHA-256 leyendo el stream por bloques sin cargar el archivo completo en memoria.
     */
    public String hash(InputStream inputStream) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[BUFFER_SIZE];
            int bytesRead;
            while ((bytesRead = inputStream.read(buffer)) != -1) {
                digest.update(buffer, 0, bytesRead);
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 algorithm not available", ex);
        } catch (IOException ex) {
            throw new UncheckedIOException("Failed to compute SHA-256 hash", ex);
        }
    }
}
