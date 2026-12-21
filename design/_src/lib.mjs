// e-aio PC 设计原型生成器：共享壳层与组件片段（仅生成静态 HTML，不引入运行时依赖）
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

export const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
export const SPRITE = fs.readFileSync(path.join(ROOT, 'icons.svg'), 'utf8');

export function esc(v) {
  return String(v ?? '').replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
}

export function icon(name, size = 16) {
  return `<svg class="icon" width="${size}" height="${size}" aria-hidden="true"><use href="#ic-tabler-${name}-outline"></use></svg>`;
}

export function elIcon(name, size = 16) {
  return `<span class="el-icon">${icon(name, size)}</span>`;
}

export function brandMark(theme = 'rail') {
  const fills = theme === 'rail'
    ? ['var(--rail-blue)', 'var(--rail-blue-2)', 'var(--rail-text-strong)', 'var(--rail-amber)']
    : ['var(--brand)', 'var(--el-color-primary-light-3)', 'var(--text-strong)', 'var(--accent)'];
  return `<svg class="brand-mark" viewBox="0 0 28 28" role="img" aria-label="e-aio">
    <rect x="1" y="1" width="12" height="12" rx="3" fill="${fills[0]}"/>
    <rect x="15" y="1" width="12" height="12" rx="3" fill="${fills[1]}"/>
    <rect x="1" y="15" width="12" height="12" rx="3" fill="${fills[2]}"/>
    <rect x="15" y="15" width="12" height="12" rx="3" fill="${fills[3]}"/>
  </svg>`;
}

export const NAV = [
  {
    label: '工作台',
    items: [{ key: 'home', file: 'home.html', label: '工作台', icon: 'gauge' }],
  },
  {
    label: '平台管理',
    items: [
      { key: 'platform-param', file: 'platform-param.html', label: '参数管理', icon: 'adjustments' },
      { key: 'platform-dict', file: 'platform-dict.html', label: '字典管理', icon: 'book' },
      { key: 'platform-job', file: 'platform-job.html', label: '定时任务', icon: 'clock' },
      { key: 'platform-file', file: 'platform-file.html', label: '文件中心', icon: 'folder' },
      { key: 'platform-excel', file: 'platform-excel.html', label: 'Excel 任务', icon: 'table' },
      { key: 'platform-notice', file: 'platform-notice.html', label: '公告管理', icon: 'bell' },
      { key: 'platform-notify-template', file: 'platform-notify-template.html', label: '通知模板', icon: 'mail' },
      { key: 'platform-monitor', file: 'platform-monitor.html', label: '监测与告警', icon: 'activity', badge: '2', warn: true },
    ],
  },
  {
    label: '身份与权限',
    items: [
      { key: 'iam-org', file: 'iam-org.html', label: '组织管理', icon: 'users' },
      { key: 'iam-user', file: 'iam-user.html', label: '用户管理', icon: 'user' },
      { key: 'iam-role', file: 'iam-role.html', label: '角色管理', icon: 'shield' },
      { key: 'iam-permission', file: 'iam-permission.html', label: '权限点与菜单', icon: 'key' },
      { key: 'iam-data-scope', file: 'iam-data-scope.html', label: '数据范围', icon: 'filter' },
      { key: 'iam-field', file: 'iam-field.html', label: '字段权限', icon: 'eye' },
      { key: 'iam-abac', file: 'iam-abac.html', label: 'ABAC 策略', icon: 'shield-check' },
      { key: 'iam-sod', file: 'iam-sod.html', label: '职责分离', icon: 'lock' },
      { key: 'iam-idp', file: 'iam-idp.html', label: '身份源', icon: 'world' },
      { key: 'iam-session', file: 'iam-session.html', label: '会话管理', icon: 'device-desktop' },
      { key: 'iam-contact', file: 'iam-contact.html', label: '通讯录', icon: 'address-book' },
      { key: 'iam-event', file: 'iam-event.html', label: 'IAM 事件', icon: 'clipboard', badge: '3' },
    ],
  },
];

