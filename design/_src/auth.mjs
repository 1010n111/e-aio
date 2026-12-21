import { SPRITE, brandMark, btn, field, input, banner, icon, esc } from './lib.mjs';

export function loginHtml() {
  const loginForm = `<div data-view="auth-default">
    <div class="auth__head">
      <h1>欢迎回来</h1>
      <p>使用企业账号登录 e-aio 工作台。</p>
    </div>
    <form class="auth__form" action="home.html" method="get">
      ${field('用户名', input({ placeholder: '请输入用户名', iconName: 'user', attrs: 'autocomplete="username" aria-label="用户名"' }))}
      ${field('密码', input({ placeholder: '请输入密码', iconName: 'lock', type: 'password', attrs: 'autocomplete="current-password" aria-label="密码"' }))}
      ${field('验证码', `<div class="auth__captcha">${input({ placeholder: '请输入验证码', attrs: 'autocomplete="off" aria-label="验证码"' })}<button type="button" class="captcha-img" aria-label="验证码 ABC7，点击刷新" title="点击刷新验证码">7K9M</button></div>`)}
      ${btn('登录', { variant: 'primary', size: 'lg', cls: 'btn-block', attrs: 'type="submit"' })}
    </form>
    <div class="auth__row">
      <span class="cell-sub">${icon('info-circle', 14)} 登录后可能需要完成两步验证，请提前打开身份验证器。</span>
    </div>
  </div>`;

  const mfaForm = `<div data-view="auth-mfa">
    <div class="auth__head">
      <h1>两步验证</h1>
      <p>请输入身份验证器应用中的 6 位动态验证码，以完成登录。</p>
    </div>
    <div class="auth__alert">
      ${banner('info', '该账号已开启 MFA，请输入认证器中的 6 位动态码')}
    </div>
    <div class="auth__form">
      ${field('动态验证码', '<input class="totp-input" type="text" inputmode="numeric" maxlength="6" autocomplete="one-time-code" placeholder="000000" aria-label="6 位动态验证码">')}
      ${btn('验证并登录', { variant: 'primary', size: 'lg', cls: 'btn-block', href: 'home.html' })}
      <div class="auth__row auth__row--center">
        <a class="auth__back" href="?state=default">返回账号密码</a>
      </div>
    </div>
  </div>`;

  return `<!doctype html>
<html lang="zh-CN">
<head>
  <meta charset="utf-8">
  <meta name="viewport" content="width=device-width, initial-scale=1">
  <title>登录 · e-aio</title>
  <meta name="dsh-design" content="web 1440x900">
  <meta name="dsh-states" content="default, mfa">
  <link rel="stylesheet" href="vendor/element-plus/index.css">
  <link rel="stylesheet" href="tokens.css">
  <link rel="stylesheet" href="app.css">
  <script>try{var s=new URLSearchParams(location.search).get('state');if(s)document.documentElement.dataset.state=s;}catch(e){}</script>
</head>
<body>
${SPRITE}
<a class="skip-link" href="#auth-main">跳到登录表单</a>
<main class="auth" id="auth-main">
  <div class="auth__wrap">
    <div class="auth__brand">
      ${brandMark('light')}
      <span class="auth__brand-name"><strong>e-aio</strong><small>企业级一体化运营平台</small></span>
    </div>
    <div class="auth__card">
      ${loginForm}
      ${mfaForm}
    </div>
  </div>
</main>
</body>
</html>
`;
}
