INSERT INTO eaio_iam.permission
    (id, code, name, perm_type, parent_id, module, resource_code, route_path, icon, sort_order, status, description,
     created_at, created_by)
VALUES
    (1301, 'portal:dir', '门户', 'MENU', NULL, 'portal', NULL, NULL, NULL, 400, 'ENABLED',
     '门户工作台目录：工作台与个人中心为登录即可页面，不建菜单权限节点', now(), 0),
    (1302, 'portal:message:list', '消息中心', 'MENU', 1301, 'portal', NULL, '/portal/message', NULL, 10, 'ENABLED',
     '消息列表/详情/已读/删除（本人）', now(), 0),
    (1303, 'portal:message:receipt', '消息已读回执', 'API', 1302, 'portal', NULL, NULL, NULL, 10, 'ENABLED',
     '查看消息收件人已读回执', now(), 0),
    (1304, 'portal:notify:list', '通知任务', 'MENU', 1301, 'portal', NULL, '/portal/notify', NULL, 20, 'ENABLED',
     '通知任务分页查询', now(), 0),
    (1305, 'portal:notify:send', '通知测试发送', 'BUTTON', 1304, 'portal', NULL, NULL, NULL, 10, 'ENABLED',
     '管理员测试发送通知', now(), 0),
    (1306, 'portal:notify:retry', '通知任务重试', 'BUTTON', 1304, 'portal', NULL, NULL, NULL, 20, 'ENABLED',
     '重试失败通知任务', now(), 0),
    (1307, 'portal:quickEntry:manage', '快捷入口管理', 'BUTTON', 1301, 'portal', NULL, NULL, NULL, 30, 'ENABLED',
     '保存/删除本人快捷入口', now(), 0),
    (1308, 'portal:profile:edit', '个人资料修改', 'BUTTON', 1301, 'portal', NULL, NULL, NULL, 40, 'ENABLED',
     '预留：个人资料修改（iam 补齐 updateProfile 后启用）', now(), 0)
ON CONFLICT DO NOTHING;

INSERT INTO eaio_iam.role_permission (id, role_id, permission_id, effect, created_at, created_by)
SELECT 8400 + row_number() OVER (ORDER BY p.id), 1101, p.id, 'GRANT', now(), 0
FROM eaio_iam.permission p
WHERE p.module = 'portal' AND p.deleted = false
ON CONFLICT DO NOTHING;

INSERT INTO eaio_iam.role_permission (id, role_id, permission_id, effect, created_at, created_by)
SELECT 8500 + row_number() OVER (ORDER BY p.id), 1102, p.id, 'GRANT', now(), 0
FROM eaio_iam.permission p
WHERE p.module = 'portal' AND p.deleted = false
ON CONFLICT DO NOTHING;

INSERT INTO eaio_iam.role_permission (id, role_id, permission_id, effect, created_at, created_by)
SELECT 8600 + row_number() OVER (ORDER BY p.id), 1103, p.id, 'GRANT', now(), 0
FROM eaio_iam.permission p
WHERE p.module = 'portal' AND p.deleted = false
ON CONFLICT DO NOTHING;

INSERT INTO eaio_iam.role_permission (id, role_id, permission_id, effect, created_at, created_by)
SELECT 8700 + row_number() OVER (ORDER BY p.id), 1105, p.id, 'GRANT', now(), 0
FROM eaio_iam.permission p
WHERE p.deleted = false
  AND p.code IN (
      'portal:message:list', 'portal:quickEntry:manage')
ON CONFLICT DO NOTHING;
