---
title: 企业级一体化管理系统详细设计说明书 · 第 P1 册（分册九）· portal（门户工作台）
type: 详细设计说明书（DD）· 分册
phase: 详细设计（P1）
version: V1.0
status: 待评审
date: 2026-12-21
tags:
  - e-aio
  - DD
  - P1
  - portal
  - 门户
  - 工作台
  - 消息中心
  - 通知推送
aliases:
  - e-aio DD P1 portal
  - e-aio DD P1 门户工作台
  - 详细设计说明书 P1 portal
  - 门户工作台详细设计
related:
  - "[[04-企业级一体化管理系统-e-aio-详细设计说明书]]"
  - "[[04-企业级一体化管理系统-e-aio-详细设计说明书-P0-工程地基]]"
  - "[[04-企业级一体化管理系统-e-aio-详细设计说明书-P1-1-批次总册]]"
  - "[[04-企业级一体化管理系统-e-aio-详细设计说明书-P1-3-platform]]"
  - "[[04-企业级一体化管理系统-e-aio-详细设计说明书-P1-4-iam]]"
  - "[[04-企业级一体化管理系统-e-aio-详细设计说明书-P1-5-audit]]"
  - "[[04-企业级一体化管理系统-e-aio-详细设计说明书-P1-6-workflow-approval]]"
  - "[[04-企业级一体化管理系统-e-aio-详细设计说明书-P1-7-mdm]]"
  - "[[04-企业级一体化管理系统-e-aio-详细设计说明书-P1-8-oa]]"
  - "[[03-企业级一体化管理系统-e-aio-概要设计说明书]]"
  - "[[02-企业级一体化管理系统-e-aio-软件需求规格说明书]]"
---

# 企业级一体化管理系统（e-aio）详细设计说明书 · 第 P1 册（分册九）· portal（门户工作台）

> **项目名称**：企业级一体化管理系统（e-aio）
> **项目定位**：通用能力大一统 + 业务逻辑按企业定制的企业级开源系统
> **编制依据**：GB/T 8567-2006《计算机软件文档编制规范》、GB/T 9385-2008《计算机软件需求规格说明规范》
> **上游文档**：[[01-企业级一体化管理系统-e-aio-可行性研究报告|01-可行性研究报告]]、[[02-企业级一体化管理系统-e-aio-软件需求规格说明书|02-软件需求规格说明书（SRS）]]、[[03-企业级一体化管理系统-e-aio-概要设计说明书|03-概要设计说明书（HLD）]]、[[04-企业级一体化管理系统-e-aio-详细设计说明书-P0-工程地基|04-DD 第 P0 册 · 工程地基]]、[[04-企业级一体化管理系统-e-aio-详细设计说明书-P1-1-批次总册|04-DD P1 册 · 批次总册]]、[[04-企业级一体化管理系统-e-aio-详细设计说明书-P1-3-platform|04-DD P1 册 · platform]]、[[04-企业级一体化管理系统-e-aio-详细设计说明书-P1-4-iam|04-DD P1 册 · iam]]、[[04-企业级一体化管理系统-e-aio-详细设计说明书-P1-5-audit|04-DD P1 册 · audit]]、[[04-企业级一体化管理系统-e-aio-详细设计说明书-P1-6-workflow-approval|04-DD P1 册 · workflow + approval]]、[[04-企业级一体化管理系统-e-aio-详细设计说明书-P1-7-mdm|04-DD P1 册 · mdm]]、[[04-企业级一体化管理系统-e-aio-详细设计说明书-P1-8-oa|04-DD P1 册 · oa]]
> **版本**：V1.1（M8–M9 实现收口；收口记录见 6.7、7.5 与 7.6）
> **日期**：2026-12-21

## 核心结论（执行摘要）

| 决策 | 结论 | 理由 |
|---|---|---|
| 模块与依赖 | `e-aio-portal`（根包 `com.eaio.portal`，Schema `eaio_portal`，错误码 27000–27999，M8–M9）；依赖 `iam`、`platform`、`audit`、`approval`、`oa`（只读 `TodoApi`/`DocApi`/`KbApi`）；不依赖 `workflow`/`mdm` 实现；无模块依赖 portal（iam 归档门禁通过 SPI 反向解耦，见 7.4） | HLD 2.4.1：平台支撑层仅依赖通用能力层与业务模块；portal 是聚合层，必须单向依赖 oa/approval；不能反向依赖 |
| 工作台聚合 | `POST /api/portal/workbench/Get` 顺序聚合：菜单（`PermissionApi.menuTree`）、快捷入口（`quick_entry`）、待办（`oa.TodoApi.getCounts/getMyTodos` 前 10 条）、未读公告（`NoticeApi.getUnread`）、未读消息数、最近消息；**分区块独立容错**，失败区块返回 `available=false` + 错误码，不静默降级 | 一个上游慢/挂不拖垮整个工作台；安全底线「不得静默降级」要求显式标注 |
| 消息中心 | `message` + `message_recipient` 收件箱模型；分类 `SYSTEM/APPROVAL/TODO/NOTICE/OA/SECURITY`；已读/全部已读/未读数；`mentioned` 标记 @提醒；已读回执按消息查收件人读态 | 与 oa IM 区分：portal 是系统通知，oa 是用户间聊天；已读回执按收件人粒度 |
| 通知推送 | `NotifyApi.send`：`SITE` 同事务写 `message`+`message_recipient`；`EMAIL/SMS/WECOM/DINGTALK` 写 `notify_task` 异步中继（SchedulerApi 每 30s + 重试退避 + 死信）；渠道适配 SPI，非 SITE 渠道统一走 HTTP 网关（JDK `HttpClient`，不新增依赖），凭据走环境变量，未配置渠道置 `SKIPPED` 不假装成功 | P1 技术栈无邮件/短信/IM 客户端依赖；HTTP 网关最通用；显式失败可观测 |
| 组织交接 | 消费 `OrgLifecycleChangedEvent`（iam）：`toState ∈ {DEREGISTERED, ARCHIVED}` 且 `affectedUserCount>0` 时为 `operatorId` 生成交接待办（调 `oa.TodoApi.createExternal`，`source_type=PORTAL_HANDOVER`，`source_id=org:{nodeId}:{eventId}`）；幂等由 `event_consume_record` + `todo` 唯一键双保险 | 消费方幂等是硬要求；交接待办归 oa 待办中心统一展示 |
| 个人中心 | 资料展示（`UserApi.get` + `OrgApi.get`）；偏好（`preference` 表）；改密委托 `AuthnApi.changePassword`；资料修改需 iam 新增 `UserApi.updateProfile`（上游缺口，登记 7.4） | 密码/MFA 归 iam，portal 不复制认证逻辑；偏好是门户自身状态 |
| 数据 | 6 张表：`quick_entry`、`preference`、`message`、`message_recipient`、`notify_task`、`event_consume_record` | 单数无模块前缀；同 Schema 可建外键 |
| 错误码/权限点 | 错误码 27000–27999（分组留空号）；权限点 7 个（工作台/个人中心/消息本人操作为登录即可） | 与 P1-1 3.2/3.7 一致 |

**验收锚点（详见第 6 章）**：

- A1 工作台：各区块数据正确、上游失败区块显式降级且不影响其他区块、菜单/快捷入口/待办/未读聚合一致。
- A2 消息中心：分页/分类过滤/已读/全部已读/未读计数/已读回执正确；越权读他人消息被拒；过期消息不可见。
- A3 通知推送：`SITE` 同步落库；异步渠道重试/退避/死信；`idempotency_key` 幂等；未配置渠道 `SKIPPED` 不假成功。
- A4 组织交接：`OrgLifecycleChangedEvent` 幂等消费并生成交接待办；重复事件不重复建待办。
- A5 个人中心：偏好读写；改密委托 iam；资料修改缺口有明确错误码。

---

## 1. 引言

### 1.1 目的与范围

本册是 `portal`（门户工作台）模块的详细设计，覆盖 HLD 13.2 顺序 9 的 M8–M9 里程碑，对应 SRS 3.17 FR-PORTAL-01 ~ FR-PORTAL-04 的 P1 部分：

| FR | 能力 | P1 归属 | 说明 |
|---|---|---|---|
| FR-PORTAL-01 | 统一工作台（菜单、快捷入口、待办聚合） | portal 实现 | 聚合 iam 菜单、oa 待办、platform 公告、portal 消息 |
| FR-PORTAL-02 | 消息中心（分类、已读回执、@提醒） | portal 实现 | 系统通知收件箱；与 oa IM 区分 |
| FR-PORTAL-03 | 通知推送渠道适配（邮件/短信/企微/钉钉） | portal 实现 | `SITE` 同步；其余异步中继 + 渠道 SPI |
| FR-PORTAL-04 | 个人中心（资料、密码、偏好） | portal 实现 + 复用 iam | 资料展示/偏好；改密委托 iam；资料修改缺口登记 |

**本册不包含**：菜单/权限/组织的自身实现（P1-4）、公告自身实现（P1-3）、待办聚合与 IM（P1-8）、审批引擎（P1-6）。

### 1.2 上游约束与追溯

