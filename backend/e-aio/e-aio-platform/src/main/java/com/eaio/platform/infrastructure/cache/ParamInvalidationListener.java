package com.eaio.platform.infrastructure.cache;

import com.eaio.platform.application.param.ParamResolver;
import com.eaio.platform.events.ParamChangedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
public class ParamInvalidationListener {

    private final ParamResolver resolver;
    private final ParamInvalidationPublisher publisher;

    public ParamInvalidationListener(ParamResolver resolver, ParamInvalidationPublisher publisher) {
        this.resolver = resolver;
        this.publisher = publisher;
    }

    @EventListener
    public void onParamChanged(ParamChangedEvent event) {
        resolver.invalidate(event.paramKey());
        publisher.publish(event.paramKey());
    }
}
