CREATE TRIGGER trg_audit_event_worm_row
    BEFORE UPDATE OR DELETE ON eaio_audit.audit_event
    FOR EACH ROW EXECUTE FUNCTION eaio_audit.audit_worm_guard();
