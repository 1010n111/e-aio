DO $$
DECLARE
    i INTEGER;
    month_start DATE;
    month_end DATE;
    suffix TEXT;
BEGIN
    FOR i IN 0..3 LOOP
        month_start := date_trunc('month', CURRENT_DATE)::DATE + make_interval(months => i);
        month_end := month_start + interval '1 month';
        suffix := to_char(month_start, 'YYYYMM');
        EXECUTE format(
            'CREATE TABLE IF NOT EXISTS eaio_audit.audit_event_p%s PARTITION OF eaio_audit.audit_event FOR VALUES FROM (%L) TO (%L)',
            suffix, month_start::timestamptz, month_end::timestamptz);
        EXECUTE format('COMMENT ON TABLE eaio_audit.audit_event_p%s IS %L', suffix,
            'audit_event 月分区 ' || suffix);
    END LOOP;
    CREATE TABLE IF NOT EXISTS eaio_audit.audit_event_p_default PARTITION OF eaio_audit.audit_event DEFAULT;
END $$;
