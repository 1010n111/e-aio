import {
  page, btn, tag, textAction, more, rowActions, field, input, select, textarea, check,
  switchControl, banner, inlineNote, filterBar, cardFoot, stateBlock, listStateViews,
  dataTable, modal, drawer, modalFoot, cellEntity, code, icon, esc,
} from './lib.mjs';
import { listScreen, actionBtn } from './screen.mjs';

const saveModal = (state, title, sub, body, { size = 'lg', save = '保存', cancel = '取消', danger = false, extra = '' } = {}) =>
  modal(state, { title, sub, size, body, foot: modalFoot(cancel, save, { danger, extra }) });

const confirmModal = (state, title, sub, message, confirmLabel, danger = true) =>
  modal(state, {
    title,
    sub,
    size: 'sm',
    body: banner('warn', message),
    foot: `${btn('取消', { href: '?state=default' })}${btn(confirmLabel, { variant: danger ? 'danger' : 'primary', href: '?state=default' })}`,
  });

const switchField = (label, on = true, hint = '', name = '') => `<div class="field field--full">
  <span class="field__label">${label}</span>
  <div class="row">${switchControl(on, name || label)}<span class="field__hint" style="margin-top:0">${hint}</span></div>
</div>`;

const treeCell = (name, sub, { open = false, leaf = false, indent = 0, badge = '' } = {}) => `<span class="tree-cell${indent ? ' tree-cell--child' : ''}">
  ${leaf ? '<span class="tree-spacer"></span>' : `<button type="button" class="tree-toggle${open ? ' is-open' : ''}" aria-label="${open ? '收起' : '展开'}${esc(name)}" aria-expanded="${open}">${icon('chevron-right', 14)}</button>`}
  <span class="tree-name"><strong>${esc(name)}</strong>${sub ? `<small>${esc(sub)}</small>` : ''}</span>
  ${badge || ''}
</span>`;

/* ============ 身份与权限 ============ */

function orgPage() {
  const orgs = [
    ['集团总部', 'org_hq', '128 人', 0],
    ['战略投资部', 'org_strategy', '12 人', 1],
    ['研发中心', 'org_rd', '64 人', 1],
    ['平台架构部', 'org_rd_platform', '18 人', 2],
    ['业务研发部', 'org_rd_biz', '32 人', 2],
    ['测试与质量部', 'org_rd_qa', '14 人', 2],
    ['财务部', 'org_fin', '16 人', 1],
    ['人力资源部', 'org_hr', '14 人', 1],
    ['市场部', 'org_mkt', '22 人', 1],
  ];
  const tree = `<div class="sub-list" role="list" aria-label="组织树">
    ${orgs.map((o, i) => `<button type="button" class="sub-item${i === 0 ? ' is-active' : ''}" role="listitem" aria-current="${i === 0 ? 'true' : 'false'}" style="padding-left:${12 + o[3] * 14}px">
      <span class="sub-item__top"><span class="sub-item__name">${o[0]}</span>${tag(o[2], 'plain')}</span>
      <span class="sub-item__code">${o[1]}</span>
    </button>`).join('\n    ')}
  </div>`;

  const aside = `<section class="card split__aside" aria-label="组织树">
    <div class="card__head">
      <div class="card__title">组织树<span class="count">9</span></div>
      <div class="card__tools">${btn('', { iconName: 'plus', href: '?state=type-form', cls: 'el-button--small is-circle', attrs: 'aria-label="新增组织" title="新增组织"' })}${btn('', { iconName: 'chevron-right', href: '?state=type-form', cls: 'el-button--small is-circle', attrs: 'aria-label="展开全部" title="展开全部"' })}</div>
    </div>
    <div class="card__body">
      <div class="field sub-search">
        ${input({ placeholder: '搜索组织名称或编码', iconName: 'search', attrs: 'aria-label="搜索组织"' })}
      </div>
      ${tree}
    </div>
  </section>`;

  const cols = [
    { label: '姓名' },
    { label: '所属部门' },
    { label: '手机号' },
    { label: '账号状态' },
    { label: '操作', cls: 'col-actions' },
  ];
  const members = [
    ['陈序', '平台架构部', '138****2041', '正常', 'ok'],
    ['周亦', '平台架构部', '139****1182', '正常', 'ok'],
    ['林知远', '平台架构部', '136****6620', '正常', 'ok'],
    ['沈知微', '业务研发部', '137****9034', '正常', 'ok'],
    ['苏晚', '业务研发部', '135****4407', '待激活', 'warn'],
  ];
  const rows = members.map((m) => [
    cellEntity({ name: m[0], sub: m[2], avatar: m[0].slice(0, 1) }),
    m[1],
    `<span class="mono">${m[2]}</span>`,
    tag(m[3], m[4]),
    rowActions(textAction('编辑', '?state=edit', { iconName: 'pencil' }), more([
      { label: '调整部门', href: '?state=assign', iconName: 'users' },
      '-',
      { label: '移出本组织', href: '?state=force', danger: true, iconName: 'trash' },
    ])),
  ]);

  const right = `<section class="card" aria-label="总部成员">
    <div class="card__head">
      <div>
        <div class="card__title">集团总部<span class="count">5</span>${tag('根组织', 'plain')}</div>
        <div class="card__sub">组织编码 <span class="mono">org_hq</span> · 负责人 林知远 · 创建于 2025-03-12</div>
      </div>
      <div class="card__tools">${btn('新增子组织', { iconName: 'plus', size: 'sm', href: '?state=type-form' })}${btn('添加成员', { iconName: 'users', size: 'sm', variant: 'primary', href: '?state=assign' })}</div>
    </div>
    ${filterBar([
      field('姓名', input({ placeholder: '输入姓名或手机号', iconName: 'search', attrs: 'aria-label="姓名"' })),
      field('账号状态', select({ options: ['全部', '正常', '待激活', '锁定'], attrs: 'aria-label="账号状态"' })),
    ].join(''), 'iam-org.html')}
    <div class="table-wrap">${dataTable(cols, rows, { caption: '集团总部成员' })}</div>
    ${cardFoot(5, { page: 1, pageSize: 5 })}
  </section>`;

  const overlays = `${saveModal('edit', '编辑组织', '集团总部 · org_hq', `<div class="form-grid">
  ${field('组织名称', input({ value: '集团总部', attrs: 'aria-label="组织名称"' }), { required: true })}
  ${field('组织编码', input({ value: 'org_hq', mono: true, attrs: 'aria-label="组织编码"' }), { required: true, hint: '用于权限与数据范围判定，创建后不可修改。' })}
  ${field('上级组织', select({ options: ['无（根组织）', '集团总部'], attrs: 'aria-label="上级组织"' }))}
  ${field('负责人', select({ options: ['林知远', '苏晚', '周亦'], attrs: 'aria-label="负责人"' }))}
  ${field('排序', input({ type: 'number', value: '1', attrs: 'aria-label="排序"' }))}
  ${field('联系电话', input({ placeholder: '选填，区号-号码', attrs: 'aria-label="联系电话"' }))}
  ${field('组织描述', textarea({ placeholder: '说明该组织的职责范围' }), { full: true })}
  ${switchField('启用组织', true, '停用后该组织成员将无法登录')}
</div>`, { size: 'md' })}
${saveModal('type-form', '新增组织', '新组织将继承所选上级组织的数据范围。', `<div class="form-grid">
  ${field('组织名称', input({ placeholder: '如：数据智能部', attrs: 'aria-label="组织名称"' }), { required: true })}
  ${field('组织编码', input({ placeholder: '自动按编码规则生成 org_xxx', mono: true, attrs: 'aria-label="组织编码"' }), { required: true })}
  ${field('上级组织', select({ options: ['集团总部', '研发中心', '财务部'], attrs: 'aria-label="上级组织"' }), { required: true })}
  ${field('负责人', select({ options: ['暂不指定', '林知远', '苏晚'], attrs: 'aria-label="负责人"' }))}
  ${field('排序', input({ type: 'number', value: '10', attrs: 'aria-label="排序"' }))}
  ${field('组织描述', textarea({ placeholder: '选填' }), { full: true })}
</div>`, { size: 'md' })}
${saveModal('assign', '调整部门 / 添加成员', '选择要将用户加入的组织，可同时勾选多个。', `<div class="form-grid">
  ${field('用户', input({ value: '陈序（chenxu@example.com）', attrs: 'readonly aria-label="用户"', disabled: true }), { full: true })}
  ${field('当前组织', input({ value: '平台架构部', attrs: 'readonly aria-label="当前组织"', disabled: true }))}
  ${field('目标组织', select({ options: ['集团总部（当前）', '研发中心', '数据智能部'], attrs: 'aria-label="目标组织"' }), { required: true })}
  ${field('职位', input({ placeholder: '如：高级工程师', attrs: 'aria-label="职位"' }))}
  ${check('同步更新该用户的主部门', true)}
  ${check('保留原组织的兼职关系', true)}
</div>`, { size: 'md', save: '确认调整' })}
${confirmModal('force', '移出组织', '陈序 · 集团总部', '移出后该用户将失去本组织关联的默认数据范围，但其角色与权限不会自动变更。', '确认移出')}`;

  return page({
    file: 'iam-org.html',
    active: 'iam-org',
    title: '组织管理',
    kicker: 'IAM · ORGANIZATIONS',
    desc: '维护组织树与成员归属；组织层级决定数据范围与审批路径的默认继承。',
    actions: btn('新增组织', { variant: 'primary', iconName: 'plus', href: '?state=type-form' }),
    crumb: [{ label: '首页', href: 'home.html' }, { label: '身份与权限' }, { label: '组织管理' }],
    body: `<div data-view="content"><div class="split">${aside}${right}</div></div>
${overlays}
${listStateViews({ cols, file: 'iam-org.html', entity: '组织成员', emptyTitle: '该组织暂无成员', emptyDesc: '添加成员或调整成员部门后，将在这里展示组织成员列表。', emptyHref: '?state=assign' })}`,
    states: 'default, loading, empty, error, noresult, edit, type-form, assign, force',
  });
}

