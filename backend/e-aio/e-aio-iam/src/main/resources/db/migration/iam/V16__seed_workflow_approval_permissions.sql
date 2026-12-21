-- 模块：iam — workflow + approval（P1-6）权限点与菜单种子（设计册 P1-6 7.3）
-- 幂等：全部 INSERT 以 ON CONFLICT DO NOTHING 结尾；固定字面量 ID，created_by = 0 表示系统。

-- 1) 权限点：workflow 29 条 + approval 20 条
INSERT INTO eaio_iam.permission
    (id, code, name, perm_type, parent_id, module, resource_code, route_path, icon, sort_order, status, description,
     created_at, created_by)
VALUES
    (1069, 'workflow:definition:list', '流程定义', 'MENU', NULL, 'workflow', NULL, '/workflow/definition', NULL, 210, 'ENABLED',
     '流程定义页/分页/版本列表', now(), 0),
    (1070, 'workflow:definition:query', '流程定义详情', 'API', 1069, 'workflow', NULL, NULL, NULL, 10, 'ENABLED',
     '定义详情/版本对比', now(), 0),
    (1071, 'workflow:definition:save', '流程定义保存', 'BUTTON', 1069, 'workflow', NULL, NULL, NULL, 20, 'ENABLED',
     '新建/保存草稿/复制版本', now(), 0),
    (1072, 'workflow:definition:publish', '流程定义发布', 'BUTTON', 1069, 'workflow', NULL, NULL, NULL, 30, 'ENABLED',
     '发布定义', now(), 0),
    (1073, 'workflow:definition:state', '流程定义状态', 'BUTTON', 1069, 'workflow', NULL, NULL, NULL, 40, 'ENABLED',
     '停用/启用/归档', now(), 0),
    (1074, 'workflow:definition:del', '流程定义删除', 'BUTTON', 1069, 'workflow', NULL, NULL, NULL, 50, 'ENABLED',
     '删除草稿', now(), 0),
    (1075, 'workflow:instance:list', '流程实例', 'MENU', NULL, 'workflow', NULL, '/workflow/instance', NULL, 220, 'ENABLED',
     '流程实例页/分页', now(), 0),
    (1076, 'workflow:instance:query', '流程实例详情', 'API', 1075, 'workflow', NULL, NULL, NULL, 10, 'ENABLED',
     '实例详情/时间线/表单数据', now(), 0),
    (1077, 'workflow:instance:start', '发起流程', 'BUTTON', 1075, 'workflow', NULL, NULL, NULL, 20, 'ENABLED',
     '发起通用流程', now(), 0),
    (1078, 'workflow:instance:suspend', '挂起流程', 'BUTTON', 1075, 'workflow', NULL, NULL, NULL, 30, 'ENABLED',
     '挂起流程实例', now(), 0),
    (1079, 'workflow:instance:resume', '恢复流程', 'BUTTON', 1075, 'workflow', NULL, NULL, NULL, 40, 'ENABLED',
     '恢复流程实例', now(), 0),
    (1080, 'workflow:instance:terminate', '终止流程', 'BUTTON', 1075, 'workflow', NULL, NULL, NULL, 50, 'ENABLED',
     '终止流程实例', now(), 0),
    (1081, 'workflow:instance:withdraw', '撤回流程', 'BUTTON', 1075, 'workflow', NULL, NULL, NULL, 60, 'ENABLED',
     '撤回流程实例', now(), 0),
    (1082, 'workflow:instance:all', '流程实例全部', 'API', 1075, 'workflow', NULL, NULL, NULL, 70, 'ENABLED',
     '查看全部实例（按组织子树过滤）', now(), 0),
    (1083, 'workflow:task:list', '流程待办', 'API', 1075, 'workflow', NULL, NULL, NULL, 80, 'ENABLED',
     '待办列表/任务详情/按实例任务', now(), 0),
    (1084, 'workflow:task:done', '流程已办', 'API', 1075, 'workflow', NULL, NULL, NULL, 90, 'ENABLED',
     '已办列表', now(), 0),
    (1085, 'workflow:task:complete', '流程任务处理', 'BUTTON', 1075, 'workflow', NULL, NULL, NULL, 100, 'ENABLED',
     '通用流程任务同意/驳回', now(), 0),
    (1086, 'workflow:task:transfer', '流程任务转办', 'BUTTON', 1075, 'workflow', NULL, NULL, NULL, 110, 'ENABLED',
     '转办', now(), 0),
    (1087, 'workflow:task:addsign', '流程任务加签', 'BUTTON', 1075, 'workflow', NULL, NULL, NULL, 120, 'ENABLED',
     '加签', now(), 0),
    (1088, 'workflow:task:urge', '流程任务催办', 'BUTTON', 1075, 'workflow', NULL, NULL, NULL, 130, 'ENABLED',
     '催办', now(), 0),
    (1089, 'workflow:task:all', '流程任务全部', 'API', 1075, 'workflow', NULL, NULL, NULL, 140, 'ENABLED',
     '查看全部任务', now(), 0),
    (1090, 'workflow:form:list', '表单模板', 'MENU', NULL, 'workflow', NULL, '/workflow/form', NULL, 230, 'ENABLED',
     '表单模板页/分页', now(), 0),
    (1091, 'workflow:form:query', '表单模板详情', 'API', 1090, 'workflow', NULL, NULL, NULL, 10, 'ENABLED',
     '模板详情/校验/数据读取', now(), 0),
    (1092, 'workflow:form:save', '表单模板保存', 'BUTTON', 1090, 'workflow', NULL, NULL, NULL, 20, 'ENABLED',
     '保存表单模板', now(), 0),
    (1093, 'workflow:form:publish', '表单模板发布', 'BUTTON', 1090, 'workflow', NULL, NULL, NULL, 30, 'ENABLED',
     '发布表单模板', now(), 0),
    (1094, 'workflow:form:archive', '表单模板归档', 'BUTTON', 1090, 'workflow', NULL, NULL, NULL, 40, 'ENABLED',
     '归档表单模板', now(), 0),
    (1095, 'workflow:stats:view', '流程统计', 'MENU', NULL, 'workflow', NULL, '/workflow/stats', NULL, 240, 'ENABLED',
     '流程统计', now(), 0),
    (1096, 'workflow:event:list', '流程事件列表', 'API', 1069, 'workflow', NULL, NULL, NULL, 60, 'ENABLED',
     '发件箱分页', now(), 0),
    (1097, 'workflow:event:retry', '流程事件重投', 'BUTTON', 1069, 'workflow', NULL, NULL, NULL, 70, 'ENABLED',
     '死信重投', now(), 0),
    (1098, 'approval:task:list', '审批中心', 'MENU', NULL, 'approval', NULL, '/approval/center', NULL, 250, 'ENABLED',
     '审批中心/待办列表', now(), 0),
    (1099, 'approval:submit', '提交审批', 'BUTTON', 1098, 'approval', NULL, NULL, NULL, 10, 'ENABLED',
     '提交审批（直接 REST；业务页通常走内部 API）', now(), 0),
    (1100, 'approval:task:done', '审批已办', 'API', 1098, 'approval', NULL, NULL, NULL, 20, 'ENABLED',
     '已办列表', now(), 0),
    (1101, 'approval:task:approve', '审批同意', 'BUTTON', 1098, 'approval', NULL, NULL, NULL, 30, 'ENABLED',
     '同意', now(), 0),
    (1102, 'approval:task:reject', '审批驳回', 'BUTTON', 1098, 'approval', NULL, NULL, NULL, 40, 'ENABLED',
     '驳回', now(), 0),
    (1103, 'approval:task:transfer', '审批转办', 'BUTTON', 1098, 'approval', NULL, NULL, NULL, 50, 'ENABLED',
     '转办', now(), 0),
    (1104, 'approval:task:addsign', '审批加签', 'BUTTON', 1098, 'approval', NULL, NULL, NULL, 60, 'ENABLED',
     '加签', now(), 0),
    (1105, 'approval:task:urge', '审批催办', 'BUTTON', 1098, 'approval', NULL, NULL, NULL, 70, 'ENABLED',
     '催办', now(), 0),
    (1106, 'approval:task:all', '审批任务全部', 'API', 1098, 'approval', NULL, NULL, NULL, 80, 'ENABLED',
     '查看全部待办/已办', now(), 0),
    (1107, 'approval:instance:list', '我发起的', 'MENU', NULL, 'approval', NULL, '/approval/instance', NULL, 260, 'ENABLED',
     '我发起的', now(), 0),
    (1108, 'approval:instance:detail', '审批实例详情', 'API', 1107, 'approval', NULL, NULL, NULL, 10, 'ENABLED',
     '详情/时间线', now(), 0),
    (1109, 'approval:instance:withdraw', '审批实例撤回', 'BUTTON', 1107, 'approval', NULL, NULL, NULL, 20, 'ENABLED',
     '撤回', now(), 0),
    (1110, 'approval:instance:all', '审批实例全部', 'API', 1107, 'approval', NULL, NULL, NULL, 30, 'ENABLED',
     '查看全部审批实例', now(), 0),
    (1111, 'approval:record:list', '审批记录', 'API', 1107, 'approval', NULL, NULL, NULL, 40, 'ENABLED',
     '审批记录分页', now(), 0),
    (1112, 'approval:rule:list', '审批规则', 'MENU', NULL, 'approval', NULL, '/approval/rule', NULL, 270, 'ENABLED',
     '审批规则页/分页', now(), 0),
    (1113, 'approval:rule:save', '审批规则保存', 'BUTTON', 1112, 'approval', NULL, NULL, NULL, 10, 'ENABLED',
     '保存规则', now(), 0),
    (1114, 'approval:rule:del', '审批规则删除', 'BUTTON', 1112, 'approval', NULL, NULL, NULL, 20, 'ENABLED',
     '删除规则', now(), 0),
    (1115, 'approval:stats:view', '审批统计', 'MENU', NULL, 'approval', NULL, '/approval/stats', NULL, 280, 'ENABLED',
     '审批统计', now(), 0),
    (1116, 'approval:event:list', '审批事件列表', 'API', 1098, 'approval', NULL, NULL, NULL, 90, 'ENABLED',
     '发件箱分页', now(), 0),
    (1117, 'approval:event:retry', '审批事件重投', 'BUTTON', 1098, 'approval', NULL, NULL, NULL, 100, 'ENABLED',
     '死信重投', now(), 0)
