package com.eaio.platform.events;

import java.time.Instant;

public interface PlatformEvent {

    String eventId();

    Instant occurredAt();
}