| 来源 | 约束 |
|---|---|
| HLD 5.19 | portal 职责：门户框架（菜单/快捷入口/待办聚合，聚合 approval 与各模块）；消息中心（分类/已读回执/@提醒）；通知推送渠道适配（邮件/短信/企微/钉钉）；个人中心（资料/密码/偏好）；对外 `PortalApi`、`NotifyApi` |
| HLD 2.4.1 | 平台支撑层（portal）仅依赖通用能力层；portal → oa/approval 单向；iam 不能依赖 portal |
| HLD 3.4 | 统一工作台：门户框架 + 各模块页面按菜单注册挂载；权限驱动渲染 |
| HLD 13.2 | 顺序 9 portal：依赖 iam、approval、oa、platform；M8–M9 |
| P1-1 3.5/3.8 | 表/列/索引命名；单数无模块前缀；安全底线（跨 Schema 禁写、越权两道防线、不得静默降级） |
| P1-1 4.1 | ArchUnit A1–A8 |
| P1-3 | `NoticeApi.getUnread/markRead`、`NotifyTemplateApi.render`、`SchedulerApi`、`ParamApi`、`CacheApi`；告警推送通道与 WebSocket 归 portal（P1-9 承接渠道适配，WebSocket 延后） |
| P1-4 | `UserApi`、`OrgApi`、`PermissionApi.menuTree`、`AuthnApi.changePassword`、`TenantCtxProvider`；`OrgLifecycleChangedEvent` 载荷与 iam 归档门禁 |
| P1-5 | `AuditApi` 审计记录 |
| P1-6 | `event_outbox`/`event_consume_record` 结构；事件消费幂等 |
| P1-8 | `TodoApi.createExternal/getCounts/getMyTodos`、`DocApi`、`KbApi`；待办 `source_type=PORTAL_HANDOVER` |

### 1.3 术语

| 术语 | 含义 |
|---|---|
| 工作台 | 登录后首页 `/portal/workbench`，聚合菜单、快捷入口、待办、公告、消息 |
| 快捷入口 | 用户自定义的页面快捷链接（`quick_entry`），受目标路由权限约束 |
| 消息中心 | portal 系统通知收件箱（`message` + `message_recipient`），与 oa IM 不同 |
| 通知任务 | `notify_task`，非 SITE 渠道的异步发送记录 |
| 渠道 SPI | `NotifyChannelSender` 接口，按 `channel` 实现（EMAIL/SMS/WECOM/DINGTALK） |
| 交接待办 | 组织注销/归档后由 portal 写入 oa 的待办（`source_type=PORTAL_HANDOVER`） |
| 已读回执 | 某条消息的收件人列表及其已读状态（`message_recipient.read/read_at`） |
| @提醒 | `message_recipient.mentioned=true`，前端显示 @ 标记；P1 不做正文解析 |

### 1.4 读者

portal 后端与前端开发者、iam/oa/platform 集成方、测试与评审人员。

### 1.5 追溯矩阵（FR → 设计点）

| FR | 设计点 | 接口/页面 | 验收 |
|---|---|---|---|
| FR-PORTAL-01 | 3.1 统一工作台 | `PortalApi`、`/api/portal/workbench/Get`、`/portal/workbench` | A1 |
| FR-PORTAL-02 | 3.2 消息中心 | `/api/portal/message/*`、`/portal/message` | A2 |
| FR-PORTAL-03 | 3.3 通知推送渠道 | `NotifyApi`、`/api/portal/notify/*`、`/portal/notify`（管理） | A3 |
| FR-PORTAL-04 | 3.4 个人中心 | `/api/portal/profile/*`、`/api/portal/preference/*`、`/portal/profile` | A5 |
| （事件） | 3.5 组织生命周期交接 | `OrgLifecycleChangedEvent` 消费 | A4 |

---

## 2. 总体设计

### 2.1 模块定位与职责边界

`portal` 是平台支撑层模块，负责门户聚合与消息通知编排；自身不实现菜单/权限、组织、公告、待办、IM、文件等能力。

| 能力 | 归属 | portal 的职责 |
|---|---|---|
| 菜单/权限渲染 | iam | 调 `PermissionApi.menuTree(userId)` 原样返回；不缓存权限判定 |
| 待办/审批待办 | oa/approval | 调 `oa.TodoApi.getCounts/getMyTodos` 聚合展示；不写待办表（交接待办经 `createExternal`） |
| 公告 | platform | 调 `NoticeApi.getUnread` 展示未读数与最近公告；已读跳 platform |
| 文件/Excel/定时/参数/缓存 | platform | `SchedulerApi` 注册通知中继任务；`NotifyTemplateApi.render` 渲染模板；`ParamApi`/`CacheApi` |
| 消息中心 | portal | 自建 `message`/`message_recipient`；系统通知落库与查询 |
| 通知渠道 | portal | 自建 `notify_task`；渠道 SPI 发送；重试/死信 |
| 组织交接 | iam（事件）+ oa（待办） | 消费 `OrgLifecycleChangedEvent`，写 oa 交接待办；不建交接表 |
| 认证/改密/MFA | iam | 改密调 `AuthnApi.changePassword`；MFA/会话跳 `/profile` |
| 偏好 | portal | `preference` 表 |

**依赖方向**：portal → iam/platform/audit/approval/oa（只读 api）；**无** iam → portal 编译依赖（归档门禁用 SPI，见 7.4）；**无** oa → portal。

### 2.2 能力清单与 FR 对照

| 能力 | 功能点 | P1 |
|---|---|---|
| 统一工作台 | 菜单、快捷入口、待办计数/预览、公告未读、消息未读/最近、分区块降级 | ✅ |
| 统一工作台 | 待办/审批待办全量分页聚合 | ❌ 7.6（P1 预览前 10 条） |
| 消息中心 | 分类分页、详情、已读、全部已读、未读数、@提醒标记、已读回执、过期隐藏 | ✅ |
| 消息中心 | 按正文全文检索消息、消息归档 | ❌ 7.6 |
| 通知推送 | `SITE` 同步；EMAIL/SMS/WECOM/DINGTALK 异步任务、重试、死信、幂等键、模板渲染 | ✅ |
| 通知推送 | 真实 SMTP/短信服务商 SDK、WebSocket 推送、用户级渠道订阅偏好 | ❌ 7.6 |
| 个人中心 | 资料展示、偏好读写、改密委托、改密/会话入口 | ✅ |
| 个人中心 | 资料编辑（依赖 iam `updateProfile` 缺口）、头像上传 | ⚠ 依赖 iam（7.4/7.6） |
| 组织交接 | 消费 `OrgLifecycleChangedEvent` 生成交接待办 | ✅ |

### 2.3 分包结构

```
com.eaio.portal
├── api            @NamedInterface("api")
│   ├── PortalApi.java  NotifyApi.java
│   ├── dto/       WorkbenchDTO、QuickEntryDTO、PreferenceDTO、MessageDTO、NotifySendCmd、NotifyTaskDTO
│   └── events/    （portal 无对外发布事件；交接待办走 oa TodoApi）
├── workbench      WorkbenchAggregator、QuickEntryService、PortalController
├── message        MessageService、MessageReceiptService、MessageController
├── notify         NotifyService、NotifyChannelSender（SPI）、HttpGatewaySender、NotifyRelayJob、NotifyController
├── profile        ProfileService、PreferenceService、ProfileController
├── handover       OrgLifecycleEventConsumer（消费 iam 事件）、HandoverTodoHandler
├── event          EventConsumeRecordMapper、PortalEventDedupe
├── support        PortalErrorCode、PortalProperties、PortalMenuSeeder、PortalAuditSupport
└── infrastructure persistence/mapper、config（@ApplicationModule allowedDependencies）
```

**依赖规则**：`api` 不依赖实现包（P1-1 A6）；`controller → service → mapper` 单向；`workbench` 聚合调用各 api，不反向被调用。

### 2.4 依赖与契约

| 方向 | 契约 | 用途 |
|---|---|---|
| portal → iam | `UserApi.get/batchGet`、`OrgApi.get`、`PermissionApi.menuTree`、`AuthnApi.changePassword`、`TenantCtxProvider` | 资料、菜单、改密、当前用户/组织 |
| portal → iam | `OrgLifecycleChangedEvent`（消费） | 组织交接事件 |
| portal → platform | `NoticeApi.getUnread/markRead`、`NotifyTemplateApi.render`、`SchedulerApi`、`ParamApi`、`CacheApi` | 工作台公告、模板、任务注册、参数/缓存 |
| portal → oa | `TodoApi.getCounts/getMyTodos/createExternal/cancel` | 工作台待办、交接待办 |
| portal → approval | 无直接调用（审批待办由 oa 聚合）；P1 保留依赖声明仅用于 P1-6 事件契约对齐 | — |
| portal → audit | `AuditApi`（P1-5 契约） | 通知任务重试/死信、交接待办、消息删除审计 |
| 其他模块 → portal | `NotifyApi.send/sendBatch`、`PortalApi` | 各模块发通知、读工作台聚合（P1 外部仅使用 `NotifyApi`；`PortalApi` 供前端/未来调用） |

**对外 API 签名（P1 冻结，`com.eaio.portal.api`）**：

```java
public interface PortalApi {
    WorkbenchDTO getWorkbench();                                  // 当前用户工作台聚合
    List<QuickEntryDTO> getQuickEntries();                        // 当前用户快捷入口
    void saveQuickEntries(List<QuickEntrySaveCmd> entries);       // 覆盖式保存（≤12 个）
    PreferenceDTO getPreferences();                               // 当前用户偏好
    void savePreferences(PreferenceSaveCmd cmd);                  // 合并保存
}

public interface NotifyApi {
    long send(NotifySendCmd cmd);                                 // 同步：SITE 写收件箱；异步：写任务
    List<Long> sendBatch(NotifyBatchCmd cmd);                     // 批量（按 userIds 展开）
    long enqueue(NotifySendCmd cmd);                              // 仅写任务（异步渠道），返回任务 id
}
```

**`NotifySendCmd` 契约**：

```java
public record NotifySendCmd(
    String category,              // SYSTEM/APPROVAL/TODO/NOTICE/OA/SECURITY（默认 SYSTEM）
    String channel,               // SITE/EMAIL/SMS/WECOM/DINGTALK（默认 SITE）
    String templateCode,          // 可选；给出时用 NotifyTemplateApi.render 渲染 title/content
    String title,                 // templateCode 为空时必填
    String content,               // templateCode 为空时必填（≤4096）
    Map<String, String> params,   // 模板参数
    List<Long> userIds,           // 接收用户（SITE 必填；异步渠道按用户解析地址）
    List<Long> mentionedUserIds,  // 可选，@提醒标记（仅 SITE）
    String receiverAddress,       // 异步渠道显式地址（EMAIL 邮箱/SMS 手机号/群 webhook 覆盖）
    String bizType, Long bizId,   // 业务关联
    String link,                  // 点击跳转（如 /approval/todo?id=123）
    String priority,              // LOW/NORMAL/HIGH/URGENT（默认 NORMAL）
    String idempotencyKey,        // 必填（异步渠道幂等；SITE 用于防重）
    String sourceEventId          // 可选，事件来源
) {}
```

