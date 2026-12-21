-- 模块：iam（身份与访问管理）— 基线种子数据（设计册 4.5）
-- 幂等：全部 INSERT 以 ON CONFLICT DO NOTHING 结尾；固定字面量 ID，created_by = 0 表示系统。
-- 设计册未指定的种子字段（名称、图标、排序、BUTTON/API 细分、数据权限资源表/列映射）按最小合理值落地，
-- 偏差登记在交付报告。

-- 1) 权限点：7.2 总表 54 条（14 MENU + 32 BUTTON + 8 API）
INSERT INTO eaio_iam.permission
    (id, code, name, perm_type, parent_id, module, resource_code, route_path, icon, sort_order, status, description,
     created_at, created_by)
VALUES
    (1001, 'iam:org:list', '组织管理', 'MENU', NULL, 'iam', NULL, '/iam/org', NULL, 10, 'ENABLED', NULL, now(), 0),
    (1002, 'iam:org:add', '组织新增', 'BUTTON', 1001, 'iam', NULL, NULL, NULL, 10, 'ENABLED', NULL, now(), 0),
    (1003, 'iam:org:up', '组织编辑', 'BUTTON', 1001, 'iam', NULL, NULL, NULL, 20, 'ENABLED', NULL, now(), 0),
    (1004, 'iam:org:del', '组织删除', 'BUTTON', 1001, 'iam', NULL, NULL, NULL, 30, 'ENABLED', NULL, now(), 0),
    (1005, 'iam:org:move', '组织移动', 'BUTTON', 1001, 'iam', NULL, NULL, NULL, 40, 'ENABLED', NULL, now(), 0),
    (1006, 'iam:org:lifecycle', '组织生命周期流转', 'BUTTON', 1001, 'iam', NULL, NULL, NULL, 50, 'ENABLED', NULL, now(), 0),
    (1007, 'iam:user:list', '用户管理', 'MENU', NULL, 'iam', NULL, '/iam/user', NULL, 20, 'ENABLED', NULL, now(), 0),
    (1008, 'iam:user:add', '用户新增', 'BUTTON', 1007, 'iam', NULL, NULL, NULL, 10, 'ENABLED', NULL, now(), 0),
    (1009, 'iam:user:up', '用户编辑', 'BUTTON', 1007, 'iam', NULL, NULL, NULL, 20, 'ENABLED', NULL, now(), 0),
    (1010, 'iam:user:del', '用户删除', 'BUTTON', 1007, 'iam', NULL, NULL, NULL, 30, 'ENABLED', NULL, now(), 0),
    (1011, 'iam:user:disable', '用户停用/启用', 'BUTTON', 1007, 'iam', NULL, NULL, NULL, 40, 'ENABLED', NULL, now(), 0),
    (1012, 'iam:user:resetPwd', '用户重置口令', 'API', 1007, 'iam', NULL, NULL, NULL, 50, 'ENABLED', NULL, now(), 0),
    (1013, 'iam:user:role', '用户角色分配', 'BUTTON', 1007, 'iam', NULL, NULL, NULL, 60, 'ENABLED', NULL, now(), 0),
    (1014, 'iam:user:mfa', '用户 MFA 重置', 'API', 1007, 'iam', NULL, NULL, NULL, 70, 'ENABLED', NULL, now(), 0),
    (1015, 'iam:position:list', '岗位管理', 'MENU', NULL, 'iam', NULL, '/iam/position', NULL, 30, 'ENABLED', NULL, now(), 0),
    (1016, 'iam:position:add', '岗位新增', 'BUTTON', 1015, 'iam', NULL, NULL, NULL, 10, 'ENABLED', NULL, now(), 0),
    (1017, 'iam:position:up', '岗位编辑', 'BUTTON', 1015, 'iam', NULL, NULL, NULL, 20, 'ENABLED', NULL, now(), 0),
    (1018, 'iam:position:del', '岗位删除', 'BUTTON', 1015, 'iam', NULL, NULL, NULL, 30, 'ENABLED', NULL, now(), 0),
    (1019, 'iam:employee:list', '员工档案', 'MENU', NULL, 'iam', NULL, '/iam/employee', NULL, 40, 'ENABLED', NULL, now(), 0),
    (1020, 'iam:employee:up', '员工编辑', 'BUTTON', 1019, 'iam', NULL, NULL, NULL, 10, 'ENABLED', NULL, now(), 0),
    (1021, 'iam:role:list', '角色管理', 'MENU', NULL, 'iam', NULL, '/iam/role', NULL, 50, 'ENABLED', NULL, now(), 0),
    (1022, 'iam:role:add', '角色新增', 'BUTTON', 1021, 'iam', NULL, NULL, NULL, 10, 'ENABLED', NULL, now(), 0),
    (1023, 'iam:role:up', '角色编辑', 'BUTTON', 1021, 'iam', NULL, NULL, NULL, 20, 'ENABLED', NULL, now(), 0),
    (1024, 'iam:role:del', '角色删除', 'BUTTON', 1021, 'iam', NULL, NULL, NULL, 30, 'ENABLED', NULL, now(), 0),
    (1025, 'iam:role:assign', '角色权限分配', 'BUTTON', 1021, 'iam', NULL, NULL, NULL, 40, 'ENABLED', NULL, now(), 0),
    (1026, 'iam:permission:list', '权限点管理', 'MENU', NULL, 'iam', NULL, '/iam/permission', NULL, 60, 'ENABLED', NULL, now(), 0),
    (1027, 'iam:permission:add', '权限点新增', 'BUTTON', 1026, 'iam', NULL, NULL, NULL, 10, 'ENABLED', NULL, now(), 0),
    (1028, 'iam:permission:up', '权限点编辑', 'BUTTON', 1026, 'iam', NULL, NULL, NULL, 20, 'ENABLED', NULL, now(), 0),
    (1029, 'iam:permission:del', '权限点删除', 'BUTTON', 1026, 'iam', NULL, NULL, NULL, 30, 'ENABLED', NULL, now(), 0),
    (1030, 'iam:dataScope:list', '数据范围', 'MENU', NULL, 'iam', NULL, '/iam/dataScope', NULL, 70, 'ENABLED', NULL, now(), 0),
    (1031, 'iam:dataScope:save', '数据范围保存', 'BUTTON', 1030, 'iam', NULL, NULL, NULL, 10, 'ENABLED', NULL, now(), 0),
    (1032, 'iam:dataScope:del', '数据范围删除', 'BUTTON', 1030, 'iam', NULL, NULL, NULL, 20, 'ENABLED', NULL, now(), 0),
    (1033, 'iam:field:list', '字段权限', 'MENU', NULL, 'iam', NULL, '/iam/field', NULL, 80, 'ENABLED', NULL, now(), 0),
    (1034, 'iam:field:save', '字段权限保存', 'BUTTON', 1033, 'iam', NULL, NULL, NULL, 10, 'ENABLED', NULL, now(), 0),
    (1035, 'iam:field:del', '字段权限删除', 'BUTTON', 1033, 'iam', NULL, NULL, NULL, 20, 'ENABLED', NULL, now(), 0),
    (1036, 'iam:abac:list', 'ABAC 策略', 'MENU', NULL, 'iam', NULL, '/iam/abac', NULL, 90, 'ENABLED', NULL, now(), 0),
    (1037, 'iam:abac:add', 'ABAC 策略新增', 'BUTTON', 1036, 'iam', NULL, NULL, NULL, 10, 'ENABLED', NULL, now(), 0),
    (1038, 'iam:abac:up', 'ABAC 策略编辑', 'BUTTON', 1036, 'iam', NULL, NULL, NULL, 20, 'ENABLED', NULL, now(), 0),
    (1039, 'iam:abac:del', 'ABAC 策略删除', 'BUTTON', 1036, 'iam', NULL, NULL, NULL, 30, 'ENABLED', NULL, now(), 0),
    (1040, 'iam:abac:test', 'ABAC 策略试算', 'API', 1036, 'iam', NULL, NULL, NULL, 40, 'ENABLED', NULL, now(), 0),
    (1041, 'iam:sod:list', 'SoD 规则', 'MENU', NULL, 'iam', NULL, '/iam/sod', NULL, 100, 'ENABLED', NULL, now(), 0),
    (1042, 'iam:sod:save', 'SoD 规则保存', 'BUTTON', 1041, 'iam', NULL, NULL, NULL, 10, 'ENABLED', NULL, now(), 0),
    (1043, 'iam:sod:del', 'SoD 规则删除', 'BUTTON', 1041, 'iam', NULL, NULL, NULL, 20, 'ENABLED', NULL, now(), 0),
    (1044, 'iam:sod:exempt', 'SoD 豁免登记', 'BUTTON', 1041, 'iam', NULL, NULL, NULL, 30, 'ENABLED', NULL, now(), 0),
    (1045, 'iam:sod:check', 'SoD 冲突校验', 'API', 1041, 'iam', NULL, NULL, NULL, 40, 'ENABLED', NULL, now(), 0),
    (1046, 'iam:idp:list', '身份源管理', 'MENU', NULL, 'iam', NULL, '/iam/idp', NULL, 110, 'ENABLED', NULL, now(), 0),
    (1047, 'iam:idp:save', '身份源保存', 'BUTTON', 1046, 'iam', NULL, NULL, NULL, 10, 'ENABLED', NULL, now(), 0),
    (1048, 'iam:idp:test', '身份源连通测试', 'API', 1046, 'iam', NULL, NULL, NULL, 20, 'ENABLED', NULL, now(), 0),
    (1049, 'iam:session:list', '会话管理', 'MENU', NULL, 'iam', NULL, '/iam/session', NULL, 120, 'ENABLED', NULL, now(), 0),
    (1050, 'iam:session:revoke', '会话强制下线', 'API', 1049, 'iam', NULL, NULL, NULL, 10, 'ENABLED', NULL, now(), 0),
    (1051, 'iam:contact:list', '通讯录', 'MENU', NULL, 'iam', NULL, '/iam/contact', NULL, 130, 'ENABLED', NULL, now(), 0),
    (1052, 'iam:contact:export', '通讯录导出', 'API', 1051, 'iam', NULL, NULL, NULL, 10, 'ENABLED', NULL, now(), 0),
    (1053, 'iam:event:list', '事件运维', 'MENU', NULL, 'iam', NULL, '/iam/event', NULL, 140, 'ENABLED', NULL, now(), 0),
    (1054, 'iam:event:retry', '事件死信重投', 'API', 1053, 'iam', NULL, NULL, NULL, 10, 'ENABLED', NULL, now(), 0)
