INSERT INTO eaio_audit.audit_alert_rule
    (id, rule_code, rule_name, enabled, level, scope, match_expr, window_seconds, threshold,
     notify_channel, notify_target, builtin, remark, created_by)
VALUES
    (1, 'AUDIT_EXPORT_BURST', '短时间大量导出', TRUE, 3, 'ALL',
     'event.action == ''EXPORT'' && count(window=300s) > 20', 300, 20, 'SITE', NULL, TRUE,
     '异常导出行为（批量窃取数据的典型特征）', 0),
    (2, 'AUDIT_OFFHOURS_GRANT', '非工作时间权限变更', TRUE, 2, 'PERM:GLOBAL',
     'event.action in [''GRANT'',''REVOKE''] && hourOfDay(occurredAt,''Asia/Shanghai'') in [0,1,2,3,4,5,22,23]',
     NULL, NULL, 'SITE', NULL, TRUE, '非工作时间授权（内部威胁特征）', 0),
    (3, 'AUDIT_WRITE_FAILURE', '审计写入失败率', TRUE, 3, 'GLOBAL',
     'event.module == ''audit'' && metric(''writeFailureRate'', window=300s) > 0.01', 300, 1, 'SITE', NULL, TRUE,
     '审计自身写入失败：审计完整性降级，必须立刻处理', 0),
    (4, 'AUDIT_QUEUE_BACKLOG', '审计队列积压', TRUE, 3, 'GLOBAL',
     'metric(''queueBacklog'') > 5000', NULL, 5000, 'SITE', NULL, TRUE,
     '队列积压说明落库跟不上（DB 慢/锁等待/归档占用）', 0),
    (5, 'AUDIT_DEFAULT_PARTITION', '审计落入默认分区', TRUE, 2, 'GLOBAL',
     'metric(''defaultPartitionRows'') > 0', NULL, 0, 'SITE', NULL, TRUE,
     '分区预建任务未生效，需检查 audit.partition.maintain', 0),
    (6, 'AUDIT_FIN_AMOUNT_MISMATCH', '财务轨迹金额与明细不一致', TRUE, 2, 'FIN:GLOBAL',
     'metric(''finAmountMismatch'', window=3600s) > 0', 3600, 0, 'SITE', NULL, TRUE,
     'amount 与 detail.totalAmount 不一致', 0),
    (7, 'AUDIT_OVERBROAD_QUERY', '超范围审计查询', TRUE, 1, 'ALL',
     'event.action == ''READ'' && event.objectType == ''audit_event'' && count(window=3600s) > 50', 3600, 50,
     'SITE', NULL, TRUE, '超级审计员频繁开上帝视角', 0)
ON CONFLICT (rule_code) WHERE deleted = FALSE DO NOTHING;