### 2.5 主链路总览

**工作台聚合**：

```
POST /api/portal/workbench/Get
  → WorkbenchAggregator.get()
      ├─ 用户/组织：UserApi.get(uid) + OrgApi.get(orgId)（失败→profile 区块降级）
      ├─ 菜单：PermissionApi.menuTree(uid)（失败→menus 区块降级）
      ├─ 快捷入口：quick_entry（本地表）
      ├─ 待办：oa.TodoApi.getCounts() + getMyTodos(pageSize=10)（失败→todo 区块降级）
      ├─ 公告：NoticeApi.getUnread()（失败→notice 区块降级）
      └─ 消息：message_recipient 未读数 + 最近 5 条（本地表）
  → 返回 WorkbenchDTO{profile, menus, quickEntries, todoCounts, todoPreview, unreadNoticeCount,
                      recentNotices, unreadMessageCount, recentMessages, degradedSections[]}
```

**通知发送**：

```
调用方 → NotifyApi.send(cmd)
  → 校验 cmd（channel/category/标题内容/收件人/idempotencyKey）
  → 模板渲染（若 templateCode）：NotifyTemplateApi.render(templateCode, params)
  → channel=SITE：事务内插入 message + 逐 userId 插入 message_recipient（幂等键命中则返回已有 messageId）
  → channel≠SITE：插入 notify_task(PENDING)（幂等键唯一，命中返回已有 taskId）
  → NotifyRelayJob（每 30s）：取 PENDING 且 next_retry_at<=now → 调 NotifyChannelSender
      ├─ 成功：SENT；失败：attempts+1，退避 1m/5m/15m；超 max_attempts → FAILED
      └─ 渠道未配置/未启用：SKIPPED（last_error=CHANNEL_NOT_CONFIGURED）
```

**组织交接**：

```
iam 发布 OrgLifecycleChangedEvent（outbox → 事件总线）
  → portal.OrgLifecycleEventConsumer
      → 事务：写 event_consume_record(event_id, 'portal-handover', business_id=nodeId)（冲突→已消费，直接返回）
             若 toState ∈ {DEREGISTERED, ARCHIVED} 且 affectedUserCount>0：
               oa.TodoApi.createExternal(operatorId, PORTAL_HANDOVER,
                   sourceId="org:"+nodeId+":"+eventId,
                   title="组织交接待办："+nodeId+"（"+affectedUserCount+" 人待交接）",
                   link="/oa/todo?sourceType=PORTAL_HANDOVER",
                   dueAt=now+7d)
      → 提交
```

### 2.6 非目标（P1 不做，登记 7.6）

- 公告/通讯录/待办/审批/IM 的自身实现（复用各自模块）。
- 真实 SMTP 邮件发送、短信服务商 SDK、企业微信/钉钉应用消息 API（P1 用 HTTP 网关配置 + SPI；未配置 SKIPPED）。
- WebSocket 实时推送（P1 轮询；P1-3 声明推送归 portal，P1-9 仅 REST）。
- 消息全文检索、消息归档、消息撤回。
- 用户级通知渠道订阅偏好（P1 只有全局 `preference` 键值与渠道开关）。
- 个人资料编辑（依赖 iam `UserApi.updateProfile` 缺口）、头像上传。
- 工作台布局自定义（拖拽/组件配置）、多首页。
- 门户多语言切换的后端资源包（P1 偏好仅存值）。

### 2.7 状态机总览

**message**：无状态机；`expire_at` 过期后对收件人不可见（查询过滤），软删 `deleted=true`。

**message_recipient**：`UNREAD → READ`（read=true, read_at=now）；`deleted=true`（收件人删除）；读态不可回退。

**notify_task**：`PENDING → SENDING → SENT`（成功）；`SENDING → PENDING`（失败且 attempts<max，置 next_retry_at）；`PENDING/SENDING → FAILED`（超 max_attempts）；`PENDING → SKIPPED`（渠道未配置/未启用/无地址）；终态不可再迁移（重试接口仅允许 FAILED→PENDING，将 attempts 重置为 0，需 `portal:notify:retry`）。

---

## 3. 详细设计

### 3.1 统一工作台（FR-PORTAL-01）

**聚合结构**（`WorkbenchDTO`）：

| 区块 | 数据源 | 字段 | 降级 |
|---|---|---|---|
| `profile` | `UserApi.get(uid)` + `OrgApi.get(orgId)` | userId、username、nickname、avatar、orgId、orgName、roles（`PermissionApi.menuTree` 不返回角色；P1 角色展示省略或由前端调 iam） | 失败 `available=false`，错误码 27031 |
| `menus` | `PermissionApi.menuTree(uid)` | 菜单树原样（`MenuTreeDTO`） | 失败 27032 |
| `quickEntries` | `quick_entry` 表 | id、name、icon、route、permission、sortOrder | 本地表不降级 |
| `todoCounts` / `todoPreview` | `oa.TodoApi.getCounts()` + `getMyTodos(TodoQuery{status=PENDING, pageNo=1, pageSize=10})` | 计数列表、待办预览（含审批合并结果） | 失败 27033 |
| `unreadNoticeCount` / `recentNotices` | `NoticeApi.getUnread()`（P1 取前 5 条标题/时间） | 未读公告数、最近 5 条 | 失败 27034 |
| `unreadMessageCount` / `recentMessages` | 本地 `message_recipient` + `message`（未读且未过期，最近 5 条） | 未读数、消息摘要 | 本地表不降级 |
| `degradedSections` | 聚合过程记录 | `[{section, errorCode, message}]` | — |

**执行策略**：顺序调用（P1 简单、可预测）；每个上游调用用 try/catch 包裹，捕获 `BizException` 与超时（Feign/HTTP 超时由 common 配置；进程内调用无超时，异常即降级）；**不因一个区块失败使整个工作台 500**；`degradedSections` 非空时 HTTP 仍 200，前端逐区块显示错误提示与重试按钮（不静默）。

**快捷入口**：

- `quick_entry`：userId、name（≤64）、icon、route（≤256，必须以 `/` 开头，禁止外部 URL）、permission（可空，前端/后端按 `PermissionApi.check` 过滤无权限入口）、sortOrder。
- `saveQuickEntries`：覆盖式保存，≤12 个（`PortalProperties.quickEntry.maxCount`），重复 route 拒绝（27014）；**保存前校验 route 对应权限**：permission 非空时调 `PermissionApi.check(uid, permission)`，无权限拒绝 27015 `QUICK_ENTRY_FORBIDDEN`；route 仅允许站内路径白名单前缀（`/oa`、`/iam`、`/platform`、`/portal`、`/approval`、`/mdm`、`/audit`、`/workflow`），拒绝 `http://`/`//`。
- 删除：软删；重排：按提交顺序更新 sortOrder。

**菜单**：`PermissionApi.menuTree` 已按用户权限过滤并含路由/组件/图标；portal 原样透传，不缓存（权限变更即时生效）；前端按 `menuTree` 渲染侧边栏，按路由挂载各模块页面（HLD 3.4）。

**待办预览**：调 `oa.TodoApi.getMyTodos`（已含审批待办前 20 条合并，portal 取前 10 条）；`todoCounts` 原样展示；点击待办按 `link` 跳转（审批待办跳 `/approval/todo?id=...`）。

**公告**：`NoticeApi.getUnread()` 返回未读公告列表；portal 不标记已读（跳 `/platform/notice` 由 platform 标记）。

**权限**：登录即可（不占权限点）；工作台内每个入口按钮按自身权限控制。

**性能**：P95 < 800ms（含上游调用；若某上游慢于 2s 由调用超时降级）。

### 3.2 消息中心（FR-PORTAL-02）

**模型**：

- `message`：category、title、content、sender_id（系统=0）、sender_name、biz_type、biz_id、link、priority、source_event_id、published_at、expire_at、统一列。
- `message_recipient`：message_id、user_id、read、read_at、mentioned、deleted、created_at；唯一 `(message_id, user_id)`。

**分类**：`SYSTEM`（系统通知）、`APPROVAL`（审批）、`TODO`（待办）、`NOTICE`（公告）、`OA`（协同）、`SECURITY`（安全）；非法分类 27004。

**发送（`MessageService.send`）**：

- 仅由 `NotifyApi`（channel=SITE）或内部调用；`userIds` 去重、必须存在（`UserApi.batchGet` 校验，不存在返回 27007 `NOTIFY_RECEIVER_INVALID`；`sendBatch` 同理）；`userIds` ≤ 500/条。
- 幂等：`message.idempotency_key` 唯一索引（`uk_message_idempotency` WHERE idempotency_key IS NOT NULL）；命中返回已有 messageId，不重复写收件人。
- `mentionedUserIds` 必须是 `userIds` 子集（否则 27007），写入 `message_recipient.mentioned=true`。
- `published_at=now`；`expire_at` 可选（默认 null）。
- 事务内写 `message` + 批量 `message_recipient`（`REQUIRES_NEW`：调用方事务失败不回滚通知；P1 明确语义，登记 7.6 如需强一致由调用方走 outbox 事件再调 `NotifyApi`）。
- 审计：`SYSTEM`/`SECURITY` 消息发送记录经 `AuditApi`（不含正文）。

**查询**：