ON CONFLICT DO NOTHING;

-- 2) 内置角色（role_type='SYSTEM'，不可删除）
INSERT INTO eaio_iam.role
    (id, code, name, parent_id, inherit_mode, is_template, org_scope_id, role_type, sort_order, status, description,
     created_at, created_by)
VALUES
    (1101, 'SUPER_ADMIN', '超级管理员', NULL, 'NO_INHERIT', false, NULL, 'SYSTEM', 10, 'ENABLED',
     '全部 54 条权限，数据范围 ALL', now(), 0),
    (1102, 'GROUP_ADMIN', '集团管理员', NULL, 'NO_INHERIT', false, NULL, 'SYSTEM', 20, 'ENABLED',
     '集团管理员：组织全树、模板下发、跨公司授权，全部 54 条权限，数据范围 ALL', now(), 0),
    (1103, 'COMPANY_ADMIN', '子公司管理员', NULL, 'NO_INHERIT', false, NULL, 'SYSTEM', 30, 'ENABLED',
     '子公司管理员：44 条权限（排除组织删除/生命周期、权限点写、身份源、事件运维），数据范围 ORG_AND_SUB', now(), 0),
    (1104, 'AUDITOR', '审计员', NULL, 'NO_INHERIT', false, NULL, 'SYSTEM', 40, 'ENABLED',
     '只读审计：14 条菜单查询权限 + iam:sod:check 共 15 条，数据范围 ORG_AND_SUB', now(), 0),
    (1105, 'BUSINESS_USER', '基础业务用户', NULL, 'NO_INHERIT', false, NULL, 'SYSTEM', 50, 'ENABLED',
     '基础业务角色：通讯录查询/导出 2 条，数据范围 SELF', now(), 0)
