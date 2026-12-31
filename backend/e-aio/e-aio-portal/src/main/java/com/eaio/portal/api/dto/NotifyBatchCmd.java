package com.eaio.portal.api.dto;

import java.util.List;

public record NotifyBatchCmd(NotifySendCmd cmd, List<Long> userIds) {
}
