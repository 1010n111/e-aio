package com.eaio.platform.application.param;

import java.util.concurrent.atomic.AtomicBoolean;

import com.eaio.platform.api.port.OrgContextPort;
import com.eaio.platform.domain.param.ParamContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

@Component
public class ParamContextProvider {

    private static final Logger log = LoggerFactory.getLogger(ParamContextProvider.class);

    private final ObjectProvider<OrgContextPort> orgContextPort;
    private final AtomicBoolean degradationWarned = new AtomicBoolean();

    public ParamContextProvider(ObjectProvider<OrgContextPort> orgContextPort) {
        this.orgContextPort = orgContextPort;
    }

    public ParamContext current() {
        OrgContextPort port = orgContextPort.getIfAvailable();
        if (port == null) {
            warnDegradation();
            return ParamContext.systemOnly();
        }
        return port.current()
                .map(context -> new ParamContext(context.orgId(), context.userId()))
                .orElseGet(ParamContext::systemOnly);
    }

    private void warnDegradation() {
        if (degradationWarned.compareAndSet(false, true)) {
            log.warn("未装配 OrgContextPort（iam 尚未交付）：参数解析退化为只看 SYSTEM 级，"
                    + "组织级/用户级覆盖不生效；traceId={}", MDC.get("traceId"));
        }
    }
}
