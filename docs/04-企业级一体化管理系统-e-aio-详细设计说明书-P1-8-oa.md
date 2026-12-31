---
title: 企业级一体化管理系统详细设计说明书 · 第 P1 册（分册八）· oa（协同办公）
type: 详细设计说明书（DD）· 分册
phase: 详细设计（P1）
version: V1.0
status: 待评审
date: 2026-12-21
tags:
  - e-aio
  - DD
  - P1
  - oa
  - 协同办公
  - 待办
  - 日程会议
  - 文档知识库
aliases:
  - e-aio DD P1 oa
  - e-aio DD P1 协同办公
  - 详细设计说明书 P1 oa
  - 协同办公详细设计
related:
  - "[[04-企业级一体化管理系统-e-aio-详细设计说明书]]"
  - "[[04-企业级一体化管理系统-e-aio-详细设计说明书-P0-工程地基]]"
  - "[[04-企业级一体化管理系统-e-aio-详细设计说明书-P1-1-批次总册]]"
  - "[[04-企业级一体化管理系统-e-aio-详细设计说明书-P1-3-platform]]"
  - "[[04-企业级一体化管理系统-e-aio-详细设计说明书-P1-4-iam]]"
  - "[[04-企业级一体化管理系统-e-aio-详细设计说明书-P1-5-audit]]"
  - "[[04-企业级一体化管理系统-e-aio-详细设计说明书-P1-6-workflow-approval]]"
  - "[[04-企业级一体化管理系统-e-aio-详细设计说明书-P1-7-mdm]]"
  - "[[03-企业级一体化管理系统-e-aio-概要设计说明书]]"
  - "[[02-企业级一体化管理系统-e-aio-软件需求规格说明书]]"
---

# 企业级一体化管理系统（e-aio）详细设计说明书 · 第 P1 册（分册八）· oa（协同办公）

> **项目名称**：企业级一体化管理系统（e-aio）
> **项目定位**：通用能力大一统 + 业务逻辑按企业定制的企业级开源系统
> **编制依据**：GB/T 8567-2006《计算机软件文档编制规范》、GB/T 9385-2008《计算机软件需求规格说明规范》
> **上游文档**：[[01-企业级一体化管理系统-e-aio-可行性研究报告|01-可行性研究报告]]、[[02-企业级一体化管理系统-e-aio-软件需求规格说明书|02-软件需求规格说明书（SRS）]]、[[03-企业级一体化管理系统-e-aio-概要设计说明书|03-概要设计说明书（HLD）]]、[[04-企业级一体化管理系统-e-aio-详细设计说明书-P0-工程地基|04-DD 第 P0 册 · 工程地基]]、[[04-企业级一体化管理系统-e-aio-详细设计说明书-P1-1-批次总册|04-DD P1 册 · 批次总册]]、[[04-企业级一体化管理系统-e-aio-详细设计说明书-P1-3-platform|04-DD P1 册 · platform]]、[[04-企业级一体化管理系统-e-aio-详细设计说明书-P1-4-iam|04-DD P1 册 · iam]]、[[04-企业级一体化管理系统-e-aio-详细设计说明书-P1-5-audit|04-DD P1 册 · audit]]、[[04-企业级一体化管理系统-e-aio-详细设计说明书-P1-6-workflow-approval|04-DD P1 册 · workflow + approval]]、[[04-企业级一体化管理系统-e-aio-详细设计说明书-P1-7-mdm|04-DD P1 册 · mdm]]
> **版本**：V1.0（M7–M9 全量设计；M9 收口项见 6.7 与 7.6）
> **日期**：2026-12-21

## 核心结论（执行摘要）

| 决策 | 结论 | 理由 |
|---|---|---|
| 模块与依赖 | `e-aio-oa`（根包 `com.eaio.oa`，Schema `eaio_oa`，错误码 26000–26999，M7–M9）；依赖 `iam`、`platform`、`audit`、`approval`（只读待办聚合）；不依赖任何业务模块，`portal` 依赖 `oa.api` | HLD 2.4.1 分层：oa 属业务模块，只依赖通用能力层；portal 属平台支撑层，单向依赖 oa；待办聚合需读 `ApprovalApi` |
| 待办中心 | 自有待办落 `todo` 表（`source_type` ∈ `SCHEDULE/MEETING/DOC/KNOWLEDGE/PORTAL_HANDOVER/EXTERNAL`）；审批待办**不落表**，实时经 `ApprovalApi.getPending` 合并前 20 条并计入总数 | 避免审批状态双写漂移；P1 单用户待办量可控；超限/延迟合并登记 7.6 |
| 公告与通讯录 | FR-OA-04 公告复用 platform `NoticeApi` + `/platform/notice` 页面；FR-OA-07 通讯录复用 iam `/iam/contact`；oa **不建表、不重复定义 `NoticeApi`** | P1-3 公告已含发布/范围/置顶/已读；P1-4 通讯录已含数据权限；避免同名 API 冲突与功能漂移 |
| 会议与日程 | 会议室预定用 Redis 锁（`eaio:{env}:oa:room:{roomId}`）+ 事务内重查冲突；预定成功同事务写 `meeting_booking`、`schedule`、`schedule_participant`；纪要 DRAFT→PUBLISHED | 无 btree_gist 扩展依赖；单实例与多实例一致；会议与日历天然联动 |
| 文档与知识库 | 文件字节走 platform `FileApi`（`bizType=oa:doc`），`doc`/`doc_version`/`doc_permission` 管版本与权限；每次上传/新版本经 outbox 发布 `DocUploadedEvent` 供 ai 消费；P1 知识库检索用 PG `ILIKE`（标题/正文），OpenSearch 与 RAG 联动延后 | 不重复造存储；事件解耦 ai；P1 不引入新依赖 |
| 站内消息 | FR-OA-08 = 私信/群聊（IM），与 portal 消息中心（系统通知收件箱）区分；P1 仅文本、REST + 轮询，不做 WebSocket 与文件消息 | 区分两套语义；实时推送登记 7.6 |
| 数据 | 17 张表：`todo`、`schedule`、`schedule_participant`、`meeting_room`、`meeting_booking`、`meeting_minutes`、`doc`、`doc_version`、`doc_permission`、`kb`、`kb_category`、`kb_article`、`chat_conversation`、`chat_member`、`chat_message`、`event_outbox`、`event_consume_record` | 单数无模块前缀（Schema 隔离）；同 Schema 内可建外键 |
| 错误码/权限点 | 错误码 26000–26999（分组留空号）；权限点 38 个（`oa:todo:*` 等），通讯录/公告权限归各自模块 | 与 P1-1 3.2/3.7 一致 |

**验收锚点（详见第 6 章）**：

- A1 待办聚合正确：自有待办 + 审批待办合并、计数一致、完成/取消幂等、仅本人可见。
- A2 会议预定无超卖：并发同会议室同时段仅 1 成功；取消释放；跨日/非法时段被拒。
- A3 文档版本与权限：版本号递增、恢复生成新版本、越权下载/改权限被拒、`DocUploadedEvent` 经 outbox 投递。
- A4 知识库：分类树/文章状态机/检索转义与权限过滤正确。
- A5 站内消息：单聊会话唯一、非成员不可读、未读数与已读正确。
- A6 定时任务：日程提醒生成待办、outbox 中继重试与死信。

---

## 1. 引言

### 1.1 目的与范围

本册是 `oa`（协同办公）模块的详细设计，覆盖 HLD 13.2 顺序 8 的 M7–M9 里程碑，对应 SRS 3.6 FR-OA-01 ~ FR-OA-08 的 P1 部分：

| FR | 能力 | P1 归属 | 说明 |
|---|---|---|---|
| FR-OA-01 | 待办中心聚合各模块待办 | oa 实现 | 审批待办经 `ApprovalApi` 实时聚合；自有待办落表 |
| FR-OA-02 | 日程（个人/团队日历、会议邀请） | oa 实现 | 含参与者响应、日程提醒（生成待办） |
| FR-OA-03 | 会议（会议室预定、纪要） | oa 实现 | 预定联动日程；纪要草稿/发布 |
| FR-OA-04 | 公告（发布、范围、置顶） | **复用 platform** | `NoticeApi` + `/platform/notice`；本册只写集成方式 |
| FR-OA-05 | 文档（在线预览、版本、权限） | oa 实现 | 在线预览 P1 为文件下载/浏览器打开，转换预览延后 |
| FR-OA-06 | 知识库（分类、检索、AI 问答联动） | oa 实现 | P1 PG 检索；OpenSearch/RAG 联动延后 |
| FR-OA-07 | 通讯录（来自组织架构） | **复用 iam** | `/iam/contact`，数据权限 `iam:contact`；本册只写菜单挂载 |
| FR-OA-08 | 站内消息（私信、群聊） | oa 实现 | P1 文本消息 + REST 轮询 |

**本册不包含**：公告/通讯录的自身实现（见 P1-3、P1-4）、审批引擎（见 P1-6）、门户工作台与系统通知收件箱（见 P1-9）。

### 1.2 上游约束与追溯

| 来源 | 约束 |
|---|---|
| HLD 5.9 | oa 职责：待办中心聚合各模块待办（经 approval/workflow 查询）；文档/知识库文件走 platform 文件存储，索引走 OpenSearch；知识库与 AI-RAG 联动；通讯录来自 iam；对外 `TodoApi`、`DocApi`、`KbApi`、`NoticeApi`、`MessageApi`；发布 `DocUploadedEvent` |
| HLD 2.4.1 | 业务模块（oa）只依赖通用能力层（platform/iam/audit 等）；禁止业务模块互相依赖；portal 依赖 oa 单向 |
| HLD 3.3 | `DocUploadedEvent` 发布方 oa，监听方 ai，副作用「知识库索引、RAG 更新」 |
| HLD 13.2 | 顺序 8 oa：依赖 iam、audit、platform（ai 可选渐进）；M7–M9 |
| P1-1 3.5/3.8 | 表/列/索引命名；单数无模块前缀；同 Schema 可建外键；安全底线（跨 Schema 禁写、越权两道防线、不得静默降级） |
| P1-1 4.1 | ArchUnit A1–A8（模块登记、错误码落段、依赖方向、分层、表前缀、事件、安全、幂等） |
| P1-3 | `NoticeApi`、`FileApi`、`SchedulerApi`、`ParamApi`、`CacheApi`、`OrgContextPort` 签名与语义；文件 `bizType` 绑定 |
| P1-4 | `UserApi`、`OrgApi`、`PermissionApi`、`DirectoryApi`、`TenantCtxProvider`；通讯录 `/iam/contact` |
| P1-5 | 审计记录经 `AuditApi`；业务审计切面约定 |
| P1-6 | `ApprovalApi.getPending` 强制当前用户；`event_outbox`/`event_consume_record` 同款结构 |
| P1-7 | 分册章节模板、DDL/附录格式、遗留项登记口径 |

### 1.3 术语

| 术语 | 含义 |
|---|---|
| 自有待办 | oa 落 `todo` 表的待办，来源为日程提醒、会议邀请、文档待处理、知识库待审、门户交接待办、外部系统写入 |
| 审批待办 | `ApprovalApi.getPending` 实时返回的待审批任务，不落 oa 表 |
| 会议室预定 | `meeting_booking`，占用会议室时段；成功后生成 `schedule` 并邀请参与者 |
| 文档版本 | `doc_version` 不可变记录，`doc.current_version_id` 指向当前版本 |
| 知识库 | `kb` 容器 + `kb_category` 分类树 + `kb_article` 文章 |
| 单聊/群聊 | `chat_conversation` 的 `SINGLE`/`GROUP` 类型；单聊会话按用户对唯一 |
| 交接待办 | portal 消费 `OrgLifecycleChangedEvent` 后经 `TodoApi.createExternal` 写入的待办（`source_type=PORTAL_HANDOVER`） |

### 1.4 读者

oa 后端与前端开发者、portal/ai 集成方、测试与评审人员。

### 1.5 追溯矩阵（FR → 设计点）

| FR | 设计点 | 接口/页面 | 验收 |
|---|---|---|---|
| FR-OA-01 | 3.1 待办中心 | `TodoApi`、`/api/oa/todo/*`、`/oa/todo` | A1 |
| FR-OA-02 | 3.2 日程 | `/api/oa/schedule/*`、`/oa/schedule` | A1、A6 |
| FR-OA-03 | 3.3 会议 | `/api/oa/meeting/*`、`/oa/meeting` | A2 |
| FR-OA-04 | 3.4 公告（复用 platform） | `/platform/notice` | — |
| FR-OA-05 | 3.5 文档 | `DocApi`、`/api/oa/doc/*`、`/oa/doc` | A3 |
| FR-OA-06 | 3.6 知识库 | `KbApi`、`/api/oa/kbArticle/*`、`/oa/kb` | A4 |
| FR-OA-07 | 3.7 通讯录（复用 iam） | `/iam/contact` | — |
| FR-OA-08 | 3.8 站内消息 | `MessageApi`、`/api/oa/message/*`、`/oa/message` | A5 |

---

## 2. 总体设计

### 2.1 模块定位与职责边界

`oa` 是业务模块，提供协同办公能力：待办中心、日程、会议、文档、知识库、站内消息。边界如下：

