
INSERT INTO eaio_platform.param
    (id, param_key, param_level, owner_id, param_value, value_type, param_group, encrypted, builtin, hot_reload, created_by)
VALUES
    (1, 'platform.time.display-zone', 'SYSTEM', 0, 'Asia/Shanghai', 'STRING', 'time', false, true, true, 0),
    (2, 'platform.file.max-size', 'SYSTEM', 0, '52428800', 'INT', 'file', false, true, true, 0),
    (3, 'platform.file.allowed-ext', 'SYSTEM', 0,
        'jpg,jpeg,png,gif,webp,bmp,pdf,doc,docx,xls,xlsx,ppt,pptx,txt,csv,jsonl,zip,7z', 'STRING', 'file', false, true, true, 0),
    (4, 'platform.file.chunk-size', 'SYSTEM', 0, '5242880', 'INT', 'file', false, true, true, 0),
    (5, 'platform.file.local-root', 'SYSTEM', 0, '${user.home}/.eaio/files', 'STRING', 'file', false, true, false, 0),
    (6, 'platform.file.session-ttl-hours', 'SYSTEM', 0, '24', 'INT', 'file', false, true, true, 0),
    (11, 'platform.file.session-retain-days', 'SYSTEM', 0, '7', 'INT', 'file', false, true, true, 0),
    (12, 'platform.file.orphan-retain-days', 'SYSTEM', 0, '7', 'INT', 'file', false, true, true, 0),
    (13, 'platform.file.purge-days', 'SYSTEM', 0, '30', 'INT', 'file', false, true, true, 0),
    (7, 'platform.excel.atomic-max-rows', 'SYSTEM', 0, '20000', 'INT', 'excel', false, true, true, 0),
    (8, 'platform.excel.max-import-rows', 'SYSTEM', 0, '200000', 'INT', 'excel', false, true, true, 0),
    (9, 'platform.excel.max-export-rows', 'SYSTEM', 0, '1000000', 'INT', 'excel', false, true, true, 0),
    (10, 'platform.excel.error-max', 'SYSTEM', 0, '1000', 'INT', 'excel', false, true, true, 0)
ON CONFLICT DO NOTHING;

INSERT INTO eaio_platform.alert_rule
    (id, rule_code, rule_name, metric_key, operator, threshold, duration_seconds, severity, silence_seconds,
     notify_site, enabled, builtin, created_by)
VALUES
    (71, 'job.failure', '任务连续失败', 'platform.job.failure', 'GTE', 3, 0, 'CRITICAL', 1800, true, true, true, 0),
    (72, 'event.dead-letter', '事件死信', 'platform.event.dead-letter', 'GT', 0, 0, 'CRITICAL', 1800, true, true, true, 0),
    (73, 'cache.degraded', '缓存降级', 'platform.cache.degraded', 'GT', 0, 60, 'WARN', 1800, true, true, true, 0)
ON CONFLICT DO NOTHING;

INSERT INTO eaio_platform.notify_template
    (id, template_code, template_name, channel, title_template, content_template, variables_json, status, builtin,
     remark, created_by)
VALUES
    (74, 'platform.job.failed', '任务失败通知', 'SITE', '任务失败：${jobCode}',
        '任务 ${jobCode} 连续失败 ${failCount} 次', '{"jobCode":true,"failCount":true}'::jsonb, 'ENABLED', true,
        '平台内置任务失败通知', 0),
    (75, 'platform.alert.raised', '告警通知', 'SITE', '告警：${ruleName}',
        '告警 ${ruleName}，当前值 ${metricValue}', '{"ruleName":true,"metricValue":true}'::jsonb, 'ENABLED', true,
        '平台内置告警通知', 0)
ON CONFLICT DO NOTHING;

INSERT INTO eaio_platform.dict_type
    (id, type_code, type_name, status, builtin, remark, created_by)
VALUES
    (21, 'platform_param_level', '参数级别', 'ENABLED', true, '参数中心的分级（P1 册 3.1.1）', 0),
    (22, 'platform_job_trigger_type', '任务触发方式', 'ENABLED', true, '定时任务的触发来源（P1 册 3.4）', 0),
    (23, 'platform_excel_task_status', 'Excel 任务状态', 'ENABLED', true, '导入导出任务的状态机（P1 册 3.5）', 0),
    (24, 'platform_alert_severity', '告警级别', 'ENABLED', true, '告警规则的严重级别（P1 册 3.8）', 0)
