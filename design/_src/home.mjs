import { page, icon, btn, tag } from './lib.mjs';

const quick = [
  ['新增用户', '创建账号并分配角色', 'user', 'iam-user.html?state=form'],
  ['组织管理', '维护组织树与成员', 'users', 'iam-org.html'],
  ['角色权限', '配置角色与授权范围', 'shield-check', 'iam-role.html'],
  ['公告管理', '发布通知与公告', 'bell', 'platform-notice.html'],
  ['定时任务', '查看调度与执行记录', 'clock', 'platform-job.html'],
  ['系统参数', '调整运行期参数', 'settings', 'platform-param.html'],
  ['监测告警', '健康检查与告警处置', 'activity', 'platform-monitor.html'],
  ['IAM 事件', '追溯安全与授权变更', 'clipboard', 'iam-event.html'],
];

const todos = [
  ['差旅报销单 · 周亦 提交', '金额 ¥12,480.00 · 研发中心 · 2 个附件', '紧急', 'bad', '2 小时前'],
  ['月度结账检查 · 财务部 发起', '12 月结账前置检查 · 共 8 项', '今日到期', 'warn', '5 小时前'],
  ['新员工账号开通 · 沈知微 提交', '入职 3 人 · 研发中心', '待处理', 'info', '昨天 18:20'],
  ['权限变更申请 · 陈序 提交', '申请 data_admin 角色 · 3 天', '待确认', 'plain', '昨天 16:05'],
  ['供应商准入 · 许清和 提交', '供应商编号 SUP-2026-118', '进行中', 'plain', '12-19'],
];

const notices = [
  ['关于 2027 年元旦假期值班安排的通知', '行政部 · 全部组织', '12-19'],
  ['平台 v2.4 升级公告', '信息技术部 · 全部组织', '12-15'],
  ['财务共享中心报销流程调整', '财务部 · 财务部', '12-12'],
];

const platformLinks = [
  ['参数管理', 'platform-param.html', 'settings'],
  ['字典管理', 'platform-dict.html', 'book'],
  ['定时任务', 'platform-job.html', 'clock'],
  ['文件中心', 'platform-file.html', 'folder'],
  ['Excel 任务', 'platform-excel.html', 'table'],
  ['公告管理', 'platform-notice.html', 'bell'],
  ['通知模板', 'platform-notify-template.html', 'mail'],
  ['监测与告警', 'platform-monitor.html', 'activity'],
];

const iamLinks = [
  ['组织管理', 'iam-org.html', 'users'],
  ['用户管理', 'iam-user.html', 'user'],
  ['角色管理', 'iam-role.html', 'shield'],
  ['权限管理', 'iam-permission.html', 'key'],
  ['数据范围', 'iam-data-scope.html', 'world'],
  ['字段级权限', 'iam-field.html', 'eye'],
  ['ABAC 策略', 'iam-abac.html', 'adjustments'],
  ['职责分离（SoD）', 'iam-sod.html', 'shield-check'],
  ['外部身份源', 'iam-idp.html', 'switch-horizontal'],
  ['会话管理', 'iam-session.html', 'device-desktop'],
  ['联系人管理', 'iam-contact.html', 'address-book'],
  ['IAM 事件', 'iam-event.html', 'clipboard'],
];