function rail(active) {
  const groups = NAV.map((group) => {
    const items = group.items.map((item) => {
      const isActive = item.key === active;
      const badge = item.badge
        ? `<span class="nav-item__badge${item.warn ? ' nav-item__badge--warn' : ''}">${item.badge}</span>`
        : '';
      return `<a class="nav-item${isActive ? ' is-active' : ''}" href="${item.file}"${isActive ? ' aria-current="page"' : ''}>${icon(item.icon, 17)}<span class="nav-item__label">${item.label}</span>${badge}</a>`;
    }).join('\n        ');
    if (group.items.length === 1 && group.items[0].label === group.label) {
      return `<div class="rail__group rail__group--single">
        ${items}
      </div>`;
    }
    return `<details class="rail__group" open>
        <summary class="rail__label">
          <span class="rail__label-icon">${icon(group.icon || 'folder', 17)}</span>
          <span class="rail__label-text">${group.label}</span>
          <span class="rail__chevron">${icon('chevron-right', 13)}</span>
        </summary>
        <div class="rail__items">
          ${items}
        </div>
      </details>`;
  }).join('\n      ');

  return `<aside class="rail" aria-label="主导航">
    <a class="rail__brand" href="home.html" aria-label="e-aio 工作台">
      ${brandMark('rail')}
      <span class="rail__wordmark"><strong>e-aio</strong><small>企业级一体化平台</small></span>
    </a>
    <nav class="rail__nav" aria-label="模块导航">
      ${groups}
    </nav>
    <div class="rail__foot">
      <div class="rail-status">
        <span class="rail-status__dot" aria-hidden="true"></span>
        <span>服务运行正常</span>
        <span class="mono">OK</span>
      </div>
    </div>
  </aside>`;
}

function topbar({ crumb }) {
  const crumbs = crumb.map((part, i) => {
    const last = i === crumb.length - 1;
    const sep = i > 0 ? icon('chevron-right', 13) : '';
    if (last) return `${sep}<strong aria-current="page">${esc(part.label)}</strong>`;
    if (part.href) return `${sep}<a href="${part.href}">${esc(part.label)}</a>`;
    return `${sep}<span>${esc(part.label)}</span>`;
  }).join('');

  return `<header class="topbar">
      <div class="topbar__left">
        <button class="icon-btn rail-toggle" type="button" aria-label="展开或收起导航">${icon('menu', 18)}</button>
        <nav class="crumbs" aria-label="面包屑">${crumbs}</nav>
      </div>
      <div class="topbar__right">
        <details class="org-switch-wrap">
          <summary class="org-switch" aria-label="切换组织">
            <span class="org-switch__mark" aria-hidden="true">总</span>
            <span class="org-switch__text"><small>当前组织</small><strong>e-aio 示例科技</strong></span>
            ${icon('chevron-right', 13)}
          </summary>
          <div class="org-menu" role="menu" aria-label="组织列表">
            <div class="org-menu__label">切换组织</div>
            <button type="button" class="org-menu__item is-current" role="menuitem">
              <span class="org-menu__mark">总</span>
              <span><strong>e-aio 示例科技</strong><small>总部 · 12 个组织节点</small></span>
              ${icon('check', 14)}
            </button>
            <button type="button" class="org-menu__item" role="menuitem">
              <span class="org-menu__mark">研</span>
              <span><strong>研发中心</strong><small>华北 · 4 个组织节点</small></span>
            </button>
            <button type="button" class="org-menu__item" role="menuitem">
              <span class="org-menu__mark">交</span>
              <span><strong>交付中心</strong><small>华东 · 3 个组织节点</small></span>
            </button>
            <hr>
            <a class="org-menu__item" href="iam-org.html" role="menuitem">${icon('users', 14)}<span>管理组织架构</span></a>
          </div>
        </details>
        <span class="topbar__sep" aria-hidden="true"></span>
        <button type="button" class="icon-btn" aria-label="站内通知，2 条未读" title="站内通知">
          ${icon('bell', 18)}<span class="icon-btn__dot" aria-hidden="true"></span>
        </button>
        <a class="icon-btn" href="index.html" aria-label="设计语言与组件说明" title="设计语言与组件说明（原型）">
          ${icon('info-circle', 18)}
        </a>
        <span class="topbar__sep" aria-hidden="true"></span>
        <div class="user-chip">
          <span class="avatar" aria-hidden="true">林</span>
          <span class="user-chip__text"><strong>林知远</strong><small>系统管理员</small></span>
        </div>
        <a class="icon-btn" href="login.html" aria-label="退出登录" title="退出登录">${icon('logout', 17)}</a>
      </div>
    </header>`;
}