function userPage() {
  const cols = [
    { label: '姓名' },
    { label: '账号 / 邮箱' },
    { label: '所属组织', cls: 'hide-lg' },
    { label: '角色', cls: 'hide-md' },
    { label: '状态' },
    { label: '最近登录', cls: 'hide-lg' },
    { label: '操作', cls: 'col-actions' },
  ];
  const users = [
    ['林知远', 'linzhiyuan', '总经办', '超级管理员 · 审计管理员', '正常', 'ok', '2026-12-21 09:42', '2026-12-21 09:42'],
    ['苏晚', 'suwan', '财务部', '财务主管', '正常', 'ok', '2026-12-21 08:55'],
    ['周亦', 'zhouyi', '平台架构部', '研发经理', '正常', 'ok', '2026-12-20 18:10'],
    ['陈序', 'chenxu', '平台架构部', '研发工程师', '正常', 'ok', '2026-12-20 17:33'],
    ['沈知微', 'shenzhiwei', '人力资源部', 'HRBP', '正常', 'ok', '2026-12-19 14:26'],
    ['许清和', 'xuqinghe', '财务部', '财务专员', '待激活', 'warn', '—'],
    ['赵一鸣', 'zhaoyiming', '市场部', '市场专员', '锁定', 'bad', '2026-12-18 10:02'],
    ['周明', 'zhouming', '业务研发部', '实习生', '停用', 'plain', '2026-11-30 16:40'],
  ];
  const rows = users.map((u) => [
    cellEntity({ name: u[0], sub: u[1], avatar: u[0].slice(0, 1) }),
    `<span class="mono">${u[1]}@e-aio.com</span>`,
    u[2],
    `<span class="row row--wrap" style="gap:4px">${u[3].split(' · ').slice(0, 2).map((r) => tag(r, 'plain')).join('')}</span>`,
    `<span class="row" style="gap:6px">${tag(u[4], u[5])}${u[4] === '正常' ? '' : ''}</span>`,
    `<span class="mono">${u[6]}</span>`,
    rowActions(
      textAction('编辑', '?state=edit', { iconName: 'pencil' }),
      textAction('重置密码', '?state=force', { iconName: 'key' }),
      more([
        { label: '分配角色', href: '?state=assign', iconName: 'shield' },
        { label: '调整组织', href: '?state=simulate', iconName: 'users' },
        { label: '解除锁定', href: '?state=default', iconName: 'lock' },
        '-',
        { label: '停用账号', href: '?state=force', danger: true, iconName: 'trash' },
      ]),
    ),
  ]);
  const filter = [
    field('姓名 / 账号', input({ placeholder: '输入姓名、账号或邮箱', iconName: 'search', attrs: 'aria-label="姓名账号"' })),
    field('所属组织', select({ options: ['全部组织', '集团总部', '研发中心', '财务部', '人力资源部', '市场部'], attrs: 'aria-label="所属组织"' })),
    field('状态', select({ options: ['全部状态', '正常', '待激活', '锁定', '停用'], attrs: 'aria-label="状态"' })),
  ].join('');

  const overlays = `${saveModal('form', '新增用户', '保存后将向用户邮箱发送激活链接，首次登录需设置密码。', `<div class="form-grid">
  ${field('姓名', input({ placeholder: '请输入真实姓名', attrs: 'aria-label="姓名"' }), { required: true })}
  ${field('账号', input({ placeholder: '如 zhangsan', mono: true, attrs: 'aria-label="账号"' }), { required: true, hint: '全局唯一，创建后不可修改。' })}
  ${field('邮箱', input({ type: 'email', placeholder: 'name@e-aio.com', attrs: 'aria-label="邮箱"' }), { required: true })}
  ${field('手机号', input({ placeholder: '用于短信验证与安全通知', attrs: 'aria-label="手机号"' }))}
  ${field('所属组织', select({ options: ['请选择组织', '集团总部', '研发中心', '财务部', '人力资源部'], attrs: 'aria-label="所属组织"' }), { required: true })}
  ${field('职位', input({ placeholder: '如：财务专员', attrs: 'aria-label="职位"' }))}
  ${field('初始角色', select({ options: ['普通用户', '财务专员', '研发工程师', '组织管理员'], attrs: 'aria-label="初始角色"' }), { full: true, hint: '更多角色可在用户详情中分配。' })}
  ${switchField('首次登录强制修改密码', true, '关闭后用户可使用邮件中提供的临时密码直接登录')}
</div>`)}
${saveModal('edit', '编辑用户', '陈序 · chenxu', `<div class="form-grid">
  ${field('姓名', input({ value: '陈序', attrs: 'aria-label="姓名"' }), { required: true })}
  ${field('账号', input({ value: 'chenxu', mono: true, attrs: 'readonly aria-label="账号"' }))}
  ${field('邮箱', input({ value: 'chenxu@e-aio.com', type: 'email', attrs: 'aria-label="邮箱"' }), { required: true })}
  ${field('手机号', input({ value: '13800002041', attrs: 'aria-label="手机号"' }))}
  ${field('所属组织', select({ options: ['平台架构部', '研发中心', '集团总部'], selected: '平台架构部', attrs: 'aria-label="所属组织"' }))}
  ${field('职位', input({ value: '研发工程师', attrs: 'aria-label="职位"' }))}
  ${field('备注', textarea({ placeholder: '选填' }), { full: true })}
  ${switchField('启用账号', true, '停用后用户将被立即登出且无法再次登录')}
</div>`) }
${modal('assign', {
    title: '分配角色',
    sub: '陈序 · chenxu',
    size: 'md',
    body: `<div class="stack">
  <div class="form-grid">
    ${field('目标用户', input({ value: '陈序（平台架构部）', attrs: 'readonly aria-label="目标用户"', disabled: true }), { full: true })}
    ${field('现有角色', `<div class="row row--wrap">${tag('研发工程师', 'plain')}</div>`)}
    ${field('新增角色', select({ options: ['请选择角色', '研发经理', '数据管理员', '审计管理员'], attrs: 'aria-label="新增角色"' }))}
    ${textarea({ placeholder: '变更原因（将写入 IAM 事件）', rows: 3, attrs: 'aria-label="变更原因"' })}
  </div>
  ${banner('info', '角色变更即时生效；若包含高敏权限，将同步记录一条 IAM 事件。')}
</div>`,
    foot: `${btn('取消', { href: '?state=default' })}${btn('确认分配', { variant: 'primary', href: '?state=default' })}`,
  })}
${modal('simulate', {
    title: '调整组织归属',
    sub: '陈序 · 当前主组织：平台架构部',
    size: 'md',
    body: `<div class="form-grid">
  ${field('主组织', select({ options: ['平台架构部（当前）', '研发中心', '集团总部'], attrs: 'aria-label="主组织"' }), { full: true })}
  ${field('兼职组织', select({ options: ['无', '数据智能部', '测试与质量部'], attrs: 'aria-label="兼职组织"' }), { full: true })}
  ${check('同步更新该用户的默认数据范围', true)}
</div>`,
    foot: `${btn('取消', { href: '?state=default' })}${btn('保存调整', { variant: 'primary', href: '?state=default' })}`,
  })}
${confirmModal('force', '重置密码并停用', '陈序 · chenxu', '停用账号后，该用户的所有会话将立即失效，需由管理员重新启用。是否继续？', '确认停用', true)}`;

  return listScreen({
    file: 'iam-user.html',
    active: 'iam-user',
    title: '用户管理',
    kicker: 'IAM · USERS',
    desc: '维护用户账号、所属组织与角色；账号生命周期与登录安全事件可在 IAM 事件中追溯。',
    pageActions: `${btn('导入用户', { iconName: 'upload', href: '?state=upload' })}${btn('新增用户', { variant: 'primary', iconName: 'plus', href: '?state=form' })}`,
    cardTitle: '用户列表',
    cardSub: '停用或锁定账号后，该用户立即失去访问权限，历史审计记录仍保留。',
    count: '128',
    filter,
    cols,
    rows,
    total: 128,
    page: 1,
    pageSize: 8,
    entity: '用户',
    emptyTitle: '暂无用户',
    emptyDesc: '新增或导入用户后，可在此管理其组织归属、角色与账号状态。',
    overlays,
    extraStates: ['form', 'edit', 'assign', 'simulate', 'force', 'upload'],
  });
}