ON CONFLICT DO NOTHING;

-- 3) 内置角色-权限点（GRANT；幂等依赖固定 ID 与唯一索引）
-- SUPER_ADMIN：全部 54 条
INSERT INTO eaio_iam.role_permission (id, role_id, permission_id, effect, created_at, created_by)
SELECT 2000 + row_number() OVER (ORDER BY p.id), 1101, p.id, 'GRANT', now(), 0
FROM eaio_iam.permission p
WHERE p.code LIKE 'iam:%' AND p.deleted = false
ON CONFLICT DO NOTHING;

-- GROUP_ADMIN：全部 54 条
INSERT INTO eaio_iam.role_permission (id, role_id, permission_id, effect, created_at, created_by)
SELECT 2100 + row_number() OVER (ORDER BY p.id), 1102, p.id, 'GRANT', now(), 0
FROM eaio_iam.permission p
WHERE p.code LIKE 'iam:%' AND p.deleted = false
ON CONFLICT DO NOTHING;

-- COMPANY_ADMIN：44 条（排除 org:del/lifecycle、permission 写、idp、event 共 10 条）
INSERT INTO eaio_iam.role_permission (id, role_id, permission_id, effect, created_at, created_by)
SELECT 2200 + row_number() OVER (ORDER BY p.id), 1103, p.id, 'GRANT', now(), 0
FROM eaio_iam.permission p
WHERE p.code LIKE 'iam:%' AND p.deleted = false
  AND p.code NOT IN (
      'iam:org:del', 'iam:org:lifecycle',
      'iam:permission:add', 'iam:permission:up', 'iam:permission:del',
      'iam:idp:list', 'iam:idp:save', 'iam:idp:test',
      'iam:event:list', 'iam:event:retry')