export function page({
  file,
  title,
  active = '',
  crumb = [{ label: '工作台', href: 'home.html' }],
  kicker = '',
  desc = '',
  actions = '',
  body = '',
  states = '',
  centerHead = false,
}) {
  const activeKey = active || file.replace(/\.html$/, '');
  const stateMeta = states ? `<meta name="dsh-states" content="${esc(states)}">` : '';
  const head = centerHead ? '' : pageHead({ kicker, title, desc, actions });
  return `<!doctype html>
<html lang="zh-CN">
<head>
  <meta charset="utf-8">
  <meta name="viewport" content="width=device-width, initial-scale=1">
  <title>${esc(title)} · e-aio</title>
  <meta name="dsh-design" content="web 1440x900">
  ${stateMeta}
  <link rel="stylesheet" href="vendor/element-plus/index.css">
  <link rel="stylesheet" href="tokens.css">
  <link rel="stylesheet" href="app.css">
  <script>try{var s=new URLSearchParams(location.search).get('state');if(s)document.documentElement.dataset.state=s;}catch(e){}</script>
</head>
<body>
${SPRITE}
<a class="skip-link" href="#main">跳到主要内容</a>
<div class="shell">
  ${rail(activeKey)}
  <div class="main">
    ${topbar({ crumb })}
    <main class="content" id="main">
      ${head}
      ${body}
    </main>
  </div>
</div>
</body>
</html>
`;
}

export function pageHead({ kicker = '', title, desc = '', actions = '' }) {
  return `<header class="page-head">
        <div>
          ${kicker ? `<div class="page-head__meta">${esc(kicker)}</div>` : ''}
          <h1>${esc(title)}</h1>
          ${desc ? `<p class="page-desc">${desc}</p>` : ''}
        </div>
        ${actions ? `<div class="page-actions">${actions}</div>` : ''}
      </header>`;
}

/* ---------------- 通用组件 ---------------- */

export function btn(label, { variant = '', iconName = '', size = '', href = '', attrs = '', title = '', cls = '' } = {}) {
  const variantMap = { primary: 'el-button--primary', danger: 'el-button--danger', success: 'el-button--success', warn: 'el-button--warning' };
  const sizeMap = { sm: 'el-button--small', lg: 'el-button--large' };
  const classes = ['el-button', variantMap[variant] || '', sizeMap[size] || '', cls].filter(Boolean).join(' ');
  const ic = iconName ? elIcon(iconName, size === 'sm' ? 14 : 16) : '';
  const inner = `${ic}${label ? `<span>${esc(label)}</span>` : ''}`;
  const t = title ? ` title="${esc(title)}"` : '';
  if (href) return `<a class="${classes}" href="${href}"${t}${attrs ? ` ${attrs}` : ''}>${inner}</a>`;
  return `<button type="button" class="${classes}"${t}${attrs ? ` ${attrs}` : ''}>${inner}</button>`;
}

