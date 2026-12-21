import {
  page, filterBar, dataTable, cardFoot, listStateViews, esc,
} from './lib.mjs';

export function listScreen({
  file,
  active,
  title,
  group = '平台管理',
  kicker = '',
  desc = '',
  pageActions = '',
  cardTitle,
  cardSub = '',
  count = '',
  tools = '',
  filter = '',
  cols,
  rows,
  total = rows.length,
  page: curPage = 1,
  pageSize = 10,
  caption = '',
  foot = '',
  overlays = '',
  extraStates = [],
  entity,
  emptyTitle,
  emptyDesc,
  emptyHref = '?state=form',
}) {
  const label = title;
  const card = `<section class="card" aria-label="${esc(label)}">
  <div class="card__head">
    <div>
      <div class="card__title">${esc(cardTitle || label)}${count !== '' ? `<span class="count">${count}</span>` : ''}</div>
      ${cardSub ? `<div class="card__sub">${cardSub}</div>` : ''}
    </div>
    ${tools ? `<div class="card__tools">${tools}</div>` : ''}
  </div>
  ${filter ? filterBar(filter, file) : ''}
  <div class="table-wrap">
    ${dataTable(cols, rows, { caption: caption || cardTitle || label })}
  </div>
  ${foot || cardFoot(total, { page: curPage, pageSize })}
</section>`;
  const states = ['default', 'loading', 'empty', 'error', 'noresult', ...extraStates].join(', ');
  const views = listStateViews({
    cols,
    file,
    entity: entity || label,
    emptyTitle,
    emptyDesc,
    emptyHref,
  });
  return page({
    file,
    active,
    title,
    kicker,
    desc,
    actions: pageActions,
    crumb: [{ label: '首页', href: 'home.html' }, { label: group }, { label }],
    body: `<div data-view="content">${card}</div>
${overlays}
${views}`,
    states,
  });
}

export function actionBtn(label, { danger = false, iconName = '', disabled = false } = {}) {
  return `<button type="button" class="el-button el-button--small is-link ${danger ? 'el-button--danger' : 'el-button--primary'}"${disabled ? ' disabled' : ''}>${iconName ? `<span class="el-icon"><svg class="icon" width="14" height="14" aria-hidden="true"><use href="#ic-tabler-${iconName}-outline"></use></svg></span>` : ''}<span>${esc(label)}</span></button>`;
}
