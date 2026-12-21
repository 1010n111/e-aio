package com.eaio.audit.application;

import com.eaio.audit.api.AuditSource;
import com.eaio.audit.api.dto.AuditEventCmd;
import com.eaio.audit.config.AuditProperties;
import tools.jackson.databind.ObjectMapper;
import jakarta.annotation.PreDestroy;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Service
@ConditionalOnProperty(name = "spring.datasource.url")
public class AuditAsyncWriter {
    private static final Logger log = LoggerFactory.getLogger(AuditAsyncWriter.class);
    private static final DateTimeFormatter FILE_DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd")
            .withZone(ZoneOffset.UTC);

    private final AuditChainWriter writer;
    private final AuditProperties props;
    private final BlockingQueue<Queued> queue;
    private final ObjectMapper mapper = new ObjectMapper();
    private final Path overflowDir;
    private final Object spillLock = new Object();
    private volatile boolean running = true;
    private volatile Thread worker;
    private TransactionTemplate txTemplate;
    private AuditAlertMatcher alertMatcher;

    public AuditAsyncWriter(AuditChainWriter writer) {
        this(writer, new AuditProperties());
    }

    @Autowired
    public AuditAsyncWriter(AuditChainWriter writer, AuditProperties props) {
        this.writer = writer;
        this.props = props;
        this.queue = new ArrayBlockingQueue<>(Math.max(1, props.getQueue().getCapacity()));
        this.overflowDir = Path.of(props.getOverflowDir()).toAbsolutePath().normalize();
    }

    @Autowired(required = false)
    public void setTransactionManager(PlatformTransactionManager transactionManager) {
        this.txTemplate = new TransactionTemplate(transactionManager);
    }

    @Autowired(required = false)
    public void setAlertMatcher(AuditAlertMatcher alertMatcher) {
        this.alertMatcher = alertMatcher;
    }

    /** Enqueue an asynchronous audit event; never throws to the business caller. */
    public void write(AuditEventCmd cmd) {
        if (cmd == null) {
            return;
        }
        ensureWorker();
        if (!running || !queue.offer(new Queued(cmd, false))) {
            spill(cmd);
            log.error("异步审计队列已满或已停止，事件已溢出落盘 eventUid={}", cmd.eventUid());
        } else {
            AlertMetrics.setQueueBacklog(queue.size());
        }
    }

    public void writeReplay(AuditEventCmd cmd) {
        if (cmd == null) {
            return;
        }
        ensureWorker();
        if (!running || !queue.offer(new Queued(withSource(cmd, AuditSource.RETRY), true))) {
            spill(cmd);
        }
    }

    private void ensureWorker() {
        if (worker != null) {
            return;
        }
        synchronized (this) {
            if (worker == null) {
                worker = Thread.ofPlatform().daemon().name("audit-async-writer").start(this::run);
            }
        }
    }

    private void run() {
        while (running || !queue.isEmpty()) {
            try {
                Queued first = queue.poll(200, TimeUnit.MILLISECONDS);
                if (first == null) {
                    continue;
                }
                List<Queued> batch = new ArrayList<>();
                batch.add(first);
                queue.drainTo(batch, Math.max(1, props.getWrite().getBatchSize()) - 1);
                AlertMetrics.setQueueBacklog(queue.size());
                process(batch);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                break;
            } catch (RuntimeException ex) {
                log.error("异步审计消费线程异常", ex);
            }
        }
    }

    private void process(List<Queued> batch) {
        List<AuditEventCmd> cmds = batch.stream().map(Queued::cmd).toList();
        if (flushWithRetry(cmds)) {
            cmds.forEach(this::matchSafely);
        } else {
            cmds.forEach(this::spill);
        }
    }

    private boolean flushWithRetry(List<AuditEventCmd> cmds) {
        int attempts = Math.max(1, props.getWrite().getMaxAttempts());
        for (int attempt = 1; attempt <= attempts; attempt++) {
            try {
                flush(cmds);
                Instant now = Instant.now();
                cmds.forEach(cmd -> AlertMetrics.recordWrite(now, true));
                return true;
            } catch (RuntimeException ex) {
                if (attempt == attempts) {
                    Instant now = Instant.now();
                    cmds.forEach(cmd -> AlertMetrics.recordWrite(now, false));
                    log.error("异步审计写入失败，重试 {} 次后溢出落盘", attempts, ex);
                    return false;
                }
                log.warn("异步审计写入失败，第 {} 次重试: {}", attempt, ex.getMessage());
                try {
                    Thread.sleep(200L << Math.min(attempt - 1, 2));
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    Instant now = Instant.now();
                    cmds.forEach(cmd -> AlertMetrics.recordWrite(now, false));
                    return false;
                }
            }
        }
        return false;
    }

