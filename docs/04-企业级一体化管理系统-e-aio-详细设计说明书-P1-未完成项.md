---
title: 企业级一体化管理系统详细设计说明书 · 第 P1 册（分册六）· 未完成项台账
type: 详细设计说明书（DD）· 分册
phase: 详细设计（P1）
version: V1.0
status: 记录中
date: 2026-12-21
tags:
  - e-aio
  - DD
  - P1
  - 未完成项
  - 台账
---

# P1 未完成项台账

> 用途：集中登记截至 2026-12-21 核查到的未完成项，避免分散在 P1-3 / P1-4 / P1-5 各册 7.5、7.6 节与前端实现之间遗漏。
> 基线：`main` HEAD `4a5f440`（P1-5 audit 已并入），工作区干净。
> 范围：P0 工程地基、P1 platform / iam / audit 设计册遗留，以及本次对 P1-5 audit 实现的只读复核；前端条目沿用 2026-12-21 原只读核查结果。
> 2026-12-31 更新：`ticket/93-router-guard`（#93 F2）、`ticket/92-frontend-pages`（#92 F1）与 `ticket/94-ui-baseline`（#94 F3）依次收口前端项；`feat/portal` 提交 `e8d21f0` 补齐个人中心“我的会话”与“MFA 绑定/恢复码”入口，FE-01～FE-07 已全部关闭。
> 2026-12-31 #99 文档收口：S3 存储适配器（#97）、SAML2 内嵌 IdP 登录闭环（#98，含 `Saml2SsoIT` 但本机无 Docker 未执行）、L-7/L-8/L-10 与端点路径裁决已关闭；L-5 真实外部 IdP/证书验证仍保留。

## 一、结论摘要

- P0 工程地基（tag `v0.1.0-p0`）与 P1 platform（issue #12–#27）已完成；IAM 后端接口已交付；P1-5 audit 的 M4–M5 主体已实现并并入主干（`4a5f440`），其前端页面按设计 3.12 留待 portal 批次。
- **IAM 前端已按设计册 P1-4 3.12 收口**：动态路由消费 `menuTree`，岗位、员工档案、个人中心及登录页 SSO 入口已补齐，顶栏模块标签由模块解析生成。
- **P1-5 audit 的运行闭环与 M6 已通过 CI 阶段 5 集成实测**：#89/#90/#91 已补齐定时链校验/告警升级/归档抽检、platform 契约接入、CSV/JSONL 导出、A7/A8 与依赖方向断言、WORM/哈希链/fallback 集成用例、`V6__indexes.sql`、`audit_login_log` 清理与归档恢复演练脚本、可选 portal 告警通知；PR #95 run `52894479702` 阶段 5 共 133 项测试通过，设计册登记的其他遗留项仍见 3.3。
- 设计册登记的遗留项主要集中在：信创数据库方言、KMS、短信 MFA、SAML2 真实 IdP 验证、数据权限申请流程、S3 存储适配器、平台 P2 能力（流程任务、富文本公告、EMAIL/SMS 编排、水印/病毒扫描、跨时区、可观测性），以及 audit 的 M6 收口项。
- workflow+approval、mdm、oa 已合入 `main`；portal 已由 `feat/portal` 交付，待 PR #80 审核合入。
- **前端路由与 UI 基线已按 #92/#93/#94 收口**：动态路由、`beforeEach` 权限守卫、岗位/员工档案/SSO 入口、兜底菜单与顶栏模块标签、共享设计令牌、页面壳层/持久错误态/空态下一步/筛选区按钮状态与登录页内联错误均已落地；#94 经 `npm run lint`、`npm test`（29 文件 / 227 用例）、`npm run build` 验证通过。FE-04 个人中心入口由 `feat/portal` 提交 `e8d21f0` 补齐，经 28 文件 / 222 用例及构建验证通过。

## 二、前端未完成项（本次核查）

