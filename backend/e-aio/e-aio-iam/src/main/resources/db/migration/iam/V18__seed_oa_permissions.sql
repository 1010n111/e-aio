INSERT INTO eaio_iam.permission
    (id, code, name, perm_type, parent_id, module, resource_code, route_path, icon, sort_order, status, description,
     created_at, created_by)
VALUES
    (1201, 'oa:todo:list', '待办中心', 'MENU', NULL, 'oa', NULL, '/oa/todo', NULL, 300, 'ENABLED',
     '待办中心页/列表', now(), 0),
    (1202, 'oa:todo:create', '外部待办写入', 'API', 1201, 'oa', NULL, NULL, NULL, 10, 'ENABLED',
     '外部待办写入', now(), 0),
    (1203, 'oa:todo:complete', '完成待办', 'BUTTON', 1201, 'oa', NULL, NULL, NULL, 20, 'ENABLED',
     '完成待办', now(), 0),
    (1204, 'oa:todo:cancel', '取消待办', 'BUTTON', 1201, 'oa', NULL, NULL, NULL, 30, 'ENABLED',
     '取消待办', now(), 0),
    (1205, 'oa:schedule:list', '日程', 'MENU', NULL, 'oa', NULL, '/oa/schedule', NULL, 310, 'ENABLED',
     '日程页/列表/日历', now(), 0),
    (1206, 'oa:schedule:create', '新建日程', 'BUTTON', 1205, 'oa', NULL, NULL, NULL, 10, 'ENABLED',
     '新建日程', now(), 0),
    (1207, 'oa:schedule:edit', '编辑日程', 'BUTTON', 1205, 'oa', NULL, NULL, NULL, 20, 'ENABLED',
     '编辑日程', now(), 0),
    (1208, 'oa:schedule:delete', '删除日程', 'BUTTON', 1205, 'oa', NULL, NULL, NULL, 30, 'ENABLED',
     '删除日程', now(), 0),
    (1209, 'oa:schedule:respond', '响应邀请', 'BUTTON', 1205, 'oa', NULL, NULL, NULL, 40, 'ENABLED',
     '参与者响应邀请', now(), 0),
    (1214, 'oa:meeting:list', '会议', 'MENU', NULL, 'oa', NULL, '/oa/meeting', NULL, 320, 'ENABLED',
     '会议页/列表/时间线', now(), 0),
    (1210, 'oa:meetingRoom:list', '会议室列表', 'API', 1214, 'oa', NULL, NULL, NULL, 10, 'ENABLED',
     '会议室列表', now(), 0),
    (1211, 'oa:meetingRoom:create', '新增会议室', 'BUTTON', 1214, 'oa', NULL, NULL, NULL, 20, 'ENABLED',
     '新增会议室', now(), 0),
    (1212, 'oa:meetingRoom:edit', '修改会议室', 'BUTTON', 1214, 'oa', NULL, NULL, NULL, 30, 'ENABLED',
     '修改会议室', now(), 0),
    (1213, 'oa:meetingRoom:delete', '删除会议室', 'BUTTON', 1214, 'oa', NULL, NULL, NULL, 40, 'ENABLED',
     '删除会议室', now(), 0),
    (1215, 'oa:meeting:book', '预定会议室', 'BUTTON', 1214, 'oa', NULL, NULL, NULL, 50, 'ENABLED',
     '预定会议室', now(), 0),
    (1216, 'oa:meeting:cancel', '取消预定', 'BUTTON', 1214, 'oa', NULL, NULL, NULL, 60, 'ENABLED',
     '取消预定', now(), 0),
    (1217, 'oa:meeting:minutes', '会议纪要', 'BUTTON', 1214, 'oa', NULL, NULL, NULL, 70, 'ENABLED',
     '保存/发布会议纪要', now(), 0),
    (1218, 'oa:doc:list', '文档', 'MENU', NULL, 'oa', NULL, '/oa/doc', NULL, 330, 'ENABLED',
     '文档页/列表', now(), 0),
    (1219, 'oa:doc:read', '文档详情', 'API', 1218, 'oa', NULL, NULL, NULL, 10, 'ENABLED',
     '文档详情/版本列表', now(), 0),
    (1220, 'oa:doc:create', '新建文档', 'BUTTON', 1218, 'oa', NULL, NULL, NULL, 20, 'ENABLED',
     '新建文档', now(), 0),
    (1221, 'oa:doc:edit', '编辑文档', 'BUTTON', 1218, 'oa', NULL, NULL, NULL, 30, 'ENABLED',
     '编辑/恢复版本', now(), 0),
    (1222, 'oa:doc:upload', '上传新版本', 'BUTTON', 1218, 'oa', NULL, NULL, NULL, 40, 'ENABLED',
     '上传新版本', now(), 0),
    (1223, 'oa:doc:permission', '文档授权', 'BUTTON', 1218, 'oa', NULL, NULL, NULL, 50, 'ENABLED',
     '授权/撤销/查看授权', now(), 0),
    (1224, 'oa:doc:download', '下载文档', 'BUTTON', 1218, 'oa', NULL, NULL, NULL, 60, 'ENABLED',
     '获取下载地址', now(), 0),
    (1225, 'oa:doc:delete', '删除文档', 'BUTTON', 1218, 'oa', NULL, NULL, NULL, 70, 'ENABLED',
     '删除文档', now(), 0),
    (1226, 'oa:kb:list', '知识库', 'MENU', NULL, 'oa', NULL, '/oa/kb', NULL, 340, 'ENABLED',
     '知识库页/列表/分类树', now(), 0),
    (1227, 'oa:kb:create', '新建知识库', 'BUTTON', 1226, 'oa', NULL, NULL, NULL, 10, 'ENABLED',
     '新建知识库', now(), 0),
    (1228, 'oa:kb:edit', '编辑知识库', 'BUTTON', 1226, 'oa', NULL, NULL, NULL, 20, 'ENABLED',
     '编辑/启停知识库/维护分类', now(), 0),
    (1229, 'oa:kbArticle:list', '文章列表', 'API', 1226, 'oa', NULL, NULL, NULL, 30, 'ENABLED',
     '文章列表/检索', now(), 0),
    (1230, 'oa:kbArticle:read', '文章详情', 'API', 1226, 'oa', NULL, NULL, NULL, 40, 'ENABLED',
     '文章详情', now(), 0),
    (1231, 'oa:kbArticle:create', '新建文章', 'BUTTON', 1226, 'oa', NULL, NULL, NULL, 50, 'ENABLED',
     '新建文章', now(), 0),
    (1232, 'oa:kbArticle:edit', '编辑文章', 'BUTTON', 1226, 'oa', NULL, NULL, NULL, 60, 'ENABLED',
     '编辑文章', now(), 0),
    (1233, 'oa:kbArticle:publish', '发布文章', 'BUTTON', 1226, 'oa', NULL, NULL, NULL, 70, 'ENABLED',
     '发布文章', now(), 0),
    (1234, 'oa:kbArticle:archive', '归档文章', 'BUTTON', 1226, 'oa', NULL, NULL, NULL, 80, 'ENABLED',
     '归档文章', now(), 0),
    (1235, 'oa:kbArticle:delete', '删除文章', 'BUTTON', 1226, 'oa', NULL, NULL, NULL, 90, 'ENABLED',
     '删除文章', now(), 0),
    (1236, 'oa:message:list', '消息', 'MENU', NULL, 'oa', NULL, '/oa/message', NULL, 350, 'ENABLED',
     '消息页/会话列表/消息/已读', now(), 0),
    (1237, 'oa:message:send', '发送消息', 'BUTTON', 1236, 'oa', NULL, NULL, NULL, 10, 'ENABLED',
     '发送消息', now(), 0),
    (1238, 'oa:message:group', '建群', 'BUTTON', 1236, 'oa', NULL, NULL, NULL, 20, 'ENABLED',
     '创建群聊', now(), 0)
