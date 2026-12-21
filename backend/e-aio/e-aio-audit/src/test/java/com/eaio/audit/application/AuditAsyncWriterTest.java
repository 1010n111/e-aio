package com.eaio.audit.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import com.eaio.audit.api.AuditAction;
import com.eaio.audit.api.AuditResult;
import com.eaio.audit.api.AuditSource;
import com.eaio.audit.api.dto.AuditEventCmd;
import com.eaio.audit.config.AuditProperties;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.ObjectMapper;

class AuditAsyncWriterTest {

    @TempDir
    Path dir;

    @Test
    void spillsReplayableJsonWhenStopped() throws Exception {
        AuditProperties props = new AuditProperties();
        props.setOverflowDir(dir.toString());
        props.getQueue().setCapacity(1);
        AuditAsyncWriter writer = new AuditAsyncWriter(mock(AuditChainWriter.class), props);
        writer.shutdown();
        AuditEventCmd event = new AuditEventCmd(UUID.randomUUID(), "GLOBAL", Instant.parse("2026-12-21T03:00:00Z"),
                1L, "u", 2L, "audit", AuditAction.CONFIG, "audit_alert", "1", "test", Map.of("a", 1), Map.of(),
                AuditResult.SUCCESS, null, "127.0.0.1", "ua", "trace", "/p", 3, "idem", AuditSource.ASYNC);
        writer.write(event);
        Path file;
        try (var files = Files.list(dir)) {
            file = files.findFirst().orElseThrow();
        }
        assertTrue(file.getFileName().toString().endsWith(".jsonl"));
        String line = Files.readString(file, StandardCharsets.UTF_8).trim();
        AuditEventCmd replay = new ObjectMapper().readValue(line, AuditEventCmd.class);
        assertEquals(event.eventUid(), replay.eventUid());
        assertEquals(event.occurredAt(), replay.occurredAt());
        assertEquals(event.afterValue(), replay.afterValue());
    }
}
