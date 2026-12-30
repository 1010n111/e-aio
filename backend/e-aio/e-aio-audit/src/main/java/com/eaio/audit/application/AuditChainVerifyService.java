package com.eaio.audit.application;

import com.eaio.audit.api.dto.ChainVerifyCmd;
import com.eaio.audit.api.dto.ChainVerifyResultDTO;
import com.eaio.audit.config.AuditProperties;
import com.eaio.audit.infrastructure.persistence.entity.ChainRootEntity;
import com.eaio.audit.infrastructure.persistence.mapper.ChainRootMapper;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

@Service
@ConditionalOnProperty(name = "spring.datasource.url")
public class AuditChainVerifyService {

    private static final Logger log = LoggerFactory.getLogger(AuditChainVerifyService.class);

    private final AuditChainService chainService;
    private final ChainRootMapper rootMapper;
    private final AuditProperties properties;

    public AuditChainVerifyService(AuditChainService chainService, ChainRootMapper rootMapper,
            AuditProperties properties) {
        this.chainService = chainService;
        this.rootMapper = rootMapper;
        this.properties = properties;
    }

    public long verifyAll() {
        long checked = 0L;
        for (String chainKey : configuredChains()) {
            try {
                checked += verifyIncremental(chainKey);
            } catch (RuntimeException ex) {
                log.error("审计哈希链定时校验失败 chainKey={}", chainKey, ex);
            }
        }
        return checked;
    }

    public long verifyIncremental(String chainKey) {
        ChainRootEntity latestRoot = rootMapper.findLatestVerified(chainKey);
        long fromSeq = latestRoot == null ? 1L : latestRoot.getToSeq() + 1L;
        long tailSeq = chainService.tailSeq(chainKey);
        if (tailSeq < fromSeq) {
            return 0L;
        }
        ChainVerifyResultDTO result = chainService.verify(
                new ChainVerifyCmd(chainKey, fromSeq, tailSeq, true));
        return result.checkedRows();
    }

    private List<String> configuredChains() {
        AuditProperties.Chain chain = properties.getChain();
        return List.of(chain.getEvent(), chain.getLogin(), chain.getPerm(), chain.getFin());
    }
}