function rolePage() {
  const cols = [
    { label: '角色名称' },
    { label: '角色编码' },
    { label: '数据范围' },
    { label: '成员数', cls: 'col-num' },
    { label: '权限项', cls: 'col-num hide-md' },
    { label: '状态' },
    { label: '操作', cls: 'col-actions' },
  ];
  const roles = [
    ['超级管理员', 'super_admin', '全部数据', '3', '86', '启用', 'ok', '2026-11-02 10:20'],
    ['审计管理员', 'audit_admin', '全部数据', '2', '24', '启用', 'ok', '2026-11-08 15:40'],
    ['组织管理员', 'org_admin', '本组织及下级', '8', '32', '启用', 'ok', '2026-12-01 09:12'],
    ['财务主管', 'finance_manager', '本组织及下级', '5', '28', '启用', 'ok', '2026-12-02 11:02'],
    ['财务专员', 'finance_staff', '本组织', '14', '12', '启用', 'ok', '2026-12-04 14:30'],
    ['研发经理', 'rd_manager', '本组织及下级', '6', '22', '启用', 'ok', '2026-12-06 10:15'],
    ['普通用户', 'normal_user', '本人', '89', '8', '启用', 'ok', '2026-12-10 16:45'],
    ['临时项目人员', 'project_temp', '自定义', '12', '6', '停用', 'warn', '2026-12-12 09:00'],
  ];
  const rows = roles.map((r) => [
    `<strong>${r[0]}</strong>`,
    code(r[1]),
    r[2],
    r[3],
    r[4],
    tag(r[5], r[6]),
    rowActions(
      textAction('权限', '?state=detail', { iconName: 'shield' }),
      textAction('成员', '?state=assign', { iconName: 'users' }),
      more([
        { label: '编辑角色', href: '?state=form', iconName: 'pencil' },
        { label: '复制角色', href: '?state=form', iconName: 'copy' },
        '-',
        { label: '删除角色', href: '?state=force', danger: true, iconName: 'trash' },
      ]),
    ),
  ]);
  const filter = [
    field('角色名称', input({ placeholder: '输入角色名称或编码', iconName: 'search', attrs: 'aria-label="角色名称"' })),
    field('数据范围', select({ options: ['全部范围', '全部数据', '本组织及下级', '本组织', '本人', '自定义'], attrs: 'aria-label="数据范围"' })),
    field('状态', select({ options: ['全部状态', '启用', '停用'], attrs: 'aria-label="状态"' })),
  ].join('');

  const permTree = `<div class="perm-tree" role="tree" aria-label="权限树">
    ${[
      ['工作台', 'dashboard:view', true],
      ['审批中心', 'approval:view', true],
      ['系统管理', 'system:view', true],
      ['组织与用户', 'iam:user:view', true],
      ['角色管理', 'iam:role:view', true],
      ['权限与数据范围', 'iam:permission:view', true],
      ['平台管理', 'platform:view', false],
    ].map(([name, key, on]) => check(`<strong>${name}</strong><span class="mono">${key}</span>`, on, `aria-label="${name}"`)).join('\n    ')}
  </div>`;

  const overlays = `${saveModal('form', '新建角色', '角色用于聚合权限点；创建后可分配数据范围与成员。', `<div class="form-grid">
  ${field('角色名称', input({ placeholder: '如：数据管理员', attrs: 'aria-label="角色名称"' }), { required: true })}
  ${field('角色编码', input({ placeholder: 'data_admin', mono: true, attrs: 'aria-label="角色编码"' }), { required: true, hint: '全局唯一，创建后不可修改。' })}
  ${field('数据范围', select({ options: ['全部数据', '本组织及下级', '本组织', '本人', '自定义'], attrs: 'aria-label="数据范围"' }))}
  ${field('排序', input({ type: 'number', value: '10', attrs: 'aria-label="排序"' }))}
  ${field('角色描述', textarea({ placeholder: '说明该角色的职责与权限边界' }), { full: true })}
  ${switchField('启用角色', true, '停用后拥有该角色的用户将立即失去对应权限')}
</div>`, { size: 'md' })}
${modal('detail', {
    title: '角色权限',
    sub: '财务主管 · finance_manager',
    size: 'lg',
    body: `<div class="stack">
  ${banner('info', '勾选后立即生效。高敏权限（标记 ●）的变更会记录审计事件。')}
  <div class="row row--between"><div class="form-grid" style="flex:1">${field('角色名称', input({ value: '财务主管', attrs: 'aria-label="角色名称"' }))}${field('数据范围', select({ options: ['本组织及下级', '全部数据', '本组织'], attrs: 'aria-label="数据范围"' }))}</div></div>
  <div>
    <div class="card__title mb-2">功能权限</div>
    ${permTree}
  </div>
  ${banner('warn', '同时授予「财务凭证审核」与「付款执行」时，系统会提示职责分离风险。')}
</div>`,
    foot: `${btn('取消', { href: '?state=default' })}${btn('保存权限', { variant: 'primary', href: '?state=default' })}`,
  })}
${modal('assign', {
    title: '角色成员',
    sub: '财务主管 · 5 名成员',
    size: 'md',
    body: `<div class="stack">
  <div class="field">
    <label class="field__label" for="role-member">添加成员</label>
    ${select({ options: ['选择用户加入该角色', '陈序（平台架构部）', '沈知微（人力资源部）', '周亦（平台架构部）'], attrs: 'aria-label="添加成员"' })}
  </div>
  <div class="table-wrap">${dataTable(
      [{ label: '成员' }, { label: '所属组织' }, { label: '操作' }],
      [
        [cellEntity({ name: '苏晚', sub: 'suwan', avatar: '苏' }), '财务部', textAction('移除', '?state=default', { danger: true })],
        [cellEntity({ name: '许清和', sub: 'xuqinghe', avatar: '许' }), '财务部', textAction('移除', '?state=default', { danger: true })],
        [cellEntity({ name: '林知远', sub: 'linzhiyuan', avatar: '林' }), '总经办', textAction('移除', '?state=default', { danger: true })],
      ],
      { caption: '财务主管角色成员' },
    )}</div>
</div>`,
    foot: `${btn('关闭', { href: '?state=default' })}${btn('保存成员', { variant: 'primary', href: '?state=default' })}`,
  })}
${confirmModal('force', '删除角色', '临时项目人员 · project_temp', '删除角色前请先确认其下已无成员。删除后该角色的权限配置与数据范围将一并移除，且不可恢复。', '确认删除', true)}`;

  return listScreen({
    file: 'iam-role.html',
    active: 'iam-role',
    title: '角色管理',
    kicker: 'IAM · ROLES',
    desc: '定义角色与权限集合；角色可关联数据范围，并作为职责分离规则的判定主体。',
    pageActions: btn('新建角色', { variant: 'primary', iconName: 'plus', href: '?state=form' }),
    cardTitle: '角色列表',
    cardSub: '修改角色权限即时生效；已登录用户刷新页面后可见最新菜单。',
    count: '12',
    filter,
    cols,
    rows,
    total: 12,
    page: 1,
    pageSize: 8,
    entity: '角色',
    emptyTitle: '暂无角色',
    emptyDesc: '创建第一个角色，为成员聚合一组清晰的权限。',
    overlays,
    extraStates: ['form', 'detail', 'assign', 'force'],
  });
}

function permissionPage() {
  const cols = [
    { label: '权限名称' },
    { label: '权限编码' },
    { label: '类型' },
    { label: '所属模块' },
    { label: '状态' },
    { label: '操作', cls: 'col-actions' },
  ];
  const groups = [
    ['工作台', [
      ['查看工作台', 'dashboard:view', '菜单', '工作台', '启用', 'ok'],
      ['查看待办卡片', 'dashboard:todo:view', '接口', '工作台', '启用', 'ok'],
      ['查看公告', 'dashboard:notice:view', '接口', '工作台', '启用', 'ok'],
    ]],
    ['审批中心', [
      ['查看审批列表', 'approval:view', '菜单', '审批中心', '启用', 'ok'],
      ['发起审批', 'approval:create', '按钮', '审批中心', '启用', 'ok'],
      ['审批通过 / 驳回', 'approval:handle', '按钮', '审批中心', '启用', 'ok'],
      ['导出审批记录', 'approval:export', '按钮', '审批中心', '停用', 'warn'],
    ]],
    ['平台管理', [
      ['管理定时任务', 'platform:job:manage', '菜单', '平台管理', '启用', 'ok'],
      ['管理通知模板', 'platform:notify:manage', '菜单', '平台管理', '启用', 'ok'],
      ['查看监测告警', 'platform:monitor:view', '菜单', '平台管理', '启用', 'ok'],
    ]],
  ];
  const rows = groups.flatMap(([g, items], gi) => [
    `<tr class="row-group"><td colspan="6"><strong>${g}</strong></td></tr>`,
    ...items.map((p) => [
      treeCell(p[0], '', { leaf: true, indent: 1 }),
      code(p[1]),
      tag(p[2], p[2] === '菜单' ? 'info' : p[2] === '按钮' ? 'plain' : 'accent'),
      p[3],
      tag(p[4], p[5]),
      rowActions(textAction('编辑', '?state=form', { iconName: 'pencil' })),
    ]),
  ]);

  const filter = [
    field('权限名称', input({ placeholder: '输入名称或编码', iconName: 'search', attrs: 'aria-label="权限名称"' })),
    field('类型', select({ options: ['全部类型', '菜单', '按钮', '接口', '数据'], attrs: 'aria-label="类型"' })),
    field('所属模块', select({ options: ['全部模块', '工作台', '审批中心', '身份与权限', '平台管理'], attrs: 'aria-label="所属模块"' })),
  ].join('');

  const overlays = `${saveModal('form', '编辑权限', '审批通过 / 驳回 · approval:handle', `<div class="form-grid">
  ${field('权限名称', input({ value: '审批通过 / 驳回', attrs: 'aria-label="权限名称"' }), { required: true })}
  ${field('权限编码', input({ value: 'approval:handle', mono: true, attrs: 'aria-label="权限编码"' }), { required: true, hint: '建议格式：模块:资源:动作，创建后不可修改。' })}
  ${field('类型', select({ options: ['菜单', '按钮', '接口', '数据'], selected: '按钮', attrs: 'aria-label="类型"' }))}
  ${field('所属模块', select({ options: ['工作台', '审批中心', '身份与权限', '平台管理'], selected: '审批中心', attrs: 'aria-label="所属模块"' }))}
  ${field('父级权限', select({ options: ['无', '审批中心 · approval:view', '平台管理 · platform:view'], attrs: 'aria-label="父级权限"' }))}
  ${field('排序', input({ type: 'number', value: '30', attrs: 'aria-label="排序"' }))}
  ${field('描述', textarea({ placeholder: '描述该权限控制的动作范围' }), { full: true })}
  ${switchField('启用权限', true, '停用后已授权用户也将无法使用该权限')}
</div>`, { size: 'md' })}
${confirmModal('force', '停用权限', '导出审批记录 · approval:export', '停用后所有角色对该权限的授权将暂时失效，已隐藏的菜单与按钮不会自动恢复。', '确认停用', true)}`;

  return listScreen({
    file: 'iam-permission.html',
    active: 'iam-permission',
    title: '权限管理',
    kicker: 'IAM · PERMISSIONS',
    desc: '维护功能权限点（菜单、按钮、接口与数据）；权限编码供后端鉴权注解引用。',
    pageActions: btn('新增权限', { variant: 'primary', iconName: 'plus', href: '?state=form' }),
    cardTitle: '权限列表',
    cardSub: '按模块分组的权限树；删除被角色引用的权限前需先解除授权。',
    count: '96',
    filter,
    cols,
    rows,
    total: 96,
    page: 1,
    pageSize: 12,
    caption: '权限点列表',
    entity: '权限点',
    emptyTitle: '暂无权限点',
    emptyDesc: '新增权限点后，可在角色权限树中为其勾选授权。',
    overlays,
    extraStates: ['form', 'force'],
  });
}

