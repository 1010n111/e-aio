package com.eaio.oa.kb;

public final class KbVisibilityPolicy {

    public static final String VISIBILITY_PRIVATE = "PRIVATE";
    public static final String VISIBILITY_ORG = "ORG";
    public static final String VISIBILITY_PUBLIC = "PUBLIC";
    public static final String STATUS_ACTIVE = "ACTIVE";
    public static final String STATUS_DISABLED = "DISABLED";

    private KbVisibilityPolicy() {
    }

    public static boolean canRead(Kb kb, long userId, Long orgId) {
        if (kb == null) {
            return false;
        }
        if (userId == kb.getOwnerId()) {
            return true;
        }
        if (STATUS_DISABLED.equals(kb.getStatus())) {
            return false;
        }
        String visibility = kb.getVisibility();
        if (VISIBILITY_PUBLIC.equals(visibility)) {
            return true;
        }
        if (VISIBILITY_ORG.equals(visibility)) {
            return orgId != null && orgId.equals(kb.getOrgId());
        }
        return false;
    }

    public static boolean isActive(Kb kb) {
        return kb != null && STATUS_ACTIVE.equals(kb.getStatus());
    }
}
