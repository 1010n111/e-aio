DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'eaio_app') THEN
        EXECUTE 'REVOKE UPDATE, DELETE, TRUNCATE ON eaio_audit.audit_event, eaio_audit.audit_login_log, '
             || 'eaio_audit.audit_perm_change, eaio_audit.audit_fin_trail, eaio_audit.audit_chain_root FROM eaio_app';
        EXECUTE 'GRANT SELECT, INSERT ON eaio_audit.audit_event, eaio_audit.audit_login_log, '
             || 'eaio_audit.audit_perm_change, eaio_audit.audit_fin_trail, eaio_audit.audit_chain_root TO eaio_app';
        EXECUTE 'REVOKE UPDATE, DELETE ON eaio_audit.audit_alert FROM eaio_app';
        EXECUTE 'GRANT UPDATE (ack_at, ack_by, ack_status) ON eaio_audit.audit_alert TO eaio_app';
        EXECUTE 'ALTER DEFAULT PRIVILEGES IN SCHEMA eaio_audit GRANT SELECT, INSERT ON TABLES TO eaio_app';
        EXECUTE 'GRANT USAGE ON ALL SEQUENCES IN SCHEMA eaio_audit TO eaio_app';
        EXECUTE 'ALTER DEFAULT PRIVILEGES IN SCHEMA eaio_audit GRANT USAGE ON SEQUENCES TO eaio_app';
    END IF;
END $$;