export function tag(text, tone = '', { plain = false, cls = '' } = {}) {
  const toneMap = { ok: 'success', success: 'success', warn: 'warning', warning: 'warning', bad: 'danger', danger: 'danger', error: 'danger', info: 'primary', accent: 'primary', plain: 'info' };
  const type = toneMap[tone] || (tone ? tone : 'primary');
  const c = ['el-tag', `el-tag--${type}`, plain || tone === 'plain' ? 'el-tag--plain' : '', cls].filter(Boolean).join(' ');
  return `<span class="${c}">${esc(text)}</span>`;
}

export function textAction(label, href = '?state=form', { danger = false, iconName = '', disabled = false } = {}) {
  const cls = `el-button el-button--small is-link ${danger ? 'el-button--danger' : 'el-button--primary'}${disabled ? ' is-disabled' : ''}`;
  const inner = `${iconName ? elIcon(iconName, 14) : ''}<span>${esc(label)}</span>`;
  if (disabled) return `<button type="button" class="${cls}" disabled>${inner}</button>`;
  return `<a class="${cls}" href="${href}">${inner}</a>`;
}

export function more(items) {
  const menu = items.map((it) => {
    if (it === '-') return '<hr>';
    const cls = it.danger ? ' class="is-danger"' : '';
    return `<a href="${it.href || '?state=default'}"${cls}>${it.iconName ? icon(it.iconName, 14) : ''}<span>${esc(it.label)}</span></a>`;
  }).join('');
  return `<details class="more"><summary aria-label="更多操作" title="更多操作">${icon('dots', 16)}</summary><div class="more__menu">${menu}</div></details>`;
}

export function rowActions(...actions) {
  return `<div class="row-actions">${actions.join('')}</div>`;
}

export function checkbox(label = '选择该行', checked = false) {
  return `<label class="el-checkbox${checked ? ' is-checked' : ''}"><span class="el-checkbox__input${checked ? ' is-checked' : ''}"><input class="el-checkbox__original" type="checkbox" aria-label="${esc(label)}"${checked ? ' checked' : ''}><span class="el-checkbox__inner"></span></span></label>`;
}

export function field(label, control, { required = false, hint = '', full = false, cls = '' } = {}) {
  return `<label class="field${full ? ' field--full' : ''}${cls ? ` ${cls}` : ''}">
          <span class="field__label">${label}${required ? '<span class="req" aria-hidden="true">*</span>' : ''}</span>
          ${control}
          ${hint ? `<span class="field__hint">${hint}</span>` : ''}
        </label>`;
}

export function input({ placeholder = '', value = '', iconName = '', mono = false, type = 'text', attrs = '', cls = '', disabled = false } = {}) {
  const prefix = iconName ? `<span class="el-input__prefix">${elIcon(iconName, 15)}</span>` : '';
  return `<div class="el-input${mono ? ' el-input--mono' : ''}${cls ? ` ${cls}` : ''}"><div class="el-input__wrapper">${prefix}<input class="el-input__inner" type="${type}" value="${esc(value)}" placeholder="${esc(placeholder)}"${disabled ? ' disabled' : ''}${attrs ? ` ${attrs}` : ''}></div></div>`;
}

export function select({ options = [], selected = '', attrs = '', cls = '' } = {}) {
  const list = options.map((o) => (typeof o === 'string' ? { value: o, label: o } : { value: o.value ?? o.label, label: o.label }));
  const cur = list.find((o) => o.value === selected) || list[0] || { label: '' };
  return `<div class="el-select${cls ? ` ${cls}` : ''}"><div class="el-select__wrapper"${attrs ? ` ${attrs}` : ''}><div class="el-select__selection"><div class="el-select__selected-item"><span>${esc(cur.label)}</span></div></div><div class="el-select__suffix">${elIcon('chevron-right', 13)}</div></div></div>`;
}

export function textarea({ placeholder = '', text = '', attrs = '', rows = 3 } = {}) {
  return `<div class="el-textarea"><textarea class="el-textarea__inner" rows="${rows}" placeholder="${esc(placeholder)}"${attrs ? ` ${attrs}` : ''}>${esc(text)}</textarea></div>`;
}

