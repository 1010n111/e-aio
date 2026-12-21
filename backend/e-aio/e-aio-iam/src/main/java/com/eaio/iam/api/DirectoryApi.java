package com.eaio.iam.api;

import java.util.List;

public interface DirectoryApi {
    List<Long> listUserIdsByRole(String roleCode, long orgId, boolean includeChildren);

    List<Long> listUserIdsByPositionLevel(long orgId, boolean includeChildren, short minLevel);

    short getUserPositionLevel(long userId);

    Long getUserPrimaryOrgId(long userId);
}
