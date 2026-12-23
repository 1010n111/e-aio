INSERT INTO eaio_iam.permission
    (id, code, name, perm_type, parent_id, module, resource_code, route_path, icon, sort_order, status, description,
     created_at, created_by)
VALUES
    (1118, 'mdm:type:list', '主数据类型', 'MENU', NULL, 'mdm', NULL, '/mdm/type', NULL, 260, 'ENABLED',
     '主数据类型页/菜单', now(), 0),
    (1119, 'mdm:type:view', '类型详情', 'API', 1118, 'mdm', NULL, NULL, NULL, 10, 'ENABLED',
     '类型详情', now(), 0),
    (1120, 'mdm:type:add', '新增类型', 'BUTTON', 1118, 'mdm', NULL, NULL, NULL, 20, 'ENABLED',
     '新增类型', now(), 0),
    (1121, 'mdm:type:up', '修改/停用/启用类型', 'BUTTON', 1118, 'mdm', NULL, NULL, NULL, 30, 'ENABLED',
     '修改/停用/启用类型', now(), 0),
    (1122, 'mdm:type:del', '删除类型', 'BUTTON', 1118, 'mdm', NULL, NULL, NULL, 40, 'ENABLED',
     '删除类型', now(), 0),
    (1123, 'mdm:attribute:list', '属性列表', 'API', 1118, 'mdm', NULL, NULL, NULL, 50, 'ENABLED',
     '属性列表', now(), 0),
    (1124, 'mdm:attribute:add', '新增属性', 'BUTTON', 1118, 'mdm', NULL, NULL, NULL, 60, 'ENABLED',
     '新增属性', now(), 0),
    (1125, 'mdm:attribute:up', '修改属性', 'BUTTON', 1118, 'mdm', NULL, NULL, NULL, 70, 'ENABLED',
     '修改属性', now(), 0),
    (1126, 'mdm:attribute:del', '删除属性', 'BUTTON', 1118, 'mdm', NULL, NULL, NULL, 80, 'ENABLED',
     '删除属性', now(), 0),
    (1127, 'mdm:category:list', '分类树', 'API', 1118, 'mdm', NULL, NULL, NULL, 90, 'ENABLED',
     '分类树', now(), 0),
    (1128, 'mdm:category:add', '新增分类', 'BUTTON', 1118, 'mdm', NULL, NULL, NULL, 100, 'ENABLED',
     '新增分类', now(), 0),
    (1129, 'mdm:category:up', '修改分类', 'BUTTON', 1118, 'mdm', NULL, NULL, NULL, 110, 'ENABLED',
     '修改分类', now(), 0),
    (1130, 'mdm:category:del', '删除分类', 'BUTTON', 1118, 'mdm', NULL, NULL, NULL, 120, 'ENABLED',
     '删除分类', now(), 0),
    (1131, 'mdm:code:view', '查看编码规则', 'API', 1118, 'mdm', NULL, NULL, NULL, 130, 'ENABLED',
     '查看编码规则', now(), 0),
    (1132, 'mdm:code:save', '保存编码规则', 'BUTTON', 1118, 'mdm', NULL, NULL, NULL, 140, 'ENABLED',
     '保存编码规则', now(), 0),
    (1133, 'mdm:instance:list', '主数据实例', 'MENU', NULL, 'mdm', NULL, '/mdm/instance', NULL, 270, 'ENABLED',
     '主数据实例页/菜单', now(), 0),
    (1134, 'mdm:instance:view', '实例详情/历史', 'API', 1133, 'mdm', NULL, NULL, NULL, 10, 'ENABLED',
     '实例详情/历史', now(), 0),
    (1135, 'mdm:instance:add', '新增实例', 'BUTTON', 1133, 'mdm', NULL, NULL, NULL, 20, 'ENABLED',
     '新增实例', now(), 0),
    (1136, 'mdm:instance:up', '修改实例', 'BUTTON', 1133, 'mdm', NULL, NULL, NULL, 30, 'ENABLED',
     '修改实例', now(), 0),
    (1137, 'mdm:instance:del', '删除草稿实例', 'BUTTON', 1133, 'mdm', NULL, NULL, NULL, 40, 'ENABLED',
     '删除草稿实例', now(), 0),
    (1138, 'mdm:instance:submit', '提交实例', 'BUTTON', 1133, 'mdm', NULL, NULL, NULL, 50, 'ENABLED',
     '提交实例（审批/生效）', now(), 0),
    (1139, 'mdm:instance:disable', '停用实例', 'BUTTON', 1133, 'mdm', NULL, NULL, NULL, 60, 'ENABLED',
     '停用实例', now(), 0),
    (1140, 'mdm:instance:enable', '启用实例', 'BUTTON', 1133, 'mdm', NULL, NULL, NULL, 70, 'ENABLED',
     '启用实例', now(), 0),
    (1141, 'mdm:instance:archive', '归档实例', 'BUTTON', 1133, 'mdm', NULL, NULL, NULL, 80, 'ENABLED',
     '归档实例', now(), 0),
    (1142, 'mdm:instance:merge', '合并实例', 'BUTTON', 1133, 'mdm', NULL, NULL, NULL, 90, 'ENABLED',
     '合并实例', now(), 0),
    (1143, 'mdm:change:list', '变更申请', 'MENU', NULL, 'mdm', NULL, '/mdm/change', NULL, 280, 'ENABLED',
     '变更申请列表/菜单', now(), 0),
    (1144, 'mdm:change:view', '变更详情', 'API', 1143, 'mdm', NULL, NULL, NULL, 10, 'ENABLED',
     '变更详情', now(), 0),
    (1145, 'mdm:change:withdraw', '撤回变更申请', 'BUTTON', 1143, 'mdm', NULL, NULL, NULL, 20, 'ENABLED',
     '撤回变更申请', now(), 0),
    (1146, 'mdm:dedup:detect', '查重检测', 'BUTTON', 1133, 'mdm', NULL, NULL, NULL, 100, 'ENABLED',
     '查重检测', now(), 0),
    (1147, 'mdm:quality:report', '基础质量报告', 'BUTTON', 1133, 'mdm', NULL, NULL, NULL, 110, 'ENABLED',
     '基础质量报告', now(), 0),
    (1148, 'mdm:feed:pull', '分发拉取/确认', 'API', 1133, 'mdm', NULL, NULL, NULL, 120, 'ENABLED',
     '分发拉取/确认（仅 integration）', now(), 0)