- `GetPage`（`MessageQuery`：category、read（UNREAD/READ）、keyword（title LIKE 转义）、pageNo/pageSize≤100）：仅当前用户 `message_recipient`；过滤 `message.deleted=false`、`recipient.deleted=false`、`expire_at IS NULL OR expire_at > now()`；按 `message.published_at DESC, message.id DESC`；返回 `MessageDTO`（含 category、title、content 摘要、link、priority、read、mentioned、publishedAt、senderName）。
- `Get`：校验 recipient 存在且未删；返回正文；**不自动标记已读**（`Read` 单独）。
- `Read`：标记单条已读（幂等；不存在 27001；越权 27002）。
- `ReadAll`：按 category（可选）批量标记未读为已读。
- `GetUnreadCount`：按 category 分组未读数 + 总数（走 `idx_message_recipient_user_read`）。
- `Delete`：软删 recipient（`deleted=true`）；不删 message（其他收件人仍需）。
- `Receipts`：按 messageId 查收件人列表（userId、userName、read、readAt、mentioned）；仅允许消息发送者（`sender_id=当前用户`）或具备 `portal:message:receipt`；系统消息（sender_id=0）仅 `portal:message:receipt` 可查；分页。
- 过期消息：查询过滤，`Get` 返回 27003（不暴露正文）。

**权限**：`portal:message:list`（列表/详情/未读数/已读/删除本人消息）、`portal:message:receipt`（已读回执）；`Read/ReadAll/Delete` 本人操作统一走权限点 `portal:message:list`。P1 权限点：`portal:message:list`、`portal:message:receipt`。

**@提醒**：P1 仅 `mentioned` 标记与前端徽标；不做正文 `@username` 解析、不做未读 @ 单独聚合（登记 7.6）。

### 3.3 通知推送渠道适配（FR-PORTAL-03）

**渠道**：`SITE`（站内，同步）、`EMAIL`、`SMS`、`WECOM`（企业微信）、`DINGTALK`（钉钉）；非法渠道 27006。

**SITE**：见 3.2；`NotifyApi.send` 同步返回 messageId。

**异步渠道**：

- `NotifyApi.send`（channel≠SITE）：校验 `idempotencyKey` 必填（为空返回 27009 `NOTIFY_IDEMPOTENCY_REQUIRED`）；解析收件地址：
  - `receiverAddress` 显式给出时直接使用（群 webhook 场景，userId 可为空）；
  - 否则按 `userIds` 逐个解析：EMAIL 取 `UserApi.get(uid).email`（缺失 → 该收件人任务 `SKIPPED` 且 last_error=`NO_ADDRESS`）；SMS 取手机号（`UserApi.get(uid).phone`，若 UserDTO 不含 phone 则登记 7.4 缺口，P1 以 receiverAddress 为主）；WECOM/DINGTALK 取配置的群 webhook（`eaio.portal.notify.wecom.webhook-url` 等），`receiverAddress` 可覆盖。
- 每条任务写 `notify_task`（PENDING）；`idempotency_key` 唯一（`uk_notify_task_idempotency`）：已存在则返回已有 taskId（幂等，不重复建）。
- 模板：`templateCode` 非空时调 `NotifyTemplateApi.render(templateCode, params)` 得 title/content；模板不存在/渲染失败 → 27005（同步报错，不建任务）；未配置模板时直接用 title/content。
- 任务状态机见 2.7；`NotifyRelayJob` 每 30s（`SchedulerApi` 注册）扫描 `status IN (PENDING, SENDING)` 且 `next_retry_at <= now()`（SENDING 超 5 分钟视为僵死回收）：
  - 调 `NotifyChannelSender.send(task)`：成功 → SENT、sent_at=now、last_error=null；
  - 失败 → attempts+1；若 attempts ≥ max_attempts → FAILED；否则 next_retry_at=now+退避（1m/5m/15m 按 attempts）；last_error 截断 512；
  - 渠道未启用（`eaio.portal.notify.channels` 不含该渠道）或网关 URL 未配置 → `SKIPPED`（last_error=`CHANNEL_NOT_CONFIGURED`），不重试、不算成功；
  - 重试任务审计（`AuditApi`，P1 仅 FAILED/SKIPPED 记录）。
- 渠道 SPI：

```java
public interface NotifyChannelSender {
    String channel();                                  // EMAIL/SMS/WECOM/DINGTALK
    SendResult send(NotifyTask task);                  // SendResult{ok, errorCode, errorMessage}
}
```

- P1 实现：`HttpGatewaySender`（EMAIL/SMS/WECOM/DINGTALK 共用）：POST JSON `{channel, to, title, content, params, taskId, idempotencyKey}` 到配置的网关 URL（`eaio.portal.notify.<channel>.gateway-url`），`HttpClient` 连接超时 3s、读超时 5s；HTTP 2xx 视为成功，其余失败并记录状态码（截断）；凭据/Token 通过环境变量注入（`EAIO_PORTAL_NOTIFY_<CHANNEL>_TOKEN`），**不入库、不写日志、不返回前端**。
- 网关响应体：P1 不解析业务码，只看 HTTP 状态；如接入服务商需在 P2 增加专用 sender 实现（7.6）。
- 管理接口：`/api/portal/notify/GetTaskPage`（`portal:notify:list`）、`/Retry`（`portal:notify:retry`，仅 FAILED→PENDING，attempts=0，清 next_retry_at）、`/Send`（`portal:notify:send`，管理员测试发送，走 `NotifyApi.send`）。
- 安全：`title/content` 长度校验（256/4096）；不记录正文日志；`receiverAddress` 仅异步渠道使用，不落明文日志；任务表 `receiver_address` 为敏感字段，查询接口脱敏展示（邮箱 `a***@x.com`、手机号 `138****0000`），P1 存储原文（业务需要发送）并展示脱敏。

**平台告警/公告推送**：P1 不自动接入（platform 告警推送归 portal 但未定义事件契约，登记 7.6）。

### 3.4 个人中心（FR-PORTAL-04）

- **资料展示**：`GET /api/portal/profile/Get` → `UserApi.get(uid)` + `OrgApi.get(主组织)`（主组织来自 `UserDTO` 的组织字段；若 `UserDTO` 无主组织字段，登记 7.4 缺口，P1 展示 orgId 可选）。返回 username、nickname、email、phone、avatar、orgId、orgName、lastLoginAt（若 `UserDTO` 有）。不返回密码/密钥。
- **资料修改**：`POST /api/portal/profile/Update`：P1 依赖 iam 新增 `UserApi.updateProfile(long userId, UserProfileUpdateCmd cmd)`（仅本人可改昵称/邮箱/手机/头像；iam 负责校验与审计）；**上游缺口**：P1-4 `UserApi` 无此方法，登记 7.4 与 7.6；在 iam 补齐前该端点返回 27018 `PROFILE_UPDATE_UNSUPPORTED`（明确提示，不静默忽略），前端个人中心资料页为只读 + 跳转 iam `/profile`。
- **改密**：`POST /api/portal/profile/ChangePassword`：委托 `AuthnApi.changePassword(uid, oldPwd, newPwd)`（iam 负责校验策略/历史/审计）；成功返回成功，失败透传 iam 错误码（不吞）。
- **MFA/会话**：跳转 iam `/profile`（iam 页面），portal 不复制。
- **偏好**：`preference` 表（userId、pref_key、pref_value JSONB）；`Get` 返回全部键值（含默认值合并：theme=light、language=zh-CN、sidebarCollapsed=false、messagePageSize=20、messagePollSeconds=30、notifyChannels 默认 `["SITE"]`）；`Save` 合并保存，键白名单（`PortalProperties.preference.allowedKeys`），非法键 27016，值类型/范围校验 27017（pageSize 10–100、pollSeconds 10–300）；`notifyChannels` 仅允许已启用渠道。偏好仅影响前端展示与轮询，不影响服务端通知（P1 无用户级渠道订阅）。
- **权限**：登录即可（个人中心不占权限点）；资料修改若 iam 补齐后仍仅本人。

### 3.5 组织生命周期交接（`OrgLifecycleChangedEvent`）

- 事件来源：`com.eaio.iam.api.events.OrgLifecycleChangedEvent`（字段见 P1-4：eventId、nodeId、fromState、toState、reason、affectedUserCount、handoverToOrgId、operatorId、occurredAt）。
- 消费：`OrgLifecycleEventConsumer` 监听事件（进程内事件总线；P1 模块间事件由 outbox 中继发布到 Spring 事件总线，消费方用 `@EventListener` + `event_consume_record` 幂等；跨进程 MQ 延后 7.6）。
- 幂等：事务内先插入 `event_consume_record(event_id, consumer='portal-handover', business_id=String.valueOf(nodeId))`，唯一键冲突 → 已消费直接返回；再调用 `oa.TodoApi.createExternal`。
- 生成条件：`toState ∈ {DEREGISTERED, ARCHIVED}` 且 `affectedUserCount > 0`；接收人 `operatorId`（操作人；若为 0 则跳过并 WARN）；`sourceType=PORTAL_HANDOVER`，`sourceId="org:"+nodeId+":"+eventId`，`title="组织交接待办：节点 "+nodeId+"（"+affectedUserCount+" 人待交接）"`，`content` 含 fromState/toState/reason/handoverToOrgId，`link="/oa/todo?sourceType=PORTAL_HANDOVER"`，`bizType="ORG_HANDOVER"`，`bizId=nodeId`，`priority=HIGH`，`dueAt=now+7d`（`PortalProperties.handover.dueDays`）。
- 失败处理：`oa.TodoApi.createExternal` 异常 → 事务回滚（消费记录一并回滚）→ 事件重投时重试；P1 若事件总线不重投，记录 ERROR 日志并登记 7.6（升级：消费失败写本地重试表）。
- **iam 归档门禁缺口**：P1-4 规定 iam 组织注销 `DEREGISTERED → ARCHIVED` 需校验「无未完成交接待办」，但 iam 不能依赖 portal。**方案**：iam 定义 SPI `com.eaio.iam.api.HandoverGate { boolean hasPendingHandover(long orgNodeId); }`，portal 实现（查 oa 待办：`TodoApi` 无按 bizType/bizId 查询方法，P1 需 oa 增加 `boolean hasPendingTodo(String sourceType, String bizType, Long bizId)` 或 portal 通过 `TodoApi.getMyTodos` 不可行；交接待办在 oa 表，portal 不能直读 oa Schema，**因此需 oa 增加 `TodoApi.hasPending(String sourceType, String bizType, Long bizId)`**（P1-8 未定义，登记 7.4 上游缺口，建议 oa M7 补）。在 SPI 与 oa 方法补齐前，P1 门禁由 iam 侧手工校验/前端提示（登记 7.4/7.6）。

