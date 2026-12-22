package com.eaio.platform.application.job;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import com.eaio.common.exception.BusinessException;
import com.eaio.platform.api.JobHandler;
import com.eaio.platform.api.PlatformErrorCode;
import org.springframework.stereotype.Component;

@Component
public class JobHandlerRegistry {

    private final Map<String, JobHandler> handlers;

    public JobHandlerRegistry(List<JobHandler> beans) {
        Map<String, JobHandler> collected = new LinkedHashMap<>();
        for (JobHandler handler : beans) {
            String code = handler.code() == null ? "" : handler.code().trim();
            if (code.isEmpty()) {
                throw new IllegalStateException("JobHandler 的 code() 为空：" + handler.getClass().getName());
            }
            JobHandler previous = collected.putIfAbsent(code, handler);
            if (previous != null) {
                throw new IllegalStateException("JobHandler code 重复：" + code + "（"
                        + previous.getClass().getName() + " 与 " + handler.getClass().getName()
                        + "）；处理点与任务是一对一关系，重复声明无法确定执行哪一个");
            }
        }
        this.handlers = Map.copyOf(collected);
    }

    public boolean contains(String code) {
        return code != null && handlers.containsKey(code.trim());
    }

    public Optional<JobHandler> find(String code) {
        return code == null ? Optional.empty() : Optional.ofNullable(handlers.get(code.trim()));
    }

    public JobHandler require(String code) {
        return find(code).orElseThrow(() -> new BusinessException(PlatformErrorCode.JOB_HANDLER_NOT_REGISTERED,
                "任务处理点未注册：" + code + "（可执行点只能来自代码里注册的 JobHandler Bean，3.4.1）"));
    }

    public Set<String> codes() {
        return handlers.keySet();
    }
}