| 编号 | 未完成项 | 现状与证据 | 设计依据 | 建议承接 |
|---|---|---|---|---|
| FE-01 ✅ | 动态路由未实现 | 已关闭（`router/index.js:364` `addRoute` 消费 `menuTree`，#93） | P1-4 3.12.2；P1-2 `:878` 路由与菜单由 permission 树驱动；P0 `:560` 动态菜单留 P1 | 前端路由重构（P1-4 收口） |
| FE-02 ✅ | 缺少岗位管理页面 | 已关闭（`views/iam/position/PositionList.vue` 与 `/iam/position` 路由，#92） | P1-4 3.12.1（约 `:1307`） | 前端补页，对接既有 IAM 岗位接口 |
| FE-03 ✅ | 缺少员工档案页面 | 已关闭（`views/iam/employee/EmployeeList.vue` 与 `/iam/employee` 路由，#92） | P1-4 3.12.1；FR-HR-07 | 前端补页 |
| FE-04 ✅ | 缺少个人中心 | 已关闭：`feat/portal` 的 `frontend/src/views/portal/profile/ProfileView.vue` 提供资料、改密与偏好设置；`e8d21f0` 增加“我的会话” `/iam/session` 与“MFA 绑定/恢复码” `/iam/mfa` 入口，目标页面由 #92/#93 交付 | P1-4 3.12.1 | 随 portal 分支并入，复用 `AuthnApi` |
| FE-05 ✅ | 登录页缺 SSO 入口 | 已关闭（#92 补 `ssoOptions`/`handleSso`，按 `sso_config` 渲染；真实 SAML2 IdP 验证仍见 BE-04） | P1-4 3.12；SSO/LDAP 配置页已存在 | 前端补登录入口；依赖后端 SAML2（见 BE-04） |
| FE-06 ✅ | 无全局路由权限守卫 | 已关闭（`router/index.js:388` `beforeEach` 与 `10401` 跳转登录，#93） | P1-4 3.12.2；P1-2 `:878` | 随 FE-01 一并实现 |
| FE-07 ✅ | 兜底菜单与顶栏标签不完整 | 已关闭（`menu.js` `FALLBACK_MENUS`/`resolveStageLabel` 覆盖 platform 八页与个人中心入口，#93） | P1-3 7.5 L1；docs/design/review-baseline.md P1-6 | 前端收口；随动态菜单/权限点补齐 |

### UI 评审基线遗留（docs/design/review-baseline.md）

| 编号 | 问题 | 现状 |
|---|---|---|
| P0-1 ✅ | 无共享设计令牌层 | 已关闭：`frontend/src/styles/tokens.css` 由 `--el-*` 派生，覆盖色板/状态色/字号/间距/圆角/阴影，`main.js` 引入；`pageStates.test.js` 断言 |
| P0-2 ✅ | 页面壳层（标题/主动作位置）漂移 | 已关闭：`PageHeader.vue` + 全局 `.el-card__header` 规整，iam/platform/oa 代表列表页与壳层已采用 |
| P0-3 ✅ | 首屏加载失败仅 toast，无页内持久错误态 | 已关闭：`PageError.vue`（`role="alert"` + 重试）接入 `AppLayout.vue` 启动失败与 6 个代表列表页；失败文案通过 `describeIamFailure` 展示 |
| P0-4 ✅ | 空态仅一行字，无下一步动作 | 已关闭：`PageEmpty.vue` + `pageState.js` 区分无数据/筛选无匹配，提供新增或清空筛选动作 |
| P1-5 ✅ | 筛选区/按钮状态不统一 | 已关闭：`FilterBar.vue` 固定查询→重置顺序与 `:loading`/`:disabled`；platform/oa 筛选按钮与 `#909399` 等硬编码色值已归一化 |
| P1-6 ✅ | 顶部岗位标签写死 | 见 FE-07（#93 已关闭） |
| P1-7 ✅ | 登录页错误不内联、缺产品标识 | 已关闭：`LoginView.vue` 已有 420px 单卡片与产品标识，#94 将校验/验证码/登录/MFA 失败改为卡片内 `PageError` 内联提示 |

## 三、平台与后端设计遗留

### 3.1 P1-3 platform 册 7.5（`docs/04-...-P1-3-platform.md:2552-2565`）

