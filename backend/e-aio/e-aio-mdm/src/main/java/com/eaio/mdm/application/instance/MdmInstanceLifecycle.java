package com.eaio.mdm.application.instance;

import com.eaio.common.exception.BusinessException;
import com.eaio.mdm.api.MdInstanceStatus;
import com.eaio.mdm.api.MdmErrorCode;

public final class MdmInstanceLifecycle {

    public enum Action { SUBMIT, DISABLE, ENABLE, ARCHIVE, DELETE }

    private MdmInstanceLifecycle() {
    }

    public static void require(Action action, String currentStatus) {
        if (action == Action.DELETE) {
            if (!MdInstanceStatus.DRAFT.name().equals(currentStatus)) {
                throw new BusinessException(MdmErrorCode.MDM_INSTANCE_NOT_DELETABLE);
            }
            return;
        }
        String expected = switch (action) {
            case SUBMIT -> MdInstanceStatus.DRAFT.name();
            case DISABLE -> MdInstanceStatus.ACTIVE.name();
            case ENABLE, ARCHIVE -> MdInstanceStatus.DISABLED.name();
            default -> throw new IllegalArgumentException("unknown action");
        };
        if (!expected.equals(currentStatus)) {
            throw new BusinessException(MdmErrorCode.MDM_INSTANCE_STATUS_INVALID);
        }
    }
}