export function check(labelHtml, checked = false, attrs = '') {
  return `<label class="el-checkbox${checked ? ' is-checked' : ''}"><span class="el-checkbox__input${checked ? ' is-checked' : ''}"><input class="el-checkbox__original" type="checkbox"${checked ? ' checked' : ''}${attrs ? ` ${attrs}` : ''}><span class="el-checkbox__inner"></span></span><span class="el-checkbox__label">${labelHtml}</span></label>`;
}

export function switchControl(on = true, label = '启用', disabled = false) {
  return `<span class="el-switch${on ? ' is-checked' : ''}${disabled ? ' is-disabled' : ''}"><input class="el-switch__input" type="checkbox" role="switch" aria-checked="${on}" aria-label="${esc(label)}"${on ? ' checked' : ''}${disabled ? ' disabled' : ''}><span class="el-switch__core"></span></span>`;
}

export function banner(kind, html, { iconName = '', action = '' } = {}) {
  const ic = iconName || (kind === 'warn' || kind === 'danger' ? 'alert-triangle' : 'info-circle');
  const map = { ok: 'success', success: 'success', warn: 'warning', warning: 'warning', danger: 'error', error: 'error', info: 'info', '': 'info' };
  const type = map[kind] || 'info';
  return `<div class="el-alert el-alert--${type} is-light" role="${kind === 'danger' ? 'alert' : 'note'}">
          <span class="el-alert__icon">${icon(ic, 16)}</span><div class="el-alert__content">${html}</div>${action}
        </div>`;
}

export function inlineNote(html, iconName = 'info-circle') {
  return banner('info', html, { iconName });
}

export function filterBar(fieldsHtml, file) {
  return `<form class="filter-bar" role="search" aria-label="筛选条件" onsubmit="return false">
          ${fieldsHtml}
          <div class="filter-bar__spacer"></div>
          <div class="filter-bar__actions">
            ${btn('查询', { variant: 'primary', iconName: 'search', attrs: 'type="submit"' })}
            ${btn('重置', { iconName: 'refresh', href: file })}
          </div>
        </form>`;
}

/* ---------------- 表格 / 分页 / 状态 ---------------- */

export function thead(cols) {
  return `<thead><tr>${cols.map((c) => {
    const cls = ['el-table__cell', `${c.cls || ''}`, c.align === 'right' || c.num ? 'is-right' : ''].filter(Boolean).join(' ');
    return `<th class="${cls}"${c.width ? ` style="width:${c.width}"` : ''} scope="col"><div class="cell">${c.label}</div></th>`;
  }).join('')}</tr></thead>`;
}

export function dataTable(cols, rows, { caption = '' } = {}) {
  const head = thead(cols);
  const body = rows.map((cells) => {
    if (typeof cells === 'string') return cells;
    const tds = cells.map((cell, i) => {
      const c = cols[i] || {};
      const cls = ['el-table__cell', `${c.cls || ''}`, c.align === 'right' || c.num ? 'is-right' : ''].filter(Boolean).join(' ');
      return `<td class="${cls}"><div class="cell">${cell}</div></td>`;
    }).join('');
    return `<tr class="el-table__row">${tds}</tr>`;
  }).join('\n          ');
  return `<div class="el-table el-table--fit el-table--enable-row-hover el-table--small" role="table">
          <div class="el-table__inner-wrapper">
            <div class="el-table__header-wrapper"><table class="el-table__header" cellspacing="0" cellpadding="0" border="0"${caption ? ` aria-label="${esc(caption)}"` : ''}${head}</table></div>
            <div class="el-table__body-wrapper"><table class="el-table__body" cellspacing="0" cellpadding="0" border="0"><tbody>
          ${body}
            </tbody></table></div>
          </div>
        </div>`;
}

export function tableCard({ cols, rows, caption = '' }) {
  return `<div class="table-wrap">${dataTable(cols, rows, { caption })}</div>`;
}