| 编号 | 遗留项 | 承接 |
|---|---|---|
| L1 | `TenantCtx`、认证/授权、动态菜单、`v-hasPermi`、数据权限细粒度 | IAM 册（后端已交付，前端见 FE-01/06/07） |
| L2 | `AuditApi` 落库、WORM、哈希链、`@AuditLog` 切面 | audit 册（P1-5 实现中） |
| L3 | 业务流程任务 handler（库存预警、逾期、对账、归档等） | P2/P3 业务分册 |
| L4 | 富文本公告 + HTML 白名单消毒、公告按角色投递 | P2 portal/通知专项 |
| L5 | EMAIL/SMS 渠道发送编排、模板多语言 | P2 portal |
| L6 | 二进制水印（PDF/Excel）、文件内容病毒扫描 | P2 安全专项 |
| L7 | 跨时区展示切换与按组织时区聚合 | P2 i18n/报表 |
| L8 | Micrometer Tracing/OTel 桥接、Grafana 面板与 Prometheus 规则 | P2 可观测性专项 |
| L9 | 信创数据库方言抽象（含 `jsonb` 替代） | P1 另册（P0 册 6.3 第 6 条） |
| L10 ✅ | `application-local.yml` 时区说明文档措辞收尾 | 已关闭（#99）：P1-3 `:1332` 按 `application.yml:27` 的 Hikari `connection-init-sql: SET TIME ZONE 'UTC'` 改写，与 `application-local.yml:8-10` 注释一致；请求层统一引用 `frontend/src/api/request.js`，P1-3 已无旧路径残留 |

补充：**S3FileStorage 与 `s3` profile 已关闭（#97）**：`S3FileStorage`（`@Profile("s3")`、`type()=S3`）经 `FileStorage`/`FileAppService` 按 `file.storage_type` 按行路由，S3 异常映射 `20015` 且不回落 Local；验收以 #97 分支的 MinIO HTTP 级集成测试与门禁结果为准。`platform.file.session-retain-days` 等 3 个参数已由 `R__platform_seed.sql:22-24` 补齐，不列为遗留。

### 3.2 P1-4 iam 册 7.6（`docs/04-...-P1-4-iam.md:2765-2780`）

| 编号 | 遗留项 | 状态/承接 |
|---|---|---|
| L-1 | M2 契约补齐 | 已关闭 |
| L-2 | ADR-0003 | 已完成 |
| L-3 | KMS/HSM 密钥托管 | 未引入；当前环境变量/参数 + 手工轮换，P3 |
| L-4 | 短信 MFA | 未实现，仅 TOTP；P2/P3 |
| L-5 | SAML2 真实 IdP/证书验证 | **保留未完成**：#98 仅完成内嵌 IdP 签名断言闭环；真实外部 IdP/证书环境与 SP 签名/加密凭据仍待验证 |
| L-6 | 数据权限申请/授权/回收流程 | 未实现，P2+approval |
| L-7 ✅ | platform 册与 iam 册契约一致性收口 | 已关闭（#99）：P1-2 §4.6（`:592-682`）镜像已补齐到实际 `com.eaio.iam.api`（`AuthnApi` 默认方法、`TenantCtxProvider.runAs(Callable)`、`UserApi.unlock`），§5.4.2（`:802-809`）与 §4.7 明确指向 P1-4 唯一权威（21100 旧号作废）；保留 `up`（与 `UserApi.java:19` 等实际接口及 P1-4 §3.9 一致） |
| L-8 ✅ | migration 文件命名规范 | 已关闭（#99）：P1-1 `:434` 的 iam 首个迁移改为 `V1__baseline.sql` 并注明 I-13 裁决；与 `backend/e-aio/e-aio-iam/src/main/resources/db/migration/iam/V1__baseline.sql` 一致，未改任何已执行迁移 |
| L-9 | 闭包表一致性校验只告警、不自动修复 | 保留人工修复 |

### 3.3 P1-5 audit 册 7.6（`docs/04-...-P1-5-audit.md:3820-3848`）

代码现状：`backend/e-aio/e-aio-audit/`（96 个 Java 文件、8 个 SQL）已并入主干；实现时 `mvn -B verify -DskipITs` 通过（408 项测试，0 errors / 0 failures）。本次只读复核发现以下未完成项：