### 3.6 并发、幂等、安全与审计

| 场景 | 机制 |
|---|---|
| 消息发送幂等 | `message.idempotency_key` 唯一；命中返回已有 messageId |
| 通知任务幂等 | `notify_task.idempotency_key` 唯一；命中返回已有 taskId |
| 事件消费幂等 | `event_consume_record` 唯一 `(event_id, consumer, business_id)`；冲突跳过 |
| 交接待办幂等 | oa `todo` 唯一 `(user_id, source_type, source_id)` 双保险 |
| 中继并发 | `SchedulerApi` 单实例执行（平台保证）；任务更新用 `UPDATE ... WHERE id=? AND status=?` 条件更新防重发；SENDING 超时回收 |
| 越权 | 消息查询强制 `user_id=当前用户`；回执校验发送者/权限；快捷入口权限校验；偏好仅本人；返回 27002 不暴露存在性 |
| 审计 | 通知任务 FAILED/SKIPPED、交接待办创建、消息删除、资料修改（iam 补齐后）经 `AuditApi`；消息正文不写日志 |
| 敏感数据 | 渠道凭据环境变量；`receiver_address` 展示脱敏；消息正文不写日志/审计详情 |

### 3.7 定时任务

| 任务 | 频率 | 逻辑 | 幂等 |
|---|---|---|---|
| `NotifyRelayJob` | 每 30s | 扫描 PENDING（及超时 SENDING）任务，调用渠道 SPI，更新状态/重试 | 条件更新 + 幂等键 |
| `MessageExpireCleanupJob` | 每日 03:00 | 清理过期消息的收件人记录（软删）或物理删除（P1 软删；登记 7.6 保留策略） | 按 id 分批 |

> 由 platform `SchedulerApi` 注册；若未就绪用 Spring `@Scheduled` + Redis 锁兜底（同 P1-8）。

### 3.8 性能目标

| 场景 | 目标 |
|---|---|
| 工作台聚合（5 个上游 + 本地） | P95 < 800ms；单上游异常 < 3s 降级 |
| 消息列表（100 条/页） | P95 < 300ms |
| 未读数查询 | P95 < 100ms |
| 通知中继（1000 任务/批） | 单批 < 5s；失败退避不阻塞其他任务 |
| 交接待办事件消费 | P95 < 200ms |

---

## 4. 数据模型与迁移

### 4.1 约定

- 全部表位于 `eaio_portal` Schema；表名单数无模块前缀；统一列 `id BIGINT`、`created_at/updated_at TIMESTAMPTZ NOT NULL DEFAULT now()`、`created_by/updated_by BIGINT NOT NULL DEFAULT 0`、`version INT NOT NULL DEFAULT 0`、`deleted BOOLEAN NOT NULL DEFAULT FALSE`（`message_recipient`、`notify_task`、`event_consume_record` 为流水/任务表：`message_recipient` 带 `created_at`/`deleted`；`notify_task` 带 `created_at/updated_at`；`event_consume_record` 只追加 `created_at`）。
- 枚举 `VARCHAR(32)` + CHECK；时间 `TIMESTAMPTZ`；JSONB 默认 `'{}'::jsonb`/`'[]'::jsonb`。
- 主键/索引/约束/注释命名同 P1-1 3.5；同 Schema 可建外键（`message_recipient.message_id → message.id`），跨 Schema 不建外键。
- 迁移：`V1__init_portal.sql`、`V2__seed_portal_menu.sql`；只新增。

### 4.2 表清单

| # | 表 | 用途 | 备注 |
|---|---|---|---|
| 1 | `quick_entry` | 用户快捷入口 | `(user_id, route)` 唯一 |
| 2 | `preference` | 用户偏好键值 | `(user_id, pref_key)` 唯一 |
| 3 | `message` | 系统通知消息 | `idempotency_key` 唯一 |
| 4 | `message_recipient` | 消息收件人与读态 | `(message_id, user_id)` 唯一 |
| 5 | `notify_task` | 异步通知任务 | `idempotency_key` 唯一 |
| 6 | `event_consume_record` | 事件消费幂等 | `(event_id, consumer, coalesce(business_id,''))` 唯一 |

### 4.3 DDL（`V1__init_portal.sql`）

```sql
CREATE TABLE eaio_portal.quick_entry (
  id BIGINT NOT NULL,
  user_id BIGINT NOT NULL,
  name VARCHAR(64) NOT NULL,
  icon VARCHAR(64),
  route VARCHAR(256) NOT NULL,
  permission VARCHAR(128),
  sort_order INT NOT NULL DEFAULT 0,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  created_by BIGINT NOT NULL DEFAULT 0,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_by BIGINT NOT NULL DEFAULT 0,
  version INT NOT NULL DEFAULT 0,
  deleted BOOLEAN NOT NULL DEFAULT FALSE,
  CONSTRAINT pk_quick_entry PRIMARY KEY (id)
);
CREATE UNIQUE INDEX uk_quick_entry_user_route ON eaio_portal.quick_entry (user_id, route) WHERE deleted = FALSE;
CREATE INDEX idx_quick_entry_user_sort ON eaio_portal.quick_entry (user_id, sort_order);
COMMENT ON TABLE eaio_portal.quick_entry IS '用户快捷入口（≤12 个；route 仅站内路径）';
COMMENT ON COLUMN eaio_portal.quick_entry.permission IS '目标路由所需权限码，可空；保存时经 PermissionApi.check 校验';

CREATE TABLE eaio_portal.preference (
  id BIGINT NOT NULL,
  user_id BIGINT NOT NULL,
  pref_key VARCHAR(64) NOT NULL,
  pref_value JSONB NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  created_by BIGINT NOT NULL DEFAULT 0,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_by BIGINT NOT NULL DEFAULT 0,
  version INT NOT NULL DEFAULT 0,
  deleted BOOLEAN NOT NULL DEFAULT FALSE,
  CONSTRAINT pk_preference PRIMARY KEY (id)
);
CREATE UNIQUE INDEX uk_preference_user_key ON eaio_portal.preference (user_id, pref_key) WHERE deleted = FALSE;
COMMENT ON TABLE eaio_portal.preference IS '用户偏好（theme/language/sidebarCollapsed/messagePageSize/messagePollSeconds/notifyChannels）';

CREATE TABLE eaio_portal.message (
  id BIGINT NOT NULL,
  category VARCHAR(32) NOT NULL DEFAULT 'SYSTEM',
  title VARCHAR(256) NOT NULL,
  content VARCHAR(4096) NOT NULL,
  sender_id BIGINT NOT NULL DEFAULT 0,
  sender_name VARCHAR(64),
  biz_type VARCHAR(64),
  biz_id BIGINT,
  link VARCHAR(512),
  priority VARCHAR(16) NOT NULL DEFAULT 'NORMAL',
  source_event_id VARCHAR(64),
  idempotency_key VARCHAR(128),
  published_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  expire_at TIMESTAMPTZ,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  created_by BIGINT NOT NULL DEFAULT 0,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_by BIGINT NOT NULL DEFAULT 0,
  version INT NOT NULL DEFAULT 0,
  deleted BOOLEAN NOT NULL DEFAULT FALSE,
  CONSTRAINT pk_message PRIMARY KEY (id),
  CONSTRAINT ck_message_category CHECK (category IN ('SYSTEM','APPROVAL','TODO','NOTICE','OA','SECURITY')),
  CONSTRAINT ck_message_priority CHECK (priority IN ('LOW','NORMAL','HIGH','URGENT'))
);
CREATE UNIQUE INDEX uk_message_idempotency ON eaio_portal.message (idempotency_key) WHERE idempotency_key IS NOT NULL AND deleted = FALSE;
CREATE INDEX idx_message_category_published ON eaio_portal.message (category, published_at DESC);
COMMENT ON TABLE eaio_portal.message IS '系统通知消息（sender_id=0 为系统；与 oa chat_message 区分）';

CREATE TABLE eaio_portal.message_recipient (
  id BIGINT NOT NULL,
  message_id BIGINT NOT NULL,
  user_id BIGINT NOT NULL,
  read BOOLEAN NOT NULL DEFAULT FALSE,
  read_at TIMESTAMPTZ,
  mentioned BOOLEAN NOT NULL DEFAULT FALSE,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  deleted BOOLEAN NOT NULL DEFAULT FALSE,
  CONSTRAINT pk_message_recipient PRIMARY KEY (id),
  CONSTRAINT fk_message_recipient_message FOREIGN KEY (message_id) REFERENCES eaio_portal.message (id)
);
CREATE UNIQUE INDEX uk_message_recipient_msg_user ON eaio_portal.message_recipient (message_id, user_id);
CREATE INDEX idx_message_recipient_user_read ON eaio_portal.message_recipient (user_id, read, message_id);
COMMENT ON TABLE eaio_portal.message_recipient IS '消息收件人与读态（read 单调 false→true；mentioned 为 @提醒标记）';

CREATE TABLE eaio_portal.notify_task (
  id BIGINT NOT NULL,
  channel VARCHAR(16) NOT NULL,
  template_code VARCHAR(64),
  title VARCHAR(256) NOT NULL,
  content VARCHAR(4096) NOT NULL,
  receiver_user_id BIGINT,
  receiver_address VARCHAR(256),
  params_json JSONB NOT NULL DEFAULT '{}'::jsonb,
  biz_type VARCHAR(64),
  biz_id BIGINT,
  status VARCHAR(16) NOT NULL DEFAULT 'PENDING',
  attempts INT NOT NULL DEFAULT 0,
  max_attempts INT NOT NULL DEFAULT 3,
  next_retry_at TIMESTAMPTZ,
  sent_at TIMESTAMPTZ,
  last_error VARCHAR(512),
  idempotency_key VARCHAR(128) NOT NULL,
  source_event_id VARCHAR(64),
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  CONSTRAINT pk_notify_task PRIMARY KEY (id),
  CONSTRAINT ck_notify_task_channel CHECK (channel IN ('EMAIL','SMS','WECOM','DINGTALK')),
  CONSTRAINT ck_notify_task_status CHECK (status IN ('PENDING','SENDING','SENT','FAILED','SKIPPED'))
);
CREATE UNIQUE INDEX uk_notify_task_idempotency ON eaio_portal.notify_task (idempotency_key);
CREATE INDEX idx_notify_task_status_retry ON eaio_portal.notify_task (status, next_retry_at);
COMMENT ON TABLE eaio_portal.notify_task IS '异步通知任务（SITE 不走此表；渠道凭据走环境变量，不落库）';
COMMENT ON COLUMN eaio_portal.notify_task.receiver_address IS '收件地址（邮箱/手机号/webhook），接口展示脱敏';

CREATE TABLE eaio_portal.event_consume_record (
  id BIGINT NOT NULL,
  event_id VARCHAR(64) NOT NULL,
  consumer VARCHAR(64) NOT NULL,
  business_id VARCHAR(128) NOT NULL DEFAULT '',
  consumed_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  CONSTRAINT pk_event_consume_record PRIMARY KEY (id)
);
CREATE UNIQUE INDEX uk_event_consume_record_dedupe ON eaio_portal.event_consume_record (event_id, consumer, coalesce(business_id, ''));
COMMENT ON TABLE eaio_portal.event_consume_record IS '事件消费幂等记录（OrgLifecycleChangedEvent 等）';
```

