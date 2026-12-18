package com.reconciliation.engine.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import org.junit.jupiter.api.Test;

class Sha256StreamingHasherTest {

    private final Sha256StreamingHasher hasher = new Sha256StreamingHasher();

    @Test
    void computesExpectedSha256AcrossMultipleBufferReads() throws Exception {
        byte[] payload = "30500010912,FA,1,10001,ARS,121000.00,2026-11-02\n"
                .repeat(500)
                .getBytes(StandardCharsets.UTF_8);

        String expected = HexFormat.of().formatHex(
                MessageDigest.getInstance("SHA-256").digest(payload)
        );

        String actual = hasher.hash(new ByteArrayInputStream(payload));
        assertThat(actual).isEqualTo(expected).hasSize(64);
    }
}
