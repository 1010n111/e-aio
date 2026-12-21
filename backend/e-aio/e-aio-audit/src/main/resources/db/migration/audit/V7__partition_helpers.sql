CREATE OR REPLACE FUNCTION eaio_audit.create_month_partition(p_month DATE)
RETURNS TEXT
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = pg_catalog, eaio_audit
AS $$
DECLARE
    start_at TIMESTAMPTZ := date_trunc('month', p_month)::TIMESTAMPTZ;
    end_at TIMESTAMPTZ := (date_trunc('month', p_month) + interval '1 month')::TIMESTAMPTZ;
    suffix TEXT := to_char(p_month, 'YYYYMM');
    part_name TEXT := format('eaio_audit.audit_event_p%s', suffix);
BEGIN
    EXECUTE format(
        'CREATE TABLE IF NOT EXISTS %s PARTITION OF eaio_audit.audit_event FOR VALUES FROM (%L) TO (%L)',
        part_name, start_at, end_at);
    RETURN part_name;
END;
$$;

COMMENT ON FUNCTION eaio_audit.create_month_partition(DATE) IS '确保 audit_event 指定月份分区存在';