### 4.4 迁移

| 版本 | 文件 | 内容 |
|---|---|---|
| V1 | `V1__init_portal.sql` | 6 张表 + 索引/约束/注释 |
| V2 | `V2__seed_portal_menu.sql` | portal 菜单（工作台/消息中心/个人中心）与权限点种子 |

`eaio.flyway.modules` 追加 `portal`（四处同时改）。

### 4.5 种子数据

- 菜单：门户（工作台 `/portal/workbench`、消息中心 `/portal/message`、个人中心 `/portal/profile`、通知任务 `/portal/notify`（管理员）），权限点见 7.2。
- 快捷入口：不预置（用户自建）；dev profile 可插 3 个示例。
- 偏好：无种子（默认值在代码中合并）。

### 4.6 Redis

| 键 | 用途 | TTL |
|---|---|---|
| `eaio:{env}:portal:workbench:{userId}` | 工作台聚合短期缓存（可选，P1 默认关闭） | 30s |
| `eaio:{env}:portal:notify:relay-lock` | 中继任务锁（SchedulerApi 未就绪时兜底） | 60s |

P1 默认不缓存工作台（权限/待办实时性优先）；键由 `RedisKeys` 构造。

### 4.7 容量估算（P1 默认）

| 表 | 量级假设 | 年增量 |
|---|---|---|
| `quick_entry` | 1000 用户 × 6 | 6000 |
| `preference` | 1000 × 5 键 | 5000 |
| `message` | 1000 用户 × 20 条/日（系统通知） | ~730 万（过期清理后可控） |
| `message_recipient` | 消息 × 平均 3 收件人 | ~2200 万/年 |
| `notify_task` | 5% 消息走异步渠道 | ~36 万/年 |
| `event_consume_record` | 组织事件少量 | — |

### 4.8 保留与清理

- 消息/收件人：`expire_at` 过期后查询不可见；`MessageExpireCleanupJob` 每日软删过期收件人；物理清理延后 7.6（`PortalProperties.message.retentionDays=365` 预留）。
- 通知任务：SENT 保留 30 天、FAILED/SKIPPED 保留 90 天（清理延后 7.6）。
- 消费记录：保留 90 天（延后 7.6）。

---

## 5. 接口与事件

### 5.1 REST 端点（统一 POST + JSON，响应 `R<T>`）

**工作台**：

| 端点 | 权限 | 说明 |
|---|---|---|
| `/api/portal/workbench/Get` | 登录即可 | 工作台聚合（分区块降级） |
| `/api/portal/quickEntry/GetList` | 登录即可 | 我的快捷入口 |
| `/api/portal/quickEntry/Save` | `portal:quickEntry:manage` | 覆盖保存（≤12） |
| `/api/portal/quickEntry/Delete` | `portal:quickEntry:manage` | 删除快捷入口 |

**消息中心**：

| 端点 | 权限 | 说明 |
|---|---|---|
| `/api/portal/message/GetPage` | `portal:message:list` | 消息分页（分类/已读/关键字） |
| `/api/portal/message/Get` | `portal:message:list` | 消息详情（不自动已读） |
| `/api/portal/message/Read` | `portal:message:list` | 标记单条已读 |
| `/api/portal/message/ReadAll` | `portal:message:list` | 全部已读（可按分类） |
| `/api/portal/message/GetUnreadCount` | `portal:message:list` | 未读数（分组+总数） |
| `/api/portal/message/Delete` | `portal:message:list` | 删除本人收件（软删） |
| `/api/portal/message/Receipts` | `portal:message:receipt` | 已读回执（收件人读态） |

**通知管理**：

| 端点 | 权限 | 说明 |
|---|---|---|
| `/api/portal/notify/GetTaskPage` | `portal:notify:list` | 通知任务分页（脱敏地址） |
| `/api/portal/notify/Retry` | `portal:notify:retry` | 重试 FAILED 任务 |
| `/api/portal/notify/Send` | `portal:notify:send` | 管理员测试发送（走 `NotifyApi.send`） |

**个人中心**：

| 端点 | 权限 | 说明 |
|---|---|---|
| `/api/portal/profile/Get` | 登录即可 | 资料展示 |
| `/api/portal/profile/Update` | 登录即可 | 资料修改（依赖 iam 缺口，未补齐返回 27018） |
| `/api/portal/profile/ChangePassword` | 登录即可 | 改密（委托 `AuthnApi.changePassword`） |
| `/api/portal/preference/Get` | 登录即可 | 偏好（含默认值合并） |
| `/api/portal/preference/Save` | 登录即可 | 偏好合并保存（白名单校验） |

### 5.2 DTO / Cmd / Query

```java
// 工作台
public record WorkbenchDTO(ProfileBriefDTO profile, List<MenuNodeDTO> menus,
                           List<QuickEntryDTO> quickEntries,
                           List<TodoCountDTO> todoCounts, List<TodoDTO> todoPreview,
                           int unreadNoticeCount, List<NoticeBriefDTO> recentNotices,
                           int unreadMessageCount, List<MessageBriefDTO> recentMessages,
                           List<DegradedSectionDTO> degradedSections) {}
public record ProfileBriefDTO(Long userId, String username, String nickname, String avatar,
                              Long orgId, String orgName) {}
public record MenuNodeDTO(Long id, Long parentId, String name, String route, String component,
                          String icon, String permission, int sortOrder, List<MenuNodeDTO> children) {}
public record QuickEntryDTO(Long id, String name, String icon, String route, String permission,
                            int sortOrder) {}
public record QuickEntrySaveCmd(Long id, String name, String icon, String route, String permission,
                                int sortOrder) {}
public record DegradedSectionDTO(String section, int errorCode, String message) {}

// 消息
public record MessageQuery(String category, String read, String keyword, int pageNo, int pageSize) {}
public record MessageDTO(Long id, String category, String title, String content, String link,
                         String priority, Long senderId, String senderName, String bizType, Long bizId,
                         Instant publishedAt, boolean read, Instant readAt, boolean mentioned) {}
public record MessageBriefDTO(Long id, String category, String title, Instant publishedAt, boolean read) {}
public record MessageReceiptDTO(Long userId, String userName, boolean read, Instant readAt,
                                boolean mentioned) {}
public record UnreadCountDTO(String category, long count) {}

// 通知
public record NotifyTaskDTO(Long id, String channel, String templateCode, String title,
                            Long receiverUserId, String receiverAddressMasked, String status,
                            int attempts, int maxAttempts, Instant nextRetryAt, Instant sentAt,
                            String lastError, Instant createdAt) {}
public record NotifyTaskQuery(String channel, String status, int pageNo, int pageSize) {}

// 偏好
public record PreferenceDTO(Map<String, Object> values) {}
public record PreferenceSaveCmd(Map<String, Object> values) {}
```

### 5.3 公共 API（`com.eaio.portal.api`）

见 2.4 签名。补充语义：

- `NotifyApi.send`：`channel=SITE` 时 `userIds` 必填非空（≤500）；`channel≠SITE` 时 `idempotencyKey` 必填；`templateCode` 与 `title/content` 二选一（都空 27005）。
- `NotifyApi.send` 的 `SITE` 写入使用 `REQUIRES_NEW`（独立事务）：调用方业务回滚不影响通知落库；调用方需要「业务成功才通知」时应在自身事务提交后调用（P1 约定，调用方责任）。
- `PortalApi.getWorkbench` 仅返回当前用户聚合；不提供任意 userId 查询。
- `NotifyApi.enqueue` 仅用于异步渠道，等价于 `send(channel≠SITE)`。

### 5.4 事件契约