function dataScopePage() {
  const scopes = [
    ['全部数据', 'all', '10', 0],
    ['本组织及下级', 'org_and_children', '6', 1],
    ['本组织', 'org', '4', 1],
    ['本人', 'self', '3', 1],
    ['自定义', 'custom', '2', 1],
  ];
  const aside = `<section class="card split__aside" aria-label="范围类型">
    <div class="card__head">
      <div class="card__title">范围类型<span class="count">5</span></div>
      <div class="card__tools">${btn('', { iconName: 'refresh', cls: 'el-button--small is-circle', attrs: 'aria-label="刷新" title="刷新" onclick="location.reload()"' })}</div>
    </div>
    <div class="card__body">
      <div class="field sub-search">${input({ placeholder: '搜索范围类型', iconName: 'search', attrs: 'aria-label="搜索范围类型"' })}</div>
      <div class="sub-list" role="list">
        ${scopes.map((s, i) => `<button type="button" class="sub-item${i === 0 ? ' is-active' : ''}" role="listitem" aria-current="${i === 0 ? 'true' : 'false'}">
          <span class="sub-item__top"><span class="sub-item__name">${s[0]}</span>${tag(s[2], 'plain')}</span>
          <span class="sub-item__code">${s[1]}</span>
        </button>`).join('\n        ')}
      </div>
      <div class="mt-3">${banner('info', '范围类型由后端枚举定义，此处修改「自定义」类型的组织清单。')}</div>
    </div>
  </section>`;

  const cols = [
    { label: '组织名称' },
    { label: '组织编码' },
    { label: '包含下级' },
    { label: '引用角色数', cls: 'col-num' },
    { label: '状态' },
    { label: '操作', cls: 'col-actions' },
  ];
  const rows = [
    ['集团总部', 'org_hq', '是', '6', '启用', 'ok'],
    ['研发中心', 'org_rd', '是', '4', '启用', 'ok'],
    ['财务部', 'org_fin', '否', '3', '启用', 'ok'],
    ['人力资源部', 'org_hr', '否', '2', '启用', 'ok'],
    ['市场部', 'org_mkt', '是', '1', '启用', 'ok'],
    ['数据智能部', 'org_data', '否', '0', '停用', 'warn'],
  ].map((r) => [
    `<strong>${r[0]}</strong>`,
    code(r[1]),
    r[2],
    r[3],
    tag(r[4], r[5]),
    rowActions(
      textAction('编辑', '?state=edit', { iconName: 'pencil' }),
      more([{ label: '删除范围', href: '?state=force', danger: true }]),
    ),
  ]);

  const right = `<section class="card" aria-label="自定义数据范围">
    <div class="card__head">
      <div>
        <div class="card__title">自定义数据范围<span class="count">6</span></div>
        <div class="card__sub">范围类型 <span class="mono">custom</span> · 被 2 个角色引用：财务主管、组织管理员</div>
      </div>
      <div class="card__tools">${btn('添加组织', { iconName: 'plus', size: 'sm', variant: 'primary', href: '?state=form' })}</div>
    </div>
    ${filterBar([
      field('组织名称', input({ placeholder: '输入组织名称', iconName: 'search', attrs: 'aria-label="组织名称"' })),
      field('是否包含下级', select({ options: ['全部', '是', '否'], attrs: 'aria-label="包含下级"' })),
    ].join(''), 'iam-data-scope.html')}
    <div class="table-wrap">${dataTable(cols, rows, { caption: '自定义数据范围组织' })}</div>
    ${cardFoot(6, { page: 1, pageSize: 6 })}
  </section>`;

  const overlays = `${saveModal('form', '添加范围组织', '自定义范围 · custom', `<div class="form-grid">
  ${field('组织', select({ options: ['请选择组织', '集团总部', '研发中心', '财务部', '数据智能部'], attrs: 'aria-label="组织"' }), { required: true })}
  ${field('包含下级组织', select({ options: ['是', '否'], attrs: 'aria-label="包含下级组织"' }))}
  ${field('生效范围说明', textarea({ placeholder: '选填，例如：仅用于季度结算期间' }), { full: true })}
  ${check('同时应用于该组织的所有下级部门', false)}
</div>`, { size: 'md', save: '添加' })}
${saveModal('edit', '编辑数据范围组织', '财务部 · org_fin', `<div class="form-grid">
  ${field('组织名称', input({ value: '财务部', attrs: 'aria-label="组织名称"' }), { required: true })}
  ${field('组织编码', input({ value: 'org_fin', mono: true, attrs: 'readonly aria-label="组织编码"' }))}
  ${field('包含下级组织', select({ options: ['是', '否'], selected: '否', attrs: 'aria-label="包含下级组织"' }))}
  ${field('访问模式', select({ options: ['只读', '读写'], attrs: 'aria-label="访问模式"' }))}
  ${field('生效范围说明', textarea({ placeholder: '选填' }), { full: true })}
  ${switchField('启用该范围', true, '停用后引用该范围的角色将看不到该组织数据')}
</div>`, { size: 'md' })}
${confirmModal('force', '删除数据范围', '数据智能部 · org_data', '删除后，引用了自定义数据范围的角色将不再包含该组织。当前有 0 个角色引用，可安全删除。', '确认删除', true)}`;

  return page({
    file: 'iam-data-scope.html',
    active: 'iam-data-scope',
    title: '数据范围',
    kicker: 'IAM · DATA SCOPE',
    desc: '定义角色可访问的组织数据范围；自定义范围通过组织清单精确圈定。',
    actions: btn('新增数据范围', { variant: 'primary', iconName: 'plus', href: '?state=form' }),
    crumb: [{ label: '首页', href: 'home.html' }, { label: '身份与权限' }, { label: '数据范围' }],
    body: `<div data-view="content"><div class="split">${aside}${right}</div></div>
${overlays}
${listStateViews({ cols, file: 'iam-data-scope.html', entity: '数据范围', emptyTitle: '暂无自定义范围组织', emptyDesc: '添加组织后，引用自定义范围的角色即可访问对应数据。', emptyHref: '?state=form' })}`,
    states: 'default, loading, empty, error, noresult, form, edit, force',
  });
}

function fieldPage() {
  const cols = [
    { label: '字段名称' },
    { label: '所属业务对象' },
    { label: '敏感级别' },
    { label: '脱敏规则' },
    { label: '可见角色', cls: 'hide-md' },
    { label: '状态' },
    { label: '操作', cls: 'col-actions' },
  ];
  const items = [
    ['手机号', 'sys_user.mobile', '用户', '高敏', 'bad', '前 3 后 4 保留', '超级管理员 · 组织管理员', '启用', 'ok'],
    ['身份证号', 'sys_user.id_card', '用户', '高敏', 'bad', '仅保留出生年份', '超级管理员', '启用', 'ok'],
    ['银行卡号', 'sys_user.bank_card', '用户', '高敏', 'bad', '后 4 位', '财务主管', '启用', 'ok'],
    ['薪资', 'employee.salary', '员工档案', '高敏', 'bad', '整值隐藏', '财务主管 · 人力资源部', '启用', 'ok'],
    ['邮箱', 'sys_user.email', '用户', '中敏', 'warn', '用户名首尾保留', '普通用户（本人）', '启用', 'ok'],
    ['合同金额', 'contract.amount', '合同', '中敏', 'warn', '按权限展示原值', '财务专员', '启用', 'ok'],
    ['家庭住址', 'employee.address', '员工档案', '中敏', 'warn', '仅保留城市', '人力资源部', '停用', 'warn'],
    ['紧急联系人', 'employee.emergency', '员工档案', '低敏', 'plain', '不脱敏', '本人', '启用', 'ok'],
  ];
  const rows = items.map((f) => [
    cellEntity({ name: f[0], sub: f[1], subMono: true }),
    f[2],
    tag(f[3], f[4]),
    f[5],
    f[6],
    tag(f[7], f[8]),
    rowActions(
      textAction('编辑', '?state=form', { iconName: 'pencil' }),
      more([{ label: '查看命中记录', href: '?state=detail' }, '-', { label: '删除字段', href: '?state=force', danger: true }]),
    ),
  ]);
  const filter = [
    field('字段名称', input({ placeholder: '输入字段名称或编码', iconName: 'search', attrs: 'aria-label="字段名称"' })),
    field('所属对象', select({ options: ['全部对象', '用户', '员工档案', '合同', '财务凭证'], attrs: 'aria-label="所属对象"' })),
    field('敏感级别', select({ options: ['全部级别', '高敏', '中敏', '低敏'], attrs: 'aria-label="敏感级别"' })),
  ].join('');

  const overlays = `${saveModal('form', '编辑敏感字段', '手机号 · sys_user.mobile', `<div class="form-grid">
  ${field('字段名称', input({ value: '手机号', attrs: 'aria-label="字段名称"' }), { required: true })}
  ${field('字段编码', input({ value: 'sys_user.mobile', mono: true, attrs: 'readonly aria-label="字段编码"' }))}
  ${field('所属业务对象', select({ options: ['用户', '员工档案', '合同', '财务凭证'], selected: '用户', attrs: 'aria-label="所属业务对象"' }))}
  ${field('敏感级别', select({ options: ['高敏', '中敏', '低敏'], selected: '高敏', attrs: 'aria-label="敏感级别"' }))}
  ${field('脱敏规则', select({ options: ['前 3 后 4 保留', '后 4 位', '整值隐藏', '仅保留出生年份', '不脱敏'], selected: '前 3 后 4 保留', attrs: 'aria-label="脱敏规则"' }))}
  ${field('排序', input({ type: 'number', value: '1', attrs: 'aria-label="排序"' }))}
  ${field('可见角色', `<div class="row row--wrap">${tag('超级管理员', 'plain')}${tag('组织管理员', 'plain')}</div>`, { full: true, hint: '未被授权的角色在列表与详情中看到脱敏后的值。' })}
  ${switchField('启用字段保护', true, '停用后接口将返回原始值，可能导致敏感信息泄露')}
</div>`)}
${drawer('detail', {
    title: '字段命中记录',
    sub: '手机号 · sys_user.mobile',
    body: `<div class="stack">
  ${banner('info', '以下为最近 24 小时内访问该敏感字段的请求摘要，最多展示 20 条。')}
  <div class="table-wrap">${dataTable(
      [{ label: '时间' }, { label: '访问人' }, { label: '场景' }, { label: '脱敏值' }],
      [
        ['14:36:02', '苏晚', '用户列表导出', '138****2041'],
        ['14:30:15', '周亦', '用户详情', '139****1182'],
        ['13:58:44', '林知远', '用户列表', '136****6620'],
        ['11:20:08', '系统任务', '组织同步', '138****0000'],
      ],
      { caption: '敏感字段访问记录' },
    )}</div>
  ${banner('info', '命中记录保留 90 天，可在 IAM 事件中按字段编码检索。', { iconName: 'shield-check' })}
</div>`,
    foot: `${btn('关闭', { href: '?state=default' })}${btn('前往 IAM 事件', { iconName: 'clipboard', href: 'iam-event.html' })}`,
  })}
${confirmModal('force', '删除敏感字段', '紧急联系人 · employee.emergency', '删除后该字段将不再应用脱敏规则，且不可恢复。建议优先使用「停用」保留配置以便追溯。', '确认删除', true)}`;

  return listScreen({
    file: 'iam-field.html',
    active: 'iam-field',
    title: '字段级权限',
    kicker: 'IAM · FIELD SECURITY',
    desc: '对高敏字段配置脱敏与可见角色；接口返回与导出时统一应用字段级规则。',
    pageActions: btn('新增敏感字段', { variant: 'primary', iconName: 'plus', href: '?state=form' }),
    cardTitle: '敏感字段列表',
    cardSub: '高敏字段默认对未授权角色脱敏；导出文件同样应用规则。',
    count: '14',
    filter,
    cols,
    rows,
    total: 14,
    page: 1,
    pageSize: 8,
    entity: '敏感字段',
    emptyTitle: '暂无敏感字段',
    emptyDesc: '新增敏感字段并配置脱敏规则后，系统会自动保护对应数据。',
    overlays,
    extraStates: ['form', 'detail', 'force'],
  });
}