export function homeHtml() {
  const body = `<div class="stack">
  <section class="hero" aria-label="欢迎">
    <div class="hero__hello">WORKBENCH · 2026-12-21 星期一</div>
    <h1>早上好，林知远</h1>
    <p>今天有 <strong>5</strong> 项待办等待处理，其中 <strong>2</strong> 项即将超时。你当前以「超级管理员」身份登录，所属组织为集团总部。</p>
    <div class="hero__meta">
      <span class="meta-chip">${icon('clock', 14)}上次登录 <strong>2026-12-20 18:42</strong></span>
      <span class="meta-chip">${icon('shield-check', 14)}MFA <strong>已开启</strong></span>
      <span class="meta-chip">${icon('users', 14)}当前在线 <strong>36 人</strong></span>
      <span class="meta-chip">${icon('alert-triangle', 14)}未解决告警 <strong>2 条</strong></span>
    </div>
  </section>

  <section class="card" aria-label="快捷入口">
    <div class="card__head">
      <div>
        <div class="card__title">快捷入口</div>
        <div class="card__sub">常用功能，一键直达</div>
      </div>
    </div>
    <div class="card__body">
      <div class="quick-grid">
        ${quick.map(([name, desc, ic, href]) => `<a class="quick-item" href="${href}">
          <span class="quick-item__icon">${icon(ic, 17)}</span>
          <span class="quick-item__text"><strong>${name}</strong><small>${desc}</small></span>
        </a>`).join('\n        ')}
      </div>
    </div>
  </section>

  <div class="two-col">
    <section class="card" aria-label="我的待办">
      <div class="card__head">
        <div>
          <div class="card__title">我的待办<span class="count">5</span></div>
          <div class="card__sub">按截止时间倒序排列</div>
        </div>
        <div class="card__tools">${btn('刷新', { iconName: 'refresh', size: 'sm', href: 'home.html' })}</div>
      </div>
      <div class="list-rows">
        ${todos.map(([title, desc, label, tone, time]) => `<div class="list-row">
          <div class="list-row__main">
            <div class="list-row__title">${title}</div>
            <div class="list-row__desc">${desc}</div>
          </div>
          ${tag(label, tone)}
          <span class="list-row__time">${time}</span>
        </div>`).join('\n        ')}
      </div>
    </section>

    <section class="card" aria-label="公告与动态">
      <div class="card__head">
        <div>
          <div class="card__title">公告与动态<span class="count">3</span></div>
          <div class="card__sub">最近发布的平台公告</div>
        </div>
        <div class="card__tools"><a class="link-btn" href="platform-notice.html">查看全部 ${icon('chevron-right', 13)}</a></div>
      </div>
      <div class="list-rows">
        ${notices.map(([title, desc, time]) => `<a class="list-row" href="platform-notice.html">
          <div class="list-row__main">
            <div class="list-row__title">${title}</div>
            <div class="list-row__desc">${desc}</div>
          </div>
          <span class="list-row__time">${time}</span>
        </a>`).join('\n        ')}
      </div>
    </section>
  </div>

  <div class="module-grid">
    <section class="card module-card" aria-label="平台管理">
      <div class="card__head">
        <div>
          <div class="card__title">平台管理</div>
          <div class="card__sub">8 个页面 · 参数、字典、任务、文件与监测</div>
        </div>
        <div class="card__tools"><a class="link-btn" href="platform-param.html">进入模块 ${icon('chevron-right', 13)}</a></div>
      </div>
      <div class="card__body">
        <div class="module-links">
          ${platformLinks.map(([name, href, ic]) => `<a class="module-link" href="${href}">${icon(ic, 15)}<span>${name}</span></a>`).join('\n          ')}
        </div>
      </div>
    </section>
    <section class="card module-card" aria-label="身份与权限">
      <div class="card__head">
        <div>
          <div class="card__title">身份与权限</div>
          <div class="card__sub">12 个页面 · 组织、用户、策略与审计</div>
        </div>
        <div class="card__tools"><a class="link-btn" href="iam-org.html">进入模块 ${icon('chevron-right', 13)}</a></div>
      </div>
      <div class="card__body">
        <div class="module-links">
          ${iamLinks.map(([name, href, ic]) => `<a class="module-link" href="${href}">${icon(ic, 15)}<span>${name}</span></a>`).join('\n          ')}
        </div>
      </div>
    </section>
  </div>
</div>`;

  return page({
    file: 'home.html',
    title: '工作台',
    active: 'home',
    crumb: [{ label: '工作台' }],
    kicker: 'WORKBENCH · HOME',
    desc: '总览个人待办、平台公告与常用模块入口。',
    body,
  });
}