export function loadingRows(cols) {
  const widths = ['58%', '42%', '70%', '46%', '36%', '52%', '44%', '60%'];
  return [0, 1, 2, 3, 4, 5].map((r) => cols.map((c, i) => {
    const w = c.cls && c.cls.includes('col-check') ? '14px' : widths[(i + r) % widths.length];
    return `<div class="skeleton-bar" style="width:${w};${c.cls && c.cls.includes('col-actions') ? 'margin-left:auto;' : ''}"></div>`;
  }));
}

export function pager(total, { page = 1, pageSize = 10 } = {}) {
  const pages = Math.max(1, Math.ceil(total / pageSize));
  if (total <= pageSize) return '';
  let nums;
  if (pages <= 5) nums = Array.from({ length: pages }, (_, i) => i + 1);
  else if (page <= 3) nums = [1, 2, 3, '…', pages];
  else if (page >= pages - 2) nums = [1, '…', pages - 2, pages - 1, pages];
  else nums = [1, '…', page, '…', pages];
  const item = (n) => (n === '…'
    ? '<li class="more-pages" aria-hidden="true">…</li>'
    : `<li class="number${n === page ? ' is-active' : ''}"${n === page ? ' aria-current="page"' : ''} aria-label="第 ${n} 页">${n}</li>`);
  return `<nav class="el-pagination el-pagination--small" aria-label="分页">
            <button type="button" class="btn-prev" aria-label="上一页"${page <= 1 ? ' disabled' : ''}>${icon('chevron-right', 13)}</button>
            <ul class="el-pager">${nums.map(item).join('')}</ul>
            <button type="button" class="btn-next" aria-label="下一页"${page >= pages ? ' disabled' : ''}>${icon('chevron-right', 13)}</button>
          </nav>`;
}

export function cardFoot(total, { page = 1, pageSize = 10, left = '', showSize = true, actions = '' } = {}) {
  const from = total === 0 ? 0 : (page - 1) * pageSize + 1;
  const to = Math.min(total, page * pageSize);
  const info = left || `共 ${total} 条${total > 0 ? ` · 第 ${from}–${to} 条` : ''}`;
  const size = total > pageSize && showSize
    ? `<label class="page-size">${select({ options: ['10 条/页', '20 条/页', '50 条/页'], selected: '10 条/页', attrs: 'aria-label="每页条数"' })}</label>`
    : '';
  return `<div class="card__foot">
            <span>${info}</span>
            <div class="row">${actions}${size}${pager(total, { page, pageSize })}</div>
          </div>`;
}

export function stateBlock({ kind = '', iconName = 'folder', title, desc = '', actions = '', code = '' }) {
  return `<div class="state${kind ? ` state--${kind}` : ''}">
            <span class="state__icon">${icon(iconName, 20)}</span>
            <p class="state__title">${esc(title)}</p>
            ${desc ? `<p class="state__desc">${desc}</p>` : ''}
            ${code ? `<span class="state__code">${esc(code)}</span>` : ''}
            ${actions ? `<div class="state__actions">${actions}</div>` : ''}
          </div>`;
}

export function listStateViews({ cols, file, entity, emptyTitle, emptyDesc, emptyHref = '?state=form' }) {
  const skeleton = `<div data-view="loading">
          <div class="table-wrap skeleton-table">${dataTable(cols, loadingRows(cols))}</div>
          <div class="card__foot"><span class="row"><span class="spinner"></span><span>正在加载${esc(entity)}…</span></span></div>
        </div>`;
  const error = `<div data-view="error">
          ${stateBlock({
            kind: 'error',
            iconName: 'alert-triangle',
            title: `${entity}加载失败`,
            desc: '无法连接到服务端，请检查网络连接后重试。',
            code: 'REQUEST_TIMEOUT · 504',
            actions: `${btn('重新加载', { variant: 'primary', iconName: 'refresh', href: file })}${btn('查看服务状态', { href: 'platform-monitor.html' })}`,
          })}
        </div>`;
  const empty = `<div data-view="empty">
          ${stateBlock({
            kind: 'empty',
            iconName: 'folder',
            title: emptyTitle || `暂无${entity}`,
            desc: emptyDesc || `还没有${entity}数据，新增后将显示在这里。`,
            actions: emptyHref ? btn(`新增${entity}`, { variant: 'primary', iconName: 'plus', href: emptyHref }) : '',
          })}
        </div>`;
  const noresult = `<div data-view="noresult">
          ${stateBlock({
            kind: 'noresult',
            iconName: 'search',
            title: `没有匹配的${entity}`,
            desc: '未找到符合当前筛选条件的结果，请调整关键字或筛选条件后重试。',
            actions: btn('清空筛选', { iconName: 'refresh', href: file }),
          })}
        </div>`;
  return skeleton + error + empty + noresult;
}