- **消费**：`com.eaio.iam.api.events.OrgLifecycleChangedEvent`（iam 发布）→ portal 生成交接待办（3.5）；幂等 `event_consume_record`。
- **发布**：portal P1 不发布对外事件（交接待办直接调 `TodoApi`；如需事件审计，后续可发 `HandoverTodoCreatedEvent`，登记 7.6）。
- 事件字段仅 ID/标量/枚举；事件不携带 DTO 嵌套。

### 5.5 前端契约

| 页面 | 路由 | 权限 | 说明 |
|---|---|---|---|
| 工作台 | `/portal/workbench` | 登录即可 | 分区块渲染；降级区块显示错误提示+重试；待办点击按 link 跳转；快捷入口可编辑 |
| 消息中心 | `/portal/message` | `portal:message:list` | 分类 tab、已读/未读过滤、列表、详情抽屉（标记已读）、全部已读、未读徽标；@ 徽标 |
| 通知任务 | `/portal/notify` | `portal:notify:list` | 管理员：任务分页、状态、失败原因、重试按钮（`portal:notify:retry`）、测试发送 |
| 个人中心 | `/portal/profile` | 登录即可 | 资料展示（只读/依赖 iam 后编辑）、改密表单（调 `ChangePassword`）、偏好表单；MFA/会话链接到 `/profile` |

- API 封装：`frontend/src/api/portal.ts`；消息未读数轮询（30s，`messagePollSeconds` 可调，页面不可见暂停）；工作台不自动轮询（手动刷新/进入页面加载）。
- 侧边栏：前端壳（P0 3.9）读 `workbench.Get.menus` 渲染；快捷入口展示在首页。
- 工作台降级展示：`degradedSections` 逐区块显示「暂时无法加载，点击重试」并保留其他区块。

---

## 6. 测试与验收

### 6.1 单元测试

| 用例 | 覆盖 |
|---|---|
| `WorkbenchAggregatorTest` | 各区块数据映射；单上游异常降级 `available=false` + 错误码；`degradedSections` 汇总；不因单区块失败抛错 |
| `MessageServiceTest` | 分类校验、收件人去重/不存在、`mentioned` 子集校验、幂等键、已读幂等、过期过滤、未读数、回执权限 |
| `NotifyServiceTest` | SITE 落库；异步任务创建；幂等键；模板渲染/缺失；渠道校验；地址解析/缺失 SKIPPED；状态机迁移 |
| `NotifyRelayJobTest` | 退避计算、max_attempts 置 FAILED、僵死 SENDING 回收、条件更新防重发、未配置渠道 SKIPPED |
| `QuickEntryServiceTest` | 数量上限、重复 route、站内路径白名单、权限校验 |
| `PreferenceServiceTest` | 白名单键、类型/范围校验、默认值合并 |
| `HandoverHandlerTest` | 事件状态过滤（仅 DEREGISTERED/ARCHIVED）、affectedUserCount=0 跳过、幂等记录、待办参数 |
| `ProfileServiceTest` | 资料映射、改密委托透传错误、Update 缺口返回 27018 |

### 6.2 集成测试（Testcontainers PG17 + Redis 7）

| 用例 | 覆盖 |
|---|---|
| `PortalWorkbenchIT` | 聚合（内存替身 `PermissionApi`/`TodoApi`/`NoticeApi`/`UserApi`/`OrgApi`）；上游抛错时区块降级、HTTP 200；快捷入口 CRUD |
| `PortalMessageIT` | 发送（SITE）/分页/分类/已读/全部已读/未读数/删除/回执/过期；越权读被拒；幂等键 |
| `PortalNotifyIT` | 异步任务创建/中继成功/失败重试/FAILED/SKIPPED；HTTP 网关替身（MockWebServer 或 `HttpServer`）；幂等键；地址脱敏 |
| `PortalEventIT` | `OrgLifecycleChangedEvent` 消费：DEREGISTERED/ARCHIVED 生成待办、重复事件幂等、affectedUserCount=0 跳过、`TodoApi` 异常回滚消费记录 |
| `PortalMigrationIT` | Flyway 从空库到最新：`V1__init_portal.sql` 建 6 表与关键索引（V2 未建迁移脚本，见 7.6） |
| `PortalProfileIT` | 资料展示、改密透传、Update 27018、偏好保存/读取 |
| `PortalPermissionSeedIT` | V19 权限点/目录种子与 3 类角色授权、重复执行幂等 |
| `PortalPerformanceIT` | 性能基线抽验（默认跳过，`-Deaio.performance=true` 启用；见 6.5） |

跨模块链路验收（以内存替身覆盖上游 api）：`PortalWorkbenchIT`（`iam`/`platform`/`oa`）、`PortalNotifyIT`（`audit`/`platform`）、`PortalEventIT`（`oa.TodoApi`）、`PortalMessageIT`（`iam.UserApi`）。

跨模块替身：`@TestConfiguration` 内存替身实现 `UserApi`、`OrgApi`、`PermissionApi`、`AuthnApi`、`NoticeApi`、`NotifyTemplateApi`、`SchedulerApi`、`TodoApi`、`AuditApi`。

### 6.3 架构断言

| 断言 | 内容 |
|---|---|
| A1 模块登记 | `com.eaio.portal` 根包 `@ApplicationModule` 与 P1-1 6.1 一致 |
| A2 错误码落段 | `PortalErrorCode` 全部在 27000–27999，互不重号 |
| A3–A5 | 沿用 P1-1 |
| A6 `api` 签名 | `com.eaio.portal.api` 不引用 `workbench/message/notify/profile/handover/support` 实现包 |
| A7 依赖方向 | `portal` 只依赖 `iam/platform/audit/approval/oa` 的 `api`；不引用 `workflow`/`mdm` 实现；`iam`/`oa`/`platform`/`audit` 不引用 `portal`（iam 归档门禁走 SPI 例外登记，见 7.4） |
| A8 表前缀/安全 | 表全部 `eaio_portal.` 前缀；无跨 Schema 关联/写；控制器 `@PreAuthorize`（登录即可端点用 `isAuthenticated()`）；写接口幂等声明；由 `ArchitectureTest` 的 A8 断言与 `PortalPermissionCodeContractTest` 守护 |

### 6.4 安全测试

| 用例 | 预期 |
|---|---|
| 读他人消息/回执（非发送者） | 27002 或 27001，不暴露存在性 |
| 回执无 `portal:message:receipt` 且非发送者 | 拒绝 |
| 快捷入口保存外部 URL/无权限路由 | 27015/27014 |
| 偏好非法键/越界值 | 27016/27017 |
| 通知任务地址展示 | 脱敏，不出现完整邮箱/手机号 |
| 渠道凭据 | 日志/接口/库中均无明文 |
| 事件重复投递 | 只生成一条待办 |
| 改密错误透传 | 不吞 iam 错误码 |

实现核对：`PortalWorkbenchIT`/`PortalMessageIT`/`PortalNotifyIT`/`PortalProfileIT` 覆盖上述 27001/27002/27014–27017/27018、回执权限、地址脱敏与重复事件幂等；`/portal/workbench/Get` 与 `/portal/quickEntry/GetList` 为登录即可端点，显式声明 `@PreAuthorize("isAuthenticated()")`。

### 6.5 性能测试

| 用例 | 目标 |
|---|---|
| 工作台聚合（上游正常） | P95 < 800ms |
| 上游单点超时/异常 | < 3s 返回降级区块，其他区块正常 |
| 消息列表 100 条 | P95 < 300ms |
| 未读数查询 | P95 < 100ms |
| 中继 1000 任务/批 | < 5s；失败任务不影响其他任务 |

实现核对：`PortalPerformanceIT` 以 `-Deaio.performance=true` 显式抽验工作台聚合、消息列表 100 条与未读数 P95；上游降级与 1000 任务/批由 `PortalWorkbenchIT`、`NotifyRelayJobTest` 与 `PortalNotifyIT` 覆盖，未做容器性能计时（见 7.6）。

### 6.6 验收标准（FR → 验收）

| FR | 验收 |
|---|---|
| FR-PORTAL-01 | 菜单/快捷入口/待办/公告/消息聚合正确；区块降级显式；快捷入口权限校验 |
| FR-PORTAL-02 | 分类/分页/已读/全部已读/未读数/已读回执/@标记/过期隐藏正确；越权被拒 |
| FR-PORTAL-03 | SITE 同步；异步渠道任务/重试/退避/死信/SKIPPED/幂等/模板渲染正确；凭据不入库 |
| FR-PORTAL-04 | 资料展示/偏好读写/改密委托正确；资料修改缺口明确返回 27018 并登记 |
| 组织交接 | 事件幂等消费生成交接待办；重复事件不重复 |

### 6.7 里程碑（M8–M9）

| 里程碑 | 交付 | 门禁 |
|---|---|---|
| M8 | 工作台聚合、快捷入口、偏好、消息中心、通知任务与渠道 SPI、`NotifyApi`/`PortalApi` 冻结、交接待办事件消费；迁移 V1（V2 未建）；审计切面 | 单测 + 迁移 IT + 工作台降级 IT + 通知中继 IT + 事件幂等 IT；`oa.api`/`iam.api`/`platform.api` 已冻结（M7/M5） |
| M9 | 前端页面 `/portal/*`；通知管理页；性能基线；验收与文档收口 | 前端 lint/test/build；安全测试；A1–A8 全绿；7.6 登记 |

---

## 7. 附录

### 7.1 错误码（段 27000–27999）