| 能力 | 归属 | oa 的职责 |
|---|---|---|
| 公告 | platform | 不实现；前端导航挂 `/platform/notice`；工作台未读数读 `NoticeApi.getUnread` |
| 通讯录 | iam | 不实现；前端导航挂 `/iam/contact`；文档权限选择人/组织走 iam `UserApi`/`OrgApi` |
| 审批待办 | approval | 只读聚合 `ApprovalApi.getPending`；不写审批表 |
| 系统通知收件箱 | portal | 不实现；oa 不调用 portal；日程提醒通过 `todo` 暴露，由工作台展示 |
| 文件存储 | platform | 上传/下载/绑定走 `FileApi`；oa 只存 `file_id` 元数据 |
| 知识库索引与 RAG | ai（P2） | P1 只发布 `DocUploadedEvent`；OpenSearch 索引延后 |

**不依赖 portal**：oa 与 portal 之间只有 portal → oa 单向依赖（`TodoApi` 写交接待办）。

### 2.2 能力清单与 FR 对照

| 能力 | 功能点 | P1 |
|---|---|---|
| 待办中心 | 我的待办列表、待办计数、外部待办写入、完成/取消 | ✅ |
| 待办中心 | 审批待办合并前 20 条、总数计入 | ✅ |
| 日程 | 日程 CRUD、个人/团队日历视图、参与者响应、提醒生成待办 | ✅ |
| 会议 | 会议室 CRUD、预定/取消、冲突检测、纪要草稿/发布 | ✅ |
| 文档 | 创建、上传版本、版本列表、恢复版本、权限授予/撤销、下载 | ✅ |
| 文档 | 在线预览转换（Office→PDF） | ❌ 7.6 |
| 知识库 | 知识库/分类树/文章 CRUD、发布/归档、关键字检索 | ✅ |
| 知识库 | OpenSearch 索引、AI 问答联动 | ❌ 7.6 |
| 站内消息 | 单聊/群聊、发消息、会话列表、消息分页、已读 | ✅ |
| 站内消息 | WebSocket 实时推送、文件消息、撤回 | ❌ 7.6 |

### 2.3 分包结构

```
com.eaio.oa
├── api            @NamedInterface("api")
│   ├── TodoApi.java  DocApi.java  KbApi.java  MessageApi.java
│   ├── dto/       TodoDTO、DocDTO、KbArticleDTO、ConversationDTO、ChatMessageDTO、命令与查询
│   └── events/    DocUploadedEvent
├── todo           TodoService、TodoAggregator（合并 ApprovalApi）、TodoController、TodoMapper
├── schedule       ScheduleService、ScheduleReminderJob、ScheduleController、ScheduleMapper
├── meeting        MeetingRoomService、MeetingBookingService、MeetingMinutesService、MeetingController
├── doc            DocService、DocPermissionService、DocController、DocMapper
├── kb             KbService、KbCategoryService、KbArticleService、KbSearchService、KbController
├── message        ConversationService、ChatMessageService、MessageController、ChatMapper
├── event          OutboxPublisher、OutboxRelayJob、EventConsumeRecordMapper
├── support        OaErrorCode、OaProperties、OaMenuSeeder、OaAuditSupport
└── infrastructure persistence/mapper、config（@ApplicationModule allowedDependencies）
```

**依赖规则**：`api` 不依赖 `application/domain/infrastructure`（P1-1 A6）；`controller → service → mapper` 单向；`event` 被各能力调用；模块间不交叉调用 service（todo 聚合审批走 `approval.api`）。

### 2.4 依赖与契约

| 方向 | 契约 | 用途 |
|---|---|---|
| oa → approval | `ApprovalApi.getPending(ApprovalTaskQuery)` | 待办聚合（强制当前用户；分页取前 20 条与 total） |
| oa → platform | `FileApi.upload/download/getUrl/del/bind` | 文档文件与下载链接 |
| oa → platform | `SchedulerApi.register/trigger` | 日程提醒、outbox 中继（若 platform 提供注册接口，P1 按 P1-3 签名） |
| oa → platform | `ParamApi.get/getInt`、`CacheApi`、`DictApi` | 参数、缓存/锁、字典 |
| oa → iam | `UserApi.batchGet/get`、`OrgApi.get/subtreeIds`、`PermissionApi.check`、`TenantCtxProvider` | 参与者姓名、组织范围、权限、当前用户/组织 |
| oa → audit | `AuditApi`（P1-5 契约） | 文档权限变更、删除、会议取消等审计 |
| oa → common | `PageResult`、`R<T>`、`BizException`、`JsonUtils`、`RedisKit` | 统一响应/异常/JSON/锁 |
| portal → oa | `TodoApi.createExternal/cancel`、`DocApi.getDoc/canRead`、`KbApi.searchArticles`、`MessageApi` | 交接待办、工作台聚合 |
| ai → oa（事件） | `DocUploadedEvent` | 知识库索引、RAG 更新 |

**对外 API 签名（P1 冻结，`com.eaio.oa.api`）**：

```java
public interface TodoApi {
    PageResult<TodoDTO> getMyTodos(TodoQuery query);              // 强制当前用户（TenantCtxProvider）
    List<TodoCountDTO> getCounts();                                // 自有待办 + 审批待办计数
    long createExternal(ExternalTodoCmd cmd);                      // portal 写交接待办/外部系统写入
    void complete(String sourceType, String sourceId);             // 幂等完成（按 source_type+source_id+user）
    void cancel(String sourceType, String sourceId);               // 幂等取消
}

public interface DocApi {
    Optional<DocDTO> getDoc(long docId);
    PageResult<DocDTO> getDocs(DocQuery query);                    // 仅返回当前用户可见
    boolean canRead(long docId, long userId);
    List<Long> getFileIds(long docId);                             // 全部版本 file_id（下载/校验）
}

public interface KbApi {
    PageResult<KbArticleDTO> searchArticles(KbSearchQuery query);  // 仅 PUBLISHED 且可见
}

public interface MessageApi {
    long sendMessage(long conversationId, long senderId, String content);
    long getOrCreateSingleConversation(long userA, long userB);
    long createGroup(long ownerId, String name, List<Long> memberIds);
    List<ConversationDTO> listConversations(long userId);
    List<ChatMessageDTO> listMessages(long conversationId, long userId, Long beforeId, int limit);
}
```

> `NoticeApi` 不在 oa 定义（已由 P1-3 platform 提供，语义即公告发布/未读/已读/分页）；oa 前端直接调用 platform 的 `/api/platform/notice/*`。

### 2.5 主链路总览

**待办聚合**：

```
前端 /oa/todo → TodoController.getMy
  → TodoAggregator.getMy(query)
      ├─ 自有待办：todo 表（user_id=当前用户, status, 分页/过滤）
      └─ 审批待办：ApprovalApi.getPending(query 强制当前用户, pageSize=20)
           → 映射为 TodoDTO（source_type=APPROVAL，仅展示不落表；source_id=taskId, link=/approval/todo?id=...）
  → 合并排序（due_at 升序，null 后置，再按 created_at 降序）→ PageResult
计数：todo 表 PENDING 计数 + ApprovalApi.getPending.total
```

**文档上传与事件**：

```
POST /api/oa/doc/UploadVersion
  → 校验文档可见/可写 → FileApi.upload(file) → fileId
  → 事务：插入 doc_version(version_no=next) → 更新 doc.current_version_id/version(乐观锁)
      → 写 event_outbox(DocUploadedEvent) → 提交
  → OutboxRelayJob（每 10s）→ 投递事件总线（ai 消费）
```

**会议预定**：

```
POST /api/oa/meeting/Book
  → RedisKit 锁 eaio:{env}:oa:room:{roomId}（TTL 10s）
  → 事务：查 meeting_booking 同时段 BOOKED 冲突 → 无冲突则插入 booking
      → 插入 schedule（source_type=MEETING, source_id=bookingId）
      → 插入 schedule_participant（organizer + attendee_ids）→ 提交
  → 释放锁；冲突返回 26024
```

**站内消息发送**：

```
POST /api/oa/message/Send
  → 校验会话成员（chat_member）→ 长度校验（≤2000）→ 插入 chat_message
  → 更新 chat_conversation.last_message_at → 更新发送者 chat_member.last_read_at
```

### 2.6 非目标（P1 不做，登记 7.6）

- 公告独立实现（复用 platform）；通讯录独立实现（复用 iam）。
- 文档在线预览转换（Office→PDF/图片）、水印、协同编辑。
- 知识库 OpenSearch 索引与 AI 问答/RAG 联动（P1 仅发布 `DocUploadedEvent`）。
- 站内消息 WebSocket 实时推送、文件消息、消息撤回、群公告、@提醒。
- 日程重复规则（RRULE）、跨时区会议提醒、日历订阅（iCal）。
- 会议纪要走审批流、会议室审批。
- 待办跨页聚合全部审批任务（P1 仅前 20 条合并，见 3.1）。

### 2.7 状态机总览

**todo**：`PENDING → DONE`（complete）；`PENDING → CANCELLED`（cancel）；终态不可再迁移（重复调用幂等返回）。

**schedule**：`ACTIVE → CANCELLED`（删除/会议取消）；`ACTIVE` 可改。

**meeting_booking**：`BOOKED → CANCELLED`（取消，释放时段）；`BOOKED → FINISHED`（结束时间已过，定时或查询时惰性判定，P1 惰性判定即可）。

**meeting_minutes**：`DRAFT → PUBLISHED`；发布后不可改（需修改则提示重新创建）。

**doc**：`ACTIVE → ARCHIVED`（归档）；`ACTIVE → DELETED`（软删）；`ARCHIVED → ACTIVE`（恢复）。

**kb_article**：`DRAFT → PUBLISHED → ARCHIVED`；`DRAFT → ARCHIVED`；`ARCHIVED → PUBLISHED`（重新发布，需权限）。

**chat_conversation**：无状态机；`SINGLE` 唯一键 `single_key`；`GROUP` 可改名（P1 只读名称，改名延后）。

---

## 3. 详细设计

### 3.1 待办中心（FR-OA-01）

**聚合模型**：

- 自有待办：`todo` 表，`user_id` 为接收人；`source_type` + `source_id` 唯一（未删除）。
- 审批待办：实时调用 `ApprovalApi.getPending`，参数 `pageSize=20`（`OaProperties.todo.approvalPreviewLimit` 默认 20），`ApprovalTaskQuery` 由当前上下文用户填充（P1-6 强制当前用户）；映射：
  - `sourceType=APPROVAL`，`sourceId=String.valueOf(taskId)`，`title=bizTitle`，`bizType`/`bizId`，`link=/approval/todo?id=<taskId>`，`dueAt` 取任务到期（无则 null），`priority` 由审批任务映射（普通 NORMAL）。
- 合并排序：自有待办与审批待办统一按 `dueAt` 升序（null 后置）、`createdAt` 降序；`TodoQuery` 支持 `status`（PENDING/DONE/CANCELLED，默认 PENDING）、`sourceType`、`keyword`（自有待办按 title LIKE 转义）、`pageNo/pageSize`（≤100）。
- 分页语义：合并结果按内存排序后分页；审批待办只取前 20 条，`total = 自有待办 total + 审批 total`；当用户请求页超出审批预览条数时，审批部分标记 `approvalTruncated=true`（DTO 字段）并提示「更多审批待办请前往审批中心」；**不谎报总数**。P1 单用户待办量小，此近似在册内声明（见 7.6 升级路径：改为 `ApprovalApi` 分页/按状态查询）。
- 计数：`TodoCountDTO(sourceType, count)`：自有待办按 `source_type` group count（PENDING）；审批待办 total 单独一项 `APPROVAL`。

**自有待办写入**：

- `TodoService.create(userId, sourceType, sourceId, title, content, link, bizType, bizId, priority, dueAt)`：唯一键冲突（`uk_todo_source_user`）时幂等返回已有 id，不抛错（交接待办重投）。
- `TodoApi.createExternal(ExternalTodoCmd)`：`sourceType` 仅允许 `PORTAL_HANDOVER` 或 `EXTERNAL`（防调用方伪造审批待办）；`userId` 必填；`sourceId` 必填；`title` 必填 ≤256。
- 日程提醒、会议邀请、文档待处理等内部来源由对应 service 调 `TodoService.create`；`sourceType` 固定枚举。

**完成/取消**：

- `complete(sourceType, sourceId)`：按 `user_id=当前用户`、`source_type`、`source_id` 定位；状态 PENDING → DONE 写 `completed_at`；不存在返回 26001；已 DONE 幂等；CANCELLED 返回 26003。
- `cancel` 同理 PENDING → CANCELLED；终态幂等。
- 外部待办完成后不回调来源系统（P1）；来源系统需同步可调 `TodoApi.complete`。

**权限与安全**：

- 所有查询/完成/取消强制 `user_id = 当前用户`（`TenantCtxProvider`）；`createExternal` 仅允许系统上下文或具备 `oa:todo:create` 的调用方，并校验 `TenantCtxProvider` 当前用户/系统身份（portal 以系统上下文调用，写入指定 userId）。
- 越权访问他人待办返回 26005（不暴露存在性）。

