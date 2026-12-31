package com.eaio.portal.notify;

import com.eaio.portal.infrastructure.persistence.entity.NotifyTaskEntity;

public interface NotifyChannelSender {

    String channel();

    SendResult send(NotifyTaskEntity task);
}
