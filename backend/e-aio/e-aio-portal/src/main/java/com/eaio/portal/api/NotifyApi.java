package com.eaio.portal.api;

import java.util.List;

import com.eaio.portal.api.dto.NotifyBatchCmd;
import com.eaio.portal.api.dto.NotifySendCmd;

public interface NotifyApi {

    long send(NotifySendCmd cmd);

    List<Long> sendBatch(NotifyBatchCmd cmd);

    long enqueue(NotifySendCmd cmd);
}