**性能**：单用户 PENDING 待办 P1 预期 < 500 条；查询走 `idx_todo_user_status`；合并排序在内存完成，O(n log n)。

### 3.2 日程（FR-OA-02）

**模型**：`schedule`（owner_id 为创建人）、`schedule_participant`（参与者与响应）。团队日历：按 `visibility=TEAM` + 同组织（`org_id` 取自创建人主组织，由 `UserApi`/`TenantCtxProvider` 获取并冗余存 `org_id`）查询；个人日历按 `owner_id=当前用户 OR 参与者含当前用户`。

**创建/修改**：

- 校验 `end_time > start_time`（26012），时长上限 31 天；`all_day=true` 时按日期边界处理（前端传当日 00:00 至次日 00:00）。
- `visibility` ∈ PRIVATE（仅 owner+参与者可见）/TEAM（同组织可见）/ORG（全组织可见）。
- 修改时间/地点/参与者时，若来源为会议（`source_type=MEETING`），仅允许改备注/地点，不允许改时间（时间改会议需走会议改期，P1 不支持改期：需取消重订，登记 7.6）。
- 冲突：创建时不阻止个人冲突，但返回 `conflicts`（同 owner 或参与者的重叠 ACTIVE 日程）供前端提示；**不**自动拒绝。

**参与者响应**：`POST /api/oa/schedule/Respond`：仅参与者本人；`PENDING → ACCEPTED/DECLINED/TENTATIVE`；响应后可再改（幂等 upsert）。

**日历查询**：`POST /api/oa/schedule/GetCalendar`（start、end、scope=MY/TEAM/ORG、userId 可选）：返回区间内与当前用户相关（owner、参与者、可见范围）的日程，按开始时间排序；区间跨度 ≤ 366 天。

**提醒（P1）**：`ScheduleReminderJob` 由 `SchedulerApi` 每 5 分钟触发（或 platform 未提供注册时用 Spring `@Scheduled` + ShedLock 模式；P1 以 P1-3 `SchedulerApi` 为准，若 `SchedulerApi` 只有手动 register，则在启动时注册）。逻辑：扫描 `status=ACTIVE` 且 `start_time - reminder_minutes <= now < start_time` 且尚未生成提醒待办的日程；为 owner 与 ACCEPTED/PENDING 参与者各创建一条 `todo`（`source_type=SCHEDULE`，`source_id = scheduleId + ":" + userId`，`due_at=start_time`）；幂等由 `todo` 唯一键保证；`reminder_minutes` 为空则不提醒（默认 15，`OaProperties.schedule.defaultReminderMinutes`）。

**权限**：`oa:schedule:list/create/edit/delete/respond`；非 owner 不可改/删；参与者仅可响应。

### 3.3 会议（FR-OA-03）

**会议室**：`meeting_room`（code 唯一、名称、所属组织 org_id、容量、位置、设备、状态 ENABLED/DISABLED）。CRUD 权限 `oa:meetingRoom:*`；删除前校验无未来 BOOKED 预定（有则 26024 拒绝，需先取消）。`org_id` 为会议室归属组织；查询可见 `org_id = 当前组织 OR org_id IS NULL`（公共会议室），越权由数据权限 `oa:meetingRoom:list` 的 resource_code 控制（P1 以组织过滤实现，登记 7.6 如需细粒度数据权限再接 `DataScopeApi`）。

**预定**：

- 输入：roomId、title、startTime、endTime、attendeeIds（可选）、remark。
- 校验：会议室存在且 ENABLED（26021/26023）；`end_time > start_time`（26026）；时长 ≤ 24h；同一时间不超过 1 个会议室/人（同一 organizer 重叠预定拒绝 26024）；attendeeIds 去重、必须存在（`UserApi.batchGet`，不存在/超 200 返回 26027 `BOOKING_ATTENDEE_INVALID`）；参与者上限 200。
- 并发：`RedisKit` 锁 `eaio:{env}:oa:room:{roomId}`（TTL 10s，等待 ≤2s），事务内 `SELECT ... WHERE room_id=? AND status='BOOKED' AND start_time < ? AND end_time > ?` 无结果才插入；冲突返回 26024（`ROOM_BOOKING_CONFLICT`，含冲突时段提示）。锁失败返回 26024（提示稍后重试）。
- 联动：同事务插入 `schedule`（`source_type=MEETING`, `source_id=bookingId`, `owner_id=organizerId`, `visibility=TEAM`）与 `schedule_participant`（organizer + attendees）；为每位参与者创建 `todo`（`source_type=MEETING`, `source_id=bookingId+":"+userId`, `title=会议邀请：<title>`, `due_at=start_time`, `link=/oa/meeting?id=<bookingId>`）。取消预定时同事务：booking→CANCELLED，schedule→CANCELLED，取消对应待办（`TodoService.cancel`）。
- 改期 P1 不支持（取消重订），登记 7.6。

**纪要**：`meeting_minutes` 一对一 booking（`uk_meeting_minutes_booking`）；创建/保存仅 organizer 或具备 `oa:meeting:minutes`；`DRAFT → PUBLISHED` 后参与者可见（查询校验 booking 参与者或 organizer）；`action_items` JSONB 数组（`[{content, assigneeId, dueDate}]`，P1 仅存展示，不自动生成待办；延后 7.6）。

**查询**：`/api/oa/meeting/GetPage`（我的预定/我参与的/我组织的）、`/Get`、`/GetTimeline`（某会议室某日时间线，含已预定与空闲块）。

### 3.4 公告（FR-OA-04，复用 platform）

- 公告的发布/范围（ALL/ORG/USER）/置顶/有效期/未读/已读由 P1-3 platform `NoticeApi` 与 `/platform/notice` 页面提供，oa 不建表、不定义 `NoticeApi`。
- OA 导航（前端）在「协同办公」下挂「公告」菜单，路由指向 `/platform/notice`（权限 `platform:notice:list`）；工作台未读数由 portal 调 `NoticeApi.getUnread()`（见 P1-9）。
- oa 的待办不聚合公告（公告有独立未读中心）；若需「公告待读」待办登记 7.6。

### 3.5 文档（FR-OA-05）

**模型**：`doc`（名称、folder_id、owner_id、org_id、file_id 冗余当前文件、current_version_id、visibility PRIVATE/ORG/SHARED、status ACTIVE/ARCHIVED/DELETED、summary、tags JSONB）；`doc_version`（doc_id、version_no、file_id、size、checksum、comment、uploaded_by、created_at，不可变）；`doc_permission`（doc_id、subject_type USER/ORG/ROLE、subject_id、permission READ/WRITE/MANAGE、granted_by）。

**权限判定（`DocPermissionService`）**：

1. owner：全部权限（读/写/管理/删除）。
2. `doc_permission` 命中当前用户（USER）、用户所属组织（ORG，取 `UserApi`/`OrgApi` 主组织精确匹配；组织子树延后）或用户角色（ROLE，P1 以 USER/ORG 为主，ROLE 类型保留字段、判定延后 7.6）→ 对应 READ/WRITE/MANAGE（取最大）。
3. `visibility=ORG`：同组织用户可读（READ）。
4. `visibility=SHARED`：通过 `doc_permission` 或公开链接（P1 无公开链接）访问；未授权不可见。
5. 越权返回 26046（不暴露存在性；查询列表过滤不可见文档）。

**创建/上传**：

- `POST /api/oa/doc/Create`：name、folder_id（P1 不提供文件夹，folder_id 固定 0，登记 7.6 文件夹树）；上传文件由 oa 后端调用 `FileApi.upload`（前端只与 oa 交互），先上传拿 fileId 再创建/更新版本。
- `FileApi.bind("oa:doc", docId, List.of(fileId))` 绑定；失败 26047 回滚。
- `doc_version` 版本号 = `max(version_no)+1`；并发上传用 `doc.version` 乐观锁 + 唯一 `(doc_id, version_no)` 兜底；失败重试 1 次后返回 26043 `DOC_VERSION_CONFLICT`。
- 每次上传/新版本后，写 outbox `DocUploadedEvent(eventId, docId, fileId, name, orgId, uploadedBy, versionNo, occurredAt)`。

**恢复版本**：`POST /api/oa/doc/RestoreVersion`：校验目标版本存在；创建**新版本**（`version_no+1`，file_id 指向目标版本的 file_id，comment="恢复自 vN"），不删历史；发布 `DocUploadedEvent`。

**删除/归档**：仅 owner/MANAGE；软删 `deleted=true` + status=DELETED；`FileApi` 文件保留（其他版本仍引用）；归档 ACTIVE↔ARCHIVED。

**下载**：`POST /api/oa/doc/Download`：校验 READ → `FileApi.getUrl(fileId)` 返回临时 URL（或流式代理，P1 返回 URL 由前端下载）；记录审计（按 P1-5 约定）。

**版本列表**：`GetVersions` 返回 version_no、size、uploaded_by 姓名（`UserApi.batchGet`）、created_at、comment；`GetPermissions` 返回授权列表。

**上限**：版本保留最近 50 个（`OaProperties.doc.maxVersions`），超出时清理最旧版本记录但**不删文件**（P1 只清记录，文件由 platform 生命周期管理；登记 7.6）。

### 3.6 知识库（FR-OA-06）

**模型**：`kb`（名称、描述、org_id、owner_id、visibility PRIVATE/ORG/PUBLIC、status ACTIVE/DISABLED）；`kb_category`（kb_id、parent_id、name、sort_order、path 物化路径）；`kb_article`（kb_id、category_id、title、content、content_format MARKDOWN/TEXT、status DRAFT/PUBLISHED/ARCHIVED、author_id、published_at、view_count、tags JSONB、search_indexed 预留）。

**分类树**：`path` 存 `/{parentPath}/{id}` 形式，子树查询 `path LIKE '{prefix}%'`；重名校验 `(kb_id, parent_id, name)` 未删除唯一（重复返回 26059 `KB_CATEGORY_NAME_DUPLICATE`）。

**文章状态机**：DRAFT→PUBLISHED（作者或 `oa:kbArticle:publish`）；PUBLISHED→ARCHIVED（`oa:kbArticle:archive`）；DRAFT→ARCHIVED（删除前归档/直接软删）；ARCHIVED→PUBLISHED（重新发布）；非法迁移 26056。发布时校验 kb 为 ACTIVE、category 存在。

