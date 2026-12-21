package com.eaio.audit.api;

public enum AuditAction {
    LOGIN, LOGOUT, CREATE, UPDATE, DELETE, READ, EXPORT, IMPORT,
    GRANT, REVOKE, SUBMIT, APPROVE, REJECT, ARCHIVE, VERIFY, CONFIG;

    public boolean defaultStrong() {
        return switch (this) {
            case LOGIN, LOGOUT, READ, EXPORT, GRANT, REVOKE, CONFIG -> true;
            default -> false;
        };
    }
}
