package com.eaio.audit.api;

public interface AuditSnapshotProvider {
    String objectType();
    Object snapshot(String objectId);
}