**检索（P1）**：`POST /api/oa/kbArticle/Search`（kbId、categoryId 可选含子树、keyword、pageNo/pageSize≤50）：仅 `status=PUBLISHED` 且文章所属 kb 对当前用户可见（kb.visibility=ORG 同组织/PUBLIC 全员/PRIVATE 仅 owner；不建 kb 级授权表，登记 7.6）；keyword 用 `ILIKE` 转义 `%_\`（26058 空关键字且无分类时拒绝）；排序 `published_at DESC`；返回高亮摘要（前端处理或后端截取）；最大结果 50（`OaProperties.kb.searchMaxResults`）。`view_count` 在 `Get` 时自增（异步或同事务，P1 同事务 update）。

**AI 联动**：P1 不做；`DocUploadedEvent` 由 ai 消费用于索引/RAG（P2）。知识库文章与 AI 问答的检索接口延后 7.6。

**权限**：`oa:kb:*`、`oa:kbArticle:*`；kb owner 可管理分类与文章；其他用户按 kb.visibility 只读。

### 3.7 通讯录（FR-OA-07，复用 iam）

- 通讯录页面、数据权限、导出由 P1-4 iam 提供：`/iam/contact`、权限 `iam:contact:list/export`、接口 `/api/iam/contact/GetPage`、`Export`。
- OA 导航在「协同办公」下挂「通讯录」菜单，路由指向 `/iam/contact`（权限 `iam:contact:list`）；oa 不建表、不定义 API。

### 3.8 站内消息（FR-OA-08）

**与 portal 消息中心区分**：portal 的 `message`/`message_recipient` 是系统通知收件箱（审批、待办、公告等，发送方为系统/模块）；oa 的 `chat_*` 是用户间 IM（私信/群聊）。

**模型**：

- `chat_conversation`：`type` SINGLE/GROUP；`single_key` 仅 SINGLE 使用（`min(userA,userB) + ":" + max`，唯一索引 `uk_chat_conversation_single_key` WHERE type='SINGLE' AND deleted=FALSE）；`name` 群名；`owner_id` 群主；`org_id`；`last_message_at`。
- `chat_member`：`conversation_id`、`user_id`、`role` OWNER/MEMBER、`last_read_at`；唯一 `(conversation_id, user_id)`。
- `chat_message`：`conversation_id`、`sender_id`、`content`、`content_type`（P1 固定 TEXT）、`client_msg_id`（可选，幂等：`uk_chat_message_client (sender_id, client_msg_id)` WHERE client_msg_id IS NOT NULL）、`created_at`、`deleted`。

**会话**：

- 单聊：`getOrCreateSingleConversation(userA, userB)`：禁止自己与自己（26064）；在锁 `eaio:{env}:oa:chat:single:{key}` 内查或建会话 + 两条成员；唯一索引兜底冲突重查。
- 群聊：`createGroup(ownerId, name, memberIds)`：名称必填（26062）、成员去重且含 owner、成员 ≤ 200、成员必须存在（`UserApi.batchGet`，非法返回 26065）；插入会话 + 成员（owner 角色 OWNER）。

**发送**：`sendMessage(conversationId, senderId, content)`：成员校验（26063）、content 非空且 ≤2000（26066，`OaProperties.chat.maxMessageLength`）；插入消息、更新 `last_message_at`、更新发送者 `last_read_at=now`；返回 messageId。`clientMsgId` 重复返回已有 id（幂等）。

**查询**：

- `listConversations(userId)`：按 `last_message_at DESC NULLS LAST`，返回会话、对方/群名、最后一条消息摘要、未读数（`count(*) where created_at > last_read_at and sender_id != userId`；用 `idx_chat_message_conv_time`）。
- `listMessages(conversationId, userId, beforeId, limit≤100)`：成员校验；按 `created_at DESC, id DESC` 取 beforeId 之前 limit 条，返回升序。
- `markRead(conversationId)`：更新 `chat_member.last_read_at=now`（`POST /api/oa/message/MarkRead`）。

**P1 实时性**：前端轮询（会话列表 15s、当前会话消息 5s，页面不可见时暂停）；WebSocket 推送登记 7.6。消息不做撤回/编辑（7.6）。

### 3.9 事件与发件箱

- 发布事件：`DocUploadedEvent`（record，字段 `eventId, docId, fileId, name, orgId, uploadedBy, versionNo, occurredAt`，位于 `com.eaio.oa.api.events`）。
- outbox：`event_outbox`（结构与 P1-6 一致：id、event_id、event_type、aggregate_type、aggregate_id、payload_json、status PENDING/PUBLISHED/DEAD、attempts、next_retry_at、last_error、occurred_at、delivered_at、created_at）；业务事务内写入；`OutboxRelayJob` 每 10s 扫描 PENDING 且 `next_retry_at<=now`，投递事件总线（Spring `ApplicationEventPublisher` + 跨模块事件契约；P1 无 MQ，使用进程内事件 + 持久化重投；跨进程消费方 ai 通过事件表/轮询或 MQ 延后 7.6）；失败 attempts+1，退避 1m/5m/15m，超过 5 次置 DEAD 并告警日志。
- 消费幂等：`event_consume_record`（本模块 P1 无消费方，预留同款表以保持模板一致；若后续消费 `OrgLifecycleChangedEvent` 等使用）。
- **注意**：ai 模块 P2 才落地；P1 的 `DocUploadedEvent` 仅落库并由中继标记 PUBLISHED（无实际订阅者时不视为失败）。

### 3.10 并发、幂等、安全与审计

| 场景 | 机制 |
|---|---|
| 会议室预定 | Redis 锁 + 事务内冲突查询；唯一索引兜底不适用（时段重叠），靠锁串行化同会议室预定 |
| 文档版本号 | `doc.version` 乐观锁 + `uk_doc_version_doc_no` 唯一；冲突重试 1 次后报 26043 |
| 单聊会话创建 | 锁 `eaio:{env}:oa:chat:single:{key}` + 唯一索引 `uk_chat_conversation_single_key` |
| 待办写入 | `uk_todo_source_user` 唯一；重复写入幂等返回已有 |
| 消息发送 | 可选 `client_msg_id` 唯一；无则允许重复（P1 前端按钮防抖） |
| 越权 | 所有写/读校验所有权/成员/可见性；返回 26005/26046/26063 不暴露存在性；列表过滤不可见对象 |
| 审计 | 文档创建/权限变更/删除/下载、会议取消、纪要发布、知识库文章发布/归档、群聊创建经 `AuditApi` 记录（P1-5 契约）；不含消息正文 |
| 敏感数据 | 消息正文/文档内容不写日志；下载 URL 短时效（FileApi） |

### 3.11 定时任务

| 任务 | 频率 | 逻辑 | 幂等 |
|---|---|---|---|
| `ScheduleReminderJob` | 每 5 分钟 | 3.2 提醒生成待办 | `todo` 唯一键 |
| `OutboxRelayJob` | 每 10s | 投递 PENDING outbox | event_id 唯一 + status 条件更新 |
| `TodoCleanupJob` | 每日 03:00 | 清理完成/取消超过 90 天的自有待办（`OaProperties.todo.retentionDays`） | 按 id 分批物理删除已终态且超期记录（登记 7.6） |
| `MeetingFinishJob` | 每小时 | 将 end_time < now 的 BOOKED 置 FINISHED | 条件更新 |

> 任务由 platform `SchedulerApi` 注册（P1-3 契约）；若注册能力未就绪，则用 Spring `@Scheduled` + 分布式锁（`RedisKit`）兜底，P1 以 `SchedulerApi` 为准（见 7.4 缺口核对）。

### 3.12 性能目标

| 场景 | 目标 |
|---|---|
| 待办列表（自有待办 ≤500 条 + 审批 20 条） | P95 < 300ms |
| 日历区间查询（≤366 天） | P95 < 500ms |
| 文档列表/详情 | P95 < 300ms |
| 知识库检索（≤10 万文章） | P95 < 800ms（PG ILIKE；后续 OpenSearch） |
| 消息列表（limit≤100） | P95 < 300ms |
| 会议室并发预定 | 50 并发同会议室仅 1 成功 |

---

## 4. 数据模型与迁移

### 4.1 约定

- 全部表位于 `eaio_oa` Schema；表名单数无模块前缀；统一列 `id BIGINT`、`created_at/updated_at TIMESTAMPTZ NOT NULL DEFAULT now()`、`created_by/updated_by BIGINT NOT NULL DEFAULT 0`、`version INT NOT NULL DEFAULT 0`、`deleted BOOLEAN NOT NULL DEFAULT FALSE`（`doc_version`、`chat_message` 为只追加表，仅 `created_at`/`deleted`；`event_outbox`/`event_consume_record` 沿用 P1-6 列不带统一列）。
- 枚举 `VARCHAR(32)` + CHECK；时间 `TIMESTAMPTZ`；JSONB 默认 `'{}'::jsonb`/`'[]'::jsonb`。
- 主键 `CONSTRAINT pk_<table> PRIMARY KEY (id)`；索引 `idx_<table>_<cols>`、`uk_<table>_<cols>`、`ck_<table>_<field>`；同 Schema 外键 `fk_<table>_<ref>`；跨 Schema 不建外键、不关联查询。
- 每表 `COMMENT ON TABLE/COLUMN`；迁移只新增，`V1__init_oa.sql`、`V2__seed_oa_menu.sql`。

### 4.2 表清单

| # | 表 | 用途 | 备注 |
|---|---|---|---|
| 1 | `todo` | 自有待办 | `uk_todo_source_user` |
| 2 | `schedule` | 日程 | `source_type/source_id` 关联会议 |
| 3 | `schedule_participant` | 日程参与者与响应 | FK → schedule |
| 4 | `meeting_room` | 会议室 | code 唯一 |
| 5 | `meeting_booking` | 会议室预定 | 冲突靠锁+查询 |
| 6 | `meeting_minutes` | 会议纪要 | 1:1 booking |
| 7 | `doc` | 文档 | current_version_id |
| 8 | `doc_version` | 文档版本（只追加） | `(doc_id, version_no)` 唯一 |
| 9 | `doc_permission` | 文档授权 | `(doc_id, subject_type, subject_id, permission)` 唯一 |
| 10 | `kb` | 知识库 | visibility |
| 11 | `kb_category` | 知识库分类树 | path 物化 |
| 12 | `kb_article` | 知识库文章 | 状态机 |
| 13 | `chat_conversation` | 会话 | `single_key` 唯一（SINGLE） |
| 14 | `chat_member` | 会话成员 | `(conversation_id, user_id)` 唯一 |
| 15 | `chat_message` | 聊天消息（只追加） | `(sender_id, client_msg_id)` 唯一 |
| 16 | `event_outbox` | 发件箱 | 同 P1-6 |
| 17 | `event_consume_record` | 消费幂等（预留） | 同 P1-6 |

### 4.3 DDL（`V1__init_oa.sql`）

```sql
CREATE TABLE eaio_oa.todo (
  id BIGINT NOT NULL,
  user_id BIGINT NOT NULL,
  source_type VARCHAR(32) NOT NULL,
  source_id VARCHAR(128) NOT NULL,
  title VARCHAR(256) NOT NULL,
  content VARCHAR(1024),
  link VARCHAR(512),
  biz_type VARCHAR(64),
  biz_id BIGINT,
  priority VARCHAR(16) NOT NULL DEFAULT 'NORMAL',
  due_at TIMESTAMPTZ,
  status VARCHAR(16) NOT NULL DEFAULT 'PENDING',
  completed_at TIMESTAMPTZ,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  created_by BIGINT NOT NULL DEFAULT 0,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_by BIGINT NOT NULL DEFAULT 0,
  version INT NOT NULL DEFAULT 0,
  deleted BOOLEAN NOT NULL DEFAULT FALSE,
  CONSTRAINT pk_todo PRIMARY KEY (id),
  CONSTRAINT ck_todo_source_type CHECK (source_type IN ('SCHEDULE','MEETING','DOC','KNOWLEDGE','PORTAL_HANDOVER','EXTERNAL')),
  CONSTRAINT ck_todo_priority CHECK (priority IN ('LOW','NORMAL','HIGH','URGENT')),
  CONSTRAINT ck_todo_status CHECK (status IN ('PENDING','DONE','CANCELLED'))
);
CREATE UNIQUE INDEX uk_todo_source_user ON eaio_oa.todo (user_id, source_type, source_id) WHERE deleted = FALSE;
CREATE INDEX idx_todo_user_status ON eaio_oa.todo (user_id, status, due_at);
CREATE INDEX idx_todo_user_source ON eaio_oa.todo (user_id, source_type, status);
COMMENT ON TABLE eaio_oa.todo IS '自有待办（不含审批待办，审批待办实时经 ApprovalApi 聚合）';
COMMENT ON COLUMN eaio_oa.todo.source_type IS 'SCHEDULE 日程提醒 / MEETING 会议邀请 / DOC 文档 / KNOWLEDGE 知识库 / PORTAL_HANDOVER 交接待办 / EXTERNAL 外部系统';

CREATE TABLE eaio_oa.schedule (
  id BIGINT NOT NULL,
  owner_id BIGINT NOT NULL,
  org_id BIGINT NOT NULL DEFAULT 0,
  title VARCHAR(256) NOT NULL,
  description VARCHAR(2048),
  start_time TIMESTAMPTZ NOT NULL,
  end_time TIMESTAMPTZ NOT NULL,
  all_day BOOLEAN NOT NULL DEFAULT FALSE,
  location VARCHAR(256),
  visibility VARCHAR(16) NOT NULL DEFAULT 'PRIVATE',
  source_type VARCHAR(16) NOT NULL DEFAULT 'MANUAL',
  source_id BIGINT,
  reminder_minutes INT,
  status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE',
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  created_by BIGINT NOT NULL DEFAULT 0,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_by BIGINT NOT NULL DEFAULT 0,
  version INT NOT NULL DEFAULT 0,
  deleted BOOLEAN NOT NULL DEFAULT FALSE,
  CONSTRAINT pk_schedule PRIMARY KEY (id),
  CONSTRAINT ck_schedule_visibility CHECK (visibility IN ('PRIVATE','TEAM','ORG')),
  CONSTRAINT ck_schedule_source_type CHECK (source_type IN ('MANUAL','MEETING','SYSTEM')),
  CONSTRAINT ck_schedule_status CHECK (status IN ('ACTIVE','CANCELLED')),
  CONSTRAINT ck_schedule_time CHECK (end_time > start_time),
  CONSTRAINT ck_schedule_reminder CHECK (reminder_minutes IS NULL OR (reminder_minutes >= 0 AND reminder_minutes <= 10080))
);
CREATE INDEX idx_schedule_owner_time ON eaio_oa.schedule (owner_id, start_time, end_time);
CREATE INDEX idx_schedule_org_time ON eaio_oa.schedule (org_id, visibility, start_time);
COMMENT ON TABLE eaio_oa.schedule IS '日程（含会议联动生成的日程，source_type=MEETING 时 source_id 为 meeting_booking.id）';
COMMENT ON COLUMN eaio_oa.schedule.org_id IS '创建人主组织冗余，用于 TEAM/ORG 可见性过滤';

CREATE TABLE eaio_oa.schedule_participant (
  id BIGINT NOT NULL,
  schedule_id BIGINT NOT NULL,
  user_id BIGINT NOT NULL,
  response VARCHAR(16) NOT NULL DEFAULT 'PENDING',
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  version INT NOT NULL DEFAULT 0,
  CONSTRAINT pk_schedule_participant PRIMARY KEY (id),
  CONSTRAINT ck_schedule_participant_response CHECK (response IN ('PENDING','ACCEPTED','DECLINED','TENTATIVE')),
  CONSTRAINT fk_schedule_participant_schedule FOREIGN KEY (schedule_id) REFERENCES eaio_oa.schedule (id)
);
CREATE UNIQUE INDEX uk_schedule_participant_schedule_user ON eaio_oa.schedule_participant (schedule_id, user_id);
CREATE INDEX idx_schedule_participant_user ON eaio_oa.schedule_participant (user_id);
COMMENT ON TABLE eaio_oa.schedule_participant IS '日程参与者与响应（会议参与者由 meeting_booking.attendee_ids 同步写入）';

