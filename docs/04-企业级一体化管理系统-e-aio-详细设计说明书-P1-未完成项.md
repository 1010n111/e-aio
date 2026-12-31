---
title: 企业级一体化管理系统详细设计说明书 · 第 P1 册（分册六）· 未完成项台账
type: 详细设计说明书（DD）· 分册
phase: 详细设计（P1）
version: V1.2
status: 已复核（含 #99 文档收口）
date: 2026-12-21
updated: 2026-12-31
tags:
  - e-aio
  - DD
  - P1
  - 未完成项
  - 台账
---

# P1 未完成项台账

> 用途：集中登记 P1 各册核查发现的未完成项，并记录已完成项的关闭证据；真正未完成、待决策或保留的条目保留在对应分节中。
> 基线：`main` HEAD `c20f5a8`（2026-12-31 复核），工作区干净。
> 范围：P0 工程地基、P1 platform / iam / audit 设计册遗留，以及前端收口与会话复核结果。
> 2026-12-31 复核：PR #80（`feat/portal`，合并 `5ea478b`）与 PR #95（`feat/p1-gap`，合并 `c20f5a8`）均已合入 main，main CI run `52918129196` 通过；FE-01～FE-07、UI 基线 P0-1～P1-7、audit A-GAP-01～A-GAP-07 已验证关闭。
> 2026-12-31 #99 文档收口：S3 存储适配器（#97）、SAML2 内嵌 IdP 登录闭环与端点路径裁决（#98/ADR-0003）、L-7/L-8/L-10 文档一致性均已关闭；L-5（真实外部 IdP/证书验证）及其他保留项仍见 3.1～3.3 与第四节。`Saml2SsoIT` 已随 #98 合入，本机无 Docker 未执行，已在集成测试套件登记。

## 一、结论摘要

- P0 工程地基（tag `v0.1.0-p0`）与 P1 platform（issue #12–#27）已完成；IAM 后端接口已交付；P1-5 audit 的 M4–M6 主体已实现并并入主干（`c20f5a8`）。
- **IAM 前端已按设计册 P1-4 3.12 收口**：动态路由消费 `menuTree`，岗位、员工档案、个人中心及登录页 SSO 入口已补齐，顶栏模块标签由模块解析生成。
- **P1-5 audit 的运行闭环与 M6 代码项已通过 CI 阶段 5 集成实测**：#89/#90/#91 已补齐定时链校验/告警升级/归档抽检、platform 契约接入、CSV/JSONL 导出、A7/A8 与依赖方向断言、WORM/哈希链/fallback 集成用例、`V6__indexes.sql`、`audit_login_log` 清理与归档恢复演练脚本、可选 portal 告警通知；PR #95 阶段 5 共 133 项测试通过，main CI 最终通过。audit 仍保留的未完成项见 3.3。
- **P1 可交付遗留已按 #96 收口（#97/#98/#99）**：`S3FileStorage` + `s3` profile（#97）；SAML2 SP `/api/saml2/{metadata,sso,acs}` + `POST /api/iam/auth/SsoExchange` 内嵌 IdP 闭环（#98，端点路径按 ADR-0003 裁决）；L-7/L-8/L-10 文档口径一致（#99）。**真实外部 IdP/证书验证（L-5）仍保留**。
- 当前真正未完成项主要集中在：信创数据库方言、KMS/HSM、短信 MFA、SAML2 真实 IdP 验证（L-5）、数据权限申请流程、平台 P2 能力（流程任务、富文本公告、EMAIL/SMS 编排、水印/病毒扫描、跨时区、可观测性），以及 audit 的 #6/#13/#14/#15 与 `audit_login_log` 分区决策。
- workflow+approval、mdm、oa、portal 已全部合入 `main`（portal 经 PR #80，其余经既有主干合并）。
- **前端路由与 UI 基线已按 #92/#93/#94/#80 收口**：动态路由、`beforeEach` 权限守卫、岗位/员工档案/SSO 入口、兜底菜单与顶栏模块标签、共享设计令牌、页面壳层/持久错误态/空态下一步/筛选区按钮状态与登录页内联错误均已落地；#94 经 `npm run lint`、`npm test`（29 文件 / 227 用例）、`npm run build` 验证通过。FE-04 个人中心入口由 `feat/portal` 提交 `e8d21f0` 补齐，个人中心“我的会话”与“MFA 绑定/恢复码”入口已交付。

## 二、前端未完成项（已关闭）

