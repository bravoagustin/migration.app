package com.reconciliation.engine.batch;

import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.batch.item.file.FlatFileParseException;

@ExtendWith(MockitoExtension.class)
class QuarantineSkipListenerTest {

    @Mock
    private QuarantineService quarantineService;

    @Test
    void deduplicatesRepeatedSkipCallbacksForSameLineAndErrorCode() {
        UUID batchId = UUID.randomUUID();
        QuarantineSkipListener listener = new QuarantineSkipListener(quarantineService, batchId.toString());

        FlatFileParseException parseEx = new FlatFileParseException("Failed line 4", "malformed", 4);
        listener.onSkipInRead(parseEx);
        listener.onSkipInRead(parseEx);
        listener.onSkipInRead(parseEx);

        verify(quarantineService, times(1))
                .saveQuarantineRecord(batchId, 4L, "malformed", "PARSE_ERROR", "Failed line 4");
    }
}
