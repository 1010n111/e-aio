CREATE INDEX IF NOT EXISTS idx_audit_event_failure_time
    ON eaio_audit.audit_event (result, occurred_at DESC)
    WHERE result = 'FAILURE';

CREATE INDEX IF NOT EXISTS idx_audit_alert_notify
    ON eaio_audit.audit_alert (notify_status, created_at)
    WHERE notify_status IN ('PENDING', 'FAILED');

CREATE INDEX IF NOT EXISTS idx_audit_alert_open_created
    ON eaio_audit.audit_alert (created_at)
    WHERE ack_status = 'OPEN';

CREATE INDEX IF NOT EXISTS idx_audit_chain_root_verified
    ON eaio_audit.audit_chain_root (chain_key, to_seq DESC)
    WHERE verified = TRUE;