function abacPage() {
  const cols = [
    { label: '策略名称' },
    { label: '适用动作' },
    { label: '条件摘要' },
    { label: '优先级', cls: 'col-num' },
    { label: '状态' },
    { label: '更新时间', cls: 'hide-lg' },
    { label: '操作', cls: 'col-actions' },
  ];
  const rules = [
    ['财务数据仅本组织可见', 'approval:view', 'user.org == resource.org', '10', '启用', 'ok', '2026-12-18 11:02'],
    ['审批金额超 50 万需财务总监', 'approval:handle', 'resource.amount > 500000 and "finance_director" in user.roles', '20', '启用', 'ok', '2026-12-16 15:26'],
    ['工作时间内允许导出', 'report:export', 'time.between(09:00, 18:00) and user.ip in 内网段', '30', '启用', 'ok', '2026-12-12 09:40'],
    ['实习生仅查看本人数据', 'user:view', 'user.role == "intern" and resource.owner == user.id', '15', '启用', 'ok', '2026-12-10 14:18'],
    ['非工作时间禁止批量导出', 'user:export', 'not time.between(09:00, 18:00)', '25', '启用', 'ok', '2026-12-08 17:30'],
    ['外部协作者限制 IP 白名单', 'contract:view', 'user.type == "external" and client.ip in 白名单', '5', '启用', 'ok', '2026-12-05 10:05'],
    ['敏感字段访问需二次认证', 'user:detail', 'resource.sensitive == true and auth.mfa == true', '12', '停用', 'warn', '2026-12-03 16:52'],
    ['测试环境不限制数据范围', 'approval:view', 'env == "test"', '90', '启用', 'ok', '2026-12-01 08:44'],
  ];
  const rows = rules.map((r) => [
    `<strong>${r[0]}</strong>`,
    code(r[1]),
    code(r[2]),
    r[3],
    tag(r[4], r[5]),
    `<span class="mono">${r[6]}</span>`,
    rowActions(
      textAction('编辑', '?state=form', { iconName: 'pencil' }),
      more([
        { label: '查看命中日志', href: '?state=detail', iconName: 'clipboard' },
        { label: '复制规则', href: '?state=rule-form', iconName: 'copy' },
        '-',
        { label: '删除规则', href: '?state=force', danger: true },
      ]),
    ),
  ]);
  const filter = [
    field('策略名称', input({ placeholder: '输入策略名称', iconName: 'search', attrs: 'aria-label="策略名称"' })),
    field('适用动作', select({ options: ['全部动作', '查看', '审批', '导出', '删除'], attrs: 'aria-label="适用动作"' })),
    field('状态', select({ options: ['全部状态', '启用', '停用'], attrs: 'aria-label="状态"' })),
  ].join('');

  const overlays = `${saveModal('rule-form', '新增 ABAC 策略', '策略按优先级从小到大匹配，命中第一条即生效。', `<div class="form-grid">
  ${field('策略名称', input({ placeholder: '如：财务数据仅本组织可见', attrs: 'aria-label="策略名称"' }), { required: true })}
  ${field('适用动作', select({ options: ['请选择动作', 'approval:view', 'approval:handle', 'report:export', 'user:view', 'user:export'], attrs: 'aria-label="适用动作"' }), { required: true })}
  ${field('生效范围', select({ options: ['全部用户', '指定角色', '指定组织'], attrs: 'aria-label="生效范围"' }))}
  ${field('优先级', input({ type: 'number', value: '20', attrs: 'aria-label="优先级"' }), { hint: '数值越小越优先，不建议小于 10。' })}
  ${field('条件表达式', textarea({ rows: 3, text: 'user.org == resource.org and resource.amount < 500000', attrs: 'aria-label="条件表达式"' }), { full: true, hint: '支持变量：user.*、resource.*、env、time、client.ip；示例为 JSON 表达式。', cls: 'mono-field' })}
  ${field('命中后动作', select({ options: ['允许', '拒绝', '要求二次认证'], attrs: 'aria-label="命中后动作"' }))}
  ${switchField('启用策略', true, '未启用时仅保存不生效')}
</div>`)}
${modal('form', {
    title: '编辑 ABAC 策略',
    sub: '财务数据仅本组织可见',
    size: 'lg',
    body: `<div class="form-grid">
  ${field('策略名称', input({ value: '财务数据仅本组织可见', attrs: 'aria-label="策略名称"' }), { required: true })}
  ${field('适用动作', select({ options: ['approval:view', 'approval:handle', 'report:export'], selected: 'approval:view', attrs: 'aria-label="适用动作"' }))}
  ${field('优先级', input({ type: 'number', value: '10', attrs: 'aria-label="优先级"' }))}
  ${field('命中后动作', select({ options: ['允许', '拒绝', '要求二次认证'], attrs: 'aria-label="命中后动作"' }))}
  ${field('条件表达式', textarea({ rows: 3, text: 'user.org == resource.org', attrs: 'aria-label="条件表达式"' }), { full: true })}
  ${field('说明', textarea({ rows: 2, text: '财务数据仅允许同组织成员查看。', attrs: 'aria-label="说明"' }), { full: true })}
  ${switchField('启用策略', true)}
</div>`,
    foot: modalFoot('取消', '保存策略'),
  })}
${drawer('detail', {
    title: '策略命中日志',
    sub: '财务数据仅本组织可见 · 最近命中',
    body: `<div class="stack">
  <div class="table-wrap">${dataTable(
      [{ label: '时间' }, { label: '用户' }, { label: '资源' }, { label: '结果' }],
      [
        ['14:31:02', '苏晚', '差旅报销单 · 财务部', tag('允许', 'ok')],
        ['14:22:48', '周亦', '差旅报销单 · 研发中心', tag('拒绝', 'bad')],
        ['13:58:15', '陈序', '差旅报销单 · 研发中心', tag('拒绝', 'bad')],
        ['11:20:30', '许清和', '费用凭证 · 财务部', tag('允许', 'ok')],
      ],
      { caption: '策略命中日志' },
    )}</div>
  <pre class="code-block">{
  "policy": "fin_org_only",
  "action": "approval:view",
  "allow": false,
  "matched": ["user.org != resource.org"]
}</pre>
</div>`,
    foot: `${btn('关闭', { href: '?state=default' })}${btn('在 IAM 事件中查看', { iconName: 'clipboard', href: 'iam-event.html' })}`,
  })}
${confirmModal('force', '删除 ABAC 策略', '财务数据仅本组织可见', '删除后，依赖该策略的访问控制将回退到角色与数据范围的默认规则，可能导致权限扩大。请确认已完成评估。', '确认删除', true)}`;

  return listScreen({
    file: 'iam-abac.html',
    active: 'iam-abac',
    title: 'ABAC 策略',
    kicker: 'IAM · ABAC POLICIES',
    desc: '按用户、资源与环境属性定义细粒度策略；策略按优先级匹配，命中第一条生效。',
    pageActions: btn('新增策略', { variant: 'primary', iconName: 'plus', href: '?state=rule-form' }),
    cardTitle: '策略列表',
    cardSub: '调整条件前建议先在测试环境验证；策略变更会记录到 IAM 事件。',
    count: '18',
    filter,
    cols,
    rows,
    total: 18,
    page: 1,
    pageSize: 8,
    entity: 'ABAC 策略',
    emptyTitle: '暂无 ABAC 策略',
    emptyDesc: '新增一条策略，按上下文属性细化访问控制。',
    overlays,
    extraStates: ['form', 'rule-form', 'detail', 'force'],
  });
}

