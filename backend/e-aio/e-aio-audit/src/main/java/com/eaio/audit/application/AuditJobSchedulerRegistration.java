package com.eaio.audit.application;

import com.eaio.platform.api.SchedulerApi;
import com.eaio.platform.api.dto.JobDefinition;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "spring.datasource.url")
public class AuditJobSchedulerRegistration {

    private static final Logger log = LoggerFactory.getLogger(AuditJobSchedulerRegistration.class);

    private final SchedulerApi schedulerApi;
    private final AuditJobSettings settings;

    public AuditJobSchedulerRegistration(SchedulerApi schedulerApi, AuditJobSettings settings) {
        this.schedulerApi = schedulerApi;
        this.settings = settings;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void register() {
        registerOne(new JobDefinition(
                AuditChainVerifyJob.CODE, "审计哈希链每日校验", settings.chainVerifyCron(),
                AuditChainVerifyJob.CODE, "按最后成功校验根增量校验审计哈希链",
                1800, 0, 60, false, true));
        registerOne(new JobDefinition(
                AuditAlertEscalationJob.CODE, "审计告警超时升级", settings.alertEscalateCron(),
                AuditAlertEscalationJob.CODE, "将超时未确认的 OPEN 审计告警升级为 ESCALATED",
                600, 0, 60, false, true));
        registerOne(new JobDefinition(
                AuditArchiveVerifyJob.CODE, "审计归档包周抽检", settings.archiveVerifyCron(),
                AuditArchiveVerifyJob.CODE, "抽检归档包校验和与条数，失败生成审计告警",
                1800, 0, 60, false, true));
    }

    private void registerOne(JobDefinition definition) {
        try {
            schedulerApi.register(definition);
        } catch (RuntimeException ex) {
            log.warn("audit 定时任务注册失败 jobCode={} reason={}", definition.jobCode(), ex.getMessage());
        }
    }
}
