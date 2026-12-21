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

CREATE TRIGGER trg_audit_event_worm
    BEFORE UPDATE OR DELETE ON eaio_audit.audit_event
    FOR EACH STATEMENT EXECUTE FUNCTION eaio_audit.audit_worm_guard();
CREATE TRIGGER trg_audit_login_log_worm
    BEFORE UPDATE OR DELETE ON eaio_audit.audit_login_log
    FOR EACH STATEMENT EXECUTE FUNCTION eaio_audit.audit_worm_guard();
CREATE TRIGGER trg_audit_perm_change_worm
    BEFORE UPDATE OR DELETE ON eaio_audit.audit_perm_change
    FOR EACH STATEMENT EXECUTE FUNCTION eaio_audit.audit_worm_guard();
CREATE TRIGGER trg_audit_fin_trail_worm
    BEFORE UPDATE OR DELETE ON eaio_audit.audit_fin_trail
    FOR EACH STATEMENT EXECUTE FUNCTION eaio_audit.audit_worm_guard();
CREATE TRIGGER trg_audit_chain_root_worm
    BEFORE UPDATE OR DELETE ON eaio_audit.audit_chain_root
    FOR EACH STATEMENT EXECUTE FUNCTION eaio_audit.audit_worm_guard();

CREATE SEQUENCE IF NOT EXISTS eaio_audit.audit_chain_seq START WITH 1 INCREMENT BY 1 NO CYCLE;
CREATE SEQUENCE IF NOT EXISTS eaio_audit.audit_login_seq START WITH 1 INCREMENT BY 1 NO CYCLE;
CREATE SEQUENCE IF NOT EXISTS eaio_audit.audit_perm_seq START WITH 1 INCREMENT BY 1 NO CYCLE;
CREATE SEQUENCE IF NOT EXISTS eaio_audit.audit_fin_seq START WITH 1 INCREMENT BY 1 NO CYCLE;
CREATE SEQUENCE IF NOT EXISTS eaio_audit.audit_alert_seq START WITH 1 INCREMENT BY 1 NO CYCLE;
CREATE SEQUENCE IF NOT EXISTS eaio_audit.audit_event_id_seq START WITH 1 INCREMENT BY 1 NO CYCLE;

COMMENT ON SEQUENCE eaio_audit.audit_chain_seq IS '操作审计链内序号（chain_seq）';
COMMENT ON SEQUENCE eaio_audit.audit_login_seq IS '登录审计链内序号';
COMMENT ON SEQUENCE eaio_audit.audit_perm_seq IS '权限变更审计链内序号';
COMMENT ON SEQUENCE eaio_audit.audit_fin_seq IS '财务审计链内序号';