| 编号 | 未完成项 | 现状与证据 | 设计依据 |
|---|---|---|---|
| A-GAP-01 | 定时链校验、告警升级、归档抽检任务缺失 | 仅有 3 个 Spring `@Scheduled`：`AuditAsyncWriter.java:204`（溢出重放）、`AuditPartitionMaintainer.java:31`（分区维护）、`AuditArchiveService.java:103`（归档，默认 `archive.enabled=false`）；无 `audit.chain.verify` 每日校验、`audit.alert.escalate` 每小时扫描、`audit.archive.verify` 每周抽检；`infrastructure/job/` 为空 | 3.7.2、3.9.4、3.11.6 |
| A-GAP-02 | 未接入 platform 调度/参数/缓存契约 | 全模块无 `SchedulerApi`/`ParamApi`/`CacheApi` 引用；定时任务直接 `@Scheduled`，缺 5 个 `JobHandler` 注册及校验/归档互斥锁（`audit.chain.maintenance`），手工 `verify` 与归档可并发 | 2.2、3.7.2、3.9.3、4.5.4、7.6 #3 |
| A-GAP-03 | 告警窗口计数与统计缓存未接入 Redis | `AlertMetrics.java` 使用进程内 `ConcurrentHashMap` + `ArrayDeque` 统计写失败率；无 Redis 窗口计数/去重，统计也无 5 分钟缓存；多实例下告警阈值与去重不共享 | 3.8.5、3.11、4.6 |
| A-GAP-04 | 导出格式未按设计全部支持 | `AuditExportService.java:26-27` 仅接受 `ExportFormat.XLSX`，CSV/JSONL 抛 `22002`；`ExportFormat` 枚举已含三值 | 3.8.5、7.2.2 |
| A-GAP-05 | 架构断言 A7/A8 缺失 | `ArchitectureTest.java` 仅登记模块名、错误码段与依赖名单（如 `:58`、`:248`），无审计仓储只增不改、审计 API 依赖方向断言及控制组“有牙齿”用例 | 6.3 |
| A-GAP-06 | 防篡改与集成验收用例不足 | 已补 `AuditWormIT`、`AuditHashChainIT`、`AuditAlertNotificationIT`、`AuditPortFallbackIT`（WORM UPDATE/DELETE/TRUNCATE 拒、0 行不冻结、新分区继承、跨重启续链、篡改检测与冻结、校验根、举证导出复算、fallback 切换）；本地编译通过，待 CI 阶段 5 实测 | 6.4、7.6 #19 |
| A-GAP-07 | M6 收口项未完成 | 已落位 `V6__indexes.sql`、`scripts/audit-login-log-cleanup.sql`（按 180 天保留分批清理）、`scripts/audit-archive-restore-drill.sh`；告警经 `ObjectProvider<AuditNotifyPort>` 可选接 portal，无 portal 时保持 `SKIPPED`；`audit_login_log` 分区化仍待部署方决策；待 CI 阶段 5 实测 | 3.9、3.11.3、7.6 #17/#7 |

设计册 7.6 原登记遗留项状态：

| 编号 | 遗留项 | 状态 |
|---|---|---|
| #17 | 审计 M6 收口项：归档自动化与演练、告警接 portal、V6 索引调优、`login_log` 分区化评估 | 代码已落地（见 A-GAP-07），待 CI 阶段 5 实测；分区化仍待决策 |
| #19 | `AuditPort` 适配器与 platform fallback 切换验证（M5 收口） | 已补 `AuditPortFallbackIT`，待 CI 阶段 5 实测 |
| #6 | FR-AUD-01 读操作采集需架构评审 | 未完成，待架构评审 |
| #7 | `audit_login_log` 清理策略待 M6 决策 | 已定按保留天数分批清理脚本（默认 180 天），分区化仍为可选项 |
| #11 | 冻结预置项删除保护依赖应用层 | 保留项 |
| #12 | `TRUNCATE` 依赖 `REVOKE` | 保留项 |
| #13 | 归档文件未加密 | 未完成 |
| #14 | 溢出目录需持久卷 | 部署要求，未落地 |
| #15 | 外部锚定运维事项 | 运维要求，未落地 |

## 四、后续批次与设计册

| 批次 | 内容 | 状态 |
|---|---|---|
| P1 队列 6–9 | workflow+approval、mdm、oa、portal | 设计册待编写，代码未开始 |
| P1 另册 | 信创数据库方言抽象 | 未开始 |
| P1 收口 | 前端动态路由/缺失页/权限守卫、platform 遗留前端接入 | 本次核查确认未完成 |

## 五、核查边界

- 本次为只读核查，未修改业务代码、未运行 `npm run lint/test/build`、未启动前后端服务。
- P1-5 的 `mvn -B verify -DskipITs` 通过（408 项测试）是模块交付时的既存结果，本次复核未重跑；前端条目沿用原只读核查结果。
- 当前仅本台账文件有未提交修改。后续设计或实现变更后需以最新主干复核本台账。
- 设计册行号以 2026-12-21 工作区版本为准，后续改动可能导致偏移。