    private void flush(List<AuditEventCmd> cmds) {
        if (txTemplate != null) {
            txTemplate.executeWithoutResult(status -> cmds.forEach(writer::appendEvent));
        } else {
            cmds.forEach(writer::appendEvent);
        }
    }

    private void matchSafely(AuditEventCmd cmd) {
        if (alertMatcher == null) {
            return;
        }
        try {
            alertMatcher.match(cmd);
        } catch (RuntimeException ex) {
            log.warn("审计告警匹配异常 eventUid={}: {}", cmd.eventUid(), ex.getMessage());
        }
    }

    private void spill(AuditEventCmd cmd) {
        try {
            String json = mapper.writeValueAsString(cmd);
            Path file = overflowDir.resolve("audit-overflow-" + FILE_DATE.format(Instant.now()) + ".jsonl");
            synchronized (spillLock) {
                Files.createDirectories(overflowDir);
                byte[] bytes = (json + "\n").getBytes(StandardCharsets.UTF_8);
                try (FileChannel channel = FileChannel.open(file, StandardOpenOption.CREATE,
                        StandardOpenOption.WRITE, StandardOpenOption.APPEND)) {
                    channel.write(ByteBuffer.wrap(bytes));
                    channel.force(true);
                }
            }
        } catch (IOException | RuntimeException ex) {
            log.error("异步审计溢出文件写入失败 eventUid={}", cmd.eventUid(), ex);
        }
    }

    /** Hourly replay of overflow files; successful lines are renamed to .done. */
    @Scheduled(initialDelayString = "${eaio.audit.overflow-replay-initial-delay-ms:60000}",
            fixedDelayString = "${eaio.audit.overflow-replay-delay-ms:3600000}")
    public void replayOverflow() {
        if (!Files.isDirectory(overflowDir)) {
            return;
        }
        try (var files = Files.list(overflowDir)) {
            for (Path file : files.filter(p -> p.getFileName().toString().endsWith(".jsonl")).toList()) {
                replayFile(file);
            }
        } catch (IOException ex) {
            log.warn("审计溢出重放扫描失败: {}", ex.getMessage());
        }
    }

    private void replayFile(Path file) {
        List<AuditEventCmd> events = new ArrayList<>();
        try {
            for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                if (line == null || line.isBlank()) {
                    continue;
                }
                events.add(mapper.readValue(line, AuditEventCmd.class));
            }
        } catch (IOException | RuntimeException ex) {
            log.warn("审计溢出文件解析失败，保留原文件 {}: {}", file, ex.getMessage());
            return;
        }
        List<AuditEventCmd> retries = events.stream()
                .map(event -> withSource(event, AuditSource.RETRY))
                .toList();
        int batchSize = Math.max(1, props.getWrite().getBatchSize());
        for (int from = 0; from < retries.size(); from += batchSize) {
            List<AuditEventCmd> chunk = retries.subList(from, Math.min(retries.size(), from + batchSize));
            if (!flushWithRetry(chunk)) {
                return;
            }
            chunk.forEach(this::matchSafely);
        }
        try {
            Files.move(file, file.resolveSibling(file.getFileName() + ".done"));
        } catch (IOException ex) {
            log.warn("审计溢出文件归档标记失败 {}: {}", file, ex.getMessage());
        }
    }

    private static AuditEventCmd withSource(AuditEventCmd c, AuditSource source) {
        return new AuditEventCmd(c.eventUid(), c.chainKey(), c.occurredAt(), c.operatorId(), c.operatorName(),
                c.orgId(), c.module(), c.action(), c.objectType(), c.objectId(), c.summary(), c.beforeValue(),
                c.afterValue(), c.result(), c.errorCode(), c.ip(), c.userAgent(), c.traceId(), c.requestPath(),
                c.durationMs(), c.idempotencyKey(), source);
    }

    @PreDestroy
    public void shutdown() {
        running = false;
        Thread thread = worker;
        if (thread == null) {
            return;
        }
        try {
            thread.join(Math.max(1, 30) * 1000L);
            if (thread.isAlive()) {
                log.warn("异步审计停机 drain 超时，仍有事件未落库");
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }

    private record Queued(AuditEventCmd cmd, boolean replay) {
    }
}
