# P1 待完成清单（2026-12-30 核对）

> 依据 GitHub Issue 开放列表、CI 状态与代码合并状态核对，仅记录"未收口"项；已合并并关闭的模块（platform/iam/audit/workflow/approval/mdm/oa）不在此列，其设计册遗留项仍按各册 7.6 登记。

## 当前主线：portal（顺序 9，M8–M9，spec #69，PR #80，分支 `feat/portal`）

### 1. 已完成并合入 `feat/portal`（PR #80 未合并到 main，对应工单仍开放待收口）

| 工单 | 内容 | 状态 |
|---|---|---|
| #70 T1 | portal 模块骨架、公共 API/DTO、错误码、6 表 V1 迁移 | 已合入 integration（`d64412d`） |
| #71 T2 | iam `V19` 权限（7 个）、菜单与角色种子 | 已合入（`527cd31`） |
| #72 T3 | `OrgLifecycleChangedEvent` 类型化发布到 `iam.api.events` | 已合入（`ad19032`） |
| #77 T8 | 组织交接事件消费、幂等记录、交接待办及审计 | 已合入（`f345a5c` / merge `ceeb385`） |

### 2. 阻塞项：PR #80 CI「阶段 5 集成测试」失败（run 52715640506）

- **根因**：`e-aio-iam` 与 `e-aio-portal` 各有 `EventConsumeRecordMapper` 且均用裸 `@Mapper`，Spring 默认 bean 名同为 `eventConsumeRecordMapper`，整应用上下文启动失败，导致 OaChatIT / OaScheduleIT / MdmIT / DictCacheIT / SchedulerLockIT / IamOrgLifecycleEventIT / PlatformPerformanceIT 等大面积 ERROR（`ConflictingBeanDefinitionException`）。
- **处置**：portal 侧显式命名 `@Mapper("portalEventConsumeRecordMapper")`（并在架构/既有模块约定中补"跨模块 Mapper bean 名必须带模块前缀"的防重名断言，避免后续模块复发）。
- **验收**：本地 `mvn -B verify -DskipITs` 通过；推送后 PR #80「阶段 5 集成测试（Testcontainers）」变 pass（阶段 1-4、1b-2b、阶段 6、GitGuardian 已通过）。

### 3. 已实现但未合并（未提交实现保留在 worktree，需先提交、按依赖顺序合入并补门禁）

| 工单 | 内容 | 现状 |
|---|---|---|
| #73 T4 | 工作台聚合与快捷入口（含 `/portal/workbench` 页） | `portal-wt-t4` 有未提交实现（`portal/workbench/`、`QuickEntryDeleteCmd`、`PortalWorkbenchIT`、前端 `api/portal/`、`router`、`AppLayout`） |
| #74 T5 | 消息中心（含 `/portal/message` 页） | `portal-wt-t5` 有未提交实现（`portal/message/`、`MessageIdCmd` 等 DTO、`PortalMessageIT`、前端页面） |
| #76 T7 | 个人中心（含 `/portal/profile` 页） | `portal-wt-t7` 有未提交实现（`portal/profile/`、`application/`、`infrastructure/`、`PortalProfileIT`、`application.yml` 偏好默认值、前端页面） |

### 4. 未开始

| 工单 | 内容 | 依赖 |
|---|---|---|
| #75 T6 | 通知推送与渠道 SPI（`NotifyApi`、`notify_task`、`NotifyRelayJob`、渠道未配置 SKIPPED、退避/FAILED、地址脱敏、`/portal/notify` 页） | #74 |
| #78 M9 | 全链路验收收口：A1–A8 架构断言、安全测试矩阵、性能基线、4 页路由与兜底菜单、7 权限码一致性、文档收口 | #73–#77 |

### 5. portal 设计册遗留项（登记，不阻塞收口）

- `profile:edit` 为预留权限；iam 缺 `updateProfile` 前 `Profile/Update` 固定返回 27018。
- `HandoverGate`/`TodoApi.hasPending` 为上游缺口，不在本 spec 实现。
- 真实 SMTP/短信 SDK 不在范围；未配置渠道 SKIPPED 不算成功。
- 通知凭据只读环境变量；消息/通知任务历史清理任务不在范围（仅过期收件人软删任务）。
- 菜单/工作台动态路由（FE-01）不在本 spec。

## P1 其他待完成

- **文档/状态口径**：
  - `docs/agents/docs-map.md`：P1-1 批次总册、P1-2 平台底座、P1-3 platform、P1-4 iam、P1-5 audit 仍标"编写完成（待评审）"；P1-8 oa 已标"已实现（feat/oa，#58–#68 收口）"；P1-9 portal 仍标"评审完成（待实现）"，需在 portal 收口时更新为"已实现（feat/portal，#70–#78 收口）"。
  - `docs/agents/handoff-P1-3-platform.md` 的 LIVE TODO 已过期，按当前 issue 状态更新或归档。
  - OA 设计偏差订正：`/GetOrCreateSingle` 的权限码任务书为 `oa:message:send`，而 P1-8 设计册 5.1 写 `oa:message:list`，需在 P1-8 修订记录中订正。
- **Issue 收口**：
  - spec 级 Issue #1（P0 工程地基）、#11（P1 platform）实现已收口但仍开放（非 blocker，建议补齐证据后关闭）。
  - #57（OA spec）按约定保持打开至 P1 批次完成；#69（portal spec）保持打开至 portal PR 合并。
  - #70/#71/#72/#77 代码已合入但工单未关闭，待 PR #80 CI 修复后按 issue-tracker 约定关闭。
- **后续批次（不在本次 P1 待完成范围，仅提示）**：HLD 13.2 队列中 P2 业务域（crm/inventory/finance/hr/project/scm/…）与 P3 开放定制与 AI 增强未排期，portal 之后按 `docs/agents/task-workflow.md` 另行立项。

## 补全执行顺序（按「/to-spec → /to-tickets → /implement-spec」）

1. `/to-spec`：以本清单为输入补充"portal 收口补丁 spec"（CI 根因修复 + T4/T5/T7 合入验收 + T6/T9 剩余实现 + 文档/Issue 状态收口），发布为 GitHub Issue。
2. `/to-tickets`：将补丁拆成最小可验收工单（P1 CI bean 冲突修复；P2 合入 #73；P3 合入 #74；P4 合入 #76；P5 实现 #75；P6 执行 #78 与文档/Issue 收口），沿用 #69 为父 spec 的关系登记依赖。
3. `/implement-spec`：在 `feat/portal` 上按补丁工单顺序实现、跑本地与 CI 门禁、双轴 code-review、PR #80 标 ready、关闭各工单，最后合并到 main 并更新本清单与 docs-map。
