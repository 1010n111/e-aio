INSERT INTO eaio_audit.audit_query_preset
    (id, preset_code, preset_name, preset_type, preset_json, owner_user_id, org_id, shared, sort_order, created_by)
VALUES
    (1, 'FAILED_OPS_7D', '近 7 天失败操作', 'QUERY',
     '{"rangeDays":7,"result":"FAILURE","sortBy":"occurred_at","sortOrder":"DESC"}'::jsonb, NULL, 0, TRUE, 10, 0),
    (2, 'PERM_CHANGES_30D', '近 30 天权限变更', 'QUERY',
     '{"rangeDays":30,"actions":["GRANT","REVOKE"],"modules":["iam"],"sortBy":"occurred_at","sortOrder":"DESC"}'::jsonb,
     NULL, 0, TRUE, 20, 0),
    (3, 'FIN_LARGE_AMOUNT_30D', '近 30 天大额财务操作', 'QUERY',
     '{"rangeDays":30,"modules":["finance","fund"],"minAmount":1000000,"sortBy":"occurred_at","sortOrder":"DESC"}'::jsonb,
     NULL, 0, TRUE, 30, 0)
ON CONFLICT (preset_code, owner_user_id) WHERE deleted = FALSE DO NOTHING;
