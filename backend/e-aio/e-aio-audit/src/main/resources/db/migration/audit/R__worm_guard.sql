CREATE OR REPLACE FUNCTION eaio_audit.audit_worm_guard()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = pg_catalog, eaio_audit
AS $$
BEGIN
    RAISE EXCEPTION
        '审计记录不可修改或删除（WORM）：%.% 被拒绝（TG_OP=%）',
        TG_TABLE_SCHEMA, TG_TABLE_NAME, TG_OP
        USING ERRCODE = 'P0001',
              HINT = '审计表为 append-only。如需更正，请追加新事件并说明原因，不要改动历史行。';
END;
$$;

COMMENT ON FUNCTION eaio_audit.audit_worm_guard() IS 'WORM 护栏：审计流水表的 UPDATE/DELETE 一律拒绝';
