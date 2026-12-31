\set retention_days 180
\set env ON_ERROR_STOP on

BEGIN;

ALTER TABLE eaio_audit.audit_login_log DISABLE TRIGGER trg_audit_login_log_worm;

DO $$
DECLARE
    deleted BIGINT;
    total BIGINT := 0;
    cutoff TIMESTAMPTZ := now() - make_interval(days => :'retention_days'::int);
BEGIN
    LOOP
        DELETE FROM eaio_audit.audit_login_log
        WHERE id IN (
            SELECT id FROM eaio_audit.audit_login_log
             WHERE occurred_at < cutoff
             ORDER BY occurred_at
             LIMIT 10000
        );
        GET DIAGNOSTICS deleted = ROW_COUNT;
        total := total + deleted;
        EXIT WHEN deleted < 10000;
    END LOOP;
    RAISE NOTICE '审计登录日志清理完成：保留天数=%，删除行数=%', :'retention_days', total;
EXCEPTION WHEN OTHERS THEN
    ALTER TABLE eaio_audit.audit_login_log ENABLE TRIGGER trg_audit_login_log_worm;
    RAISE;
END $$;

ALTER TABLE eaio_audit.audit_login_log ENABLE TRIGGER trg_audit_login_log_worm;

COMMIT;
