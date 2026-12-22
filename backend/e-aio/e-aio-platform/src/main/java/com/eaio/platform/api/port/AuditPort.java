package com.eaio.platform.api.port;

import com.eaio.platform.api.dto.AuditRecord;

public interface AuditPort {

    void record(AuditRecord record);
}
