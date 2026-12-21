package com.eaio.iam.api;

import com.eaio.iam.api.dto.AccessGrantCmd;

public interface AccessGrantApi {
    long grant(AccessGrantCmd cmd);

    int revoke(String resourceCode, String businessId);
}