ON CONFLICT DO NOTHING;

-- 2) 角色-权限点：SUPER_ADMIN / GROUP_ADMIN / COMPANY_ADMIN 全部 49 条
INSERT INTO eaio_iam.role_permission (id, role_id, permission_id, effect, created_at, created_by)
SELECT 6000 + row_number() OVER (ORDER BY p.id), 1101, p.id, 'GRANT', now(), 0
FROM eaio_iam.permission p
WHERE (p.code LIKE 'workflow:%' OR p.code LIKE 'approval:%') AND p.deleted = false
ON CONFLICT DO NOTHING;

INSERT INTO eaio_iam.role_permission (id, role_id, permission_id, effect, created_at, created_by)
SELECT 6100 + row_number() OVER (ORDER BY p.id), 1102, p.id, 'GRANT', now(), 0
FROM eaio_iam.permission p
WHERE (p.code LIKE 'workflow:%' OR p.code LIKE 'approval:%') AND p.deleted = false
ON CONFLICT DO NOTHING;

INSERT INTO eaio_iam.role_permission (id, role_id, permission_id, effect, created_at, created_by)
SELECT 6200 + row_number() OVER (ORDER BY p.id), 1103, p.id, 'GRANT', now(), 0
FROM eaio_iam.permission p
WHERE (p.code LIKE 'workflow:%' OR p.code LIKE 'approval:%') AND p.deleted = false
ON CONFLICT DO NOTHING;

-- 3) BUSINESS_USER：流程与审批运行时权限（不含定义/表单/规则管理与全部视图）
INSERT INTO eaio_iam.role_permission (id, role_id, permission_id, effect, created_at, created_by)
SELECT 6300 + row_number() OVER (ORDER BY p.id), 1105, p.id, 'GRANT', now(), 0
FROM eaio_iam.permission p
WHERE p.deleted = false
  AND p.code IN (
      'workflow:instance:list', 'workflow:instance:query', 'workflow:instance:start',
      'workflow:instance:withdraw', 'workflow:task:list', 'workflow:task:done',
      'workflow:task:complete', 'workflow:task:transfer', 'workflow:task:addsign',
      'workflow:task:urge', 'workflow:form:list', 'workflow:form:query',
      'approval:submit', 'approval:task:list', 'approval:task:done',
      'approval:task:approve', 'approval:task:reject', 'approval:task:transfer',
      'approval:task:addsign', 'approval:task:urge', 'approval:instance:list',
      'approval:instance:detail', 'approval:instance:withdraw', 'approval:record:list')
ON CONFLICT DO NOTHING;
