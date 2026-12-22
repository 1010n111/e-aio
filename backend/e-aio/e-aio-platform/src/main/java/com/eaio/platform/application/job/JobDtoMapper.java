package com.eaio.platform.application.job;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

import com.eaio.common.json.JsonUtils;
import com.eaio.platform.api.dto.JobDTO;
import com.eaio.platform.api.dto.JobRunDTO;
import com.eaio.platform.domain.job.Job;
import com.eaio.platform.domain.job.JobRun;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class JobDtoMapper {

    private static final Logger log = LoggerFactory.getLogger(JobDtoMapper.class);

    public Map<String, String> decodeParams(String paramsJson) {
        if (paramsJson == null || paramsJson.isBlank()) {
            return Map.of();
        }
        try {
            Map<String, Object> raw = JsonUtils.toMap(paramsJson);
            Map<String, String> params = new LinkedHashMap<>();
            for (Map.Entry<String, Object> entry : raw.entrySet()) {
                if (entry.getValue() != null) {
                    params.put(entry.getKey(), String.valueOf(entry.getValue()));
                }
            }
            return Map.copyOf(params);
        } catch (RuntimeException e) {
            log.warn("任务参数不是合法 JSON 对象，按无参数处理：{}（{}）", paramsJson, e.getMessage());
            return Map.of();
        }
    }

    public String encodeParams(Map<String, String> params) {
        return params == null || params.isEmpty() ? null : JsonUtils.toJson(params);
    }

    public JobDTO toDto(Job job, boolean scheduled, boolean running, Instant nextRunTime) {
        return new JobDTO(
                job.getId() == null ? 0L : job.getId(),
                job.getJobCode(),
                job.getJobName(),
                job.getHandlerCode(),
                job.getCron(),
                decodeParams(job.getParamsJson()),
                job.isEnabled(),
                job.getTimeoutSeconds(),
                job.getRetryMax(),
                job.getBackoffSeconds(),
                job.isAllowConcurrent(),
                nextRunTime,
                job.getLastRunTime(),
                job.getLastStatus(),
                job.getRemark(),
                scheduled,
                running,
                job.getVersion() == null ? 0 : job.getVersion());
    }

    public JobRunDTO toDto(JobRun run) {
        return new JobRunDTO(
                run.getId() == null ? 0L : run.getId(),
                run.getJobCode(),
                run.getTriggerType(),
                run.getStatus(),
                run.getAttempt() == null ? 0 : run.getAttempt(),
                run.getStartTime(),
                run.getEndTime(),
                run.getDurationMs(),
                run.getNextRetryTime(),
                run.getErrorMessage(),
                run.getTraceId());
    }
}
