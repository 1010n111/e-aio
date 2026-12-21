import {
  page, btn, tag, textAction, more, rowActions, field, input, select, textarea, check,
  switchControl, banner, inlineNote, filterBar, cardFoot, stateBlock, dataTable, modal, drawer,
  modalFoot, cellEntity, code, icon, esc,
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

const opt = (extra = []) => ['全部', ...extra];

/* ============ 平台管理 ============ */

function paramPage() {
  const cols = [
    { label: '参数名称' },
    { label: '参数键' },
    { label: '参数值' },
    { label: '备注' },
    { label: '更新时间' },
    { label: '操作', cls: 'col-actions' },
  ];
  const rows = [
    ['系统名称', 'sys.name', 'e-aio 企业平台', '显示在顶栏与登录页', '2026-12-18 10:24'],
    ['系统短名称', 'sys.short.name', 'e-aio', '顶栏折叠时显示', '2026-12-16 09:02'],
    ['登录验证码开关', 'auth.login.captcha.enabled', 'true', '登录页图形验证码总开关', '2026-12-15 17:40'],
    ['管理员强制 MFA', 'auth.mfa.enabled', 'true', '系统管理员登录必须完成两步验证', '2026-12-15 17:40'],
    ['会话空闲超时', 'auth.session.timeout', '120', '单位：分钟；超时后自动退出', '2026-12-12 11:08'],
    ['密码最小长度', 'auth.password.min-length', '8', '修改密码时的最小位数', '2026-12-11 14:22'],
    ['上传文件上限', 'platform.upload.max-size', '50MB', '单文件大小上限', '2026-12-10 16:30'],
    ['通知发送重试', 'platform.notify.retry', '3', '站内信与邮件发送失败后的重试次数', '2026-12-09 10:15'],
    ['Excel 导入分批行数', 'platform.excel.batch-size', '1000', '单批处理行数，超过后分批提交', '2026-12-08 15:44'],
    ['初始密码策略说明', 'iam.user.init-password', '首次登录需修改', '用户激活页展示的提示文案', '2026-12-08 09:20'],
    ['IAM 事件保留天数', 'iam.event.retention-days', '180', '到期事件进入归档表', '2026-12-05 18:03'],
    ['监测采集间隔', 'platform.monitor.interval', '60', '单位：秒；最小 30 秒', '2026-12-04 13:57'],
  ].map((r) => [
    `<strong>${r[0]}</strong>`,
    code(r[1]),
    code(r[2]),
    `<span class="cell-sub">${r[3]}</span>`,
    `<span class="mono">${r[4]}</span>`,
    rowActions(textAction('编辑', '?state=form', { iconName: 'pencil' }), more([{ label: '查看变更历史', href: '?state=detail' }])),
  ]);
  const filter = [
    field('参数名称', input({ placeholder: '输入参数名称', iconName: 'search', attrs: 'aria-label="参数名称"' })),
    field('参数键', input({ placeholder: '如 auth.mfa.enabled', mono: true, attrs: 'aria-label="参数键"' })),
  ].join('');

  const overlays = `${saveModal('form', '新增参数', '参数保存后立即生效，请确认键名与生产环境保持一致。', `<div class="form-grid">
  ${field('参数名称', input({ placeholder: '如：登录验证码开关', attrs: 'aria-label="参数名称"' }), { required: true })}
  ${field('参数键', input({ placeholder: '如 auth.login.captcha.enabled', mono: true, attrs: 'aria-label="参数键"' }), { required: true })}
  ${field('参数值', input({ placeholder: '请输入参数值', attrs: 'aria-label="参数值"' }), { required: true })}
  ${field('参数类型', select({ options: ['字符串', '布尔值', '数字', 'JSON'], attrs: 'aria-label="参数类型"' }))}
  ${field('备注', textarea({ placeholder: '说明该参数的用途与影响范围' }), { full: true })}
  ${switchField('启用参数', true, '停用后业务代码将回退到默认值')}
</div>`, { size: 'md' })}
${drawer('detail', {
    title: '参数详情',
    sub: 'sys.name · 系统名称',
    body: `<div class="stack">
  <div class="table-wrap">${dataTable([{ label: '属性' }, { label: '值' }], [
    ['参数键', code('sys.name')],
    ['参数值', '<strong>e-aio 企业平台</strong>'],
    ['参数类型', tag('字符串', 'plain')],
    ['用途说明', '显示在顶栏与登录页的品牌名称'],
    ['最近更新', '<span class="mono">2026-12-18 10:24 · 林知远</span>'],
  ])}</div>
  <div>
    <div class="card__title mb-2">最近变更</div>
    <div class="table-wrap">${dataTable([{ label: '时间' }, { label: '操作人' }, { label: '变更内容' }], [
      ['2026-12-18 10:24', '林知远', code('e-aio 企业平台'), ],
      ['2026-12-16 09:02', '苏晚', code('e-aio')],
    ])}</div>
  </div>
</div>`,
    foot: `${btn('关闭', { href: '?state=default' })}${btn('编辑参数', { variant: 'primary', href: '?state=form' })}`,
  })}`;

  return listScreen({
    file: 'platform-param.html',
    active: 'platform-param',
    title: '参数管理',
    kicker: 'PLATFORM · PARAMETERS',
    desc: '集中维护运行期可调参数；保存后立即生效，请谨慎修改全局开关。',
    pageActions: btn('新增参数', { variant: 'primary', iconName: 'plus', href: '?state=form' }),
    cardTitle: '参数列表',
    cardSub: '修改前请确认参数键与所属环境，避免影响线上登录与任务调度。',
    count: '168',
    filter,
    cols,
    rows,
    total: 168,
    page: 1,
    pageSize: 12,
    entity: '参数',
    emptyTitle: '暂无参数',
    emptyDesc: '新增第一个系统参数后，可在这里统一维护与追溯变更。',
    overlays,
    extraStates: ['form', 'detail'],
  });
}

function dictPage() {
  const leftTypes = [
    ['用户状态', 'user_status', '8'],
    ['用户性别', 'user_gender', '3'],
    ['公告类型', 'notice_type', '4'],
    ['通知通道', 'notify_channel', '5'],
    ['任务状态', 'job_status', '5'],
    ['文件存储类型', 'file_storage', '3'],
    ['事件类型', 'iam_event_type', '12'],
    ['审批结果', 'approval_result', '6'],
    ['数据范围类型', 'data_scope_type', '5'],
  ];
  const left = `<section class="card split__aside" aria-label="字典类型">
  <div class="card__head">
    <div class="card__title">字典类型<span class="count">9</span></div>
    <div class="card__tools">${btn('', { iconName: 'plus', href: '?state=type-form', cls: 'el-button--small is-circle', attrs: 'aria-label="新增字典类型" title="新增字典类型"' })}</div>
  </div>
  <div class="card__body">
    <div class="field sub-search">
      ${input({ placeholder: '搜索类型名称或编码', iconName: 'search', attrs: 'aria-label="搜索字典类型"' })}
    </div>
    <div class="sub-list" role="list">
      ${leftTypes.map(([name, codeName, cnt], i) => `<button type="button" class="sub-item${i === 0 ? ' is-active' : ''}" aria-current="${i === 0 ? 'true' : 'false'}" role="listitem">
        <span class="sub-item__top"><span class="sub-item__name">${name}</span>${tag(cnt, 'plain')}</span>
        <span class="sub-item__code">${codeName}</span>
      </button>`).join('\n      ')}
    </div>
  </div>
</section>`;

  const cols = [
    { label: '字典标签' },
    { label: '键值' },
    { label: '排序', cls: 'col-num' },
    { label: '显示样式' },
    { label: '状态' },
    { label: '操作', cls: 'col-actions' },
  ];
  const rows = [
    ['正常', 'enabled', '1', tag('成功', 'ok'), tag('启用', 'ok')],
    ['停用', 'disabled', '2', tag('警告', 'warn'), tag('启用', 'ok')],
    ['锁定', 'locked', '3', tag('危险', 'bad'), tag('启用', 'ok')],
    ['待激活', 'invited', '4', tag('信息', 'info'), tag('启用', 'ok')],
    ['已注销', 'deactivated', '5', tag('中性', 'plain'), tag('启用', 'ok')],
    ['审核中', 'pending', '6', tag('信息', 'info'), tag('启用', 'ok')],
    ['已驳回', 'rejected', '7', tag('危险', 'bad'), tag('启用', 'ok')],
    ['已过期', 'expired', '8', tag('中性', 'plain'), tag('停用', 'warn')],
  ].map((r) => [
    `<strong>${r[0]}</strong>`,
    code(r[1]),
    r[2],
    r[3],
    r[4],
    rowActions(textAction('编辑', '?state=form', { iconName: 'pencil' })),
  ]);

  const right = `<section class="card" aria-label="字典项">
  <div class="card__head">
    <div>
      <div class="card__title">用户状态<span class="count">8</span></div>
      <div class="card__sub">字典编码 <span class="mono">user_status</span> · 用于用户状态展示与筛选</div>
    </div>
    <div class="card__tools">${btn('刷新缓存', { iconName: 'refresh', size: 'sm', href: 'platform-dict.html' })}</div>
  </div>
  ${filterBar([
    field('字典标签', input({ placeholder: '输入标签关键字', iconName: 'search', attrs: 'aria-label="字典标签"' })),
    field('状态', select({ options: ['全部状态', '启用', '停用'], attrs: 'aria-label="状态"' })),
  ].join(''), 'platform-dict.html')}
  <div class="table-wrap">${dataTable(cols, rows, { caption: '用户状态字典项' })}</div>
  ${cardFoot(8, { page: 1 })}
</section>`;

  const overlays = `${saveModal('form', '新增字典项', '所属字典：用户状态（user_status）', `<div class="form-grid">
  ${field('字典标签', input({ placeholder: '如：正常', attrs: 'aria-label="字典标签"' }), { required: true })}
  ${field('键值', input({ placeholder: '如 enabled', mono: true, attrs: 'aria-label="键值"' }), { required: true })}
  ${field('排序', input({ type: 'number', value: '9', attrs: 'aria-label="排序"' }))}
  ${field('显示样式', select({ options: ['成功（绿）', '警告（橙）', '危险（红）', '信息（蓝）', '中性（灰）'], attrs: 'aria-label="显示样式"' }))}
  ${switchField('启用该字典项', true, '停用后业务下拉与列表中不再出现该选项')}
</div>`, { size: 'md' })}
${saveModal('type-form', '新增字典类型', '创建后可在左侧类型列表中找到并维护字典项。', `<div class="form-grid">
  ${field('类型名称', input({ placeholder: '如：项目阶段', attrs: 'aria-label="类型名称"' }), { required: true })}
  ${field('类型编码', input({ placeholder: '如 project_stage', mono: true, attrs: 'aria-label="类型编码"' }), { required: true, hint: '创建后不可修改，需与后端字典编码保持一致。' })}
  ${field('描述', textarea({ placeholder: '说明该字典的使用场景' }), { full: true })}
  ${switchField('启用类型', true, '停用后其下所有字典项在业务中不可见')}
</div>`, { size: 'md' })}`;

  const views = listStateViewsFor('platform-dict.html');

  const body = `<div data-view="content">
  <div class="split">
    ${left}
    ${right}
  </div>
</div>
${overlays}
${views}`;

  return page({
    file: 'platform-dict.html',
    active: 'platform-dict',
    title: '字典管理',
    kicker: 'PLATFORM · DICTIONARIES',
    desc: '维护业务下拉与状态映射；左侧选择字典类型，右侧维护对应字典项。',
    actions: btn('新增字典项', { variant: 'primary', iconName: 'plus', href: '?state=form' }),
    crumb: [{ label: '首页', href: 'home.html' }, { label: '平台管理' }, { label: '字典管理' }],
    body,
    states: 'default, loading, empty, error, noresult, form, type-form',
  });
}

function listStateViewsFor(file) {
  return stateBlockViews(file, '字典项', '该字典暂无字典项', '为当前选中的字典类型新增第一个字典项。');
}

function stateBlockViews(file, entity, emptyTitle, emptyDesc) {
  const cols = [{ label: '字典标签' }, { label: '键值' }, { label: '排序' }, { label: '显示样式' }, { label: '状态' }, { label: '操作' }];
  const returnVal = (() => {
    // 复用 listStateViews 的结构，但避免循环 import；直接用同一份模板逻辑
    return null;
  })();
  return `<div data-view="loading"><div class="skeleton-block stack">
    <span class="row"><span class="spinner"></span><span>正在加载${entity}…</span></span>
    <div class="form-grid">${[0, 1, 2, 3, 4, 5].map((i) => `<div class="skeleton-bar" style="width:${[72, 54, 66, 48, 60, 40][i]}%;height:12px"></div>`).join('')}</div>
  </div></div>
  <div data-view="error">${stateBlock({
    kind: 'error', iconName: 'alert-triangle', title: `${entity}加载失败`,
    desc: '无法连接到服务端，请检查网络连接后重试。', code: 'REQUEST_TIMEOUT · 504',
    actions: `${btn('重新加载', { variant: 'primary', iconName: 'refresh', href: file })}${btn('查看服务状态', { href: 'platform-monitor.html' })}`,
  })}</div>
  <div data-view="empty">${stateBlock({
    kind: 'empty', iconName: 'folder', title: emptyTitle, desc: emptyDesc,
    actions: btn('新增字典项', { variant: 'primary', iconName: 'plus', href: '?state=form' }),
  })}</div>
  <div data-view="noresult">${stateBlock({
    kind: 'noresult', iconName: 'search', title: `没有匹配的${entity}`,
    desc: '未找到符合当前筛选条件的结果，请调整关键字或筛选条件后重试。',
    actions: btn('清空筛选', { iconName: 'refresh', href: file }),
  })}</div>`;
}

function jobPage() {
  const cols = [
    { label: '任务名称' },
    { label: '调用目标' },
    { label: 'Cron 表达式' },
    { label: '状态' },
    { label: '上次执行' },
    { label: '操作', cls: 'col-actions' },
  ];
  const data = [
    ['日终结算', 'settlement.closeDay', '0 30 23 * * ?', '运行中', 'ok', '2026-12-20 23:30:02'],
    ['过期会话清理', 'iam.session.purge', '0 0/30 * * * ?', '运行中', 'ok', '2026-12-21 14:00:00'],
    ['监测指标采集', 'monitor.metrics.collect', '0 */1 * * * ?', '运行中', 'ok', '2026-12-21 14:40:00'],
    ['通知重试', 'platform.notify.retry', '0 */5 * * * ?', '运行中', 'ok', '2026-12-21 14:40:05'],
    ['文件临时目录清理', 'platform.file.cleanup', '0 0 2 * * ?', '暂停', 'warn', '2026-12-18 02:00:00'],
    ['Excel 任务结果归档', 'platform.excel.archive', '0 0 3 * * ?', '运行中', 'ok', '2026-12-21 03:00:00'],
    ['IAM 事件归档', 'iam.event.archive', '0 15 3 * * ?', '运行中', 'ok', '2026-12-21 03:15:01'],
    ['组织同步（企业微信）', 'iam.idp.sync', '0 0/10 * * * ?', '暂停', 'warn', '2026-12-17 18:10:00'],
  ];
  const rows = data.map((r) => [
    `<strong>${r[0]}</strong>`,
    code(r[1]),
    code(r[2]),
    tag(r[3], r[4]),
    `<span class="mono">${r[5]}</span>`,
    rowActions(
      textAction('立即执行', '?state=simulate', { iconName: 'player-play' }),
      more([
        { label: '编辑任务', href: '?state=form', iconName: 'pencil' },
        { label: '查看运行记录', href: '?state=runs', iconName: 'clock' },
        { label: r[3] === '运行中' ? '暂停任务' : '恢复任务', href: '?state=default' },
        '-',
        { label: '删除任务', href: '?state=force', danger: true, iconName: 'trash' },
      ]),
    ),
  ]);
  const filter = [
    field('任务名称', input({ placeholder: '输入任务名称', iconName: 'search', attrs: 'aria-label="任务名称"' })),
    field('状态', select({ options: ['全部状态', '运行中', '暂停'], attrs: 'aria-label="状态"' })),
  ].join('');

  const overlays = `${saveModal('form', '编辑定时任务', '任务保存后立即按新的 Cron 表达式重新调度。', `<div class="form-grid">
  ${field('任务名称', input({ value: '日终结算', attrs: 'aria-label="任务名称"' }), { required: true })}
  ${field('调用目标', input({ value: 'settlement.closeDay', mono: true, attrs: 'aria-label="调用目标"' }), { required: true, hint: 'Bean 名称 + 方法名，需在服务端注册。' })}
  ${field('Cron 表达式', input({ value: '0 30 23 * * ?', mono: true, attrs: 'aria-label="Cron 表达式"' }), { required: true, hint: '秒 分 时 日 月 周' })}
  ${field('执行策略', select({ options: ['单机执行', '允许并发', '并发时跳过'], attrs: 'aria-label="执行策略"' }))}
  ${field('执行参数', textarea({ placeholder: '可选，JSON 格式' }), { full: true })}
  ${switchField('启用任务', true, '停用后不再自动触发，仍可手动执行')}
</div>`)}
${modal('simulate', {
    title: '立即执行任务',
    sub: '日终结算 · settlement.closeDay',
    size: 'md',
    body: `<div class="stack">
  ${banner('info', '将立即触发一次「日终结算」，不会影响后续调度计划。请确认当前业务时段可执行该任务。')}
  <div class="form-grid">
    ${field('任务名称', input({ value: '日终结算', attrs: 'readonly aria-label="任务名称"', disabled: true }))}
    ${field('执行方式', select({ options: ['仅本次', '本次及重试'], attrs: 'aria-label="执行方式"' }))}
    ${field('执行参数', textarea({ placeholder: '{"date": "2026-12-21"}' }), { full: true, hint: '参数会以 JSON 传入任务方法。' })}
  </div>
</div>`,
    foot: `${btn('取消', { href: '?state=default' })}${btn('立即执行', { variant: 'primary', iconName: 'player-play', href: '?state=default' })}`,
  })}
${modal('runs', {
    title: '运行记录',
    sub: '日终结算 · 最近 5 次执行',
    size: 'lg',
    body: `<div class="table-wrap">${dataTable(
      [{ label: '触发时间' }, { label: '结果' }, { label: '耗时' }, { label: '触发方式' }],
      [
        ['2026-12-20 23:30:00', tag('成功', 'ok'), '12.4 s', '自动调度'],
        ['2026-12-19 23:30:00', tag('成功', 'ok'), '11.9 s', '自动调度'],
        ['2026-12-18 23:30:00', tag('失败', 'bad'), '2.1 s', '自动调度'],
        ['2026-12-17 14:02:11', tag('成功', 'ok'), '13.0 s', '手动触发 · 林知远'],
        ['2026-12-16 23:30:00', tag('成功', 'ok'), '12.2 s', '自动调度'],
      ],
      { caption: '日终结算运行记录' },
    )}</div>`,
    foot: `${btn('关闭', { href: '?state=default' })}${btn('下载日志', { iconName: 'download', href: '?state=default' })}`,
  })}
${confirmModal('force', '删除定时任务', '日终结算 · settlement.closeDay', '删除后该任务将不再被调度，已产生的运行记录仍会保留 30 天。此操作不可撤销。', '确认删除', true)}`;

  return listScreen({
    file: 'platform-job.html',
    active: 'platform-job',
    title: '定时任务',
    kicker: 'PLATFORM · JOBS',
    desc: '管理服务端调度任务，查看执行历史并支持手动触发与暂停。',
    pageActions: btn('新增任务', { variant: 'primary', iconName: 'plus', href: '?state=form' }),
    cardTitle: '任务列表',
    cardSub: 'Cron 按服务端时区（Asia/Shanghai）执行；失败重试 3 次。',
    count: '18',
    filter,
    cols,
    rows,
    total: 18,
    page: 1,
    pageSize: 8,
    entity: '定时任务',
    emptyTitle: '暂无定时任务',
    emptyDesc: '创建第一个调度任务，并在这里查看运行状态与记录。',
    overlays,
    extraStates: ['form', 'simulate', 'runs', 'force'],
  });
}

function filePage() {
  const cols = [
    { label: '文件名称' },
    { label: '存储类型' },
    { label: '文件大小' },
    { label: '上传人' },
    { label: '上传时间' },
    { label: '操作', cls: 'col-actions' },
  ];
  const files = [
    ['2026 年 12 月对账单.pdf', '对象存储', '2.4 MB', '林知远', '2026-12-21 10:12'],
    ['产品需求说明书 v3.docx', '本地存储', '1.2 MB', '苏晚', '2026-12-20 16:45'],
    ['组织导入模板.xlsx', '本地存储', '86 KB', '周亦', '2026-12-20 09:03'],
    ['用户头像批量.zip', '对象存储', '18.6 MB', '陈序', '2026-12-19 14:28'],
    ['年度预算明细.xls', '数据库', '540 KB', '沈知微', '2026-12-19 10:31'],
    ['合同附件-2026-118.pdf', '对象存储', '5.8 MB', '许清和', '2026-12-18 15:02'],
    ['IAM 事件导出-20261220.csv', '本地存储', '4.1 MB', '系统任务', '2026-12-20 02:00'],
    ['财务凭证影像-031.png', '数据库', '3.7 MB', '许清和', '2026-12-17 11:20'],
  ];
  const rows = files.map((f) => [
    cellEntity({ name: f[0], sub: '文件 ID 可在详情中复制', avatar: icon('folder', 14), tone: 'neutral' }),
    tag(f[1], f[1] === '对象存储' ? 'info' : 'plain'),
    `<span class="mono">${f[2]}</span>`,
    f[3],
    `<span class="mono">${f[4]}</span>`,
    rowActions(
      textAction('下载', '?state=default', { iconName: 'download' }),
      textAction('删除', '?state=force', { danger: true }),
    ),
  ]);
  const filter = [
    field('文件名', input({ placeholder: '输入文件名关键字', iconName: 'search', attrs: 'aria-label="文件名"' })),
    field('存储类型', select({ options: ['全部类型', '本地存储', '对象存储', '数据库'], attrs: 'aria-label="存储类型"' })),
  ].join('');

  const overlays = `${modal('upload', {
    title: '上传文件',
    sub: '支持 PDF、Office、图片与压缩包，单文件不超过 50 MB。',
    size: 'md',
    body: `<div class="form-grid">
  ${field('存储位置', select({ options: ['对象存储（推荐）', '本地存储', '数据库'], attrs: 'aria-label="存储位置"' }))}
  ${field('文件说明', input({ placeholder: '可选，便于后续检索', attrs: 'aria-label="文件说明"' }))}
  <label class="dropzone" for="file-upload" style="grid-column:1/-1">
    ${icon('upload', 22)}
    <strong>点击选择或拖拽文件到此处</strong>
    <span>单个文件不超过 50 MB；支持扩展名 .pdf .docx .xlsx .png .zip</span>
    <input id="file-upload" type="file" aria-label="选择要上传的文件">
  </label>
  ${check('覆盖同名文件（如存在）', false)}
</div>`,
    foot: `${btn('取消', { href: '?state=default' })}${btn('开始上传', { variant: 'primary', iconName: 'upload', href: '?state=default' })}`,
  })}
${confirmModal('force', '删除文件', '2026 年 12 月对账单.pdf', '删除后文件将从存储中移除且不可恢复；引用该文件的业务记录将无法再预览附件。', '确认删除', true)}`;

  return listScreen({
    file: 'platform-file.html',
    active: 'platform-file',
    title: '文件中心',
    kicker: 'PLATFORM · FILES',
    desc: '查看平台内上传与导出的文件；删除操作不可恢复，请先确认引用关系。',
    pageActions: btn('上传文件', { variant: 'primary', iconName: 'upload', href: '?state=upload' }),
    cardTitle: '文件列表',
    cardSub: '文件默认按上传时间倒序排列；对象存储文件通过临时签名链接下载。',
    count: '126',
    filter,
    cols,
    rows,
    total: 126,
    page: 1,
    pageSize: 8,
    entity: '文件',
    emptyTitle: '暂无文件',
    emptyDesc: '上传第一个文件后，可在这里查看大小、存储位置与引用情况。',
    emptyHref: '?state=upload',
    overlays,
    extraStates: ['upload', 'force'],
  });
}

function excelPage() {
  const cols = [
    { label: '任务名称' },
    { label: '类型' },
    { label: '状态' },
    { label: '进度' },
    { label: '创建时间' },
    { label: '操作', cls: 'col-actions' },
  ];
  const prog = (n, tone = '') =>
    `<div style="display:flex;align-items:center;gap:8px;min-width:120px"><div class="progress" style="flex:1" role="progressbar" aria-valuemin="0" aria-valuemax="100" aria-valuenow="${n}" aria-label="处理进度"><div class="progress__bar ${tone}" style="width:${n}%"></div></div><span class="mono" style="width:34px;text-align:right">${n}%</span></div>`;
  const tasks = [
    ['11 月员工名单导入', '导入', 'info', '已完成', 'ok', 100, 'ok', '2026-12-20 09:12', 'done'],
    ['组织架构批量更新', '导入', 'info', '处理中', 'info', 68, '', '2026-12-21 14:26', 'progress'],
    ['12 月费用明细导出', '导出', 'plain', '已完成', 'ok', 100, 'ok', '2026-12-21 11:04', 'done'],
    ['用户角色分配导入', '导入', 'info', '失败', 'bad', 32, 'bad', '2026-12-21 10:33', 'failed'],
    ['通知模板批量导出', '导出', 'plain', '等待中', 'plain', 0, '', '2026-12-21 14:38', 'waiting'],
    ['供应商名录导入', '导入', 'info', '已完成', 'ok', 100, 'ok', '2026-12-19 16:21', 'done'],
    ['权限点对照表导出', '导出', 'plain', '已完成', 'ok', 100, 'ok', '2026-12-19 10:02', 'done'],
    ['合同附件清单导入', '导入', 'info', '失败', 'bad', 12, 'bad', '2026-12-18 15:40', 'failed'],
  ];
  const rows = tasks.map((t) => [
    `<strong>${t[0]}</strong>`,
    tag(t[1], t[2]),
    tag(t[3], t[4]),
    prog(t[5], t[6]),
    `<span class="mono">${t[7]}</span>`,
    rowActions(
      t[8] === 'done' || t[8] === 'failed'
        ? textAction('下载结果', '?state=default', { iconName: 'download' })
        : t[8] === 'failed'
          ? textAction('重试', '?state=default', { iconName: 'refresh' })
          : textAction('查看详情', '?state=detail'),
      t[8] === 'failed' ? textAction('查看错误', '?state=detail') : '',
      t[8] === 'done' ? textAction('删除', '?state=force', { danger: true }) : '',
    ),
  ]);
  const filter = [
    field('任务名称', input({ placeholder: '输入任务名称', iconName: 'search', attrs: 'aria-label="任务名称"' })),
    field('类型', select({ options: ['全部类型', '导入', '导出'], attrs: 'aria-label="类型"' })),
    field('状态', select({ options: ['全部状态', '等待中', '处理中', '已完成', '失败'], attrs: 'aria-label="状态"' })),
  ].join('');

  const overlays = `${saveModal('form', '新建任务', '导入任务需先上传模板文件；导出任务完成后可在任务行下载结果。', `<div class="form-grid">
  ${field('任务名称', input({ placeholder: '如：12 月费用明细导出', attrs: 'aria-label="任务名称"' }), { required: true })}
  ${field('任务类型', select({ options: ['导入', '导出'], attrs: 'aria-label="任务类型"' }))}
  ${field('业务对象', select({ options: ['用户', '组织', '角色', '供应商', '费用明细'], attrs: 'aria-label="业务对象"' }))}
  ${field('完成通知', select({ options: ['站内通知', '站内通知 + 邮件', '不通知'], attrs: 'aria-label="完成通知"' }))}
  <label class="dropzone" for="excel-file" style="grid-column:1/-1">
    ${icon('upload', 22)}
    <strong>点击选择 Excel 文件</strong>
    <span>仅导入任务需要上传；支持 .xlsx / .xls，单文件不超过 20 MB</span>
    <input id="excel-file" type="file" aria-label="选择 Excel 文件">
  </label>
  ${field('备注', textarea({ placeholder: '可选，记录本次导入导出的用途' }), { full: true })}
</div>`, { save: '创建任务' })}
${drawer('detail', {
    title: 'Excel 任务详情',
    sub: '组织架构批量更新 · 导入',
    body: `<div class="stack">
  <div class="row row--between">
    <div>${tag('处理中', 'info')} <span class="cell-sub">任务 ID <span class="mono">excel_20261221_014</span></span></div>
    <div class="row">${btn('下载已处理结果', { iconName: 'download', size: 'sm', href: '?state=default' })}</div>
  </div>
  <div class="progress" role="progressbar" aria-valuemin="0" aria-valuemax="100" aria-valuenow="68" aria-label="处理进度"><div class="progress__bar" style="width:68%"></div></div>
  <div class="row row--between"><span class="cell-sub">已处理 680 / 1000 行</span><span class="mono">68%</span></div>
  ${banner('info', '导入按 1000 行分批提交；处理期间可关闭抽屉，任务会在后台继续。')}
  <div>
    <div class="card__title mb-2">处理日志</div>
    <div class="table-wrap">${dataTable(
      [{ label: '批次' }, { label: '处理行数' }, { label: '结果' }, { label: '时间' }],
      [
        ['第 1 批', '500 行', tag('成功', 'ok'), '14:26:12'],
        ['第 2 批', '180 行', tag('成功', 'ok'), '14:26:18'],
        ['第 3 批', '处理中', tag('处理中', 'info'), '—'],
      ],
      { caption: '处理日志' },
    )}</div>
  </div>
</div>`,
    foot: `${btn('关闭', { href: '?state=default' })}${btn('跳转到文件中心', { iconName: 'folder', href: 'platform-file.html' })}`,
  })}
${confirmModal('force', '删除 Excel 任务', '11 月员工名单导入', '删除任务会同时移除导出结果文件；已导入的业务数据不会回滚。是否继续？', '确认删除', true)}`;

  return listScreen({
    file: 'platform-excel.html',
    active: 'platform-excel',
    title: 'Excel 任务',
    kicker: 'PLATFORM · EXCEL JOBS',
    desc: '查看批量导入与导出任务的进度、结果与错误明细；失败任务可重试。',
    pageActions: btn('新建任务', { variant: 'primary', iconName: 'plus', href: '?state=form' }),
    cardTitle: '任务列表',
    cardSub: '列表按创建时间倒序；处理中任务每 5 秒刷新一次进度。',
    count: '24',
    filter,
    cols,
    rows,
    total: 24,
    page: 1,
    pageSize: 8,
    entity: 'Excel 任务',
    emptyTitle: '暂无 Excel 任务',
    emptyDesc: '新建导入或导出任务后，可在此查看进度与结果。',
    overlays,
    extraStates: ['form', 'detail', 'force'],
  });
}

function noticePage() {
  const cols = [
    { label: '标题' },
    { label: '类型' },
    { label: '发布范围' },
    { label: '状态' },
    { label: '发布时间' },
    { label: '操作', cls: 'col-actions' },
  ];
  const notices = [
    ['关于 2027 年元旦假期值班安排的通知', '通知', 'info', '全部组织', '已发布', 'ok', '2026-12-19 10:00', 'published'],
    ['平台 v2.4 升级公告', '公告', 'accent', '全部组织', '已发布', 'ok', '2026-12-15 18:30', 'published'],
    ['财务共享中心报销流程调整', '公告', 'accent', '财务部', '已发布', 'ok', '2026-12-12 09:20', 'published'],
    ['测试环境维护通知（草稿）', '通知', 'info', '研发中心', '草稿', 'plain', '—', 'draft'],
    ['关于加强账号安全管理的通知', '通知', 'info', '全部组织', '已发布', 'ok', '2026-12-05 14:10', 'published'],
    ['2026 年度评优结果公示', '公告', 'accent', '全部组织', '已撤回', 'warn', '2026-11-28 17:00', 'withdrawn'],
    ['新员工入职指引更新', '通知', 'info', '人力资源部', '草稿', 'plain', '—', 'draft'],
    ['园区停车位调整通知', '通知', 'info', '全部组织', '已发布', 'ok', '2026-11-20 09:30', 'published'],
  ];
  const rows = notices.map((n) => [
    `<strong>${n[0]}</strong>`,
    tag(n[1], n[2]),
    n[3],
    tag(n[4], n[5]),
    `<span class="mono">${n[6]}</span>`,
    rowActions(
      textAction('编辑', '?state=form', { iconName: 'pencil' }),
      more(
        n[7] === 'published'
          ? [{ label: '撤回公告', href: '?state=withdraw', iconName: 'arrow-back-up' }, { label: '删除公告', href: '?state=force', danger: true }]
          : n[7] === 'draft'
            ? [{ label: '立即发布', href: '?state=default' }, { label: '删除草稿', href: '?state=force', danger: true }]
            : [{ label: '删除公告', href: '?state=force', danger: true }],
      ),
    ),
  ]);
  const filter = [
    field('标题', input({ placeholder: '输入标题关键字', iconName: 'search', attrs: 'aria-label="标题"' })),
    field('类型', select({ options: ['全部类型', '通知', '公告'], attrs: 'aria-label="类型"' })),
    field('状态', select({ options: ['全部状态', '草稿', '已发布', '已撤回'], attrs: 'aria-label="状态"' })),
  ].join('');

  const overlays = `${saveModal('form', '发布公告', '公告将出现在所选组织的公告栏；保存后可再次编辑或撤回。', `<div class="form-grid">
  ${field('公告标题', input({ placeholder: '请输入公告标题', attrs: 'aria-label="公告标题"' }), { required: true, full: true })}
  ${field('公告类型', select({ options: ['通知', '公告'], attrs: 'aria-label="公告类型"' }))}
  ${field('发布范围', select({ options: ['全部组织', '总部', '研发中心', '财务部', '人力资源部'], attrs: 'aria-label="发布范围"' }))}
  ${field('正文', textarea({ rows: 5, placeholder: '请输入公告正文，支持换行与纯文本' }), { full: true })}
  ${switchField('置顶显示', false, '置顶公告会固定在公告栏顶部')}
</div>`, { save: '保存并发布' })}
${withdrawModal()}
${confirmModal('force', '删除公告', '关于 2027 年元旦假期值班安排的通知', '删除后公告不可恢复，已发送的站内通知不会收回。若仅需停止展示，请使用「撤回」。', '确认删除', true)}`;

  return listScreen({
    file: 'platform-notice.html',
    active: 'platform-notice',
    title: '公告管理',
    kicker: 'PLATFORM · NOTICES',
    desc: '发布面向组织的通知与公告；已发布公告支持撤回，删除无法恢复。',
    pageActions: btn('发布公告', { variant: 'primary', iconName: 'plus', href: '?state=form' }),
    cardTitle: '公告列表',
    cardSub: '置顶公告会优先展示；草稿仅对发布人可见。',
    count: '26',
    filter,
    cols,
    rows,
    total: 26,
    page: 1,
    pageSize: 8,
    entity: '公告',
    emptyTitle: '暂无公告',
    emptyDesc: '发布第一条公告，让成员及时了解平台与组织动态。',
    overlays,
    extraStates: ['form', 'withdraw', 'force'],
  });
}

function withdrawModal() {
  return modal('withdraw', {
    title: '撤回公告',
    sub: '关于 2027 年元旦假期值班安排的通知',
    size: 'sm',
    body: `<div class="stack">
  ${banner('warn', '撤回后员工将无法在公告栏看到该公告，已发送的站内通知不会收回。')}
  ${field('撤回原因', textarea({ placeholder: '可选，用于留痕' }))}
</div>`,
    foot: `${btn('取消', { href: '?state=default' })}${btn('确认撤回', { variant: 'danger', href: '?state=default' })}`,
  });
}

function notifyTemplatePage() {
  const cols = [
    { label: '模板名称' },
    { label: '模板编码' },
    { label: '通道' },
    { label: '状态' },
    { label: '更新时间' },
    { label: '操作', cls: 'col-actions' },
  ];
  const templates = [
    ['审批结果通知', 'notify.approval.result', ['站内', '邮件'], '启用', 'ok', '2026-12-18 11:20'],
    ['重置密码验证', 'verify.reset', ['邮件'], '启用', 'ok', '2026-12-14 16:05'],
    ['新用户激活', 'user.activate', ['邮件', '短信'], '启用', 'ok', '2026-12-11 09:40'],
    ['登录异常提醒', 'security.login.alert', ['站内', '短信'], '启用', 'ok', '2026-12-09 15:12'],
    ['告警已确认', 'monitor.alarm.ack', ['站内'], '启用', 'ok', '2026-12-08 10:02'],
    ['待办超时提醒', 'approval.timeout', ['站内'], '停用', 'warn', '2026-12-05 17:33'],
    ['每周运行简报', 'platform.weekly.digest', ['邮件'], '启用', 'ok', '2026-12-04 08:50'],
    ['身份源同步失败', 'idp.sync.failed', ['站内', '邮件'], '启用', 'ok', '2026-12-02 14:28'],
  ];
  const rows = templates.map((t) => [
    `<strong>${t[0]}</strong>`,
    code(t[1]),
    `<span class="row row--wrap" style="gap:4px">${t[2].map((c) => tag(c, 'plain')).join('')}</span>`,
    tag(t[3], t[4]),
    `<span class="mono">${t[5]}</span>`,
    rowActions(
      textAction('预览', '?state=detail', { iconName: 'eye' }),
      textAction('编辑', '?state=form', { iconName: 'pencil' }),
      more([
        { label: t[3] === '启用' ? '停用模板' : '启用模板', href: '?state=default' },
        '-',
        { label: '删除模板', href: '?state=force', danger: true },
      ]),
    ),
  ]);
  const filter = [
    field('模板名称', input({ placeholder: '输入模板名称', iconName: 'search', attrs: 'aria-label="模板名称"' })),
    field('通道', select({ options: ['全部通道', '站内', '邮件', '短信', '企业微信'], attrs: 'aria-label="通道"' })),
    field('状态', select({ options: ['全部状态', '启用', '停用'], attrs: 'aria-label="状态"' })),
  ].join('');

  const overlays = `${saveModal('form', '编辑通知模板', 'notify.approval.result · 审批结果通知', `<div class="form-grid">
  ${field('模板名称', input({ value: '审批结果通知', attrs: 'aria-label="模板名称"' }), { required: true })}
  ${field('模板编码', input({ value: 'notify.approval.result', mono: true, attrs: 'readonly aria-label="模板编码"' }), { hint: '创建后不可修改，用于服务端触发。' })}
  ${field('发送通道', select({ options: ['站内通知', '邮件', '短信', '站内 + 邮件'], attrs: 'aria-label="发送通道"' }))}
  ${field('标题', input({ value: '您的${approvalName}已有审批结果', attrs: 'aria-label="标题"' }), { full: true, hint: '可用变量：${applicant}、${approvalName}、${result}' })}
  ${field('正文', textarea({ rows: 5, text: '${applicant}，您好：\n您提交的「${approvalName}」已完成审批，结果为：${result}。\n请登录系统查看详情。' }), { full: true, hint: '可用变量：${applicant}、${approvalName}、${result}、${url}' })}
  ${switchField('启用模板', true, '停用后触发该编码时不再发送通知')}
</div>`)}
${drawer('detail', {
    title: '模板预览',
    sub: 'notify.approval.result · 审批结果通知',
    body: `<div class="stack">
  ${banner('info', '预览使用示例变量渲染：applicant=周亦、approvalName=差旅报销单、result=已通过。')}
  <div class="table-wrap">${dataTable([{ label: '属性' }, { label: '值' }], [
    ['模板编码', code('notify.approval.result')],
    ['发送通道', '<span class="row row--wrap">' + tag('站内', 'plain') + tag('邮件', 'plain') + '</span>'],
    ['状态', tag('启用', 'ok')],
  ])}</div>
  <div>
    <div class="card__title mb-2">渲染结果</div>
    <div class="stack stack--sm">
      <div class="field__label">标题</div>
      ${banner('info', '<strong>您的差旅报销单已有审批结果</strong>', { iconName: 'mail' })}
      <div class="field__label">正文</div>
      <pre class="code-block">周亦，您好：
您提交的「差旅报销单」已完成审批，结果为：已通过。
请登录系统查看详情。</pre>
    </div>
  </div>
</div>`,
    foot: `${btn('关闭', { href: '?state=default' })}${btn('编辑模板', { variant: 'primary', href: '?state=form' })}`,
  })}
${confirmModal('force', '删除通知模板', '审批结果通知 · notify.approval.result', '删除后，触发该模板编码的通知将无法发送，且模板不可恢复。建议优先使用「停用」。', '确认删除', true)}`;

  return listScreen({
    file: 'platform-notify-template.html',
    active: 'platform-notify-template',
    title: '通知模板',
    kicker: 'PLATFORM · MESSAGE TEMPLATES',
    desc: '维护站内、邮件与短信通知模板；编码供服务端事件触发，创建后不可修改。',
    pageActions: btn('新建模板', { variant: 'primary', iconName: 'plus', href: '?state=form' }),
    cardTitle: '模板列表',
    cardSub: '模板正文支持变量替换；发送前由服务端校验必填变量。',
    count: '16',
    filter,
    cols,
    rows,
    total: 16,
    page: 1,
    pageSize: 8,
    entity: '通知模板',
    emptyTitle: '暂无通知模板',
    emptyDesc: '新建第一个模板，为业务事件配置站内、邮件或短信通知。',
    overlays,
    extraStates: ['form', 'detail', 'force'],
  });
}

function monitorPage() {
  const stat = (iconName, label, value, unit, meta, mod = '') => `<article class="stat ${mod}">
  <span class="stat__label">${icon(iconName, 14)}${label}</span>
  <div class="stat__value">${value}${unit ? `<small>${unit}</small>` : ''}</div>
  <span class="stat__meta">${meta}</span>
</article>`;

  const content = `<div data-view="content">
  <div class="stack">
    ${banner('warn', '<strong>2 条告警尚未解决</strong>：通知服务响应超时（严重）、事件投递队列积压（警告）。<a class="el-link el-link--warning" href="#alarms">查看未解决告警</a>')}
    <div class="stat-grid">
      ${stat('activity', '平台可用性', '99.98', '%', '<span class="up">↑ 0.02%</span> 较昨日', 'stat--brand')}
      ${stat('alert-triangle', '未解决告警', '2', '条', '<span class="warn">1 条严重</span> · 需尽快处理', 'stat--warn')}
      ${stat('clock', '平均响应时间', '86', 'ms', '<span class="up">↓ 12 ms</span> 较昨日')}
      ${stat('send', '24h 错误请求', '14', '次', '错误率 0.42% · 主要来自通知服务')}
    </div>
    <div class="health-grid" aria-label="服务健康总览">
      <div class="health-item"><span class="health-item__icon">${icon('table', 17)}</span><span class="health-item__text"><strong>数据库连接</strong><small>响应 12 ms</small></span>${tag('正常', 'ok')}</div>
      <div class="health-item"><span class="health-item__icon">${icon('clock', 17)}</span><span class="health-item__text"><strong>任务调度</strong><small>最近调度 14:40:00</small></span>${tag('正常', 'ok')}</div>
      <div class="health-item"><span class="health-item__icon">${icon('folder', 17)}</span><span class="health-item__text"><strong>文件存储</strong><small>已用 62% · 剩余 38 GB</small></span>${tag('正常', 'ok')}</div>
      <div class="health-item"><span class="health-item__icon is-warn">${icon('send', 17)}</span><span class="health-item__text"><strong>事件投递</strong><small>积压 3 条 · 阈值 10 条</small></span>${tag('关注', 'warn')}</div>
    </div>
    <div class="two-col">
      <section class="card" id="alarms" aria-label="未解决告警">
        <div class="card__head">
          <div class="card__title">未解决告警<span class="count">2</span></div>
          <div class="card__tools">${btn('查看全部 IAM 事件', { size: 'sm', iconName: 'clipboard', href: 'iam-event.html' })}</div>
        </div>
        <div class="card__body">
          <div class="alarm-row alarm-row--bad">
            <span class="alarm-row__bar" aria-hidden="true"></span>
            <div class="alarm-row__body">
              <div class="alarm-row__title">${tag('严重', 'bad')} 通知服务响应超时</div>
              <div class="alarm-row__desc">企业微信通道连续 3 次发送超时，影响 12 条待发通知。</div>
              <div class="alarm-row__meta"><span>14:32 首次发生</span><span>已持续 9 分钟</span><span>来源 platform-notify</span></div>
            </div>
            <div class="alarm-row__actions">${actionBtn('确认')}${actionBtn('处理', { iconName: 'chevron-right' })}</div>
          </div>
          <div class="alarm-row">
            <span class="alarm-row__bar" aria-hidden="true"></span>
            <div class="alarm-row__body">
              <div class="alarm-row__title">${tag('警告', 'warn')} 事件投递队列积压</div>
              <div class="alarm-row__desc">iam-event 异步队列待处理 3 条，最早一条已等待 6 分钟。</div>
              <div class="alarm-row__meta"><span>14:35 首次发生</span><span>已持续 6 分钟</span><span>来源 iam-event</span></div>
            </div>
            <div class="alarm-row__actions">${actionBtn('确认')}${actionBtn('处理', { iconName: 'chevron-right' })}</div>
          </div>
        </div>
      </section>
      <section class="card" aria-label="接口健康">
        <div class="card__head">
          <div class="card__title">接口健康</div>
          <div class="card__tools">${btn('刷新', { size: 'sm', iconName: 'refresh', href: 'platform-monitor.html' })}</div>
        </div>
        <div class="card__body">
          <div class="metric-list">
            <div class="metric-row"><span class="metric-row__name">登录接口<small>POST /api/auth/login</small></span><div class="progress"><div class="progress__bar" style="width:32%"></div></div><span class="metric-row__value">118 ms</span><span class="metric-row__threshold">≤ 500 ms</span></div>
            <div class="metric-row"><span class="metric-row__name">审批列表<small>GET /api/approvals</small></span><div class="progress"><div class="progress__bar" style="width:48%"></div></div><span class="metric-row__value">96 ms</span><span class="metric-row__threshold">≤ 300 ms</span></div>
            <div class="metric-row"><span class="metric-row__name">通知发送<small>POST /api/notify/send</small></span><div class="progress"><div class="progress__bar is-warn" style="width:88%"></div></div><span class="metric-row__value">1.8 s</span><span class="metric-row__threshold">≤ 2 s</span></div>
            <div class="metric-row"><span class="metric-row__name">事件查询<small>GET /api/iam/events</small></span><div class="progress"><div class="progress__bar" style="width:26%"></div></div><span class="metric-row__value">84 ms</span><span class="metric-row__threshold">≤ 400 ms</span></div>
          </div>
          <div class="mt-3">${banner('info', '响应时间为近 5 分钟 P95 值；超过阈值会触发告警。')}</div>
        </div>
      </section>
    </div>
  </div>
</div>`;

  const loading = `<div data-view="loading" class="stack">
  <div class="stat-grid">${[0, 1, 2, 3].map((i) => `<div class="stat"><span class="skeleton-bar" style="width:42%;height:11px"></span><span class="skeleton-bar" style="width:56%;height:26px;margin-top:8px"></span><span class="skeleton-bar" style="width:70%;height:10px"></span></div>`).join('')}</div>
  <div class="health-grid">${[0, 1, 2, 3].map(() => `<div class="health-item"><span class="skeleton-bar" style="width:32px;height:32px;border-radius:8px"></span><span class="skeleton-bar" style="flex:1;height:12px"></span></div>`).join('')}</div>
  <div class="skeleton-block stack">
    <span class="row"><span class="spinner"></span><span>正在加载监测数据…</span></span>
    <div class="skeleton-bar" style="width:46%;height:12px"></span>
    <div class="skeleton-bar" style="width:78%;height:12px"></div>
    <div class="skeleton-bar" style="width:64%;height:12px"></div>
  </div>
</div>`;

  const error = `<div data-view="error">${stateBlock({
    kind: 'error', iconName: 'alert-triangle', title: '监测数据加载失败',
    desc: '无法从监测接口获取最新指标，请求在 10 秒后超时。告警通知仍在后台继续运行。',
    code: 'MONITOR_TIMEOUT · 504',
    actions: `${btn('重新加载', { variant: 'primary', iconName: 'refresh', href: 'platform-monitor.html' })}${btn('前往 IAM 事件', { href: 'iam-event.html' })}`,
  })}</div>`;

  const empty = `<div data-view="empty">${stateBlock({
    kind: 'empty', iconName: 'shield-check', title: '暂无未解决告警',
    desc: '所有服务与任务运行正常，最近一次巡检于 2026-12-21 14:40 完成。',
    actions: btn('刷新数据', { variant: 'primary', iconName: 'refresh', href: 'platform-monitor.html' }),
  })}</div>`;

  return page({
    file: 'platform-monitor.html',
    active: 'platform-monitor',
    title: '监测与告警',
    kicker: 'PLATFORM · OBSERVABILITY',
    desc: '集中查看平台健康度、未解决告警与接口指标；告警处置记录会进入 IAM 事件。',
    actions: `${btn('刷新数据', { iconName: 'refresh', href: 'platform-monitor.html' })}${btn('查看巡检事件', { variant: 'ghost', iconName: 'clipboard', href: 'iam-event.html' })}`,
    crumb: [{ label: '首页', href: 'home.html' }, { label: '平台管理' }, { label: '监测与告警' }],
    body: `${content}
${loading}
${error}
${empty}`,
    states: 'default, loading, error, empty',
  });
}

export const platformPages = [
  { file: 'platform-param.html', render: paramPage },
  { file: 'platform-dict.html', render: dictPage },
  { file: 'platform-job.html', render: jobPage },
  { file: 'platform-file.html', render: filePage },
  { file: 'platform-excel.html', render: excelPage },
  { file: 'platform-notice.html', render: noticePage },
  { file: 'platform-notify-template.html', render: notifyTemplatePage },
  { file: 'platform-monitor.html', render: monitorPage },
];