| 编号 | 未完成项 | 现状与证据 | 设计依据 | 建议承接 |
|---|---|---|---|---|
| FE-01 ✅ | 动态路由未实现 | 已关闭（`router/index.js:388` `addRoute` 消费 `menuTree`，#93） | P1-4 3.12.2；P1-2 `:878` 路由与菜单由 permission 树驱动；P0 `:560` 动态菜单留 P1 | 前端路由重构（P1-4 收口） |
| FE-02 ✅ | 缺少岗位管理页面 | 已关闭（`views/iam/position/PositionList.vue` 与 `/iam/position` 路由，#92） | P1-4 3.12.1（约 `:1307`） | 前端补页，对接既有 IAM 岗位接口 |
| FE-03 ✅ | 缺少员工档案页面 | 已关闭（`views/iam/employee/EmployeeList.vue` 与 `/iam/employee` 路由，#92） | P1-4 3.12.1；FR-HR-07 | 前端补页 |
| FE-04 ✅ | 缺少个人中心 | 已关闭：`frontend/src/views/portal/profile/ProfileView.vue` 提供资料、改密与偏好设置；`e8d21f0` 增加“我的会话” `/iam/session` 与“MFA 绑定/恢复码” `/iam/mfa` 入口，目标页面由 #92/#93 交付 | P1-4 3.12.1 | 随 portal 分支并入，复用 `AuthnApi` |
| FE-05 ✅ | 登录页缺 SSO 入口 | 已关闭（#92 补 `ssoOptions`/`handleSso`，按 `sso_config` 渲染；真实 SAML2 IdP 验证仍见 BE-04） | P1-4 3.12；SSO/LDAP 配置页已存在 | 前端补登录入口；依赖后端 SAML2（见 3.2 L-5） |
| FE-06 ✅ | 无全局路由权限守卫 | 已关闭（`router/index.js:412` `beforeEach` 与 `10401` 跳转登录，#93） | P1-4 3.12.2；P1-2 `:878` | 随 FE-01 一并实现 |
| FE-07 ✅ | 兜底菜单与顶栏标签不完整 | 已关闭（`menu.js` `FALLBACK_MENUS`/`resolveStageLabel` 覆盖 platform 八页与个人中心入口，#93） | P1-3 7.5 L1；docs/design/review-baseline.md P1-6 | 前端收口；随动态菜单/权限点补齐 |

### UI 评审基线遗留（docs/design/review-baseline.md）

| 编号 | 问题 | 现状 |
|---|---|---|
| P0-1 ✅ | 无共享设计令牌层 | 已关闭：`frontend/src/styles/tokens.css` 由 `--el-*` 派生，覆盖色板/状态色/字号/间距/圆角/阴影，`main.js` 引入；`pageStates.test.js` 断言 |
| P0-2 ✅ | 页面壳层（标题/主动作位置）漂移 | 已关闭：`PageHeader.vue` + 全局 `.el-card__header` 规整，iam/platform/oa 代表列表页与壳层已采用 |
| P0-3 ✅ | 首屏加载失败仅 toast，无页内持久错误态 | 已关闭：`PageError.vue`（`role="alert"` + 重试）接入 `AppLayout.vue` 启动失败与 6 个代表列表页；失败文案通过 `describeIamFailure` 展示 |
| P0-4 ✅ | 空态仅一行字，无下一步动作 | 已关闭：`PageEmpty.vue` + `pageState.js` 区分无数据/筛选无匹配，提供新增或清空筛选动作 |
| P1-5 ✅ | 筛选区/按钮状态不统一 | 已关闭：`FilterBar.vue` 固定查询→重置顺序与 `:loading`/`:disabled`；platform/oa 筛选按钮与 `#909399` 等硬编码色值已归一化 |
| P1-6 ✅ | 顶部岗位标签写死 | 已关闭（#93，`menu.js`/`resolveStageLabel` 已覆盖） |
| P1-7 ✅ | 登录页错误不内联、缺产品标识 | 已关闭：`LoginView.vue` 已有 420px 单卡片与产品标识，#94 将校验/验证码/登录/MFA 失败改为卡片内 `PageError` 内联提示 |

## 三、平台与后端设计遗留

### 3.1 P1-3 platform 册 7.5（`docs/04-...-P1-3-platform.md:2552-2565`）