CREATE TABLE eaio_oa.meeting_room (
  id BIGINT NOT NULL,
  code VARCHAR(64) NOT NULL,
  name VARCHAR(128) NOT NULL,
  org_id BIGINT NOT NULL DEFAULT 0,
  capacity INT,
  location VARCHAR(256),
  equipment VARCHAR(512),
  status VARCHAR(16) NOT NULL DEFAULT 'ENABLED',
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  created_by BIGINT NOT NULL DEFAULT 0,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_by BIGINT NOT NULL DEFAULT 0,
  version INT NOT NULL DEFAULT 0,
  deleted BOOLEAN NOT NULL DEFAULT FALSE,
  CONSTRAINT pk_meeting_room PRIMARY KEY (id),
  CONSTRAINT ck_meeting_room_status CHECK (status IN ('ENABLED','DISABLED'))
);
CREATE UNIQUE INDEX uk_meeting_room_code ON eaio_oa.meeting_room (code) WHERE deleted = FALSE;
CREATE INDEX idx_meeting_room_org ON eaio_oa.meeting_room (org_id, status);
COMMENT ON TABLE eaio_oa.meeting_room IS '会议室（org_id=0 为公共会议室）';

CREATE TABLE eaio_oa.meeting_booking (
  id BIGINT NOT NULL,
  room_id BIGINT NOT NULL,
  title VARCHAR(256) NOT NULL,
  organizer_id BIGINT NOT NULL,
  start_time TIMESTAMPTZ NOT NULL,
  end_time TIMESTAMPTZ NOT NULL,
  attendee_ids JSONB NOT NULL DEFAULT '[]'::jsonb,
  remark VARCHAR(1024),
  status VARCHAR(16) NOT NULL DEFAULT 'BOOKED',
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  created_by BIGINT NOT NULL DEFAULT 0,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_by BIGINT NOT NULL DEFAULT 0,
  version INT NOT NULL DEFAULT 0,
  deleted BOOLEAN NOT NULL DEFAULT FALSE,
  CONSTRAINT pk_meeting_booking PRIMARY KEY (id),
  CONSTRAINT ck_meeting_booking_status CHECK (status IN ('BOOKED','CANCELLED','FINISHED')),
  CONSTRAINT ck_meeting_booking_time CHECK (end_time > start_time),
  CONSTRAINT fk_meeting_booking_room FOREIGN KEY (room_id) REFERENCES eaio_oa.meeting_room (id)
);
CREATE INDEX idx_meeting_booking_room_time ON eaio_oa.meeting_booking (room_id, status, start_time, end_time);
CREATE INDEX idx_meeting_booking_organizer ON eaio_oa.meeting_booking (organizer_id, start_time);
COMMENT ON TABLE eaio_oa.meeting_booking IS '会议室预定（冲突由 Redis 锁 + 事务内查询保证，无数据库排他约束）';
COMMENT ON COLUMN eaio_oa.meeting_booking.attendee_ids IS '参与者 userId 数组（去重、≤200）';

CREATE TABLE eaio_oa.meeting_minutes (
  id BIGINT NOT NULL,
  booking_id BIGINT NOT NULL,
  content TEXT NOT NULL DEFAULT '',
  action_items JSONB NOT NULL DEFAULT '[]'::jsonb,
  author_id BIGINT NOT NULL,
  status VARCHAR(16) NOT NULL DEFAULT 'DRAFT',
  published_at TIMESTAMPTZ,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  created_by BIGINT NOT NULL DEFAULT 0,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_by BIGINT NOT NULL DEFAULT 0,
  version INT NOT NULL DEFAULT 0,
  deleted BOOLEAN NOT NULL DEFAULT FALSE,
  CONSTRAINT pk_meeting_minutes PRIMARY KEY (id),
  CONSTRAINT ck_meeting_minutes_status CHECK (status IN ('DRAFT','PUBLISHED')),
  CONSTRAINT fk_meeting_minutes_booking FOREIGN KEY (booking_id) REFERENCES eaio_oa.meeting_booking (id)
);
CREATE UNIQUE INDEX uk_meeting_minutes_booking ON eaio_oa.meeting_minutes (booking_id) WHERE deleted = FALSE;
COMMENT ON TABLE eaio_oa.meeting_minutes IS '会议纪要（1:1 预定；发布后不可改）';
COMMENT ON COLUMN eaio_oa.meeting_minutes.action_items IS '行动项数组 [{content, assigneeId, dueDate}]，P1 仅展示';

CREATE TABLE eaio_oa.doc (
  id BIGINT NOT NULL,
  name VARCHAR(256) NOT NULL,
  folder_id BIGINT NOT NULL DEFAULT 0,
  owner_id BIGINT NOT NULL,
  org_id BIGINT NOT NULL DEFAULT 0,
  file_id BIGINT,
  current_version_id BIGINT,
  visibility VARCHAR(16) NOT NULL DEFAULT 'PRIVATE',
  summary VARCHAR(1024),
  tags JSONB NOT NULL DEFAULT '[]'::jsonb,
  status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE',
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  created_by BIGINT NOT NULL DEFAULT 0,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_by BIGINT NOT NULL DEFAULT 0,
  version INT NOT NULL DEFAULT 0,
  deleted BOOLEAN NOT NULL DEFAULT FALSE,
  CONSTRAINT pk_doc PRIMARY KEY (id),
  CONSTRAINT ck_doc_visibility CHECK (visibility IN ('PRIVATE','ORG','SHARED')),
  CONSTRAINT ck_doc_status CHECK (status IN ('ACTIVE','ARCHIVED','DELETED'))
);
CREATE INDEX idx_doc_owner ON eaio_oa.doc (owner_id, status);
CREATE INDEX idx_doc_org ON eaio_oa.doc (org_id, visibility, status);
COMMENT ON TABLE eaio_oa.doc IS '文档元数据（文件字节存 platform FileApi，bizType=oa:doc）';
COMMENT ON COLUMN eaio_oa.doc.folder_id IS 'P1 固定 0（无文件夹树，登记 7.6）';
COMMENT ON COLUMN eaio_oa.doc.file_id IS '当前版本 file_id 冗余';

CREATE TABLE eaio_oa.doc_version (
  id BIGINT NOT NULL,
  doc_id BIGINT NOT NULL,
  version_no INT NOT NULL,
  file_id BIGINT NOT NULL,
  size BIGINT NOT NULL DEFAULT 0,
  checksum VARCHAR(64),
  comment VARCHAR(512),
  uploaded_by BIGINT NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  deleted BOOLEAN NOT NULL DEFAULT FALSE,
  CONSTRAINT pk_doc_version PRIMARY KEY (id),
  CONSTRAINT fk_doc_version_doc FOREIGN KEY (doc_id) REFERENCES eaio_oa.doc (id)
);
CREATE UNIQUE INDEX uk_doc_version_doc_no ON eaio_oa.doc_version (doc_id, version_no) WHERE deleted = FALSE;
COMMENT ON TABLE eaio_oa.doc_version IS '文档版本（只追加；恢复版本创建新版本，不删历史）';

CREATE TABLE eaio_oa.doc_permission (
  id BIGINT NOT NULL,
  doc_id BIGINT NOT NULL,
  subject_type VARCHAR(16) NOT NULL,
  subject_id BIGINT NOT NULL,
  permission VARCHAR(16) NOT NULL,
  granted_by BIGINT NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  deleted BOOLEAN NOT NULL DEFAULT FALSE,
  CONSTRAINT pk_doc_permission PRIMARY KEY (id),
  CONSTRAINT ck_doc_permission_subject CHECK (subject_type IN ('USER','ORG','ROLE')),
  CONSTRAINT ck_doc_permission_level CHECK (permission IN ('READ','WRITE','MANAGE')),
  CONSTRAINT fk_doc_permission_doc FOREIGN KEY (doc_id) REFERENCES eaio_oa.doc (id)
);
CREATE UNIQUE INDEX uk_doc_permission_subject ON eaio_oa.doc_permission (doc_id, subject_type, subject_id, permission) WHERE deleted = FALSE;
CREATE INDEX idx_doc_permission_subject ON eaio_oa.doc_permission (subject_type, subject_id);
COMMENT ON TABLE eaio_oa.doc_permission IS '文档授权（USER/ORG 生效，ROLE P1 仅存不判定，登记 7.6）';

CREATE TABLE eaio_oa.kb (
  id BIGINT NOT NULL,
  name VARCHAR(128) NOT NULL,
  description VARCHAR(1024),
  org_id BIGINT NOT NULL DEFAULT 0,
  owner_id BIGINT NOT NULL,
  visibility VARCHAR(16) NOT NULL DEFAULT 'ORG',
  status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE',
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  created_by BIGINT NOT NULL DEFAULT 0,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_by BIGINT NOT NULL DEFAULT 0,
  version INT NOT NULL DEFAULT 0,
  deleted BOOLEAN NOT NULL DEFAULT FALSE,
  CONSTRAINT pk_kb PRIMARY KEY (id),
  CONSTRAINT ck_kb_visibility CHECK (visibility IN ('PRIVATE','ORG','PUBLIC')),
  CONSTRAINT ck_kb_status CHECK (status IN ('ACTIVE','DISABLED'))
);
CREATE INDEX idx_kb_org ON eaio_oa.kb (org_id, visibility, status);
COMMENT ON TABLE eaio_oa.kb IS '知识库容器（P1 无库级授权表，PRIVATE 仅 owner）';

CREATE TABLE eaio_oa.kb_category (
  id BIGINT NOT NULL,
  kb_id BIGINT NOT NULL,
  parent_id BIGINT NOT NULL DEFAULT 0,
  name VARCHAR(128) NOT NULL,
  sort_order INT NOT NULL DEFAULT 0,
  path VARCHAR(512) NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  created_by BIGINT NOT NULL DEFAULT 0,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_by BIGINT NOT NULL DEFAULT 0,
  version INT NOT NULL DEFAULT 0,
  deleted BOOLEAN NOT NULL DEFAULT FALSE,
  CONSTRAINT pk_kb_category PRIMARY KEY (id),
  CONSTRAINT fk_kb_category_kb FOREIGN KEY (kb_id) REFERENCES eaio_oa.kb (id)
);
CREATE UNIQUE INDEX uk_kb_category_name ON eaio_oa.kb_category (kb_id, parent_id, name) WHERE deleted = FALSE;
CREATE INDEX idx_kb_category_path ON eaio_oa.kb_category (kb_id, path);
COMMENT ON TABLE eaio_oa.kb_category IS '知识库分类树（path 物化路径 /{parentPath}/{id}）';

CREATE TABLE eaio_oa.kb_article (
  id BIGINT NOT NULL,
  kb_id BIGINT NOT NULL,
  category_id BIGINT NOT NULL DEFAULT 0,
  title VARCHAR(256) NOT NULL,
  content TEXT NOT NULL DEFAULT '',
  content_format VARCHAR(16) NOT NULL DEFAULT 'MARKDOWN',
  status VARCHAR(16) NOT NULL DEFAULT 'DRAFT',
  author_id BIGINT NOT NULL,
  published_at TIMESTAMPTZ,
  view_count BIGINT NOT NULL DEFAULT 0,
  tags JSONB NOT NULL DEFAULT '[]'::jsonb,
  search_indexed BOOLEAN NOT NULL DEFAULT FALSE,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  created_by BIGINT NOT NULL DEFAULT 0,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_by BIGINT NOT NULL DEFAULT 0,
  version INT NOT NULL DEFAULT 0,
  deleted BOOLEAN NOT NULL DEFAULT FALSE,
  CONSTRAINT pk_kb_article PRIMARY KEY (id),
  CONSTRAINT ck_kb_article_format CHECK (content_format IN ('MARKDOWN','TEXT')),
  CONSTRAINT ck_kb_article_status CHECK (status IN ('DRAFT','PUBLISHED','ARCHIVED')),
  CONSTRAINT fk_kb_article_kb FOREIGN KEY (kb_id) REFERENCES eaio_oa.kb (id)
);
CREATE INDEX idx_kb_article_kb_status ON eaio_oa.kb_article (kb_id, status, published_at DESC);
CREATE INDEX idx_kb_article_category ON eaio_oa.kb_article (category_id, status);
COMMENT ON TABLE eaio_oa.kb_article IS '知识库文章（search_indexed 预留给 OpenSearch 索引）';

