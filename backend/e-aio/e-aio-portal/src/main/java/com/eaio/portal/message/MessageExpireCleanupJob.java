package com.eaio.portal.message;

import java.time.Instant;

import com.eaio.portal.infrastructure.persistence.mapper.MessageRecipientMapper;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@ConditionalOnProperty(name = "spring.datasource.url")
public class MessageExpireCleanupJob {

    private final MessageRecipientMapper recipientMapper;

    public MessageExpireCleanupJob(MessageRecipientMapper recipientMapper) {
        this.recipientMapper = recipientMapper;
    }

    @Scheduled(cron = "${eaio.portal.message.cleanup-cron:0 0 3 * * *}")
    @Transactional(rollbackFor = Exception.class)
    public void cleanup() {
        recipientMapper.softDeleteExpired(Instant.now());
    }
}