| 编号 | 遗留项 | 状态 | 承接 |
|---|---|---|---|
| L1 ✅ | `TenantCtx`、认证/授权、动态菜单、`v-hasPermi`、数据权限细粒度 | 已关闭 | IAM 后端已交付；前端 FE-01/06/07 已关闭 |
| L2 ✅ | `AuditApi` 落库、WORM、哈希链、`@AuditLog` 切面 | 已关闭 | audit A-GAP-01～07 已交付并通过主干 CI |
| L3 | 业务流程任务 handler（库存预警、逾期、对账、归档等） | 未完成 | P2/P3 业务分册 |
| L4 | 富文本公告 + HTML 白名单消毒、公告按角色投递 | 未完成 | P2 portal/通知专项 |
| L5 | EMAIL/SMS 渠道发送编排、模板多语言 | 未完成 | P2 portal |
| L6 | 二进制水印（PDF/Excel）、文件内容病毒扫描 | 未完成 | P2 安全专项 |
| L7 | 跨时区展示切换与按组织时区聚合 | 未完成 | P2 i18n/报表 |
| L8 | Micrometer Tracing/OTel 桥接、Grafana 面板与 Prometheus 规则 | 未完成 | P2 可观测性专项 |
| L9 | 信创数据库方言抽象（含 `jsonb` 替代） | 未完成 | P1 另册（P0 册 6.3 第 6 条，未开始） |
| L10 ✅ | `application-local.yml` 时区说明文档措辞收尾 | 已关闭（#99） | P1-3 `:1332` 按 `application.yml:27` 的 Hikari `connection-init-sql: SET TIME ZONE 'UTC'` 改写，与 `application-local.yml:8-10` 注释一致；请求层统一引用 `frontend/src/api/request.js`，P1-3 已无旧路径残留 |

补充：**S3FileStorage 与 `s3` profile 已关闭（#97）**：`S3FileStorage`（`@Profile("s3")`、`type()=S3`）经 `FileStorage`/`FileAppService` 按 `file.storage_type` 按行路由，S3 异常映射 `20015` 且不回落 Local；验收以 #97 分支的 MinIO HTTP 级集成测试与门禁结果为准。本轮 #99 仅做文档核对，未改源码。`platform.file.session-retain-days` 等 3 个参数已由 `R__platform_seed.sql:22-24` 补齐，不列为遗留。

### 3.2 P1-4 iam 册 7.6（`docs/04-...-P1-4-iam.md:2765-2780`）

| 编号 | 遗留项 | 状态/承接 |
|---|---|---|
| L-1 ✅ | M2 契约补齐 | 已关闭 |
| L-2 ✅ | ADR-0003 | 已完成 |
| L-3 | KMS/HSM 密钥托管 | 未完成；当前环境变量/参数 + 手工轮换，P3 |
| L-4 | 短信 MFA | 未完成，仅 TOTP；P2/P3 |
| L-5 | SAML2 真实 IdP/证书验证 | **保留未完成**：#98 仅完成内嵌 IdP 签名断言闭环；真实外部 IdP/证书环境与 SP 签名/加密凭据仍待验证 |
| L-6 | 数据权限申请/授权/回收流程 | 未完成，P2+approval |
| L-7 ✅ | platform 册与 iam 册契约一致性收口 | 已关闭（#99）：P1-2 §4.6（`:592-682`）镜像已补齐到实际 `com.eaio.iam.api`（`AuthnApi` 默认方法、`TenantCtxProvider.runAs(Callable)`、`UserApi.unlock`），§5.4.2（`:802-809`）与 §4.7 明确指向 P1-4 唯一权威（21100 旧号作废）；保留 `up`（与 `UserApi.java:19` 等实际接口及 P1-4 §3.9 一致） |
| L-8 ✅ | migration 文件命名规范 | 已关闭（#99）：P1-1 `:434` 的 iam 首个迁移改为 `V1__baseline.sql` 并注明 I-13 裁决；与 `backend/e-aio/e-aio-iam/src/main/resources/db/migration/iam/V1__baseline.sql` 一致，未改任何已执行迁移 |
| L-9 | 闭包表一致性校验只告警、不自动修复 | 保留项（人工修复） |

### 3.3 P1-5 audit 册 7.6（`docs/04-...-P1-5-audit.md:3820-3848`）

代码现状：`backend/e-aio/e-aio-audit/`（96 个 Java 文件、8 个 SQL）已并入主干；实现时 `mvn -B verify -DskipITs` 通过（408 项测试，0 errors / 0 failures）。