CREATE TABLE eaio_oa.chat_conversation (
  id BIGINT NOT NULL,
  type VARCHAR(16) NOT NULL,
  single_key VARCHAR(64),
  name VARCHAR(128),
  owner_id BIGINT NOT NULL DEFAULT 0,
  org_id BIGINT NOT NULL DEFAULT 0,
  last_message_at TIMESTAMPTZ,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  created_by BIGINT NOT NULL DEFAULT 0,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_by BIGINT NOT NULL DEFAULT 0,
  version INT NOT NULL DEFAULT 0,
  deleted BOOLEAN NOT NULL DEFAULT FALSE,
  CONSTRAINT pk_chat_conversation PRIMARY KEY (id),
  CONSTRAINT ck_chat_conversation_type CHECK (type IN ('SINGLE','GROUP'))
);
CREATE UNIQUE INDEX uk_chat_conversation_single_key ON eaio_oa.chat_conversation (single_key) WHERE type = 'SINGLE' AND deleted = FALSE;
CREATE INDEX idx_chat_conversation_last ON eaio_oa.chat_conversation (last_message_at DESC NULLS LAST);
COMMENT ON TABLE eaio_oa.chat_conversation IS 'IM 会话（SINGLE 单聊按 single_key=min:max 唯一；GROUP 群聊）';
COMMENT ON COLUMN eaio_oa.chat_conversation.single_key IS '单聊唯一键 min(userA,userB):max(userA,userB)';

CREATE TABLE eaio_oa.chat_member (
  id BIGINT NOT NULL,
  conversation_id BIGINT NOT NULL,
  user_id BIGINT NOT NULL,
  role VARCHAR(16) NOT NULL DEFAULT 'MEMBER',
  last_read_at TIMESTAMPTZ,
  joined_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  CONSTRAINT pk_chat_member PRIMARY KEY (id),
  CONSTRAINT ck_chat_member_role CHECK (role IN ('OWNER','MEMBER')),
  CONSTRAINT fk_chat_member_conversation FOREIGN KEY (conversation_id) REFERENCES eaio_oa.chat_conversation (id)
);
CREATE UNIQUE INDEX uk_chat_member_conv_user ON eaio_oa.chat_member (conversation_id, user_id);
CREATE INDEX idx_chat_member_user ON eaio_oa.chat_member (user_id);
COMMENT ON TABLE eaio_oa.chat_member IS '会话成员（未读=last_read_at 之后他人消息数）';

CREATE TABLE eaio_oa.chat_message (
  id BIGINT NOT NULL,
  conversation_id BIGINT NOT NULL,
  sender_id BIGINT NOT NULL,
  content TEXT NOT NULL,
  content_type VARCHAR(16) NOT NULL DEFAULT 'TEXT',
  client_msg_id VARCHAR(64),
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  deleted BOOLEAN NOT NULL DEFAULT FALSE,
  CONSTRAINT pk_chat_message PRIMARY KEY (id),
  CONSTRAINT ck_chat_message_content_type CHECK (content_type IN ('TEXT')),
  CONSTRAINT fk_chat_message_conversation FOREIGN KEY (conversation_id) REFERENCES eaio_oa.chat_conversation (id)
);
CREATE INDEX idx_chat_message_conv_time ON eaio_oa.chat_message (conversation_id, created_at DESC, id DESC);
CREATE UNIQUE INDEX uk_chat_message_client ON eaio_oa.chat_message (sender_id, client_msg_id) WHERE client_msg_id IS NOT NULL;
COMMENT ON TABLE eaio_oa.chat_message IS '聊天消息（只追加；P1 仅文本，文件消息延后）';

CREATE TABLE eaio_oa.event_outbox (
  id BIGINT NOT NULL,
  event_id VARCHAR(64) NOT NULL,
  event_type VARCHAR(64) NOT NULL,
  aggregate_type VARCHAR(64) NOT NULL,
  aggregate_id BIGINT NOT NULL,
  payload_json JSONB NOT NULL,
  status VARCHAR(16) NOT NULL DEFAULT 'PENDING',
  attempts INT NOT NULL DEFAULT 0,
  next_retry_at TIMESTAMPTZ,
  last_error VARCHAR(512),
  occurred_at TIMESTAMPTZ NOT NULL,
  delivered_at TIMESTAMPTZ,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  CONSTRAINT pk_event_outbox PRIMARY KEY (id),
  CONSTRAINT ck_event_outbox_status CHECK (status IN ('PENDING','PUBLISHED','DEAD'))
);
CREATE UNIQUE INDEX uk_event_outbox_event ON eaio_oa.event_outbox (event_id);
CREATE INDEX idx_event_outbox_status ON eaio_oa.event_outbox (status, next_retry_at);
COMMENT ON TABLE eaio_oa.event_outbox IS '发件箱（同 P1-6 结构；DocUploadedEvent 经此投递）';