ON CONFLICT DO NOTHING;

INSERT INTO eaio_iam.role_permission (id, role_id, permission_id, effect, created_at, created_by)
SELECT 7000 + row_number() OVER (ORDER BY p.id), 1101, p.id, 'GRANT', now(), 0
FROM eaio_iam.permission p
WHERE p.module = 'mdm' AND p.deleted = false
ON CONFLICT DO NOTHING;

INSERT INTO eaio_iam.role_permission (id, role_id, permission_id, effect, created_at, created_by)
SELECT 7100 + row_number() OVER (ORDER BY p.id), 1102, p.id, 'GRANT', now(), 0
FROM eaio_iam.permission p
WHERE p.module = 'mdm' AND p.deleted = false
ON CONFLICT DO NOTHING;

INSERT INTO eaio_iam.role_permission (id, role_id, permission_id, effect, created_at, created_by)
SELECT 7200 + row_number() OVER (ORDER BY p.id), 1103, p.id, 'GRANT', now(), 0
FROM eaio_iam.permission p
WHERE p.module = 'mdm' AND p.deleted = false
ON CONFLICT DO NOTHING;

INSERT INTO eaio_iam.role_permission (id, role_id, permission_id, effect, created_at, created_by)
SELECT 7300 + row_number() OVER (ORDER BY p.id), 1105, p.id, 'GRANT', now(), 0
FROM eaio_iam.permission p
WHERE p.deleted = false
  AND p.code IN (
      'mdm:type:list', 'mdm:type:view', 'mdm:attribute:list', 'mdm:category:list', 'mdm:code:view',
      'mdm:instance:list', 'mdm:instance:view', 'mdm:instance:add', 'mdm:instance:up',
      'mdm:instance:del', 'mdm:instance:submit', 'mdm:instance:disable', 'mdm:instance:enable',
      'mdm:instance:archive', 'mdm:instance:merge', 'mdm:dedup:detect', 'mdm:quality:report',
      'mdm:change:list', 'mdm:change:view', 'mdm:change:withdraw')
ON CONFLICT DO NOTHING;
