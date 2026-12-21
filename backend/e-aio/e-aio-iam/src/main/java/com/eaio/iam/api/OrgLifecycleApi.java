package com.eaio.iam.api;

import com.eaio.iam.api.dto.OrgDeregisterPreviewDTO;
import com.eaio.iam.api.dto.OrgLifecycleDTO;

public interface OrgLifecycleApi {
    OrgLifecycleDTO transition(long nodeId, String targetState, String reason);
    OrgDeregisterPreviewDTO deregisterPreview(long nodeId);
}
