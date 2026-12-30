package com.eaio.oa.kb;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class KbVisibilityPolicyTest {

    @Test
    void ownerCanReadRegardlessOfVisibilityAndStatus() {
        Kb kb = kb(KbVisibilityPolicy.VISIBILITY_PRIVATE, KbVisibilityPolicy.STATUS_DISABLED, 1L, 100L);
        assertThat(KbVisibilityPolicy.canRead(kb, 100L, 1L)).isTrue();
    }

    @Test
    void privateKbHiddenFromOthers() {
        Kb kb = kb(KbVisibilityPolicy.VISIBILITY_PRIVATE, KbVisibilityPolicy.STATUS_ACTIVE, 1L, 100L);
        assertThat(KbVisibilityPolicy.canRead(kb, 200L, 1L)).isFalse();
    }

    @Test
    void orgKbVisibleOnlyToSameOrg() {
        Kb kb = kb(KbVisibilityPolicy.VISIBILITY_ORG, KbVisibilityPolicy.STATUS_ACTIVE, 1L, 100L);
        assertThat(KbVisibilityPolicy.canRead(kb, 200L, 1L)).isTrue();
        assertThat(KbVisibilityPolicy.canRead(kb, 200L, 2L)).isFalse();
        assertThat(KbVisibilityPolicy.canRead(kb, 200L, null)).isFalse();
    }

    @Test
    void publicActiveKbVisibleToAllButDisabledHiddenFromNonOwner() {
        Kb active = kb(KbVisibilityPolicy.VISIBILITY_PUBLIC, KbVisibilityPolicy.STATUS_ACTIVE, 1L, 100L);
        assertThat(KbVisibilityPolicy.canRead(active, 200L, null)).isTrue();
        Kb disabled = kb(KbVisibilityPolicy.VISIBILITY_PUBLIC, KbVisibilityPolicy.STATUS_DISABLED, 1L, 100L);
        assertThat(KbVisibilityPolicy.canRead(disabled, 200L, 1L)).isFalse();
    }

    @Test
    void nullKbIsNotReadable() {
        assertThat(KbVisibilityPolicy.canRead(null, 100L, 1L)).isFalse();
    }

    private static Kb kb(String visibility, String status, Long orgId, Long ownerId) {
        Kb kb = new Kb();
        kb.setVisibility(visibility);
        kb.setStatus(status);
        kb.setOrgId(orgId);
        kb.setOwnerId(ownerId);
        return kb;
    }
}