ON CONFLICT DO NOTHING;

-- AUDITOR：15 条（14 MENU + iam:sod:check）
INSERT INTO eaio_iam.role_permission (id, role_id, permission_id, effect, created_at, created_by)
SELECT 2300 + row_number() OVER (ORDER BY p.id), 1104, p.id, 'GRANT', now(), 0
FROM eaio_iam.permission p
WHERE p.deleted = false
  AND (p.perm_type = 'MENU' OR p.code = 'iam:sod:check')
ON CONFLICT DO NOTHING;

-- BUSINESS_USER：2 条
INSERT INTO eaio_iam.role_permission (id, role_id, permission_id, effect, created_at, created_by)
SELECT 2400 + row_number() OVER (ORDER BY p.id), 1105, p.id, 'GRANT', now(), 0
FROM eaio_iam.permission p
WHERE p.deleted = false AND p.code IN ('iam:contact:list', 'iam:contact:export')
ON CONFLICT DO NOTHING;

-- 4) 数据权限资源白名单（设计册 4.5：iam:user/iam:org/iam:employee/iam:contact）
-- 设计册未指定物理表与列映射：按表真实列落位（sys_user 无 org_id，用户/通讯录落到 user_org；employee 无 org_id）
INSERT INTO eaio_iam.data_scope_resource
    (id, resource_code, table_name, org_column, owner_column, dept_column, max_scope, enabled, description,
     created_at, created_by)
VALUES
    (3001, 'iam:user', 'user_org', 'org_id', 'user_id', NULL, 'ORG_AND_SUB', true,
     '用户查询的数据范围落到 user_org 挂载组织与用户本人', now(), 0),
    (3002, 'iam:org', 'org_node', 'id', NULL, NULL, 'ORG_AND_SUB', true,
     '组织树按节点自身 id 过滤', now(), 0),
    (3003, 'iam:employee', 'employee', NULL, 'user_id', NULL, 'ORG_AND_SUB', true,
     '员工任职无 org_id 列，按本人 user_id 过滤', now(), 0),
    (3004, 'iam:contact', 'user_org', 'org_id', 'user_id', NULL, 'ORG_AND_SUB', true,
     '通讯录只读聚合落到 user_org 的组织与用户列', now(), 0)
ON CONFLICT DO NOTHING;

-- 5) 内置角色默认数据范围规则（设计册 7.3 角色矩阵；4.5 未逐条列出，属补齐项）
INSERT INTO eaio_iam.data_scope_rule
    (id, subject_type, subject_id, resource_code, scope_type, custom_org_ids, effect, priority,
     valid_from, valid_to, description, created_at, created_by)
