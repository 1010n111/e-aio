package com.eaio.platform.infrastructure.cache;

import com.eaio.platform.application.dict.DictResolver;
import com.eaio.platform.events.DictChangedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
public class DictInvalidationListener {

    private final DictResolver resolver;
    private final DictInvalidationPublisher publisher;

    public DictInvalidationListener(DictResolver resolver, DictInvalidationPublisher publisher) {
        this.resolver = resolver;
        this.publisher = publisher;
    }

    @EventListener
    public void onDictChanged(DictChangedEvent event) {
        resolver.invalidate(event.typeCode());
        publisher.publish(event.typeCode());
    }
}