export function modal(state, { title, sub = '', size = 'md', body = '', foot = '', flush = false }) {
  const width = size === 'sm' ? 440 : size === 'lg' ? 760 : 560;
  return `<div class="modal" data-view="${state}" role="presentation">
        <a class="modal__scrim" href="?state=default" aria-label="关闭对话框"></a>
        <div class="el-dialog" role="dialog" aria-modal="true" aria-labelledby="dlg-${state}-title" style="width:${width}px;max-width:calc(100vw - 48px)">
          <div class="el-dialog__header">
            <div>
              <h2 class="el-dialog__title" id="dlg-${state}-title">${title}</h2>
              ${sub ? `<p class="modal__sub">${sub}</p>` : ''}
            </div>
            <a class="el-dialog__headerbtn" href="?state=default" aria-label="关闭">${icon('x', 18)}</a>
          </div>
          <div class="el-dialog__body${flush ? ' modal__body--flush' : ''}">${body}</div>
          <div class="el-dialog__footer">${foot}</div>
        </div>
      </div>`;
}

export function drawer(state, { title, sub = '', body = '', foot = '' }) {
  return `<div class="drawer" data-view="${state}" role="presentation">
        <a class="drawer__scrim" href="?state=default" aria-label="关闭抽屉"></a>
        <aside class="el-drawer rtl" role="dialog" aria-modal="true" aria-labelledby="drw-${state}-title" style="width:min(680px,92vw)">
          <div class="el-drawer__header">
            <div>
              <h2 class="el-drawer__title" id="drw-${state}-title">${title}</h2>
              ${sub ? `<p class="modal__sub">${sub}</p>` : ''}
            </div>
            <a class="el-drawer__close-btn" href="?state=default" aria-label="关闭">${icon('x', 18)}</a>
          </div>
          <div class="el-drawer__body">${body}</div>
          ${foot ? `<div class="el-drawer__footer">${foot}</div>` : ''}
        </aside>
      </div>`;
}

export function modalFoot(cancelLabel = '取消', saveLabel = '保存', { danger = false, extra = '' } = {}) {
  return `${extra}${btn(cancelLabel, { href: '?state=default' })}${btn(saveLabel, { variant: danger ? 'danger' : 'primary', href: '?state=default' })}`;
}

export function cellEntity({ name, sub = '', avatar = '', tone = '', subMono = false }) {
  return `<div class="cell-entity">${avatar ? `<span class="avatar avatar--sm${tone ? ` avatar--${tone}` : ''}" aria-hidden="true">${avatar.startsWith('<') ? avatar : esc(avatar)}</span>` : ''}<span class="cell-entity__text"><strong>${name}</strong>${sub ? `<small${subMono ? ' class="mono"' : ''}>${sub}</small>` : ''}</span></div>`;
}

export function code(text) {
  return `<span class="code-inline">${esc(text)}</span>`;
}

export function copyBtn(label = '复制') {
  return `<button type="button" class="el-button el-button--small is-text copy-btn" aria-label="${esc(label)}" title="${esc(label)}">${elIcon('copy', 13)}</button>`;
}