VALUES
    (3101, 'ROLE', 1101, 'iam:user', 'ALL', NULL, 'ALLOW', 0, NULL, NULL, 'SUPER_ADMIN 默认范围', now(), 0),
    (3102, 'ROLE', 1101, 'iam:org', 'ALL', NULL, 'ALLOW', 0, NULL, NULL, 'SUPER_ADMIN 默认范围', now(), 0),
    (3103, 'ROLE', 1101, 'iam:employee', 'ALL', NULL, 'ALLOW', 0, NULL, NULL, 'SUPER_ADMIN 默认范围', now(), 0),
    (3104, 'ROLE', 1101, 'iam:contact', 'ALL', NULL, 'ALLOW', 0, NULL, NULL, 'SUPER_ADMIN 默认范围', now(), 0),
    (3111, 'ROLE', 1102, 'iam:user', 'ALL', NULL, 'ALLOW', 0, NULL, NULL, 'GROUP_ADMIN 默认范围', now(), 0),
    (3112, 'ROLE', 1102, 'iam:org', 'ALL', NULL, 'ALLOW', 0, NULL, NULL, 'GROUP_ADMIN 默认范围', now(), 0),
    (3113, 'ROLE', 1102, 'iam:employee', 'ALL', NULL, 'ALLOW', 0, NULL, NULL, 'GROUP_ADMIN 默认范围', now(), 0),
    (3114, 'ROLE', 1102, 'iam:contact', 'ALL', NULL, 'ALLOW', 0, NULL, NULL, 'GROUP_ADMIN 默认范围', now(), 0),
    (3121, 'ROLE', 1103, 'iam:user', 'ORG_AND_SUB', NULL, 'ALLOW', 0, NULL, NULL, 'COMPANY_ADMIN 默认范围', now(), 0),
    (3122, 'ROLE', 1103, 'iam:org', 'ORG_AND_SUB', NULL, 'ALLOW', 0, NULL, NULL, 'COMPANY_ADMIN 默认范围', now(), 0),
    (3123, 'ROLE', 1103, 'iam:employee', 'ORG_AND_SUB', NULL, 'ALLOW', 0, NULL, NULL, 'COMPANY_ADMIN 默认范围', now(), 0),
    (3124, 'ROLE', 1103, 'iam:contact', 'ORG_AND_SUB', NULL, 'ALLOW', 0, NULL, NULL, 'COMPANY_ADMIN 默认范围', now(), 0),
    (3131, 'ROLE', 1104, 'iam:user', 'ORG_AND_SUB', NULL, 'ALLOW', 0, NULL, NULL, 'AUDITOR 默认范围', now(), 0),
    (3132, 'ROLE', 1104, 'iam:org', 'ORG_AND_SUB', NULL, 'ALLOW', 0, NULL, NULL, 'AUDITOR 默认范围', now(), 0),
    (3133, 'ROLE', 1104, 'iam:employee', 'ORG_AND_SUB', NULL, 'ALLOW', 0, NULL, NULL, 'AUDITOR 默认范围', now(), 0),
    (3134, 'ROLE', 1104, 'iam:contact', 'ORG_AND_SUB', NULL, 'ALLOW', 0, NULL, NULL, 'AUDITOR 默认范围', now(), 0),
    (3141, 'ROLE', 1105, 'iam:contact', 'SELF', NULL, 'ALLOW', 0, NULL, NULL, 'BUSINESS_USER 默认范围', now(), 0)
ON CONFLICT DO NOTHING;

-- 6) SoD 示例规则（付款制单 vs 付款审批，HIGH，过渡期 enforce=false）
INSERT INTO eaio_iam.sod_rule
    (id, code, name, severity, scope_type, org_id, enforce, status, description, created_at, created_by)
VALUES
    (4001, 'SOD_PAYMENT_CREATE_APPROVE', '付款制单与付款审批互斥', 'HIGH', 'GLOBAL', NULL, false, 'ENABLED',
     '过渡期仅告警不拦截（FR-SEC-12 示例规则）', now(), 0)
ON CONFLICT DO NOTHING;

INSERT INTO eaio_iam.sod_rule_permission
    (id, rule_id, permission_code, mutual_group, created_at, created_by)
VALUES
    (4101, 4001, 'finance:payment:create', 1, now(), 0),
    (4102, 4001, 'finance:payment:approve', 2, now(), 0)
ON CONFLICT DO NOTHING;