function sodPage() {
  const cols = [
    { label: '冲突集名称' },
    { label: '互斥角色' },
    { label: '判定维度' },
    { label: '风险等级' },
    { label: '状态' },
    { label: '引用用户', cls: 'col-num' },
    { label: '操作', cls: 'col-actions' },
  ];
  const rules = [
    ['付款申请与审核分离', '财务专员 ⟂ 财务主管', '同组织', '高', 'bad', '启用', 'ok', '0'],
    ['凭证录入与复核分离', '财务专员 ⟂ 审计管理员', '同组织', '高', 'bad', '启用', 'ok', '1'],
    ['采购下单与验收分离', '采购专员 ⟂ 仓管员', '同项目', '中', 'warn', '启用', 'ok', '2'],
    ['用户创建与授权分离', '组织管理员 ⟂ 超级管理员', '全局', '中', 'warn', '启用', 'ok', '0'],
    ['角色定义与分配分离', '组织管理员 ⟂ 审计管理员', '全局', '高', 'bad', '停用', 'warn', '0'],
    ['测试与发布分离', '研发工程师 ⟂ 运维发布', '同项目', '低', 'plain', '启用', 'ok', '0'],
  ];
  const rows = rules.map((r) => [
    `<strong>${r[0]}</strong>`,
    r[1],
    r[2],
    tag(r[3], r[4]),
    tag(r[5], r[6]),
    r[7],
    rowActions(
      textAction('编辑', '?state=form', { iconName: 'pencil' }),
      more([
        { label: '扫描违规用户', href: '?state=default', iconName: 'search' },
        { label: '查看冲突实例', href: '?state=detail' },
        '-',
        { label: '删除冲突集', href: '?state=force', danger: true },
      ]),
    ),
  ]);
  const filter = [
    field('冲突集名称', input({ placeholder: '输入名称或角色', iconName: 'search', attrs: 'aria-label="冲突集名称"' })),
    field('风险等级', select({ options: ['全部等级', '高', '中', '低'], attrs: 'aria-label="风险等级"' })),
    field('状态', select({ options: ['全部状态', '启用', '停用'], attrs: 'aria-label="状态"' })),
  ].join('');

  const overlays = `${saveModal('form', '编辑冲突集', '付款申请与审核分离', `<div class="form-grid">
  ${field('冲突集名称', input({ value: '付款申请与审核分离', attrs: 'aria-label="冲突集名称"' }), { required: true, full: true })}
  ${field('互斥角色 A', select({ options: ['财务专员', '财务主管', '审计管理员', '组织管理员'], selected: '财务专员', attrs: 'aria-label="互斥角色 A"' }), { required: true })}
  ${field('互斥角色 B', select({ options: ['财务专员', '财务主管', '审计管理员', '组织管理员'], selected: '财务主管', attrs: 'aria-label="互斥角色 B"' }), { required: true })}
  ${field('判定维度', select({ options: ['同组织', '同项目', '全局'], selected: '同组织', attrs: 'aria-label="判定维度"' }))}
  ${field('风险等级', select({ options: ['高', '中', '低'], selected: '高', attrs: 'aria-label="风险等级"' }))}
  ${field('冲突说明', textarea({ text: '同一用户不得在同一组织内同时拥有付款申请与审核角色。', attrs: 'aria-label="冲突说明"' }), { full: true })}
  ${switchField('启用冲突检测', true, '启用后分配角色时若命中互斥规则将弹窗拦截')}
</div>`)}
${modal('rule-form', {
    title: '新增冲突集',
    sub: '职责分离规则用于检测同主体同时拥有互斥角色。',
    size: 'lg',
    body: `<div class="form-grid">
  ${field('冲突集名称', input({ placeholder: '如：开票与收款分离', attrs: 'aria-label="冲突集名称"' }), { required: true, full: true })}
  ${field('互斥角色 A', select({ options: ['请选择角色', '财务专员', '财务主管', '组织管理员'], attrs: 'aria-label="互斥角色 A"' }), { required: true })}
  ${field('互斥角色 B', select({ options: ['请选择角色', '财务专员', '财务主管', '审计管理员'], attrs: 'aria-label="互斥角色 B"' }), { required: true })}
  ${field('判定维度', select({ options: ['同组织', '同项目', '全局'], attrs: 'aria-label="判定维度"' }))}
  ${field('风险等级', select({ options: ['高', '中', '低'], attrs: 'aria-label="风险等级"' }))}
  ${field('冲突说明', textarea({ placeholder: '说明该冲突可能带来的风险' }), { full: true })}
</div>`,
    foot: modalFoot('取消', '保存并扫描'),
  })}
${drawer('detail', {
    title: '冲突实例',
    sub: '付款申请与审核分离 · 最近扫描 2026-12-21 09:00',
    body: `<div class="stack">
  ${banner('warn', '发现 <strong>1</strong> 名用户同时拥有互斥角色，请确认是否已通过补偿控制。')}
  <div class="table-wrap">${dataTable(
      [{ label: '用户' }, { label: '角色' }, { label: '组织' }, { label: '处理' }],
      [
        [cellEntity({ name: '苏晚', sub: 'suwan', avatar: '苏' }), '财务专员 / 财务主管', '财务部', '<a class="link-btn" href="?state=default">发起整改</a>'],
        [cellEntity({ name: '赵一鸣', sub: 'zhaoyiming', avatar: '赵' }), '财务专员 / 财务主管', '市场部', '<span class="cell-sub">已豁免（2026-11-30）</span>'],
      ],
      { caption: '冲突实例列表' },
    )}</div>
</div>`,
    foot: `${btn('关闭', { href: '?state=default' })}${btn('导出冲突清单', { iconName: 'download', href: '?state=default' })}`,
  })}
${confirmModal('force', '删除冲突集', '付款申请与审核分离', '删除后，系统将不再拦截该互斥组合的角色分配，已有冲突实例仍会保留在历史扫描结果中。', '确认删除', true)}`;

  return listScreen({
    file: 'iam-sod.html',
    active: 'iam-sod',
    title: '职责分离（SoD）',
    kicker: 'IAM · SEGREGATION OF DUTIES',
    desc: '定义互斥角色组合，在分配角色时自动检测并提示冲突，降低越权与舞弊风险。',
    pageActions: btn('新增冲突集', { variant: 'primary', iconName: 'plus', href: '?state=rule-form' }),
    cardTitle: '冲突集列表',
    cardSub: '每次角色变更后实时检测；每日 09:00 全量扫描并生成冲突实例。',
    count: '8',
    filter,
    cols,
    rows,
    total: 8,
    page: 1,
    pageSize: 8,
    entity: '冲突集',
    emptyTitle: '暂无冲突集',
    emptyDesc: '新增互斥角色组合，系统将在授权时自动检测职责分离冲突。',
    overlays,
    extraStates: ['form', 'rule-form', 'detail', 'force'],
  });
}

