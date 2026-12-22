package com.eaio.platform.events;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

public final class EventTypes {

  private static final Map<String, Class<? extends PlatformEvent>> REGISTERED = registered();

  private EventTypes() {}

  public static Optional<Class<? extends PlatformEvent>> resolve(String eventType) {
    return eventType == null
        ? Optional.empty()
        : Optional.ofNullable(REGISTERED.get(eventType.trim()));
  }

  public static Set<String> registeredNames() {
    return REGISTERED.keySet();
  }

  private static Map<String, Class<? extends PlatformEvent>> registered() {
    Map<String, Class<? extends PlatformEvent>> types = new LinkedHashMap<>();
    types.put(ParamChangedEvent.class.getName(), ParamChangedEvent.class);
    types.put(DictChangedEvent.class.getName(), DictChangedEvent.class);
    types.put(JobFailedEvent.class.getName(), JobFailedEvent.class);
    types.put(EventDeadLetteredEvent.class.getName(), EventDeadLetteredEvent.class);
    types.put(FileUploadedEvent.class.getName(), FileUploadedEvent.class);
    types.put(FileDeletedEvent.class.getName(), FileDeletedEvent.class);
    types.put(NoticePublishedEvent.class.getName(), NoticePublishedEvent.class);
    return Map.copyOf(types);
  }
}
