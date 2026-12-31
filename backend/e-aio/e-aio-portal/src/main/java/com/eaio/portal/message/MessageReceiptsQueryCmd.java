package com.eaio.portal.message;

public record MessageReceiptsQueryCmd(Long messageId, int pageNum, int pageSize) {
}