ON CONFLICT DO NOTHING;

INSERT INTO eaio_iam.permission
    (id, code, name, perm_type, parent_id, module, resource_code, route_path, icon, sort_order, status, description,
     created_at, created_by)
VALUES
    (1239, 'platform:notice:list', '公告', 'MENU', NULL, 'platform', NULL, '/platform/notice', NULL, 360, 'ENABLED',
     '协同办公公告入口（复用 platform 公告）', now(), 0)
ON CONFLICT DO NOTHING;

INSERT INTO eaio_iam.role_permission (id, role_id, permission_id, effect, created_at, created_by)
SELECT 8000 + row_number() OVER (ORDER BY p.id), 1101, p.id, 'GRANT', now(), 0
FROM eaio_iam.permission p
WHERE p.deleted = false AND (p.module = 'oa' OR p.code IN ('platform:notice:list', 'iam:contact:list'))
ON CONFLICT DO NOTHING;

INSERT INTO eaio_iam.role_permission (id, role_id, permission_id, effect, created_at, created_by)
SELECT 8100 + row_number() OVER (ORDER BY p.id), 1102, p.id, 'GRANT', now(), 0
FROM eaio_iam.permission p
WHERE p.deleted = false AND (p.module = 'oa' OR p.code IN ('platform:notice:list', 'iam:contact:list'))
ON CONFLICT DO NOTHING;

INSERT INTO eaio_iam.role_permission (id, role_id, permission_id, effect, created_at, created_by)
SELECT 8200 + row_number() OVER (ORDER BY p.id), 1103, p.id, 'GRANT', now(), 0
FROM eaio_iam.permission p
WHERE p.deleted = false AND (p.module = 'oa' OR p.code IN ('platform:notice:list', 'iam:contact:list'))
ON CONFLICT DO NOTHING;

INSERT INTO eaio_iam.role_permission (id, role_id, permission_id, effect, created_at, created_by)
SELECT 8300 + row_number() OVER (ORDER BY p.id), 1105, p.id, 'GRANT', now(), 0
FROM eaio_iam.permission p
WHERE p.deleted = false
  AND p.code IN (
      'oa:todo:list', 'oa:todo:complete', 'oa:todo:cancel',
      'oa:schedule:list', 'oa:schedule:create', 'oa:schedule:edit', 'oa:schedule:delete', 'oa:schedule:respond',
      'oa:meeting:list', 'oa:meetingRoom:list', 'oa:meeting:book', 'oa:meeting:cancel', 'oa:meeting:minutes',
      'oa:doc:list', 'oa:doc:read', 'oa:doc:create', 'oa:doc:edit', 'oa:doc:upload', 'oa:doc:permission',
      'oa:doc:download', 'oa:doc:delete',
      'oa:kb:list', 'oa:kbArticle:list', 'oa:kbArticle:read', 'oa:kbArticle:create', 'oa:kbArticle:edit',
      'oa:kbArticle:publish', 'oa:kbArticle:archive', 'oa:kbArticle:delete',
      'oa:message:list', 'oa:message:send', 'oa:message:group',
      'platform:notice:list', 'iam:contact:list')
ON CONFLICT DO NOTHING;