ON CONFLICT DO NOTHING;

INSERT INTO eaio_platform.dict_item
    (id, type_code, item_value, item_label, sort_no, status, is_default, created_by)
VALUES
    (31, 'platform_param_level', 'SYSTEM', '系统级', 10, 'ENABLED', false, 0),
    (32, 'platform_param_level', 'ORG', '组织级', 20, 'ENABLED', false, 0),
    (33, 'platform_param_level', 'USER', '用户级', 30, 'ENABLED', false, 0),
    (34, 'platform_job_trigger_type', 'CRON', '定时触发', 10, 'ENABLED', false, 0),
    (35, 'platform_job_trigger_type', 'MANUAL', '手动触发', 20, 'ENABLED', false, 0),
    (36, 'platform_job_trigger_type', 'RETRY', '失败重试', 30, 'ENABLED', false, 0),
    (37, 'platform_excel_task_status', 'PENDING', '待执行', 10, 'ENABLED', false, 0),
    (38, 'platform_excel_task_status', 'RUNNING', '执行中', 20, 'ENABLED', false, 0),
    (39, 'platform_excel_task_status', 'SUCCESS', '成功', 30, 'ENABLED', false, 0),
    (40, 'platform_excel_task_status', 'PARTIAL', '部分成功', 40, 'ENABLED', false, 0),
    (41, 'platform_excel_task_status', 'FAILED', '失败', 50, 'ENABLED', false, 0),
    (42, 'platform_excel_task_status', 'CANCELLED', '已取消', 60, 'ENABLED', false, 0),
    (43, 'platform_alert_severity', 'INFO', '提示', 10, 'ENABLED', false, 0),
    (44, 'platform_alert_severity', 'WARN', '警告', 20, 'ENABLED', false, 0),
    (45, 'platform_alert_severity', 'CRITICAL', '严重', 30, 'ENABLED', false, 0)
ON CONFLICT DO NOTHING;

INSERT INTO eaio_platform.job
    (id, job_code, job_name, handler_code, cron, enabled, timeout_seconds, retry_max, backoff_seconds,
     allow_concurrent, remark, created_by)
VALUES
    (51, 'platform.job.log.clean', '任务运行日志清理', 'platform.job.log.clean', '0 0 3 * * *',
        true, 300, 3, 30, false, '删除超保留天数的 job_run，并把疑似实例宕机的 RUNNING 行置 FAILED（3.4.7）', 0),
    (52, 'platform.file.session.expire', '分片上传会话过期清理', 'platform.file.session.expire', '0 */10 * * * *',
        true, 300, 3, 30, false, '过期分片会话置 EXPIRED 并删分片文件（4.3.6）', 0),
    (53, 'platform.file.orphan.clean', '孤儿文件清理', 'platform.file.orphan.clean', '0 30 3 * * *',
        true, 300, 3, 30, false, '无 file_binding 且超期的 file 软删，再超期物理删（4.3.8）', 0),
    (54, 'platform.event.retry', '事件投递重试扫描', 'platform.event.retry', '*/30 * * * * *',
        true, 300, 0, 30, false, '重投 event_delivery；重投类任务不重试自己，避免重试风暴（3.4.7）', 0),
    (55, 'platform.alert.evaluate', '告警规则评估', 'platform.alert.evaluate', '0 * * * * *',
        true, 300, 3, 30, false, '按 alert_rule 评估指标并触发告警（3.7）', 0),
    (56, 'platform.notice.publish.scan', '定时公告发布扫描', 'platform.notice.publish.scan', '0 * * * * *',
        true, 300, 3, 30, false, '到点的定时公告由 DRAFT 置 PUBLISHED（3.8）', 0)
ON CONFLICT DO NOTHING;

INSERT INTO eaio_platform.param
    (id, param_key, param_level, owner_id, param_value, value_type, param_group, encrypted, builtin, hot_reload, created_by)
VALUES
    (61, 'platform.event.retry-max', 'SYSTEM', 0, '5', 'INT', 'event', false, true, true, 0),
    (62, 'platform.event.retry-backoff-seconds', 'SYSTEM', 0, '30', 'INT', 'event', false, true, true, 0),
    (63, 'platform.event.delivery-retain-days', 'SYSTEM', 0, '7', 'INT', 'event', false, true, true, 0),
    (64, 'platform.job.alert.fail-threshold', 'SYSTEM', 0, '3', 'INT', 'job', false, true, true, 0)
ON CONFLICT DO NOTHING;
