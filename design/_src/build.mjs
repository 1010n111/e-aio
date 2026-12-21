import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { homeHtml } from './home.mjs';
import { loginHtml } from './auth.mjs';
import { platformPages } from './platform.mjs';
import { iamPages } from './iam.mjs';
import { page, btn, tag, icon } from './lib.mjs';

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const pages = [
  { file: 'home.html', render: homeHtml },
  { file: 'login.html', render: loginHtml },
  ...platformPages,
  ...iamPages,
];
for (const { file, render } of pages) {
  const html = render();
  fs.writeFileSync(path.join(root, file), html);
  console.log('built', file, html.length);
}

const titleOf = (file) => {
  try {
    const m = fs.readFileSync(path.join(root, file), 'utf8').match(/<title>([^<]+) · e-aio<\/title>/);
    return m ? m[1] : file;
  } catch { return file; }
};
const groups = [
  { title: '全局', items: [['工作台', 'home.html'], ['登录', 'login.html']] },
  { title: '平台管理', items: platformPages.map((p) => [titleOf(p.file), p.file]) },
  { title: '身份与权限', items: iamPages.map((p) => [titleOf(p.file), p.file]) },
];
const body = `<div class="stack">
  <section class="card"><div class="card__head"><div><div class="card__title">e-aio PC 设计语言与原型索引</div><div class="card__sub">开源 Element Plus 基础组件 · 品牌令牌覆盖 · 22 个页面状态可切换</div></div></div>
    <div class="card__body">
      <div class="stack">
        <div style="max-width:66ch"><strong>基础组件：</strong>Element Plus 组件样式（按钮 / 输入 / 选择 / 复选框 / 开关 / 表格 / 分页 / 标签 / 提示 / 弹窗 / 抽屉）直接复用开源实现，仅用 <code class="mono">tokens.css</code> 中的 <code class="mono">--el-*</code> 变量替换主题，业务样式不再自造基础控件。</div>
        <div style="max-width:66ch"><strong>设计令牌：</strong>主色 <span class="mono">#1f4ed8</span>、标题墨色 <span class="mono">#13202d</span>、4px 间距体系、6px 圆角、组件高度 32px、表头 40px / 表格行高 44px。</div>
        <div style="max-width:66ch"><strong>状态预览：</strong>在任意页面 URL 后加 <code class="mono">?state=loading</code>、<code class="mono">?state=error</code>、<code class="mono">?state=empty</code>、<code class="mono">?state=form</code> 等查看交互态。</div>
      </div>
    </div>
  </section>
  <div class="module-grid">
    ${groups.map((g) => `<section class="card module-card"><div class="card__head"><div><div class="card__title">${g.title}</div><div class="card__sub">${g.items.length} 个页面</div></div></div><div class="card__body"><div class="module-links">
      ${g.items.map(([name, href]) => `<a class="module-link" href="${href}">${icon('file', 15)}<span>${name}</span></a>`).join('\n      ')}
    </div></div></section>`).join('\n    ')}
  </div>
</div>`;
fs.writeFileSync(path.join(root, 'index.html'), page({
  file: 'index.html', title: '设计语言与组件', active: 'home', centerHead: true,
  crumb: [{ label: '设计语言与组件' }], body,
}));
console.log('built index.html');