function idpPage() {
  const cols = [
    { label: '身份源标识' },
    { label: '协议' },
    { label: '连接地址' },
    { label: '同步状态' },
    { label: '上次同步' },
    { label: '操作', cls: 'col-actions' },
  ];
  const idps = [
    ['企业微信（总部）', 'wecom', 'OAuth 2.0 / SCIM', 'qyapi.weixin.qq.com', '正常', 'ok', '2026-12-21 14:00', '2026-12-21 09:00'],
    ['钉钉（研发中心）', 'dingtalk', 'OAuth 2.0 / SCIM', 'oapi.dingtalk.com', '同步失败', 'bad', '2026-12-20 18:30', '2026-12-18 09:00'],
    ['飞书（财务）', 'feishu', 'OIDC / SCIM', 'open.feishu.cn', '正常', 'ok', '2026-12-21 11:30', '2026-12-21 09:00'],
    ['LDAP（内网）', 'ldap', 'LDAP / LDAPS', 'ldap://10.20.1.5:389', '正常', 'ok', '2026-12-21 14:10', '2026-12-21 09:00'],
    ['OIDC（测试环境）', 'oidc-test', 'OIDC', 'https://sso-test.e-aio.com', '未同步', 'plain', '—'],
  ];
  const rows = idps.map((s) => [
    `<strong>${s[0]}</strong>`,
    tag(s[2], 'plain'),
    `<span class="mono">${esc(s[3])}</span>`,
    tag(s[4], s[5]),
    `<span class="mono">${s[6]}</span>`,
    rowActions(
      textAction('测试连接', '?state=simulate', { iconName: 'player-play' }),
      more([
        { label: '立即同步', href: '?state=default', iconName: 'refresh' },
        { label: '编辑配置', href: '?state=form', iconName: 'pencil' },
        { label: '查看同步日志', href: '?state=detail' },
        '-',
        { label: '删除身份源', href: '?state=force', danger: true },
      ]),
    ),
  ]);
  const filter = [
    field('标识 / 名称', input({ placeholder: '输入标识或名称', iconName: 'search', attrs: 'aria-label="标识名称"' })),
    field('协议', select({ options: ['全部协议', 'OAuth 2.0', 'OIDC', 'LDAP', 'SCIM'], attrs: 'aria-label="协议"' })),
    field('状态', select({ options: ['全部状态', '正常', '同步失败', '未同步'], attrs: 'aria-label="状态"' })),
  ].join('');

  const overlays = `${saveModal('form', '编辑外部身份源', '企业微信（总部） · wecom', `<div class="form-grid">
  ${field('身份源名称', input({ value: '企业微信（总部）', attrs: 'aria-label="身份源名称"' }), { required: true })}
  ${field('标识', input({ value: 'wecom', mono: true, attrs: 'aria-label="标识"' }), { required: true, hint: '全局唯一，用于回调地址与事件来源。' })}
  ${field('协议类型', select({ options: ['OAuth 2.0', 'OIDC', 'LDAP', 'SCIM'], selected: 'OAuth 2.0', attrs: 'aria-label="协议类型"' }))}
  ${field('连接地址', input({ value: 'https://qyapi.weixin.qq.com', mono: true, attrs: 'aria-label="连接地址"' }), { required: true })}
  ${field('Corp ID / Client ID', input({ value: 'ww6a8c****9d02', mono: true, attrs: 'aria-label="客户端标识"' }))}
  ${field('Client Secret', input({ value: '••••••••••••••••', type: 'password', attrs: 'autocomplete="new-password" aria-label="客户端密钥"' }), { hint: '保存后不可回显，仅支持替换。' })}
  ${field('绑定属性', select({ options: ['手机号', '邮箱', '工号'], attrs: 'aria-label="绑定属性"' }))}
  ${field('同步范围', select({ options: ['全量组织', '指定部门', '指定标签'], attrs: 'aria-label="同步范围"' }))}
  ${switchField('启用单点登录', true, '停用后用户仍可使用本地密码登录')}
</div>`)}
${modal('simulate', {
    title: '测试连接',
    sub: '企业微信（总部） · wecom',
    size: 'md',
    body: `<div class="stack">
  <div class="row"><span class="spinner"></span><span>正在连接 qyapi.weixin.qq.com 并校验凭据…</span></div>
  <div class="table-wrap">${dataTable(
      [{ label: '检查项' }, { label: '结果' }],
      [
        ['网络连通性', tag('正常', 'ok')],
        ['TLS 证书', tag('正常', 'ok')],
        ['应用凭据校验', tag('正常', 'ok')],
        ['通讯录读取权限', tag('正常', 'ok')],
        ['回调地址可达', tag('正常', 'ok')],
      ],
      { caption: '连接检查项' },
    )}</div>
  ${banner('ok', '连接成功，耗时 412 ms；可保存配置并执行首次同步。')}
</div>`,
    foot: `${btn('关闭', { href: '?state=default' })}${btn('保存配置', { variant: 'primary', href: '?state=default' })}`,
  })}
${drawer('detail', {
    title: '同步日志',
    sub: '企业微信（总部） · 最近一次同步',
    body: `<div class="stack">
  <div class="table-wrap">${dataTable(
      [{ label: '阶段' }, { label: '结果' }, { label: '耗时' }],
      [
        ['组织同步', '新增 2 · 更新 5 · 忽略 0', '2.1 s'],
        ['用户同步', '新增 12 · 更新 38 · 离职禁用 1', '6.4 s'],
        ['角色映射', '完成', '0.3 s'],
        ['结束', tag('成功', 'ok'), '8.8 s'],
      ],
      { caption: '同步阶段' },
    )}</div>
  <pre class="code-block">[09:00:01] sync wecom start, scope=all
[09:00:03] orgs: +2 ~5
[09:00:09] users: +12 ~38 disabled=1
[09:00:09] done, duration=8.8s</pre>
</div>`,
    foot: `${btn('关闭', { href: '?state=default' })}${btn('重新同步', { iconName: 'refresh', href: '?state=default' })}`,
  })}
${confirmModal('force', '删除身份源', '企业微信（总部） · wecom', '删除后，该身份源绑定的用户将无法使用单点登录，但本地账号及已同步的组织数据仍保留。', '确认删除', true)}`;

  return listScreen({
    file: 'iam-idp.html',
    active: 'iam-idp',
    title: '外部身份源',
    kicker: 'IAM · IDENTITY PROVIDERS',
    desc: '接入企业微信、钉钉、飞书与 LDAP；同步组织与用户，并支持单点登录。',
    pageActions: btn('接入身份源', { variant: 'primary', iconName: 'plus', href: '?state=form' }),
    cardTitle: '身份源列表',
    cardSub: '同步失败时会在 IAM 事件中生成告警；修改凭据前请确认回调地址。',
    count: '5',
    filter,
    cols,
    rows,
    total: 5,
    page: 1,
    pageSize: 5,
    entity: '身份源',
    emptyTitle: '暂无外部身份源',
    emptyDesc: '接入第一个身份源，打通企业组织与用户同步。',
    overlays,
    extraStates: ['form', 'simulate', 'detail', 'force'],
  });
}

function sessionPage() {
  const cols = [
    { label: '用户' },
    { label: '登录 IP / 位置' },
    { label: '登录方式' },
    { label: '登录时间' },
    { label: '状态' },
    { label: '操作', cls: 'col-actions' },
  ];
  const sessions = [
    ['林知远', 'linzhiyuan', '223.104.41.22 · 北京', '账号密码 + MFA', '2026-12-21 09:42', '活跃', 'ok', '42 分钟'],
    ['苏晚', 'suwan', '114.242.12.88 · 北京', '企业微信 SSO', '2026-12-21 08:55', '活跃', 'ok', '68 分钟'],
    ['周亦', 'zhouyi', '223.104.41.19 · 北京', '账号密码', '2026-12-20 18:10', '已过期', 'plain', '—'],
    ['陈序', 'chenxu', '10.20.1.44 · 内网', '账号密码 + MFA', '2026-12-20 17:33', '活跃', 'ok', '2 小时'],
    ['临时项目组', 'project_bj', '203.0.113.42 · 上海', '企业微信 SSO', '2026-12-20 11:20', '已强制下线', 'warn', '—'],
    ['周明', 'zhouming', '10.20.1.77 · 内网', '账号密码', '2026-11-30 16:40', '已过期', 'plain', '—'],
  ];
  const rows = sessions.map((s) => [
    cellEntity({ name: s[0], sub: s[1], avatar: s[0].slice(0, 1) }),
    `<span class="mono">${s[2]}</span>`,
    s[3],
    `<span class="mono">${s[4]}</span>`,
    tag(s[5], s[6]),
    rowActions(
      textAction('强制下线', '?state=force', { danger: true, disabled: s[5] !== '活跃' }),
      more([{ label: '查看会话详情', href: '?state=detail' }]),
    ),
  ]);
  const filter = [
    field('用户', input({ placeholder: '输入姓名或账号', iconName: 'search', attrs: 'aria-label="用户"' })),
    field('状态', select({ options: ['全部状态', '活跃', '已过期', '已强制下线'], attrs: 'aria-label="状态"' })),
    field('登录方式', select({ options: ['全部方式', '账号密码', '账号密码 + MFA', '企业微信 SSO'], attrs: 'aria-label="登录方式"' })),
  ].join('');

  const overlays = `${confirmModal('force', '强制下线', '林知远 · 223.104.41.22 · 北京', '强制下线将立即使该用户的全部会话失效，正在进行中的操作可能被打断。请确认后继续。', '确认下线', true)}
${drawer('detail', {
    title: '会话详情',
    sub: '林知远 · 活跃会话',
    body: `<div class="stack">
  <div class="table-wrap">${dataTable(
      [{ label: '属性' }, { label: '值' }],
      [
        ['会话 ID', code('sess_7f2a9c41')],
        ['用户', '林知远（linzhiyuan）'],
        ['来源', '<span class="mono">223.104.41.22 · 北京市 · Chrome 131 / Windows</span>'],
        ['登录方式', tag('账号密码 + MFA', 'plain')],
        ['创建时间', '<span class="mono">2026-12-21 09:42:10</span>'],
        ['最近活跃', '<span class="mono">2026-12-21 14:28:03</span>'],
        ['空闲超时', '120 分钟'],
      ],
      { caption: '会话属性' },
    )}</div>
  ${banner('info', '强制下线后，该用户需要重新登录并完成 MFA。')}
</div>`,
    foot: `${btn('关闭', { href: '?state=default' })}${btn('强制下线', { variant: 'danger', href: '?state=force' })}`,
  })}`;

  return listScreen({
    file: 'iam-session.html',
    active: 'iam-session',
    title: '会话管理',
    kicker: 'IAM · SESSIONS',
    desc: '查看在线会话并支持强制下线；空闲超过设置时长后会话自动过期。',
    pageActions: btn('刷新会话', { iconName: 'refresh', href: 'iam-session.html' }),
    cardTitle: '会话列表',
    cardSub: '刷新不会中断活跃用户；强制下线会立即失效全部令牌。',
    count: '36',
    filter,
    cols,
    rows,
    total: 36,
    page: 1,
    pageSize: 6,
    entity: '会话',
    emptyTitle: '暂无在线会话',
    emptyDesc: '当前没有活跃会话；用户登录后会话会显示在这里。',
    emptyHref: 'iam-session.html',
    overlays,
    extraStates: ['force', 'detail'],
  });
}