| 编号 | 未完成项 | 现状与证据 |
|---|---|---|
| A-GAP-01 ✅ | 定时链校验、告警升级、归档抽检任务缺失 | 已关闭：`AuditChainVerifyJob`、`AuditAlertEscalationJob`、`AuditArchiveVerifyJob` 已实现 `JobHandler`，`audit.chain.verify` / `audit.alert.escalate` / `audit.archive.verify` 配置见 `AuditJobSettings.java` |
| A-GAP-02 ✅ | 未接入 platform 调度/参数/缓存契约 | 已关闭：`AuditJobSchedulerRegistration` 接入 `SchedulerApi`，`AuditJobSettings` 接入 `ParamApi`，`AuditStatsCache` 接入 `CacheApi`；定时任务注册与互斥锁由 `AuditSchedulerLocker` 提供 |
| A-GAP-03 ✅ | 告警窗口计数与统计缓存未接入 Redis | 已关闭：`AlertMetrics`/`AuditWriteFailureWindow` 使用 Redis 窗口计数与去重，统计缓存经 `CacheApi` 接入 |
| A-GAP-04 ✅ | 导出格式未按设计全部支持 | 已关闭：`AuditExportService.java:42-55` 支持 `CSV`、`XLSX`、`JSONL` |
| A-GAP-05 ✅ | 架构断言 A7/A8 缺失 | 已关闭：`ArchitectureTest.java:370` 起已增加审计流水仓储只增不改断言、控制组“有牙齿”用例及 API 依赖方向断言 |
| A-GAP-06 ✅ | 防篡改与集成验收用例不足 | 已关闭：`AuditWormIT`、`AuditHashChainIT`、`AuditAlertNotificationIT`、`AuditPortFallbackIT` 已落地；PR #95 阶段 5 通过，main CI 通过 |
| A-GAP-07 ✅ | M6 收口项未完成 | 代码项已关闭：`V6__indexes.sql`、`scripts/audit-login-log-cleanup.sql`（180 天保留分批清理）、`scripts/audit-archive-restore-drill.sh` 已落地；告警经 `ObjectProvider<AuditNotifyPort>` 可选接 portal，无 portal 时保持 `SKIPPED`。`audit_login_log` 分区化仍待部署方决策（见 #7） |

设计册 7.6 原登记遗留项状态：

| 编号 | 遗留项 | 状态 |
|---|---|---|
| #17 ✅ | 审计 M6 收口项：归档自动化与演练、告警接 portal、V6 索引调优、`login_log` 分区化评估 | 已关闭（代码项落地；分区化决策归入 #7） |
| #19 ✅ | `AuditPort` 适配器与 platform fallback 切换验证（M5 收口） | 已关闭（`AuditPortFallbackIT` 已落地，阶段 5 通过） |
| #6 | FR-AUD-01 读操作采集需架构评审 | 未完成，待架构评审 |
| #7 | `audit_login_log` 清理策略待 M6 决策 | 部分完成：保留天数分批清理脚本已落地（默认 180 天）；分区化仍待部署方决策 |
| #11 | 冻结预置项删除保护依赖应用层 | 保留项 |
| #12 | `TRUNCATE` 依赖 `REVOKE` | 保留项 |
| #13 | 归档文件未加密 | 未完成 |
| #14 | 溢出目录需持久卷 | 部署要求，未落地 |
| #15 | 外部锚定运维事项 | 未完成（运维要求，未落地） |

## 四、后续批次与设计册

| 批次 | 内容 | 状态 |
|---|---|---|
| P1 队列 6–9 | workflow+approval、mdm、oa、portal | ✅ 已合入 `main`（portal 经 PR #80，合并 `5ea478b`） |
| P1 另册 | 信创数据库方言抽象 | 未开始（未完成） |
| P1 可交付遗留（#96） | #97 S3 存储适配器、#98 SAML2 内嵌 IdP 闭环、#99 L-7/L-8/L-10 文档收口与 ADR-0003 端点裁决 | ✅ #99 文档收口完成；#97/#98 实现与实测门禁见各自分支（真实 IdP 验证 L-5 仍保留） |
| P1 收口 | 前端动态路由/缺失页/权限守卫、platform 遗留前端接入 | ✅ 已完成（#92/#93/#94/#80） |

## 五、核查边界

- 本次为文档复核，以静态文件与符号扫描为主，未修改业务代码、未运行 `npm run lint/test/build`、未启动前后端服务。
- P1-5 的 `mvn -B verify -DskipITs` 通过（408 项测试）是模块交付时的既存结果；PR #95 阶段 5 与 main CI run `52918129196` 为自动化流水线结果，本次未重新执行长测试。
- 2026-12-31 #99 仅修改文档（P1-1/P1-2/P1-3/P1-4/未完成项/`api-conventions.md`），未改业务代码、迁移、`tech-stack.md`；S3 与 SAML2 的实现与运行门禁由 #97/#98 各自分支负责，本任务未重新执行 `mvn`/`npm` 门禁。
- 端点路径裁决以 [ADR-0003](adr/0003-protocol-endpoint-exceptions.md) 为准：P1-4 §3.3.2 与 §5.2 第 46 行统一为 `/api/saml2/{metadata,sso,acs}`，`api-conventions.md` 例外表已含 `/saml2/*` 并补 context-path 说明。
- 设计册行号以 2026-12-31 工作区版本为准，后续改动可能导致偏移。