CREATE TABLE eaio_oa.event_consume_record (
  id BIGINT NOT NULL,
  event_id VARCHAR(64) NOT NULL,
  consumer VARCHAR(64) NOT NULL,
  business_id VARCHAR(128) NOT NULL DEFAULT '',
  consumed_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  CONSTRAINT pk_event_consume_record PRIMARY KEY (id)
);
CREATE UNIQUE INDEX uk_event_consume_record_dedupe ON eaio_oa.event_consume_record (event_id, consumer, coalesce(business_id, ''));
COMMENT ON TABLE eaio_oa.event_consume_record IS '消费幂等记录（P1 无消费方，预留）';
```

### 4.4 迁移

| 版本 | 文件 | 内容 |
|---|---|---|
| V1 | `V1__init_oa.sql` | 17 张表 + 索引/约束/注释 |
| V2 | `V2__seed_oa_menu.sql` | oa 菜单与权限点种子（`sys_menu`/权限表，按 P1-4 种子格式） |

`eaio.flyway.modules` 追加 `oa`（四处同时改：Maven 模块、父 POM、`package-info`、P1-1 6.1 登记）。

### 4.5 种子数据

- 菜单：协同办公（待办 `/oa/todo`、日程 `/oa/schedule`、会议 `/oa/meeting`、文档 `/oa/doc`、知识库 `/oa/kb`、消息 `/oa/message`、公告 `/platform/notice`、通讯录 `/iam/contact`），权限点见 7.2。
- 会议室：仅 dev profile 由 `OaDemoDataInitializer` 插入 2 个示例会议室；生产不插。
- 知识库：不预置；首次由管理员创建（或 dev 插入示例知识库/文章）。

### 4.6 Redis

| 键 | 用途 | TTL |
|---|---|---|
| `eaio:{env}:oa:room:{roomId}` | 会议室预定互斥锁 | 10s |
| `eaio:{env}:oa:chat:single:{min}:{max}` | 单聊会话创建锁 | 5s |
| `eaio:{env}:oa:doc:version:{docId}` | 版本号并发锁（可选，乐观锁为主） | 5s |

键统一由 `RedisKeys`（common）构造，禁止散拼。

### 4.7 容量估算（P1 默认）

| 表 | 量级假设 | 年增量 |
|---|---|---|
| `todo` | 1000 用户 × 5 条/日 | ~180 万（终态 90 天清理后 ~45 万） |
| `schedule` | 1000 × 2/日 | ~70 万 |
| `meeting_booking` | 100 会议室 × 5/日 | ~18 万 |
| `doc`/`doc_version` | 1000 × 1/日 | ~36 万版本 |
| `kb_article` | 1 万 | — |
| `chat_message` | 1000 × 50/日 | ~1800 万（2 年保留） |

### 4.8 保留与清理

- 聊天消息保留 2 年（`OaProperties.chat.retentionDays`），每日清理超期（P1 登记 7.6 不自动清理，保留策略预留）。
- 终态待办保留 90 天后清理（`TodoCleanupJob`）。
- outbox PUBLISHED 保留 30 天、DEAD 保留 90 天（清理任务延后 7.6，P1 只清理 PUBLISHED）。
- 文档版本记录保留最近 50 个；文件本体由 platform 生命周期管理。

---

## 5. 接口与事件

### 5.1 REST 端点（统一 POST + JSON，响应 `R<T>`）

**待办**：

| 端点 | 权限 | 说明 |
|---|---|---|
| `/api/oa/todo/GetMy` | `oa:todo:list` | 我的待办（合并审批前 20 条）；请求 `TodoQuery` |
| `/api/oa/todo/GetCounts` | `oa:todo:list` | 待办计数（自有待办按来源 + 审批总数） |
| `/api/oa/todo/CreateExternal` | `oa:todo:create` | 外部待办写入（portal/系统） |
| `/api/oa/todo/Complete` | `oa:todo:complete` | 完成（`sourceType`+`sourceId`） |
| `/api/oa/todo/Cancel` | `oa:todo:cancel` | 取消 |

**日程**：

| 端点 | 权限 | 说明 |
|---|---|---|
| `/api/oa/schedule/GetPage` | `oa:schedule:list` | 我的/团队日程分页 |
| `/api/oa/schedule/GetCalendar` | `oa:schedule:list` | 区间日历视图 |
| `/api/oa/schedule/Get` | `oa:schedule:list` | 详情 |
| `/api/oa/schedule/Save` | `oa:schedule:create`/`edit` | 新建/修改（id 空为新建） |
| `/api/oa/schedule/Delete` | `oa:schedule:delete` | 取消/删除（软删） |
| `/api/oa/schedule/Respond` | `oa:schedule:respond` | 参与者响应 |

**会议**：

| 端点 | 权限 | 说明 |
|---|---|---|
| `/api/oa/meetingRoom/GetPage` | `oa:meetingRoom:list` | 会议室分页 |
| `/api/oa/meetingRoom/Save` | `oa:meetingRoom:create`/`edit` | 新建/修改 |
| `/api/oa/meetingRoom/Delete` | `oa:meetingRoom:delete` | 删除（有未来预定拒绝） |
| `/api/oa/meeting/GetPage` | `oa:meeting:list` | 我的预定/参与 |
| `/api/oa/meeting/Get` | `oa:meeting:list` | 详情 |
| `/api/oa/meeting/GetTimeline` | `oa:meeting:list` | 会议室某日时间线 |
| `/api/oa/meeting/Book` | `oa:meeting:book` | 预定 |
| `/api/oa/meeting/Cancel` | `oa:meeting:cancel` | 取消预定 |
| `/api/oa/meetingMinutes/Get` | `oa:meeting:list` | 纪要详情 |
| `/api/oa/meetingMinutes/Save` | `oa:meeting:minutes` | 保存草稿 |
| `/api/oa/meetingMinutes/Publish` | `oa:meeting:minutes` | 发布纪要 |

**文档**：

| 端点 | 权限 | 说明 |
|---|---|---|
| `/api/oa/doc/GetPage` | `oa:doc:list` | 文档分页（可见过滤） |
| `/api/oa/doc/Get` | `oa:doc:read` | 详情 + 权限 |
| `/api/oa/doc/Create` | `oa:doc:create` | 新建文档（含首个文件上传，multipart） |
| `/api/oa/doc/Update` | `oa:doc:edit` | 改名/摘要/可见性 |
| `/api/oa/doc/UploadVersion` | `oa:doc:upload` | 上传新版本（multipart） |
| `/api/oa/doc/GetVersions` | `oa:doc:read` | 版本列表 |
| `/api/oa/doc/RestoreVersion` | `oa:doc:edit` | 恢复版本（生成新版本） |
| `/api/oa/doc/Grant` | `oa:doc:permission` | 授权（USER/ORG） |
| `/api/oa/doc/Revoke` | `oa:doc:permission` | 撤销授权 |
| `/api/oa/doc/GetPermissions` | `oa:doc:permission` | 授权列表 |
| `/api/oa/doc/Download` | `oa:doc:download` | 获取下载 URL |
| `/api/oa/doc/Delete` | `oa:doc:delete` | 软删 |

**知识库**：

| 端点 | 权限 | 说明 |
|---|---|---|
| `/api/oa/kb/GetPage` | `oa:kb:list` | 知识库分页 |
| `/api/oa/kb/Save` | `oa:kb:create`/`edit` | 新建/修改 |
| `/api/oa/kb/ChangeStatus` | `oa:kb:edit` | 启用/停用 |
| `/api/oa/kbCategory/GetTree` | `oa:kb:list` | 分类树 |
| `/api/oa/kbCategory/Save` | `oa:kb:edit` | 新建/修改分类 |
| `/api/oa/kbCategory/Delete` | `oa:kb:edit` | 删除分类（有子/文章拒绝） |
| `/api/oa/kbArticle/GetPage` | `oa:kbArticle:list` | 文章分页 |
| `/api/oa/kbArticle/Get` | `oa:kbArticle:read` | 详情（view_count+1） |
| `/api/oa/kbArticle/Search` | `oa:kbArticle:list` | 关键字检索 |
| `/api/oa/kbArticle/Save` | `oa:kbArticle:create`/`edit` | 新建/修改 |
| `/api/oa/kbArticle/Publish` | `oa:kbArticle:publish` | 发布 |
| `/api/oa/kbArticle/Archive` | `oa:kbArticle:archive` | 归档 |
| `/api/oa/kbArticle/Delete` | `oa:kbArticle:delete` | 软删 |

**站内消息**：

| 端点 | 权限 | 说明 |
|---|---|---|
| `/api/oa/message/GetConversations` | `oa:message:list` | 会话列表（含未读数） |
| `/api/oa/message/GetMessages` | `oa:message:list` | 消息分页（beforeId） |
| `/api/oa/message/Send` | `oa:message:send` | 发送文本消息 |
| `/api/oa/message/MarkRead` | `oa:message:list` | 会话已读 |
| `/api/oa/message/CreateGroup` | `oa:message:group` | 建群 |
| `/api/oa/message/GetOrCreateSingle` | `oa:message:send` | 获取/创建单聊会话 |

> 公告端点（`/api/platform/notice/*`）与通讯录端点（`/api/iam/contact/*`）不在本册重复，见 P1-3/P1-4。

### 5.2 DTO / Cmd / Query

```java
// 待办
public record TodoDTO(Long id, String sourceType, String sourceId, String title, String content,
                      String link, String bizType, Long bizId, String priority, Instant dueAt,
                      String status, Instant completedAt, boolean approvalTruncated) {}
public record TodoQuery(String status, String sourceType, String keyword, int pageNo, int pageSize) {}
public record ExternalTodoCmd(long userId, String sourceType, String sourceId, String title,
                              String content, String link, String bizType, Long bizId,
                              String priority, Instant dueAt) {}
public record TodoCountDTO(String sourceType, long count) {}

// 日程
public record ScheduleDTO(Long id, Long ownerId, String ownerName, String title, String description,
                          Instant startTime, Instant endTime, boolean allDay, String location,
                          String visibility, String sourceType, Long sourceId,
                          Integer reminderMinutes, String status,
                          List<ScheduleParticipantDTO> participants,
                          List<ScheduleConflictDTO> conflicts) {}
public record ScheduleSaveCmd(Long id, String title, String description, Instant startTime,
                              Instant endTime, boolean allDay, String location, String visibility,
                              Integer reminderMinutes, List<Long> participantIds) {}
public record ScheduleParticipantDTO(Long userId, String userName, String response) {}
public record ScheduleConflictDTO(Long scheduleId, String title, Instant startTime, Instant endTime) {}
public record ScheduleCalendarQuery(Instant start, Instant end, String scope, Long userId) {}

// 会议
public record MeetingRoomDTO(Long id, String code, String name, Long orgId, Integer capacity,
                             String location, String equipment, String status) {}
public record MeetingBookingDTO(Long id, Long roomId, String roomName, String title, Long organizerId,
                                String organizerName, Instant startTime, Instant endTime,
                                List<Long> attendeeIds, List<AttendeeDTO> attendees,
                                String remark, String status, boolean hasMinutes) {}
public record MeetingBookCmd(Long roomId, String title, Instant startTime, Instant endTime,
                             List<Long> attendeeIds, String remark) {}
public record MeetingMinutesDTO(Long id, Long bookingId, String content, List<ActionItemDTO> actionItems,
                                Long authorId, String authorName, String status, Instant publishedAt) {}
public record ActionItemDTO(String content, Long assigneeId, String dueDate) {}

// 文档
public record DocDTO(Long id, String name, Long ownerId, String ownerName, Long fileId,
                     Long currentVersionId, Integer currentVersionNo, String visibility,
                     String summary, List<String> tags, String status, Instant updatedAt,
                     List<DocPermissionDTO> permissions) {}
public record DocQuery(String keyword, String visibility, String status, int pageNo, int pageSize) {}
public record DocVersionDTO(Long id, Long docId, int versionNo, Long fileId, long size,
                            String checksum, String comment, Long uploadedBy, String uploaderName,
                            Instant createdAt) {}
public record DocPermissionDTO(Long id, String subjectType, Long subjectId, String subjectName,
                               String permission, Long grantedBy, Instant createdAt) {}
public record DocGrantCmd(Long docId, String subjectType, Long subjectId, String permission) {}

// 知识库
public record KbDTO(Long id, String name, String description, Long ownerId, String visibility, String status) {}
public record KbCategoryDTO(Long id, Long kbId, Long parentId, String name, int sortOrder,
                            String path, List<KbCategoryDTO> children) {}
public record KbArticleDTO(Long id, Long kbId, Long categoryId, String title, String content,
                           String contentFormat, String status, Long authorId, String authorName,
                           Instant publishedAt, long viewCount, List<String> tags) {}
public record KbArticleQuery(Long kbId, Long categoryId, String status, String keyword,
                             int pageNo, int pageSize) {}
public record KbSearchQuery(Long kbId, Long categoryId, String keyword, int pageNo, int pageSize) {}

// 站内消息
public record ConversationDTO(Long id, String type, String name, Long ownerId,
                              String displayName, String lastMessage, Instant lastMessageAt,
                              int unreadCount) {}
public record ChatMessageDTO(Long id, Long conversationId, Long senderId, String senderName,
                             String content, String contentType, Instant createdAt) {}
public record SendMessageCmd(Long conversationId, String content, String clientMsgId) {}
public record CreateGroupCmd(String name, List<Long> memberIds) {}
```

### 5.3 公共 API（`com.eaio.oa.api`）

见 2.4 签名。补充语义：

- `TodoApi.getMyTodos/getCounts` 使用 `TenantCtxProvider` 当前用户；无当前用户（系统上下文）时拒绝（26005）。
- `TodoApi.createExternal` 仅接受 `PORTAL_HANDOVER`/`EXTERNAL`；`userId` 必须存在（`UserApi.get`），否则 26004。
- `DocApi.canRead` 与 `getDocs` 复用 `DocPermissionService`，保证与 REST 判定一致。
- `KbApi.searchArticles` 仅 PUBLISHED；调用方（portal）可传 `kbId` 限制。
- `MessageApi` 仅内部/系统使用；REST 走当前用户身份，不接受任意 `senderId`。

### 5.4 事件契约

```java
public record DocUploadedEvent(
    String eventId, Long docId, Long fileId, String name, Long orgId,
    Long uploadedBy, Integer versionNo, Instant occurredAt) {}
```

- 发布时机：`doc/Create` 首版、`UploadVersion`、`RestoreVersion`（均写 outbox，同一事务）。
- 消费方：ai（P2）；P1 无订阅者时中继仍标记 PUBLISHED。
- 事件字段仅 ID/标量/枚举，无 DTO 嵌套（P1-1 A6）。

### 5.5 前端契约

| 页面 | 路由 | 权限 | 说明 |
|---|---|---|---|
| 待办中心 | `/oa/todo` | `oa:todo:list` | 来源标签、审批待办跳转审批中心、完成/取消、计数卡片 |
| 日程 | `/oa/schedule` | `oa:schedule:list` | 月/周/日视图（P1 周/日列表 + 日历网格）、参与者响应 |
| 会议 | `/oa/meeting` | `oa:meeting:list` | 会议室列表/时间线、预定、纪要编辑/发布 |
| 文档 | `/oa/doc` | `oa:doc:list` | 列表/详情/版本历史/权限弹窗/上传（≤50MB，前端校验） |
| 知识库 | `/oa/kb` | `oa:kb:list` | 左侧知识库+分类树、文章列表、纯文本+换行预览（富文本渲染登记 7.6）、搜索框 |
| 消息 | `/oa/message` | `oa:message:list` | 会话列表 + 消息窗 + 发送、5s/15s 轮询、进入会话即已读 |
| 公告（链接） | `/platform/notice` | `platform:notice:list` | 复用 P1-3 页面 |
| 通讯录（链接） | `/iam/contact` | `iam:contact:list` | 复用 P1-4 页面 |

- API 封装：`frontend/src/api/oa.ts`，统一 `request.post('/api/oa/...')`；类型与后端 DTO 对齐；分页统一 `PageResult`。
- 菜单注册：经 iam 菜单种子挂到「协同办公」目录；按钮权限码见 7.2。
- 上传：multipart 表单字段 `file` + `docId`（Create 时 `name`）；限制 50MB、类型白名单（`OaProperties.doc.allowedExtensions` 默认 pdf/doc/docx/xls/xlsx/ppt/pptx/txt/md/png/jpg/jpeg/zip），前端与后端双重校验。

---

## 6. 测试与验收

### 6.1 单元测试

| 用例 | 覆盖 |
|---|---|
| `TodoAggregatorTest` | 自有待办 + 审批待办合并排序、审批截断标记、计数一致、状态过滤、关键字转义 |
| `TodoServiceTest` | 幂等创建、完成/取消状态机、越权、来源枚举校验 |
| `ScheduleServiceTest` | 时间校验、可见性、参与者响应、冲突检测、会议来源不可改时间 |
| `MeetingBookingServiceTest` | 冲突检测（重叠/相邻不冲突/取消释放）、时段边界、取消联动 |
| `DocPermissionServiceTest` | owner/授权 USER/ORG/visibility/越权不暴露存在性 |
| `DocVersionServiceTest` | 版本号递增、恢复生成新版本、50 版本上限、乐观锁冲突 |
| `KbArticleServiceTest` | 状态机迁移、分类树 path、删除校验、检索转义与空关键字 |
| `ChatServiceTest` | 单聊唯一、群成员校验、长度校验、未读数计算、已读更新、clientMsgId 幂等 |

### 6.2 集成测试（Testcontainers PG17 + Redis 7）

| 用例 | 覆盖 |
|---|---|
| `OaTodoIT` | 待办 CRUD/幂等/分页；审批聚合（内存替身 `ApprovalApi`）；`createExternal` 仅 portal 来源 |
| `OaScheduleIT` | 日程/参与者/日历区间/提醒任务生成待办幂等 |
| `OaMeetingIT` | 会议室 CRUD；并发预定 50 线程同会议室仅 1 成功；取消释放后重订成功；纪要发布可见性 |
| `OaDocIT` | 上传（FileApi 内存替身）/版本/恢复/权限/下载越权；`DocUploadedEvent` outbox 落库与中继 PUBLISHED |
| `OaKbIT` | 知识库/分类树/文章状态机/检索/权限过滤 |
| `OaChatIT` | 单聊并发创建唯一、群聊、发消息、分页、未读数、非成员拒绝 |
| `OaOutboxIT` | 中继失败重试与 DEAD；消费记录唯一（预留） |
| `OaMigrationIT` | Flyway 从空库到最新；V1/V2 校验 |

跨模块 API 替身模式：`@TestConfiguration` 内存替身实现 `ApprovalApi`、`FileApi`、`SchedulerApi`、`ParamApi`、`CacheApi`、`UserApi`、`OrgApi`（与 P1-3/P1-6 一致）。

### 6.3 架构断言

| 断言 | 内容 |
|---|---|
| A1 模块登记 | `com.eaio.oa` 根包 `@ApplicationModule` 与 P1-1 6.1 一致 |
| A2 错误码落段 | `OaErrorCode` 全部在 26000–26999，互不重号 |
| A3–A5 | 沿用 P1-1（`TenantCtxProvider` 接口性、装配例外、`internal` 不可跨模块） |
| A6 `api` 签名 | `com.eaio.oa.api` 不引用 `todo/schedule/meeting/doc/kb/message/event/support` 等实现包 |
| A7 依赖方向 | `oa` 只依赖 `iam/platform/audit/approval` 的 `api`；不引用 `portal`/`mdm`/`workflow` 实现；`platform`/`iam`/`audit` 不引用 `oa` |
| A8 表前缀 | Mapper/实体引用的表全部 `eaio_oa.` 前缀；无跨 Schema 关联/写；控制器方法带 `@PreAuthorize`；写接口声明幂等 |

### 6.4 安全测试

| 用例 | 预期 |
|---|---|
| 非成员读会话/发消息 | 26063 |
| 越权读/改/删他人日程 | 26015 |
| 越权读/下载/改权限他人 PRIVATE 文档 | 26046，列表不出现 |
| 越权读他人待办/完成他人待办 | 26005 |
| 非组织成员读 ORG 可见日程/文档 | 过滤不可见 |
| 知识库关键字含 `%_\` | 转义后按字面匹配，不扩大结果 |
| 会议室并发预定 | 仅 1 成功 |
| 文档上传超限/非法扩展名 | 26047 拒绝 |
| 消息正文超长/空 | 26066 |
| 公告/通讯录权限 | 分别由 platform/iam 权限校验（集成冒烟） |

### 6.5 性能测试

| 用例 | 目标 |
|---|---|
| 待办列表（500 自有待办 + 20 审批） | P95 < 300ms |
| 日历区间查询（1 年） | P95 < 500ms |
| 知识库检索（10 万文章，ILIKE） | P95 < 800ms（记录基线，P2 换 OpenSearch） |
| 消息列表（100 条） | P95 < 300ms |
| 50 并发同会议室预定 | 1 成功、49 冲突，无死锁 |

### 6.6 验收标准（FR → 验收）

| FR | 验收 |
|---|---|
| FR-OA-01 | 自有待办 + 审批待办合并展示与计数正确；完成/取消幂等；仅本人可见 |
| FR-OA-02 | 个人/团队日历、参与者响应、提醒生成待办；时间校验 |
| FR-OA-03 | 会议室预定无冲突超卖；取消释放；纪要草稿/发布可见 |
| FR-OA-04 | 公告入口指向 `/platform/notice`，发布/范围/置顶/已读走 platform 验收 |
| FR-OA-05 | 文档上传/版本/恢复/权限/下载正确；越权被拒；事件落 outbox |
| FR-OA-06 | 知识库/分类/文章状态机/检索/权限正确 |
| FR-OA-07 | 通讯录入口指向 `/iam/contact`，走 iam 验收 |
| FR-OA-08 | 单聊/群聊/发送/分页/未读/已读正确；非成员被拒 |

### 6.7 里程碑（M7–M9）

| 里程碑 | 交付 | 门禁 |
|---|---|---|
| M7 | 待办中心（含审批聚合）、日程、会议室/预定、纪要、文档、知识库、站内消息后端与迁移 V1–V2；`TodoApi`/`DocApi`/`KbApi`/`MessageApi` 冻结；审计切面 | 单测 + 迁移 IT + 会议并发 IT + 文档/知识库/消息 IT；`approval.api`、`platform.api`、`iam.api` 已冻结（M5） |
| M8 | 前端页面 `/oa/*`；公告/通讯录入口挂载；outbox 中继与提醒任务；性能基线 | 前端 lint/test/build；安全测试；性能基线 |
| M9 | 验收、文档收口、遗留登记 | A1–A8 全绿；6.6 全通过；7.6 登记 |

---

## 7. 附录

### 7.1 错误码（段 26000–26999）

| 码 | 常量 | 含义 | 触发 |
|---|---|---|---|
| 26001 | `TODO_NOT_FOUND` | 待办不存在 | 完成/取消定位不到 |
| 26002 | `TODO_SOURCE_DUPLICATE` | 待办来源重复 | 唯一键冲突（内部幂等，不直接抛） |
| 26003 | `TODO_STATUS_INVALID` | 待办状态不允许该操作 | 对 CANCELLED 完成、对 DONE 取消 |
| 26004 | `TODO_SOURCE_INVALID` | 待办来源非法 | `createExternal` 传非 PORTAL_HANDOVER/EXTERNAL 或用户不存在 |
| 26005 | `TODO_ACCESS_DENIED` | 无权访问待办 | 非本人/无系统上下文 |
| 26011 | `SCHEDULE_NOT_FOUND` | 日程不存在 | 详情/修改/删除定位不到 |
| 26012 | `SCHEDULE_TIME_INVALID` | 日程时间非法 | `end<=start` 或跨度超限 |
| 26013 | `SCHEDULE_STATUS_INVALID` | 日程状态不允许 | 对 CANCELLED 修改 |
| 26014 | `SCHEDULE_SOURCE_LOCKED` | 会议来源日程不可改时间 | 修改 `source_type=MEETING` 日程的时间 |
| 26015 | `SCHEDULE_ACCESS_DENIED` | 无权访问日程 | 非 owner/参与者/可见范围 |
| 26021 | `ROOM_NOT_FOUND` | 会议室不存在 | 预定/修改定位不到 |
| 26022 | `ROOM_CODE_DUPLICATE` | 会议室编码重复 | code 冲突 |
| 26023 | `ROOM_DISABLED` | 会议室已停用 | 对 DISABLED 会议室预定 |
| 26024 | `ROOM_BOOKING_CONFLICT` | 会议室时段冲突/占用 | 同时段已有 BOOKED 或 organizer 重叠 |
| 26025 | `BOOKING_NOT_FOUND` | 预定不存在 | 取消/详情定位不到 |
| 26026 | `BOOKING_TIME_INVALID` | 预定时段非法 | `end<=start`、超 24h |
| 26027 | `BOOKING_ATTENDEE_INVALID` | 参与者非法 | 用户不存在/超 200 人 |
| 26028 | `BOOKING_STATUS_INVALID` | 预定状态不允许 | 对 CANCELLED 取消/发布纪要 |
| 26029 | `MINUTES_NOT_FOUND` | 纪要不存在 | 发布/查询定位不到 |
| 26030 | `MINUTES_ALREADY_PUBLISHED` | 纪要已发布不可改 | 修改已发布纪要 |
| 26041 | `DOC_NOT_FOUND` | 文档不存在/不可见 | 定位不到或无权 |
| 26042 | `DOC_NAME_DUPLICATE` | 文档名重复 | 同 owner 同目录同名（P1 同 owner 同名） |
| 26043 | `DOC_VERSION_CONFLICT` | 文档版本冲突 | 乐观锁/版本号唯一冲突重试仍失败 |
| 26044 | `DOC_VERSION_NOT_FOUND` | 文档版本不存在 | 恢复版本定位不到 |
| 26045 | `DOC_PERMISSION_DUPLICATE` | 授权重复 | 同主体同权限重复授权 |
| 26046 | `DOC_ACCESS_DENIED` | 无文档权限 | 读/写/下载/改权限越权 |
| 26047 | `DOC_FILE_BIND_FAILED` | 文件上传/绑定失败 | FileApi 异常或类型/大小超限 |
| 26048 | `DOC_STATUS_INVALID` | 文档状态不允许 | 对 DELETED 操作 |
| 26051 | `KB_NOT_FOUND` | 知识库不存在 | 定位不到或不可见 |
| 26052 | `KB_CATEGORY_NOT_FOUND` | 分类不存在 | 定位不到 |
| 26053 | `KB_CATEGORY_HAS_CHILDREN` | 分类有子节点 | 删除非叶子分类 |
| 26054 | `KB_CATEGORY_HAS_ARTICLE` | 分类被文章引用 | 删除有文章的分类 |
| 26055 | `KB_ARTICLE_NOT_FOUND` | 文章不存在/不可见 | 定位不到 |
| 26056 | `KB_ARTICLE_STATUS_INVALID` | 文章状态不允许 | 非法状态迁移 |
| 26057 | `KB_ARTICLE_NOT_PUBLISHED` | 文章未发布不可读 | 非作者读 DRAFT |
| 26058 | `KB_SEARCH_QUERY_INVALID` | 检索条件非法 | 无关键字且无分类/kbId |
| 26059 | `KB_CATEGORY_NAME_DUPLICATE` | 分类名重复 | 同父级同名 |
| 26061 | `CHAT_CONVERSATION_NOT_FOUND` | 会话不存在 | 定位不到 |
| 26062 | `CHAT_GROUP_NAME_REQUIRED` | 群名必填 | 建群空名 |
| 26063 | `CHAT_NOT_MEMBER` | 非会话成员 | 读写会话 |
| 26064 | `CHAT_SINGLE_SELF_FORBIDDEN` | 不能与自己单聊 | 单聊双方相同 |
| 26065 | `CHAT_MEMBER_INVALID` | 成员非法 | 用户不存在/含 owner 外的重复/超 200 |
| 26066 | `CHAT_MESSAGE_TOO_LONG` | 消息过长/为空 | content 空或 >2000 |
| 26071 | `OUTBOX_EVENT_INVALID` | 事件载荷非法 | 事件字段缺失/序列化失败 |

### 7.2 权限点（38 个）

| 模块 | 权限点 | 说明 |
|---|---|---|
| 待办 | `oa:todo:list`、`oa:todo:create`、`oa:todo:complete`、`oa:todo:cancel` | 4 |
| 日程 | `oa:schedule:list`、`oa:schedule:create`、`oa:schedule:edit`、`oa:schedule:delete`、`oa:schedule:respond` | 5 |
| 会议 | `oa:meetingRoom:list`、`oa:meetingRoom:create`、`oa:meetingRoom:edit`、`oa:meetingRoom:delete`、`oa:meeting:list`、`oa:meeting:book`、`oa:meeting:cancel`、`oa:meeting:minutes` | 8 |
| 文档 | `oa:doc:list`、`oa:doc:read`、`oa:doc:create`、`oa:doc:edit`、`oa:doc:upload`、`oa:doc:permission`、`oa:doc:download`、`oa:doc:delete` | 8 |
| 知识库 | `oa:kb:list`、`oa:kb:create`、`oa:kb:edit`、`oa:kbArticle:list`、`oa:kbArticle:read`、`oa:kbArticle:create`、`oa:kbArticle:edit`、`oa:kbArticle:publish`、`oa:kbArticle:archive`、`oa:kbArticle:delete` | 10 |
| 消息 | `oa:message:list`、`oa:message:send`、`oa:message:group` | 3 |
| 合计 | | 38 |

> 上表合计 **38** 个（4+5+8+8+10+3）；公告权限归 `platform:notice:*`，通讯录权限归 `iam:contact:*`，不计入 oa。

### 7.3 配置项

| 键 | 默认 | 说明 |
|---|---|---|
| `eaio.oa.todo.approval-preview-limit` | 20 | 待办合并时审批待办预览条数（≤50） |
| `eaio.oa.todo.retention-days` | 90 | 终态自有待办清理保留天数 |
| `eaio.oa.schedule.default-reminder-minutes` | 15 | 日程默认提醒提前分钟 |
| `eaio.oa.schedule.reminder-interval-seconds` | 300 | 提醒任务间隔（若用 Spring 兜底） |
| `eaio.oa.doc.max-versions` | 50 | 每文档保留版本数 |
| `eaio.oa.doc.max-file-size-mb` | 50 | 单文件上限 |
| `eaio.oa.doc.allowed-extensions` | pdf,doc,docx,xls,xlsx,ppt,pptx,txt,md,png,jpg,jpeg,zip | 上传扩展名白名单 |
| `eaio.oa.kb.search-max-results` | 50 | 检索分页上限 |
| `eaio.oa.chat.max-message-length` | 2000 | 消息最大长度 |
| `eaio.oa.chat.retention-days` | 730 | 聊天消息保留天数（预留） |
| `eaio.oa.outbox.relay-interval-seconds` | 10 | outbox 中继间隔 |
| `eaio.oa.outbox.max-attempts` | 5 | 中继最大重试次数 |

### 7.4 依赖关系与上游缺口

| 项 | 状态 | 说明 |
|---|---|---|
| `platform.NoticeApi` | 已有（P1-3） | FR-OA-04 复用，无缺口 |
| `platform.FileApi` | 已有（P1-3） | 文档文件存储与绑定；`bizType=oa:doc` |
| `platform.SchedulerApi` | 已有（P1-3） | 注册提醒/中继/清理任务；若仅支持手动 register 则在启动时注册 |
| `platform.ParamApi`/`CacheApi` | 已有（P1-3） | 参数与 Redis 锁 |
| `iam.UserApi`/`OrgApi`/`PermissionApi` | 已有（P1-4） | 参与者/组织/权限 |
| `iam.DirectoryApi` | P1-6 建议 M5 落地 | oa 通讯录复用 iam 页面，不直接依赖 DirectoryApi；无需缺口 |
| `approval.ApprovalApi.getPending` | 已有（P1-6） | 待办聚合；仅取前 20 条，若需全量分页需 approval 提供按状态计数/查询（见 7.6） |
| `ai` 订阅 `DocUploadedEvent` | P2 | P1 事件落库并标记 PUBLISHED，无订阅者不算失败 |
| `FileApi.getUrl` 返回临时 URL 的时效 | 待 P1-3 实现核对 | 若返回流式内容则 Download 代理下载；契约以 P1-3 为准 |
| 文件上传大小限制 | 待 platform 配置核对 | oa 前端/后端双重校验，platform 限制以 P1-3 为准 |

### 7.5 修订记录

| 版本 | 日期 | 修订 |
|---|---|---|
| V1.0 | 2026-12-21 | 初版：M7–M9 全量设计 |
| V1.1 | 2026-12-30 | 实现收口记录：分页字段统一 `pageNum/pageSize`；V18 种子公告入口使用 `platform:notice:list`（V18 幂等补齐 MENU 行），通讯录入口复用既有 `iam:contact:list`（`/iam/contact`），两者均不计入 oa 的 38 个权限点；`DocUploadedEvent` 的 `occurredAt` 位于末位并登记在 ArchitectureTest 事件白名单；文档版本冲突按乐观锁重读重试 1 次后返回 26043；其余实现口径与 4.x/5.x 一致，7.6 遗留项不变 |
| V1.2 | 2026-12-31 | 5.1 权限表修正：`/api/oa/message/GetOrCreateSingle` 按 `MessageController` 实现改为 `oa:message:send`（原记 `oa:message:list`）；其余实现口径与 7.6 遗留项不变 |

### 7.6 遗留项（P1 不做/登记）

1. 待办聚合仅合并审批前 20 条，超出部分不展示（升级：approval 提供按用户/状态分页与计数查询后全量合并）。
2. 文档在线预览转换（Office→PDF/图片）、水印、协同编辑、文件夹树（`folder_id` 预留 0）。
3. 文档 `ROLE` 授权类型仅存不判定；`ORG` 授权仅主组织精确匹配（升级：接 `DataScopeApi` 组织子树）。
4. 文档版本超过 50 个仅清理记录、不删文件（升级：联动 `FileApi.del` 清理无引用文件）。
5. 知识库 OpenSearch 索引、AI 问答/RAG 联动、Markdown 富文本渲染（P1 纯文本+换行）。
6. 站内消息 WebSocket 实时推送、文件消息、撤回/编辑、群改名/踢人、@提醒。
7. 日程重复规则（RRULE）、跨时区提醒、日历订阅（iCal）、会议改期、行动项自动生成待办。
8. 会议纪要审批流、会议室审批、会议室数据权限细粒度（P1 按组织过滤）。
9. 公告独立待办/未读聚合、通讯录独立实现（已复用 platform/iam）。
10. 聊天消息/outbox 历史清理任务（保留策略已定义，清理任务延后）。
11. 跨进程事件投递（P1 进程内事件 + outbox 落库；P2 接 MQ/事件表轮询供 ai 消费）。
