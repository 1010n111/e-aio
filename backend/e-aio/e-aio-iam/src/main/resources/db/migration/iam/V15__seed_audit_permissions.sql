-- 模块：iam — 审计模块（P1-5）权限点与数据范围种子（设计册 P1-5 7.4）
-- 幂等：全部 INSERT 以 ON CONFLICT DO NOTHING 结尾；固定字面量 ID，created_by = 0 表示系统。

-- 1) 审计权限点：14 条（7.4）
INSERT INTO eaio_iam.permission
    (id, code, name, perm_type, parent_id, module, resource_code, route_path, icon, sort_order, status, description,
     created_at, created_by)
VALUES
    (1055, 'audit:event:list', '审计检索', 'MENU', NULL, 'audit', NULL, '/audit/event', NULL, 150, 'ENABLED',
     '审计事件多维检索', now(), 0),
    (1056, 'audit:event:detail', '审计明细', 'BUTTON', 1055, 'audit', NULL, NULL, NULL, 10, 'ENABLED',
     '审计事件明细查看', now(), 0),
    (1057, 'audit:event:export', '审计导出', 'BUTTON', 1055, 'audit', NULL, NULL, NULL, 20, 'ENABLED',
     '审计事件导出', now(), 0),
    (1058, 'audit:login:list', '登录日志', 'MENU', NULL, 'audit', NULL, '/audit/login', NULL, 160, 'ENABLED',
     '登录/登出/认证失败日志', now(), 0),
    (1059, 'audit:perm:list', '权限变更', 'MENU', NULL, 'audit', NULL, '/audit/perm', NULL, 170, 'ENABLED',
     '权限变更审计', now(), 0),
    (1060, 'audit:fin:list', '财务轨迹', 'MENU', NULL, 'audit', NULL, '/audit/fin', NULL, 180, 'ENABLED',
     '财务专项审计轨迹', now(), 0),
    (1061, 'audit:chain:verify', '链校验', 'BUTTON', 1055, 'audit', NULL, NULL, NULL, 30, 'ENABLED',
     '哈希链校验与解冻', now(), 0),
    (1062, 'audit:chain:root', '校验根', 'BUTTON', 1055, 'audit', NULL, NULL, NULL, 40, 'ENABLED',
     '哈希链校验根查看', now(), 0),
    (1063, 'audit:proof:export', '举证导出', 'BUTTON', 1055, 'audit', NULL, NULL, NULL, 50, 'ENABLED',
     '第三方举证包导出', now(), 0),
    (1064, 'audit:archive:list', '归档台账', 'MENU', NULL, 'audit', NULL, '/audit/archive', NULL, 190, 'ENABLED',
     '审计归档台账', now(), 0),
    (1065, 'audit:alert:rule', '告警规则', 'MENU', NULL, 'audit', NULL, '/audit/alert-rule', NULL, 200, 'ENABLED',
     '审计告警规则管理', now(), 0),
    (1066, 'audit:alert:list', '告警列表', 'BUTTON', 1065, 'audit', NULL, NULL, NULL, 10, 'ENABLED',
     '审计告警查看', now(), 0),
    (1067, 'audit:alert:ack', '告警确认', 'BUTTON', 1065, 'audit', NULL, NULL, NULL, 20, 'ENABLED',
     '审计告警确认', now(), 0),
    (1068, 'audit:query:all', '超级审计查询', 'API', 1055, 'audit', NULL, NULL, NULL, 60, 'ENABLED',
     '跳过数据范围收窄的全集团审计查询（每次留痕）', now(), 0)
ON CONFLICT DO NOTHING;

-- 2) 数据权限资源：audit_event 可按 org_id/operator_id 收窄
INSERT INTO eaio_iam.data_scope_resource
    (id, resource_code, table_name, org_column, owner_column, dept_column, max_scope, enabled, description,
     created_at, created_by)
VALUES
    (3005, 'audit_event', 'audit_event', 'org_id', 'operator_id', NULL, 'ORG_AND_SUB', true,
     '审计事件按所属组织/操作人收窄', now(), 0)
ON CONFLICT DO NOTHING;

-- 3) 内置角色默认数据范围（与 V14 角色矩阵同向）
INSERT INTO eaio_iam.data_scope_rule
    (id, subject_type, subject_id, resource_code, scope_type, custom_org_ids, effect, priority,
     valid_from, valid_to, description, created_at, created_by)
VALUES
    (3151, 'ROLE', 1101, 'audit_event', 'ALL', NULL, 'ALLOW', 0, NULL, NULL, 'SUPER_ADMIN 审计全集团范围', now(), 0),
    (3152, 'ROLE', 1102, 'audit_event', 'ALL', NULL, 'ALLOW', 0, NULL, NULL, 'GROUP_ADMIN 审计全集团范围', now(), 0),
    (3153, 'ROLE', 1103, 'audit_event', 'ORG_AND_SUB', NULL, 'ALLOW', 0, NULL, NULL,
     'COMPANY_ADMIN 审计本公司及下级范围', now(), 0),
    (3154, 'ROLE', 1104, 'audit_event', 'ORG_AND_SUB', NULL, 'ALLOW', 0, NULL, NULL,
     'AUDITOR 审计本公司及下级范围', now(), 0)
ON CONFLICT DO NOTHING;

-- 4) 角色-权限点：SUPER_ADMIN / GROUP_ADMIN 全部 14 条
INSERT INTO eaio_iam.role_permission (id, role_id, permission_id, effect, created_at, created_by)
SELECT 5000 + row_number() OVER (ORDER BY p.id), 1101, p.id, 'GRANT', now(), 0
FROM eaio_iam.permission p
WHERE p.code LIKE 'audit:%' AND p.deleted = false
ON CONFLICT DO NOTHING;

INSERT INTO eaio_iam.role_permission (id, role_id, permission_id, effect, created_at, created_by)
SELECT 5100 + row_number() OVER (ORDER BY p.id), 1102, p.id, 'GRANT', now(), 0
FROM eaio_iam.permission p
WHERE p.code LIKE 'audit:%' AND p.deleted = false
ON CONFLICT DO NOTHING;

-- COMPANY_ADMIN：检索/查询/导出/告警查看确认，不含链校验、举证导出、告警规则与 query:all
INSERT INTO eaio_iam.role_permission (id, role_id, permission_id, effect, created_at, created_by)
SELECT 5200 + row_number() OVER (ORDER BY p.id), 1103, p.id, 'GRANT', now(), 0
FROM eaio_iam.permission p
WHERE p.deleted = false
  AND p.code IN (
      'audit:event:list', 'audit:event:detail', 'audit:event:export',
      'audit:login:list', 'audit:perm:list', 'audit:fin:list',
      'audit:chain:root', 'audit:archive:list', 'audit:alert:list', 'audit:alert:ack')
ON CONFLICT DO NOTHING;

-- AUDITOR：审计只读/校验/举证/告警确认，不含告警规则与 query:all
INSERT INTO eaio_iam.role_permission (id, role_id, permission_id, effect, created_at, created_by)
SELECT 5300 + row_number() OVER (ORDER BY p.id), 1104, p.id, 'GRANT', now(), 0
FROM eaio_iam.permission p
WHERE p.deleted = false
  AND p.code IN (
      'audit:event:list', 'audit:event:detail', 'audit:event:export',
      'audit:login:list', 'audit:perm:list', 'audit:fin:list',
      'audit:chain:verify', 'audit:chain:root', 'audit:proof:export',
      'audit:archive:list', 'audit:alert:list', 'audit:alert:ack')
ON CONFLICT DO NOTHING;