| 码 | 常量 | 含义 | 触发 |
|---|---|---|---|
| 27001 | `MESSAGE_NOT_FOUND` | 消息不存在/不可见 | 详情/已读定位不到或非收件人 |
| 27002 | `MESSAGE_ACCESS_DENIED` | 无权访问消息 | 非收件人/非发送者查回执 |
| 27003 | `MESSAGE_EXPIRED` | 消息已过期 | 读取过期消息正文 |
| 27004 | `MESSAGE_CATEGORY_INVALID` | 消息分类非法 | 发送/查询传非法 category |
| 27005 | `NOTIFY_TEMPLATE_MISSING` | 通知模板缺失/渲染失败 | templateCode 无模板或渲染异常 |
| 27006 | `NOTIFY_CHANNEL_UNSUPPORTED` | 通知渠道不支持 | 非法 channel |
| 27007 | `NOTIFY_RECEIVER_INVALID` | 收件人非法 | userIds 为空/不存在/超 500；mentioned 非子集 |
| 27008 | `NOTIFY_CONTENT_INVALID` | 通知内容非法 | title/content 为空或超长 |
| 27009 | `NOTIFY_IDEMPOTENCY_REQUIRED` | 幂等键缺失 | 异步渠道未传 idempotencyKey |
| 27010 | `NOTIFY_TASK_NOT_FOUND` | 通知任务不存在 | 重试定位不到 |
| 27011 | `NOTIFY_TASK_STATUS_INVALID` | 任务状态不允许重试 | 非 FAILED 调 Retry |
| 27012 | `NOTIFY_CHANNEL_NOT_CONFIGURED` | 渠道未配置/未启用 | 发送时网关/开关缺失（任务置 SKIPPED 并返回该码提示） |
| 27013 | `QUICK_ENTRY_NOT_FOUND` | 快捷入口不存在 | 删除/更新定位不到 |
| 27014 | `QUICK_ENTRY_DUPLICATE` | 快捷入口重复 | route 重复或超 12 个 |
| 27015 | `QUICK_ENTRY_FORBIDDEN` | 快捷入口路由非法/无权限 | 外部 URL、非白名单前缀、permission 校验失败 |
| 27016 | `PREFERENCE_KEY_INVALID` | 偏好键非法 | 不在白名单 |
| 27017 | `PREFERENCE_VALUE_INVALID` | 偏好值非法 | 类型/范围不符 |
| 27018 | `PROFILE_UPDATE_UNSUPPORTED` | 资料修改暂不支持 | iam `updateProfile` 缺口未补齐 |
| 27019 | `PROFILE_UPDATE_FAILED` | 资料修改失败 | iam 返回失败 |
| 27020 | `HANDOVER_EVENT_INVALID` | 交接事件载荷非法 | 事件字段缺失/operatorId=0 等 |
| 27031 | `WORKBENCH_PROFILE_DEGRADED` | 工作台资料区块降级 | `UserApi`/`OrgApi` 失败（区块错误码） |
| 27032 | `WORKBENCH_MENU_DEGRADED` | 工作台菜单区块降级 | `PermissionApi.menuTree` 失败 |
| 27033 | `WORKBENCH_TODO_DEGRADED` | 工作台待办区块降级 | `TodoApi` 失败 |
| 27034 | `WORKBENCH_NOTICE_DEGRADED` | 工作台公告区块降级 | `NoticeApi` 失败 |

### 7.2 权限点（7 个）

| 模块 | 权限点 | 说明 |
|---|---|---|
| 快捷入口 | `portal:quickEntry:manage` | 保存/删除快捷入口 |
| 消息 | `portal:message:list` | 消息列表/详情/已读/删除（本人） |
| 消息 | `portal:message:receipt` | 查看任意消息已读回执 |
| 通知 | `portal:notify:list` | 通知任务分页 |
| 通知 | `portal:notify:send` | 管理员测试发送 |
| 通知 | `portal:notify:retry` | 重试失败任务 |
| 个人中心 | `portal:profile:edit` | 预留（资料修改补齐后启用） |
| 合计 | | 7 |

> 工作台、消息本人已读/未读/偏好/改密为登录即可，不占权限点。

### 7.3 配置项

| 键 | 默认 | 说明 |
|---|---|---|
| `eaio.portal.workbench.todo-preview-limit` | 10 | 工作台待办预览条数（≤20） |
| `eaio.portal.workbench.message-preview-limit` | 5 | 工作台最近消息条数 |
| `eaio.portal.workbench.notice-preview-limit` | 5 | 工作台最近公告条数 |
| `eaio.portal.quickEntry.max-count` | 12 | 快捷入口上限 |
| `eaio.portal.message.page-size-max` | 100 | 消息分页上限 |
| `eaio.portal.message.retention-days` | 365 | 消息保留（预留清理） |
| `eaio.portal.notify.channels` | site,email,sms,wecom,dingtalk | 启用的渠道（未含则 SKIPPED） |
| `eaio.portal.notify.max-attempts` | 3 | 异步任务最大尝试次数 |
| `eaio.portal.notify.retry-interval-seconds` | 30 | 中继扫描间隔 |
| `eaio.portal.notify.timeout-ms` | 5000 | 渠道 HTTP 超时 |
| `eaio.portal.notify.email.gateway-url` | 空 | 邮件网关 URL（未配置则 SKIPPED） |
| `eaio.portal.notify.sms.gateway-url` | 空 | 短信网关 URL |
| `eaio.portal.notify.wecom.webhook-url` | 空 | 企微 webhook |
| `eaio.portal.notify.dingtalk.webhook-url` | 空 | 钉钉 webhook |
| `eaio.portal.notify.max-recipients-per-send` | 500 | 单次发送收件人上限 |
| `eaio.portal.handover.due-days` | 7 | 交接待办到期天数 |

渠道凭据通过环境变量：`EAIO_PORTAL_NOTIFY_EMAIL_TOKEN`、`EAIO_PORTAL_NOTIFY_SMS_TOKEN`、`EAIO_PORTAL_NOTIFY_WECOM_TOKEN`、`EAIO_PORTAL_NOTIFY_DINGTALK_TOKEN`（不落库、不写日志）。

### 7.4 依赖关系与上游缺口

| 项 | 状态 | 说明 |
|---|---|---|
| `iam.PermissionApi.menuTree` | 已有（P1-4） | 工作台菜单 |
| `iam.AuthnApi.changePassword` | 已有（P1-4） | 改密委托 |
| `iam.UserApi.get/batchGet` | 已有（P1-4） | 资料、收件人校验；`UserDTO` 是否含 email/phone/avatar 需 P1-4 实现核对（不含则地址解析需 `receiverAddress` 为主，登记） |
| `iam.UserApi.updateProfile` | **缺口** | 个人中心资料修改需要；P1 未定义，建议 iam M5 补 `void updateProfile(long userId, UserProfileUpdateCmd cmd)`；未补齐前返回 27018 |
| `iam` 归档门禁 | **缺口** | 需 `HandoverGate` SPI（iam 定义，portal 实现）+ oa 增加 `TodoApi.hasPending(sourceType, bizType, bizId)`；P1-8 未定义该方法，建议 oa M7 补；未补齐前门禁由 iam 手工/前端提示 |
| `platform.NoticeApi.getUnread` | 已有（P1-3） | 工作台公告 |
| `platform.NotifyTemplateApi.render` | 已有（P1-3） | 模板渲染 |
| `platform.SchedulerApi` | 已有（P1-3） | 中继/清理任务注册 |
| `oa.TodoApi.getCounts/getMyTodos/createExternal` | 已有（P1-8） | 工作台待办、交接待办 |
| 真实邮件/短信/IM 发送 | 未接入 | P1 走 HTTP 网关；接入服务商 SDK 需 tech-stack 评审（7.6） |
| 平台告警/公告事件推送 | 未定义契约 | P1 不自动接入 portal 通知（7.6） |

### 7.5 修订记录

| 版本 | 日期 | 修订 |
|---|---|---|
| V1.0 | 2026-12-21 | 初版：M8–M9 全量设计 |
| V1.1 | 2026-12-31 | 实现收口记录：M8/M9 由 `feat/portal`（#70–#78）落地；`/portal/workbench/Get` 与 `/portal/quickEntry/GetList` 补 `isAuthenticated()`；`PortalWorkbenchController` 使用 `@RestController("portalMessageController")` 消歧；`V19__seed_portal_permissions.sql` 与 7.2 均为 7 个权限点，其中 `portal:profile:edit` 为预留（后端/前端启用 6 个）；`PortalMigrationIT` 仅校验实际存在的 V1；`PortalPerformanceIT` 默认跳过，`-Deaio.performance=true` 启用；新增 6.4/6.5/6.6 实现核对说明与 7.6 剩余差异 |

### 7.6 遗留项（P1 不做/登记）

1. 工作台待办/审批待办全量分页聚合（P1 预览前 10 条，依赖 oa/approval 分页查询）。
2. 真实 SMTP 邮件、短信服务商 SDK、企微/钉钉应用消息（P1 统一 HTTP 网关 + SPI；接入需 tech-stack 评审并新增依赖）。
3. WebSocket 实时推送（P1 轮询）；平台告警/公告推送事件契约（P1 未定义，后续在 platform 定义事件后由 portal 消费）。
4. 消息全文检索、消息归档、消息撤回、正文 `@username` 解析、@未读单独聚合。
5. 个人资料编辑（iam `UserApi.updateProfile` 缺口）、头像上传。
6. iam 归档门禁 SPI（`HandoverGate`）与 oa `TodoApi.hasPending`（P1 缺口，建议 oa M7/iam M5 补齐）。
7. 用户级通知渠道订阅偏好（P1 仅全局渠道开关与偏好键值）。
8. 工作台布局自定义/多首页、消息保留物理清理任务、通知任务清理任务、消费记录清理任务。
9. 交接待办事件消费失败重试表（P1 依赖事件总线重投；无重投则 ERROR 日志）。
10. 跨进程事件投递（P1 进程内事件总线 + `event_consume_record`；P2 接 MQ）。
11. V2 迁移脚本未实际创建（当前仅 `V1__init_portal.sql` 6 表）；设计册 6.2/M8 中「V1/V2 校验」以 V1 实测为准。
12. 6.5 中上游单点超时 < 3s 与 1000 任务/批 < 5s 未做容器性能计时（分别由 `PortalWorkbenchIT` 降级场景与 `NotifyRelayJobTest`/`PortalNotifyIT` 功能覆盖）。
