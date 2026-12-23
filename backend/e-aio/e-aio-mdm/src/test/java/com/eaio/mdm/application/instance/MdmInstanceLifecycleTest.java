package com.eaio.mdm.application.instance;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.eaio.common.exception.BusinessException;
import com.eaio.mdm.api.MdInstanceStatus;
import com.eaio.mdm.api.MdmErrorCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class MdmInstanceLifecycleTest {

    @Test
    @DisplayName("允许的状态迁移放行")
    void allowsValidTransitions() {
        assertThatCode(() -> MdmInstanceLifecycle.require(MdmInstanceLifecycle.Action.SUBMIT, "DRAFT"))
                .doesNotThrowAnyException();
        assertThatCode(() -> MdmInstanceLifecycle.require(MdmInstanceLifecycle.Action.DISABLE, "ACTIVE"))
                .doesNotThrowAnyException();
        assertThatCode(() -> MdmInstanceLifecycle.require(MdmInstanceLifecycle.Action.ENABLE, "DISABLED"))
                .doesNotThrowAnyException();
        assertThatCode(() -> MdmInstanceLifecycle.require(MdmInstanceLifecycle.Action.ARCHIVE, "DISABLED"))
                .doesNotThrowAnyException();
        assertThatCode(() -> MdmInstanceLifecycle.require(MdmInstanceLifecycle.Action.DELETE, "DRAFT"))
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("非法状态迁移返回 25032")
    void rejectsInvalidTransitions() {
        for (MdInstanceStatus status : MdInstanceStatus.values()) {
            if (status != MdInstanceStatus.DRAFT) {
                assertInvalid(MdmInstanceLifecycle.Action.SUBMIT, status);
                assertInvalid(MdmInstanceLifecycle.Action.DELETE, status);
            }
            if (status != MdInstanceStatus.ACTIVE) {
                assertInvalid(MdmInstanceLifecycle.Action.DISABLE, status);
            }
            if (status != MdInstanceStatus.DISABLED) {
                assertInvalid(MdmInstanceLifecycle.Action.ENABLE, status);
                assertInvalid(MdmInstanceLifecycle.Action.ARCHIVE, status);
            }
        }
    }

    private void assertInvalid(MdmInstanceLifecycle.Action action, MdInstanceStatus status) {
        assertThatThrownBy(() -> MdmInstanceLifecycle.require(action, status.name()))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> org.assertj.core.api.Assertions.assertThat(e.getCode()).isEqualTo(
                                action == MdmInstanceLifecycle.Action.DELETE
                                        ? MdmErrorCode.MDM_INSTANCE_NOT_DELETABLE.getCode()
                                        : MdmErrorCode.MDM_INSTANCE_STATUS_INVALID.getCode()));
    }
}
