package com.eaio.platform.api.port;

import java.util.Optional;

public interface OrgContextPort {

    Optional<OrgContext> current();

    record OrgContext(long orgId, long userId) {
    }
}