function contactPage() {
  const cols = [
    { label: '姓名' },
    { label: '联系人类型' },
    { label: '手机号' },
    { label: '邮箱' },
    { label: '所属组织' },
    { label: '状态' },
    { label: '操作', cls: 'col-actions' },
  ];
  const contacts = [
    ['林知远', '平台管理员', '13800001001', 'linzhiyuan@e-aio.com', '总经办', '启用', 'ok'],
    ['苏晚', '财务联系人', '13900002002', 'suwan@e-aio.com', '财务部', '启用', 'ok'],
    ['周亦', '研发联系人', '13600003003', 'zhouyi@e-aio.com', '平台架构部', '启用', 'ok'],
    ['陈序', '研发联系人', '13800004004', 'chenxu@e-aio.com', '平台架构部', '启用', 'ok'],
    ['许清和', '财务联系人', '13500005005', 'xuqinghe@e-aio.com', '财务部', '待验证', 'warn'],
    ['沈知微', '安全联系人', '13700006006', 'shenzhiwei@e-aio.com', '人力资源部', '启用', 'ok'],
    ['赵一鸣', '运维值守', '13300007007', 'zhaoyiming@e-aio.com', '市场部', '停用', 'plain'],
  ];
  const rows = contacts.map((c) => [
    cellEntity({ name: c[0], sub: c[3], avatar: c[0].slice(0, 1) }),
    c[1],
    `<span class="mono">${c[2]}</span>`,
    `<span class="mono">${c[3]}</span>`,
    c[4],
    tag(c[5], c[6]),
    rowActions(
      textAction('编辑', '?state=form', { iconName: 'pencil' }),
      more([
        { label: '发送验证码', href: '?state=default', iconName: 'send' },
        '-',
        { label: '删除联系人', href: '?state=force', danger: true },
      ]),
    ),
  ]);
  const filter = [
    field('姓名', input({ placeholder: '输入姓名或手机号', iconName: 'search', attrs: 'aria-label="姓名"' })),
    field('类型', select({ options: ['全部类型', '平台管理员', '财务联系人', '研发联系人', '安全联系人', '运维值守'], attrs: 'aria-label="类型"' })),
    field('状态', select({ options: ['全部状态', '启用', '待验证', '停用'], attrs: 'aria-label="状态"' })),
  ].join('');

  const overlays = `${saveModal('form', '编辑联系人', '林知远 · 平台管理员', `<div class="form-grid">
  ${field('姓名', input({ value: '林知远', attrs: 'aria-label="姓名"' }), { required: true })}
  ${field('联系人类型', select({ options: ['平台管理员', '财务联系人', '研发联系人', '安全联系人', '运维值守'], selected: '平台管理员', attrs: 'aria-label="联系人类型"' }))}
  ${field('手机号', input({ value: '13800001001', attrs: 'aria-label="手机号"' }), { required: true })}
  ${field('邮箱', input({ value: 'linzhiyuan@e-aio.com', type: 'email', attrs: 'aria-label="邮箱"' }))}
  ${field('所属组织', select({ options: ['总经办', '财务部', '平台架构部', '人力资源部'], selected: '总经办', attrs: 'aria-label="所属组织"' }))}
  ${field('排序', input({ type: 'number', value: '1', attrs: 'aria-label="排序"' }))}
  ${field('值班时段', input({ placeholder: '如：工作日 09:00-18:00', attrs: 'aria-label="值班时段"' }), { full: true })}
  ${switchField('启用联系人', true, '停用后不会收到系统告警与业务提醒')}
</div>`, { size: 'md' })}
${confirmModal('force', '删除联系人', '赵一鸣 · 运维值守', '删除后，该联系人将不再接收平台告警与业务提醒，且配置不可恢复。', '确认删除', true)}`;

  return listScreen({
    file: 'iam-contact.html',
    active: 'iam-contact',
    title: '联系人管理',
    kicker: 'IAM · CONTACTS',
    desc: '维护平台管理员、业务联系人与值守人员；用于告警通知与业务通知的接收。',
    pageActions: btn('新增联系人', { variant: 'primary', iconName: 'plus', href: '?state=form' }),
    cardTitle: '联系人列表',
    cardSub: '安全联系人会接收到登录异常与权限变更告警。',
    count: '15',
    filter,
    cols,
    rows,
    total: 15,
    page: 1,
    pageSize: 7,
    entity: '联系人',
    emptyTitle: '暂无联系人',
    emptyDesc: '新增联系人后，系统告警与业务通知可推送给对应负责人。',
    overlays,
    extraStates: ['form', 'force'],
  });
}

function eventPage() {
  const cols = [
    { label: '事件时间' },
    { label: '事件类型' },
    { label: '操作人' },
    { label: '来源 IP' },
    { label: '结果' },
    { label: '事件 ID', cls: 'hide-lg' },
    { label: '操作', cls: 'col-actions' },
  ];
  const events = [
    ['2026-12-21 14:38:22', '登录成功', 'user:login', '林知远', '223.104.41.22', '成功', 'ok', 'evt_20261221_0038'],
    ['2026-12-21 14:32:05', '强制下线', 'session:force', '周亦', '10.20.1.22', '成功', 'ok', 'evt_20261221_0037'],
    ['2026-12-21 14:26:41', '角色分配', 'role:assign', '林知远', '223.104.41.22', '成功', 'ok', 'evt_20261221_0036'],
    ['2026-12-21 14:18:10', '登录失败', 'user:login', '赵一鸣', '203.0.113.42', '失败', 'bad', 'evt_20261221_0035'],
    ['2026-12-21 14:02:33', '策略命中', 'abac:deny', '陈序', '10.20.1.44', '拒绝', 'bad', 'evt_20261221_0034'],
    ['2026-12-21 13:40:19', '密码修改', 'user:password', '苏晚', '114.242.12.88', '成功', 'ok', 'evt_20261221_0033'],
    ['2026-12-21 13:12:02', '同步失败', 'idp:sync', '系统任务', '127.0.0.1', '失败', 'bad', 'evt_20261221_0032'],
    ['2026-12-21 09:00:01', '同步成功', 'idp:sync', '系统任务', '127.0.0.1', '成功', 'ok', 'evt_20261221_0031'],
    ['2026-12-20 18:30:44', '角色移除', 'role:revoke', '林知远', '223.104.41.22', '成功', 'ok', 'evt_20261220_0245'],
    ['2026-12-20 17:33:10', '登录成功', 'user:login', '陈序', '10.20.1.44', '成功', 'ok', 'evt_20261220_0244'],
  ];
  const rows = events.map((e) => [
    `<span class="mono">${e[0]}</span>`,
    `<div><strong>${e[1]}</strong><br><code class="code-inline">${e[2]}</code></div>`,
    e[3],
    `<span class="mono">${e[4]}</span>`,
    tag(e[5], e[6]),
    `<span class="mono">${e[7]}</span>`,
    rowActions(textAction('详情', '?state=detail', { iconName: 'eye' }), more([
      { label: '复制事件 ID', href: '?state=default', iconName: 'copy' },
      { label: '查看操作人', href: 'iam-user.html', iconName: 'user' },
    ])),
  ]);
  const filter = [
    field('事件类型', select({ options: ['全部事件', '登录成功', '登录失败', '强制下线', '角色分配', '策略命中', '同步失败'], attrs: 'aria-label="事件类型"' })),
    field('操作人', input({ placeholder: '输入姓名或账号', iconName: 'search', attrs: 'aria-label="操作人"' })),
    field('时间范围', input({ type: 'date', value: '2026-12-20', attrs: 'aria-label="开始日期"' })),
    field('结果', select({ options: ['全部结果', '成功', '失败', '拒绝'], attrs: 'aria-label="结果"' })),
  ].join('');

  const overlays = `${drawer('detail', {
    title: '事件详情',
    sub: '角色分配 · evt_20261221_0036',
    body: `<div class="stack">
  <div class="row row--wrap">${tag('成功', 'ok')}${tag('角色分配', 'plain')}<span class="cell-sub">2026-12-21 14:26:41</span></div>
  <div class="table-wrap">${dataTable(
      [{ label: '字段' }, { label: '值' }],
      [
        ['事件 ID', code('evt_20261221_0036')],
        ['事件类型', '角色分配 · <span class="mono">role:assign</span>'],
        ['操作人', '林知远（linzhiyuan） · 超级管理员'],
        ['目标用户', '陈序（chenxu）'],
        ['来源 IP', '<span class="mono">223.104.41.22 · 北京市</span>'],
        ['User-Agent', 'Chrome 131 / Windows 11'],
        ['请求 ID', code('req_9a83c1f4')],
        ['结果', tag('成功', 'ok')],
      ],
      { caption: '事件字段' },
    )}</div>
  <div>
    <div class="card__title mb-2">事件载荷</div>
    <pre class="code-block">{
  "eventId": "evt_20261221_0036",
  "type": "role:assign",
  "actor": { "id": "u_1001", "name": "林知远", "ip": "223.104.41.22" },
  "target": { "id": "u_1004", "name": "陈序" },
  "roles": ["finance_manager"],
  "reason": "项目需要临时参与月度结算"
}</pre>
  </div>
  ${banner('info', '事件按写入顺序只增不改；保留 180 天后归档至事件归档表。')}
</div>`,
    foot: `${btn('关闭', { href: '?state=default' })}${btn('复制事件 ID', { iconName: 'copy', href: '?state=default' })}`,
  })}`;

  return listScreen({
    file: 'iam-event.html',
    active: 'iam-event',
    title: 'IAM 事件',
    kicker: 'IAM · AUDIT EVENTS',
    desc: '记录登录、授权与策略命中等安全事件；事件只增不改，支持按类型与操作人追溯。',
    pageActions: btn('导出事件', { iconName: 'download', href: '?state=default' }),
    cardTitle: '事件列表',
    cardSub: '最近 30 天共 128 条事件；排查越权问题时可按操作人或目标用户检索。',
    count: '128',
    filter,
    cols,
    rows,
    total: 128,
    page: 1,
    pageSize: 10,
    entity: '事件',
    emptyTitle: '暂无 IAM 事件',
    emptyDesc: '调整时间范围或清空筛选条件后重试；新事件会实时写入。',
    overlays,
    extraStates: ['detail'],
  });
}

export const iamPages = [
  { file: 'iam-org.html', render: orgPage },
  { file: 'iam-user.html', render: userPage },
  { file: 'iam-role.html', render: rolePage },
  { file: 'iam-permission.html', render: permissionPage },
  { file: 'iam-data-scope.html', render: dataScopePage },
  { file: 'iam-field.html', render: fieldPage },
  { file: 'iam-abac.html', render: abacPage },
  { file: 'iam-sod.html', render: sodPage },
  { file: 'iam-idp.html', render: idpPage },
  { file: 'iam-session.html', render: sessionPage },
  { file: 'iam-contact.html', render: contactPage },
  { file: 'iam-event.html', render: eventPage },
];
