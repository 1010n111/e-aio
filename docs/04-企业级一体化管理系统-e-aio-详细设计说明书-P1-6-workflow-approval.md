---
title: 企业级一体化管理系统详细设计说明书 · 第 P1 册（分册六）· workflow + approval（工作流引擎与统一审批中心）
type: 详细设计说明书（DD）· 分册
phase: 详细设计（P1）
version: V1.0
status: 待评审
date: 2026-12-21
tags:
  - e-aio
  - DD
  - P1
  - workflow
  - approval
  - Flowable
  - BPMN
  - 审批中心
aliases:
  - e-aio DD P1 workflow
  - e-aio DD P1 approval
  - 详细设计说明书 P1 workflow + approval
  - 工作流与统一审批中心详细设计
related:
  - "[[04-企业级一体化管理系统-e-aio-详细设计说明书]]"
  - "[[04-企业级一体化管理系统-e-aio-详细设计说明书-P0-工程地基]]"
  - "[[04-企业级一体化管理系统-e-aio-详细设计说明书-P1-1-批次总册]]"
  - "[[04-企业级一体化管理系统-e-aio-详细设计说明书-P1-2-平台底座]]"
  - "[[04-企业级一体化管理系统-e-aio-详细设计说明书-P1-4-iam]]"
  - "[[04-企业级一体化管理系统-e-aio-详细设计说明书-P1-5-audit]]"
  - "[[03-企业级一体化管理系统-e-aio-概要设计说明书]]"
  - "[[02-企业级一体化管理系统-e-aio-软件需求规格说明书]]"
---

# 企业级一体化管理系统（e-aio）详细设计说明书 · 第 P1 册（分册六）· workflow + approval（工作流引擎与统一审批中心）

> **项目名称**：企业级一体化管理系统（e-aio）
> **项目定位**：通用能力大一统 + 业务逻辑按企业定制的企业级开源系统
> **编制依据**：GB/T 8567-2006《计算机软件文档编制规范》、GB/T 9385-2008《计算机软件需求规格说明规范》
> **上游文档**：[[01-企业级一体化管理系统-e-aio-可行性研究报告|01-可行性研究报告]]、[[02-企业级一体化管理系统-e-aio-软件需求规格说明书|02-软件需求规格说明书（SRS）]]、[[03-企业级一体化管理系统-e-aio-概要设计说明书|03-概要设计说明书（HLD）]]、[[04-企业级一体化管理系统-e-aio-详细设计说明书-P0-工程地基|04-DD 第 P0 册 · 工程地基]]、[[04-企业级一体化管理系统-e-aio-详细设计说明书-P1-1-批次总册|04-DD P1 册 · 批次总册]]、[[04-企业级一体化管理系统-e-aio-详细设计说明书-P1-2-平台底座|04-DD P1 册 · 平台底座]]、[[04-企业级一体化管理系统-e-aio-详细设计说明书-P1-4-iam|04-DD P1 册 · iam]]、[[04-企业级一体化管理系统-e-aio-详细设计说明书-P1-5-audit|04-DD P1 册 · audit]]
> **版本**：V1.0（M5–M8 全量设计；M8 收口项见 6.7 与 7.6）
> **日期**：2026-12-21
> **分册归属**：本文档为详细设计说明书 **第 P1 册（分册六）· workflow + approval**，覆盖 HLD 13.2 开发队列 **顺序 6**（workflow 工作流引擎 + approval 统一审批中心，M5–M8）。

---

## 核心结论（执行摘要）

| 设计主题 | 关键决策 | 落点 |
|---|---|---|
| 引擎选型 | **Flowable 7.1.x 内嵌模式**（同库、同事务、同 Schema），关闭其 auto-DDL 与异步执行器，表结构由 Flyway 管理 | 2.4.1、4.4 |
| 两模块分工 | `workflow` = 引擎/定义/实例/任务/动态表单；`approval` = 统一审批中心/分级规则/审批记录。**approval 编译期依赖 workflow.api，workflow 永不依赖 approval** | 2.1、2.4 |
| 流程定义 | BPMN 2.0 子集（开始/用户任务/排他网关/并行网关/单层嵌入式子流程/结束）；**草稿可改、发布不可变、按版本冻结**；发布时校验并投影节点/条件/表单绑定 | 3.1、3.2 |
| 条件分支 | **不使用 Flowable JUEL 承载业务条件**：结构化 `condition_json` 由本模块 `ConditionEvaluator` 求值，Flowable 只消费生成好的 `__cond_<gwKey>=<targetKey>` 等值表达式，杜绝表达式注入 | 3.3 |
| 审批人解析 | 五种策略 `INITIATOR / ORG_MANAGER / USER / ROLE / POSITION_LEVEL`；跨组织按 `OrgApi` 向上取负责人；**跨公司审批授权**调 iam 的显式授权（`APPROVAL_CROSS_ORG`，business_id 粒度） | 3.4、3.4.4 |
| 会签/或签 | 会签 `ALL`（全部同意才通过，任一驳回即驳回）；或签 `ANY`（任一完成即通过并取消其余任务）；均以 Flowable 多实例 + 本地任务表双写 | 3.5 |
| 驳回/撤回/终止 | **驳回 = 终止当前实例（结果 `REJECTED`），不提供退回上一节点**（P2 扩展）；撤回仅发起人、且无任务已完成时允许；终止由管理员触发 | 3.6 |
| 动态表单 | 模板 = JSON Schema（数据契约）+ uiSchema（布局）；**白名单校验器子集**（type/required/enum/range/pattern/长度）；表单数据按节点快照，提交时做服务端校验并写入流程变量 | 3.7 |
| 统一审批中心 | 聚合全部 `source=APPROVAL` 实例的待办/已办/我发起/详情/时间线；**分级审批规则**（金额/职级/公司）按优先级匹配到目标流程定义；审批记录**只追加** | 3.8、3.9 |
| 事件与回写 | 本地事务内写 `event_outbox`；发布 `ApprovalCompletedEvent`（approval）与 `ProcessCompletedEvent`（workflow）；消费方按 `event_id` 幂等；**业务回写只认 approval 事件** | 3.10、5.4 |
| 超时与提醒 | 节点级 `timeoutSeconds` + `timeoutAction`（`REMIND`/`ESCALATE`），`@Scheduled` 每分钟扫描 + ShedLock；提醒经 platform `NoticeApi` 投递 | 3.11 |
| 安全与审计 | BPMN XML 安全解析（禁 DTD/外部实体）；全部写操作 `@PreAuthorize` + 数据归属校验；`@AuditLog` 记录定义发布/实例操作/任务操作/规则变更；租户上下文由 platform 过滤器注入 | 3.12、3.13 |
| 上游缺口（M5 门禁） | iam 需增补 `AccessGrantApi` 与 `DirectoryApi`（按角色/职级查人、查用户职级）；Flowable 与 Spring Boot 4.1 兼容性须在 M5 先做 spike | 5.3.3、6.7、7.6 |

**验收锚点（本册承诺）**：A1 流程定义发布→发起→审批→完成回写闭环（含条件分支、会签、或签、跨组织、超时提醒）；A2 审批中心聚合待办与时间线回放正确；A3 分级规则按金额/职级/公司命中正确；A4 驳回/撤回/终止状态与事件一致；A5 重复提交与并发审批不产生重复副作用；A6 跨公司授权按 business_id 收敛且过期回收；A7 架构测试（A1–A7）与依赖方向断言通过；A8 关键路径性能达标（6.5）。

---

## 1. 引言

### 1.1 目的与范围

本册给出 e-aio 工作流引擎（`workflow`）与统一审批中心（`approval`）的详细设计，覆盖 SRS `FR-WF-01…09` 与 `FR-APR-01…07`，对应 HLD 13.2 开发队列顺序 6（M5–M8）。内容含模块边界、流程定义/实例/任务/表单模型、审批规则与记录、事件回写、DDL、冻结接口契约、测试与验收。

**不在本册范围**：业务单据自身状态机（各业务模块）；电子签章；移动端原生 App（P2）；流程设计器前端实现细节另见前端分册；iam/audit/platform 内部实现（只引用其冻结契约）。

### 1.2 上游约束与追溯

| 上游 | 约束 |
|---|---|
| HLD 5.4 | Flowable 内嵌（同库同事务）；`ProcessApi/TaskApi/FormApi/ApprovalApi`；发布 `ApprovalCompletedEvent` |
| HLD 4.1.3 | 实体：流程定义/节点配置/条件规则/流程实例/任务/审批记录/表单模板/表单数据/表单绑定 |
| P1-1 批次总册 | 顺序 6；模块 `workflow`（Schema `eaio_workflow`，错误码 23000–23999）与 `approval`（Schema `eaio_approval`，错误码 24000–24999）；M5 先冻结 `workflow.api` 再冻结 `approval.api`；迁移目录 `db/migration/workflow`、`db/migration/approval` |
| P1-4 iam | `OrgApi/UserApi/EmployeeApi/RoleApi/PermissionApi/DataScopeApi/SoDCheckApi/TenantCtxProvider`；跨公司审批 `access_grant(APPROVAL_CROSS_ORG)`；SoD 审批人校验 |
| P1-3 platform | `NoticeApi/NotifyTemplateApi/FileApi/SchedulerApi`；幂等与 `Result<T>` 约定 |
| P1-5 audit | `@AuditLog` 注解与 `AuditAction`；写操作审计 |
| P1-2/P0 | 统一列、显式 Schema、Flyway、模块事件 Outbox、架构测试 A1–A7 |

### 1.3 术语

| 术语 | 含义 |
|---|---|
| 流程定义（definition） | 一条 BPMN 模型的一个不可变版本；`def_key` 相同、`def_version` 递增 |
| 流程实例（instance） | 一次具体业务单据的流转；与 `biz_type + biz_id` 绑定 |
| 任务（task） | 某个用户待处理的节点工作项；会签/或签产生多条任务 |
| 节点（node） | 流程中的用户任务/网关/子流程/起止节点，发布时投影到 `process_node` |
| 表单模板（form_template） | 版本化 JSON Schema + uiSchema |
| 审批记录（approval_record） | 审批中心侧只追加的操作流水（提交/同意/驳回/转办/加签/撤回/终止/催办） |
| 分级审批规则（approval_rule） | 按 `biz_type + 条件（金额/职级/组织）+ 优先级` 选择目标流程定义 |
| 跨公司审批授权 | 审批人与单据不同组织时，授予其仅该 `business_id` 的数据可见性（iam `access_grant`） |
| SoD | 职责分离：同一用户不得同时持有冲突权限；审批人指定前做校验 |

### 1.4 读者

后端开发（workflow/approval/各业务模块）、前端开发（审批中心与流程设计器）、测试、运维、架构评审。

### 1.5 追溯矩阵（FR → 设计点）

| FR | 优先级 | 设计点 |
|---|---|---|
| FR-WF-01 可视化流程设计 | P0 | 3.1、3.2、3.3 |
| FR-WF-02 流程实例管理 | P0 | 3.5、3.6 |
| FR-WF-03 任务操作 | P0 | 3.5、3.6、3.11 |
| FR-WF-04 超时升级与提醒 | P1 | 3.11 |
| FR-WF-05 动态表单绑定 | P0 | 3.7 |
| FR-WF-06 审批结果回写业务单据 | P0 | 3.10、5.4 |
| FR-WF-07 跨组织流转 | P0 | 3.4、3.4.4 |
| FR-WF-08 流程版本管理 | P1 | 3.2 |
| FR-WF-09 流程审计 | P0 | 3.13 |
| FR-APR-01 统一审批中心 | P0 | 3.8 |
| FR-APR-02 分级审批规则 | P0 | 3.9 |
| FR-APR-03 动态表单渲染 | P0 | 3.7、3.8 |
| FR-APR-04 意见/附件/加签转签 | P0 | 3.6、3.8 |
| FR-APR-05 时效统计与超时提醒 | P1 | 3.11、3.8 |
| FR-APR-06 审批历史与回放 | P1 | 3.8.4 |
| FR-APR-07 移动端审批 | P1 | 6.6（同一 REST 契约；页面适配另册） |

---

## 2. 总体设计

### 2.1 模块定位与职责边界

| 模块 | 职责 | 不负责 |
|---|---|---|
| `workflow` | BPMN 定义管理/校验/版本；流程实例生命周期（发起/挂起/恢复/终止/撤回）；任务生成/完成/转办/加签/催办；审批人解析；条件求值；动态表单模板与数据；超时扫描；`ProcessCompletedEvent` | 审批中心聚合与分级规则；业务单据状态 |
| `approval` | 统一审批中心（待办/已办/我发起/详情/时间线）；分级审批规则；审批记录（只追加）；审批动作编排（记录 + 调 `TaskApi`）；审批时效统计；`ApprovalCompletedEvent` | 引擎调度与流程实例状态机（委托 workflow） |
| 业务模块 | 提供 `bizType/bizId` 与资源标识；订阅 `ApprovalCompletedEvent` 推进自身单据状态；按需调用 `ProcessApi` 发起非审批流程 | 流程引擎内部表 |

**依赖方向（编译期，由 ArchUnit A1–A7 断言）**：

```
业务模块 ──► approval.api（提交/查询/规则/事件）
业务模块 ──► workflow.api（仅非审批类通用流程）
approval ──► workflow.api + iam.api + platform.api + audit.api
workflow ──► iam.api + platform.api + audit.api
workflow  ──✗ approval（任何形式）
```
运行期：同进程内方法调用；跨模块只经 `api` 包接口与事件，不跨 Schema 写库（只读关联同样禁止）。

### 2.2 能力清单与 FR 对照

见 1.5。补充能力点：定义导入/导出（BPMN XML + 表单引用）、定义差异查看（版本对比，P1 只返回节点清单差异）、待办数量角标、审批统计（按定义/组织/时间段）。

### 2.3 分包结构

```
com.eaio.workflow
├── api/                       @NamedInterface("api")
│   ├── ProcessApi  TaskApi  FormApi
│   ├── dto/  ProcessStartCmd ProcessInstanceDTO ProcessInstanceQuery
│   │         TaskDTO TaskQuery TaskCompleteCmd TaskCompleteResult
│   │         TaskTransferCmd TaskAddSignCmd TaskStatsQuery TaskStatsDTO
│   │         FormTemplateDTO FormTemplateSaveCmd FormDataDTO FormDataSaveCmd
│   │         FormValidationResult FormFieldError FormTemplateQuery
│   │         DefinitionSaveCmd DefinitionDiffDTO OutboxEventDTO OutboxEventQuery 等（全量见 5.2）
│   └── events/  ProcessCompletedEvent
├── application/
│   ├── definition/ DefinitionService DefinitionProjectionService ConditionEvaluator
│   ├── instance/   ProcessService InstanceActionService AssigneeResolver
│   ├── task/       TaskService TaskActionService TaskQueryService TaskStatsService
│   ├── form/       FormTemplateService FormDataService FormValidator
│   ├── event/      WorkflowEventPublisher OutboxRelay EventRetryService
│   └── timeout/    TimeoutScanService
├── domain/         实体/枚举/值对象/仓储接口（ProcessDefinition ProcessInstance ProcessTask ProcessAction FormTemplate FormData ProcessNode ProcessCondition ProcessFormBinding OutboxEvent）
├── infrastructure/
│   ├── flowable/   FlowableEngineConfig FlowableDeploymentService FlowableTaskAdapter
│   │               BpmnValidator BpmnConditionInjector FlowableEventListener
│   ├── persistence/ mapper/* + MetaObjectHandler
│   ├── web/        DefinitionController InstanceController TaskController FormController EventController
│   ├── scheduler/  WorkflowSchedules
│   └── integration/ IamDirectoryAdapter IamAccessGrantAdapter IamSodAdapter PlatformNoticeAdapter PlatformFileAdapter

com.eaio.approval
├── api/            ApprovalApi + dto/（全量见 5.2）+ events/ApprovalCompletedEvent
├── application/    ApprovalService ApprovalActionService ApprovalCenterService
│                   ApprovalRuleService ApprovalRuleMatcher ApprovalRecordService
│                   ApprovalTimelineService ApprovalStatsService ApprovalEventPublisher
│                   OutboxRelay EventRetryService
├── domain/         ApprovalRule ApprovalRecord OutboxEvent 等
└── infrastructure/ persistence/ web/ scheduler/ integration/
```

### 2.4 引擎与依赖

#### 2.4.1 Flowable 内嵌模式（关键选型）

- 依赖：`org.flowable:flowable-spring-boot-starter-process`（7.1.x，版本在 M5 spike 后锁定；**必须**验证与 Spring Boot 4.1.x / Java 21 兼容，否则降级为 `flowable-engine` + `flowable-spring` 手工装配，不改变本册其余设计）。
- 同一数据源、同一 Schema `eaio_workflow`；Flowable 表前缀保持默认 `ACT_`（Flyway 建表）；**关闭** `flowable.database-schema-update`（设为 `false`）、关闭 async executor（`flowable.process.async-executor-activate=false`）、关闭事件注册表与 IDM（`flowable.idm.enabled=false`，用户体系由 iam 提供）。
- 事务：业务写与引擎调用同一本地事务（`@Transactional`）；引擎异常映射为 `23020 WF_FLOWABLE_ERROR`。
- 引擎只做"状态机执行器"：流程定义部署、实例启动、任务创建/完成/转办/加签（多实例）、网关路由、实例状态变更；**审批人、条件、表单、超时、记录、通知全部在本地表/本地代码**，避免把业务规则写进 BPMN 表达式。

#### 2.4.2 依赖与契约

| 依赖 | 用途 | 契约 |
|---|---|---|
| iam | 组织/用户/角色/职级查询、数据权限、SoD 校验、显式授权 | 5.3.3（含需增补的 `AccessGrantApi`/`DirectoryApi`） |
| platform | 通知、附件元数据、幂等、统一响应 | `NoticeApi`、`FileApi` |
| audit | 操作审计 | `@AuditLog` |
| 业务模块 | 发起审批/查询、消费完成事件 | `ApprovalApi`/`ProcessApi`/事件 |

### 2.5 主链路总览

```
业务模块：校验单据 → ApprovalApi.submit(bizType, bizId, ...)
   │
   ▼ approval：匹配规则（金额/职级/公司）→ 选目标 defKey
   │   ProcessApi.start(source=APPROVAL) ──► workflow：
   │       部署版本 → Flowable startProcessInstance → 解析 START 表单数据 → 首节点任务
   │       解析审批人（ORG_MANAGER/ROLE/...）→ 跨组织授权 → SoD 过滤 → 写 process_task
   │       写 process_action(START) + event_outbox(ProcessCompletedEvent 仅完成时)
   │   approval 写 approval_record(SUBMIT) + event_outbox(ApprovalCompletedEvent 仅完成时)
   ▼ 审批人：ApprovalApi.approve/reject/transfer/addSign
   │   approval 写 approval_record(APPROVE/...) → TaskApi.complete/transfer/addSign
   │   workflow：Flowable 完成任务 → 网关求值 → 下一节点任务或结束
   │   结束时：instance=COMPLETED(result=APPROVED/REJECTED) → ProcessCompletedEvent
   ▼ approval 监听 ProcessCompletedEvent(source=APPROVAL)
   │   写收口记录（终止场景）+ ApprovalCompletedEvent → outbox
   ▼ 业务模块监听 ApprovalCompletedEvent → 按 event_id 幂等推进单据状态
```

### 2.6 非目标（P1 不做，登记 7.6）

- 退回上一节点/任意节点（P2 作为"驳回策略"扩展）；并行网关复杂编排（仅支持标准 fork/join）；多层嵌套子流程与 CallActivity（发布时拒绝）；动态增减审批人（除加签外）；流程委托/代理；流程归档与历史迁移（P2）；移动端原生页面（P2）。

### 2.7 状态机总览

```
流程实例：RUNNING ──完成(全部通过)──► COMPLETED(result=APPROVED)
            │──任一驳回──► TERMINATED(result=REJECTED)  (驳回=终止)
            │──管理员终止──► TERMINATED(result=NULL)
            │──发起人撤回──► WITHDRAWN
            │──挂起──► SUSPENDED ──恢复──► RUNNING
任务：PENDING ──同意/驳回──► COMPLETED(action=APPROVE/REJECT)
        │──转办/超时升级──► 仍 PENDING，assignee 变更（action=TRANSFER/ESCALATE）
        │──或签被抢/实例终止/撤回──► CANCELLED(action=CANCEL)
        └──加签──► 新增 PENDING 任务（原任务保持）
```

---

## 3. 详细设计

### 3.1 流程定义模型（BPMN 2.0 子集）

**支持元素（发布时校验，其余一律拒绝）**：`startEvent`（恰好 1 个）、`userTask`、`exclusiveGateway`、`parallelGateway`、`subProcess`（嵌入式，**最多 1 层嵌套**，内部仅允许 `userTask`/`exclusiveGateway`/`parallelGateway`/`endEvent`）、`endEvent`（≥1）、`sequenceFlow`。**拒绝**：`serviceTask/scriptTask/callActivity/receiveTask/timerEvent/boundaryEvent/signalEvent/messageEvent/eventBasedGateway`、多层嵌套子流程、环（非网关回边）。

**扩展元素（命名空间 `xmlns:eaio="http://eaio.io/schema/workflow"`，写在 `userTask/extensionElements` 内）**：

```xml
<extensionElements>
  <eaio:assignee type="ORG_MANAGER" config="{&quot;levelsUp&quot;:1}"/>
  <eaio:multiInstance mode="ALL"/>
  <eaio:form templateKey="expense_form"/>
  <eaio:timeout seconds="86400" action="REMIND" remindIntervalSeconds="3600"/>
  <eaio:sod permissionCode="finance:payment:approve"/>
</extensionElements>
```

| 扩展 | 必填 | 取值 | 说明 |
|---|---|---|---|
| `assignee` | 是（userTask） | `type` ∈ `INITIATOR/ORG_MANAGER/USER/ROLE/POSITION_LEVEL`；`config` JSON | 见 3.4 |
| `multiInstance` | 否（默认 `NONE`） | `NONE/ALL/ANY` | 会签/或签，**在本地任务层实现**（3.6.2），不注入 Flowable 多实例 |
| `form` | 否 | `templateKey` | 节点绑定表单模板；发布时解析为 `form_template_id`（最新 `PUBLISHED` 版本）快照 |
| `timeout` | 否 | `seconds`(≥60)、`action` ∈ `REMIND/ESCALATE`、`remindIntervalSeconds`(≥60，`REMIND` 必填) | 见 3.11 |
| `sod` | 否 | `permissionCode` | 审批人指定前做 SoD 校验（3.4.3） |

**条件分支写法（`exclusiveGateway` 出边）**：不使用 JUEL，设计器把结构化条件写入扩展：

```xml
<sequenceFlow id="flow_to_finance" sourceRef="gw_amount" targetRef="task_finance">
  <extensionElements>
    <eaio:condition>{"all":[{"field":"amount","op":"GE","value":50000}]}</eaio:condition>
  </extensionElements>
</sequenceFlow>
```
网关 `default="flow_to_manager"` 指定默认分支；**必须**有默认分支或覆盖全部取值的条件，否则发布校验失败（`23018`）。变量字段须在定义 `variable_schema`（JSON Schema）中声明，类型必须与比较符匹配。

**发布时的投影**：解析 BPMN（namespace-aware DOM，**禁用 DTD/外部实体**、限 512 KB）→ 写 `process_node`（含 `parent_node_key`、`sort_order`）、`process_condition`（`condition_json` 原文 + `expr_text` 生成值）、`process_form_binding`；同时生成部署用 XML：把每个排他网关出边的 `conditionExpression` 替换为 `${__cond_<gwKey> == '<targetKey>'}`，并保留 `default` 属性。原 BPMN（含结构化条件）存 `process_definition.bpmn_xml` 供设计器回显；Flowable 只看到生成的等值表达式，**业务值永不进入表达式字符串**。

**图校验**：所有 `userTask` 从 `startEvent` 可达且可到 `endEvent`；`sequenceFlow` 端点存在；id 全局唯一；排他网关出边 ≥2、并行网关入/出边 ≥1；子流程内有结束节点；`variable_schema` 为合法 JSON Schema 且 `properties` 与条件字段一致。

### 3.2 流程定义生命周期与版本管理

```
DRAFT ──发布──► PUBLISHED ──停用──► SUSPENDED ──启用──► PUBLISHED
  │                 │                    │
  └─删除(软删)       └──────归档─────────┴──► ARCHIVED（终态）
```

| 动作 | 规则 | 错误码 |
|---|---|---|
| 新建草稿 | `def_key` 合法（同一 `def_key` 允许多版本）；`def_version = max(version)+1`（并发冲突 `23004`）；`category` ∈ `GENERIC/APPROVAL` | 23004 |
| 保存草稿 | 仅 `DRAFT` 可改（BPMN、名称、变量 Schema、`bizResourceCode`、`sodPermissionCode`） | 23002 |
| 发布 | 校验 3.1 全部规则 + 表单绑定模板必须存在且 `PUBLISHED`；写投影表；Flowable `deployment`（名称 `{defKey}:{version}`）；状态 `PUBLISHED`、`flowable_def_id`；**不可再改** | 23003/23015/23018 |
| 复制为新版本 | 基于任意版本生成 `DRAFT`（`def_version+1`），不复制运行实例 | — |
| 停用/启用 | 停用后禁止新发起（`23002`），**运行中实例不受影响**；启用恢复 | 23002 |
| 归档 | 终态，禁止新发起与再启用；运行中实例继续走完；历史可查 | 23002 |
| 删除 | 仅 `DRAFT` 软删 | 23002 |

**发起选版**：`ProcessStartCmd.defVersion` 为空 → 取该 `def_key` 下 `status=PUBLISHED` 的最大 `def_version`；显式指定则必须 `PUBLISHED`。实例冻结 `def_key + def_version + definition_id`，旧版本实例始终按其版本的投影表与 Flowable 部署运行。**版本对比**：`GetVersions` 返回版本清单；`DiffVersions` 返回节点/绑定/条件集合差异（P1 最小实现）。

### 3.3 变量与条件求值

**变量来源**：内置变量（`initiatorId/orgId/bizType/bizId`）、发起入参 `variables`、`START` 表单数据（扁平化后覆盖同名变量）、任务节点表单数据（提交时合并，同名覆盖）。变量类型：标量（string/number/boolean/null）或标量数组；**类型变化拒绝**（`23019`）。变量写入 Flowable 实例变量，供运行期与历史查询；同时 `form_data` 保存表单快照。

**条件模型**：

```json
{"all":[{"field":"amount","op":"GE","value":50000},{"field":"applicantLevel","op":"IN","value":[3,4]}]}
```
- 组合：`all`/`any`（可嵌套，深度 ≤3）；叶子 `{field, op, value}`。
- `op`：`EQ/NE/GT/GE/LT/LE/IN/NOT_IN/CONTAINS/IS_NULL/NOT_NULL/BETWEEN`（`BETWEEN` 的 value 为 `[lo,hi]`）。
- 缺失变量：`IS_NULL` 为真，其余为假；数值比较要求两侧均为数字，否则求值为假并记 WARN；字符串比较区分大小写。
- 求值器 `ConditionEvaluator` 纯函数、无 IO，单测覆盖全部算符与组合。

**网关路由算法**（`GatewayRouter`）：从当前节点沿出边做图遍历（跳过已走过的并行分支，按 `sort_order` 顺序）：
1. 遇到排他网关：按 `sort_order` 求值 `process_condition`，取首个为真者；都不为真走默认边；生成变量 `__cond_<gwKey>=<targetKey>`。
2. 遇到并行网关：记录分支集合继续遍历（不生成变量）。
3. 遇到用户任务/结束节点：停止该分支。
在调用 Flowable `startProcessInstance` / `taskService.complete` **之前**把本轮生成的所有 `__cond_*` 写入实例变量（同事务），Flowable 执行时按等值表达式确定路由。**约束**：条件只能依赖变量（不依赖外部实时查询），变量在动作前已落定。

### 3.4 审批人解析与跨组织流转

#### 3.4.1 策略

`AssigneeResolver.resolve(def, node, instance)` 返回去重后的候选用户 ID 列表（保持顺序）：

| 类型 | 配置 | 解析规则 |
|---|---|---|
| `INITIATOR` | `{}` | `[initiatorId]` |
| `ORG_MANAGER` | `{"levelsUp":1}` | 从实例 `org_id` 向上走 `levelsUp-1` 级得基准组织，取 `OrgApi.get(基准).managerUserId`；为空/用户停用则继续向上直至根；仍无 → 无候选。levelsUp ∈ 1..6 |
| `USER` | `{"userIds":[1,2]}` | 固定用户列表（过滤停用） |
| `ROLE` | `{"roleCode":"FINANCE_MANAGER","orgScope":"ORG"}` | 调 iam `DirectoryApi.listUserIdsByRole(roleCode, orgId, includeChildren)`；`orgScope` ∈ `ORG/ORG_SUBTREE/GROUP`（`GROUP` 传根组织且 includeChildren=true） |
| `POSITION_LEVEL` | `{"minLevel":3,"orgScope":"ORG_SUBTREE"}` | 调 iam `DirectoryApi.listUserIdsByPositionLevel(orgId, includeChildren, minLevel)` |

候选过滤：用户必须 `ACTIVE`；去重保序；空候选 → `23012 WF_NO_ELIGIBLE_APPROVER`。

#### 3.4.2 审批人解析时机

节点进入时解析并**落本地任务**（每个候选一条 `process_task`，共享同一 `flowable_task_id`）。解析结果写入 `process_action.detail`（`assigneeType/candidates/excluded`）。同一节点不会二次解析（转办/加签除外，见 3.6）。

#### 3.4.3 SoD 过滤

节点配置 `eaio:sod permissionCode` 时，对每个候选调用 `SoDCheckApi.check(userId, [permissionCode])`；未通过者剔除并记入 `detail.excluded`；全部被剔除 → `23013 WF_SOD_CONFLICT`；未配置 `permissionCode` 不校验。转办/加签目标同样校验，冲突 → `23013`。

#### 3.4.4 跨公司审批授权（对接 iam `access_grant`）

- 触发：候选用户的组织 ≠ 实例 `org_id`（用户主组织由 `DirectoryApi.getUserPrimaryOrgId(userId)` 取）时，需要该用户能看到这张单据。
- 前提：定义必须配置 `bizResourceCode`（单据资源码，如 `finance:payment`）；未配置且出现跨组织候选 → `23026 WF_BIZ_RESOURCE_REQUIRED`（发布时若节点可能跨组织则提示配置，运行期兜底）。
- 动作：节点进入为每个跨组织候选调用 `AccessGrantApi.grant(APPROVAL_CROSS_ORG, granteeUserId, resourceCode, businessId=bizId, orgIds=[instance.orgId], validFrom=now, validTo=now+24h)`；若已有有效 grant 则**续期**（幂等，按 grantee+resource+businessId 匹配）。
- 收敛：实例结束（COMPLETED/TERMINATED/WITHDRAWN）时调用 `AccessGrantApi.revoke(resourceCode, bizId)` 立即撤销全部该单据 grant（比 P1-4 的"完成+24h"更紧）；`validTo=now+24h` 与 platform 的过期任务是兜底。审批中的每次任务动作续期一次，避免长流程中途过期。
- 失败：授权失败 → 整个动作失败（`23023`），不产生"无权限的待办"。
- **上游缺口**：P1-4 的 `DataScopeApi` 只有规则方法，无 grant 方法；本册要求 iam 在 M5 增补 `AccessGrantApi`（5.3.3），workflow 侧经 `IamAccessGrantAdapter` 调用。

### 3.5 流程实例生命周期

#### 3.5.1 发起（`ProcessApi.start`）

1. 校验入参（`defKey/bizType/bizId/title` 必填，长度；`variables` 为 JSON 标量/数组；`formData` 若 START 绑定了表单则必填并校验）。
2. 选版（3.2）；校验 `(biz_type,biz_id)` 无活动实例（`RUNNING/SUSPENDED`，DB 部分唯一索引兜底）→ `23008`。
3. 生成实例 ID；合并变量（3.3）；`GatewayRouter` 预计算从开始节点出发的网关变量；`FlowableDeploymentService` 启动流程（`businessKey = instanceId`，启动变量含内置变量与 `__cond_*`）；插入 `process_instance`（`RUNNING`、`flowable_instance_id`、`current_node_key/name`）。
4. 查询 Flowable 活动任务 → 首节点；解析审批人（3.4）→ 跨组织授权 → 写 `process_task`（PENDING，`due_at = now + timeout.seconds`）；写 `process_action(START, detail={defKey, defVersion, variables? 摘要})`。
5. `source` 由调用方传入（`APPROVAL` 由 approval 设置，其余 `DIRECT`）；`DIRECT` 发起同样可走完整流程，但**不产生 `ApprovalCompletedEvent`**。
6. 首节点若直接到结束节点（无用户任务），实例立即 `COMPLETED`，写 `ProcessCompletedEvent`。

#### 3.5.2 挂起/恢复/终止/撤回

| 动作 | 权限与状态 | 实现 |
|---|---|---|
| 挂起 | 发起人或 `workflow:instance:suspend`；实例 `RUNNING` | Flowable `suspendProcessInstanceById`；状态 `SUSPENDED`；待办任务保留但动作被拒（`23007`）；写 action `SUSPEND` |
| 恢复 | 同上；实例 `SUSPENDED` | Flowable `activateProcessInstanceById`；状态 `RUNNING`；写 `RESUME` |
| 终止 | `workflow:instance:terminate`；实例 `RUNNING/SUSPENDED` | 取消全部 PENDING 任务（`CANCELLED`）；Flowable `deleteProcessInstance`（或挂起态 `deleteProcessInstance`）；状态 `TERMINATED`、`result=NULL`、`ended_at`；撤销跨组织 grant；写 `TERMINATE`；写 `ProcessCompletedEvent` |
| 撤回 | 仅发起人；`RUNNING`；且**无任何任务已完成**（无 `APPROVE/REJECT` action）；`APPROVAL` 来源还须 `approval` 侧允许 | 取消 PENDING 任务；`deleteProcessInstance`；状态 `WITHDRAWN`；撤销 grant；写 `WITHDRAW`；写 `ProcessCompletedEvent` |

**并发**：实例级动作对 `process_instance` 行 `SELECT ... FOR UPDATE`（按 ID 锁）；`suspend/resume/terminate/withdraw` 与任务完成互斥，避免"完成与终止同时发生"。任务完成锁 `process_task` 行（`version` 乐观锁 + 行锁），见 3.6.4。

**版本与运行实例**：停用/归档定义不影响运行实例；Flowable 部署不可删除（保留历史）；实例始终按自身 `definition_id` 的投影运行。

### 3.6 任务模型与任务操作

#### 3.6.1 任务生成

`TaskFactory` 在首节点与每次流转进入用户任务节点时调用：解析审批人（3.4）→ 为每个候选写 `process_task`（`PENDING`，`flowable_task_id` 相同，`due_at` 按节点超时配置，`assignee_org_id` 取用户主组织）。`mode=NONE` 时解析出多人（如角色命中多人）按**或签**处理：多人任务并存，任一完成即通过（见 3.6.2）。

#### 3.6.2 会签 / 或签 / 单任务策略

| 模式 | 任务数 | 完成语义 | 驳回 |
|---|---|---|---|
| `NONE`（默认） | 1（解析出多人时按 `ANY` 语义） | 完成唯一任务即完成节点 | 驳回即实例 `TERMINATED(REJECTED)` |
| `ALL`（会签） | N | 全部 `PENDING` 任务均同意后，才调用 Flowable 完成节点；中间每次同意只更新本地任务并合并变量 | 任一驳回 → 实例终止 |
| `ANY`（或签） | N | 首个同意者：取消同节点其余任务（`CANCELLED`），调用 Flowable 完成节点 | 任一驳回 → 实例终止 |

**实现要点**：Flowable 侧始终只有**一个**用户任务（不启用 Flowable 多实例），本地多任务共享 `flowable_task_id`。同意时：
1. 校验并保存表单数据、合并变量到 Flowable 实例（`runtimeService.setVariable`）；
2. 本地任务 `PENDING → COMPLETED(action=APPROVE)`；
3. 若节点仍需等待（`ALL` 且仍有同节点 `PENDING` 任务）→ 结束，不调用 Flowable；
4. 否则：`ANY` 先取消同节点其余任务；`GatewayRouter` 预计算下一段网关变量；调用 Flowable `taskService.complete(flowableTaskId, variables)`；
5. 查询实例是否结束（`runtimeService.createProcessInstanceQuery()...` 为空）：结束 → 实例 `COMPLETED(result=APPROVED)`、写 `COMPLETE` action、写 `ProcessCompletedEvent`、撤销 grant；未结束 → 查询新的活动任务 → 解析审批人 → 生成任务 → 更新 `current_node_key/name`；
6. 写 `process_action(APPROVE, comment, detail={formTemplateId, formVersion, addedVariables})`。

**驳回**：本地任务 `COMPLETED(action=REJECT)`；实例内所有 `PENDING` 任务 `CANCELLED`；`deleteProcessInstance(reason)`；实例 `TERMINATED(result=REJECTED)`；写 `REJECT` action；写 `ProcessCompletedEvent`；撤销 grant。**不提供退回上一节点**（P2 扩展，登记 7.6）。

#### 3.6.3 转办 / 加签 / 催办

| 动作 | 规则 | 效果 |
|---|---|---|
| 转办 `transfer` | 当前待办人本人（或 `workflow:task:transfer` 管理员）；目标用户 `ACTIVE`、≠ 原办理人、未在该节点已有 `PENDING` 任务；SoD 校验；跨组织补 grant | 更新本地任务 `assignee_id/assignee_org_id`；Flowable `setAssignee`；写 `process_action(TRANSFER, detail={from,to})`；原办理人不再拥有该任务 |
| 加签 `addSign` | 当前待办人本人；目标同上；仅用户任务节点；节点为 `ANY` 时加签后仍 `ANY`，其余按 `ALL` 语义（见 3.6.2） | 新增一条 `process_task(PENDING, 同一 flowable_task_id)`；写 `ADD_SIGN` action；目标用户获得待办与跨组织 grant |
| 催办 `urge` | 发起人、实例相关人（已办人）或管理员；仅 `RUNNING`；**同一任务 10 分钟内限一次**（按 `process_action` 最近 `URGE` 判断，`23025`） | 向当前全部 `PENDING` 任务办理人发 platform `NoticeApi.publish(scopeType=USER, targetIds=[...])`；写 `URGE` action（`operator=催办人`）；不改任务状态 |

**加签后的完成语义**：`ANY` 节点加签：任一任务完成即通过并取消其余（含加签任务）；非 `ANY` 节点加签：原任务 + 加签任务均需同意（按 `ALL` 处理）；任一驳回即驳回。**撤回/终止**：加签任务随实例一起被 `CANCELLED`。

#### 3.6.4 并发与幂等

- 任务动作携带 `taskId` + 客户端 `Idempotency-Key`（platform 幂等拦截，`5.1`）；重复请求返回首次结果。
- 本地任务更新：`UPDATE process_task SET status=..., version=version+1 WHERE id=? AND status='PENDING' AND version=?`；影响行数 0 → `23011 WF_TASK_STATE_CONFLICT`。
- 同一节点多人并发（`ALL`/`ANY`）：对实例行 `FOR UPDATE` 串行化节点完成判定（避免两个任务同时触发 Flowable complete 或重复取消）；`ANY` 的取消与完成在同一事务。
- 事件幂等：`ProcessCompletedEvent.eventId = "process-completed:" + instanceId`（确定性）；`ApprovalCompletedEvent.eventId = "approval-completed:" + instanceId`；消费方按 `event_id` 去重。
- 实例动作（终止/撤回/挂起/恢复）与任务完成互斥：实例行锁 + 任务行锁顺序固定（先实例后任务），避免死锁。

### 3.7 动态表单

#### 3.7.1 模板模型

`form_template`：`form_key`（业务可读键）+ `form_version`（递增）+ `status`（`DRAFT/PUBLISHED/ARCHIVED`）+ `schema_json`（JSON Schema）+ `ui_schema_json`（布局）。**发布不可变**：修改 = 复制为新版本；`DRAFT` 可改可删；`ARCHIVED` 不可再发布、不可被新绑定引用，但已有实例继续使用其冻结版本。

**schema_json 白名单子集**（发布时校验，超集关键字 → `23015`）：`type`（`object/string/number/integer/boolean/array/date`）、`properties`、`required`、`enum`、`minimum/maximum`、`minLength/maxLength`、`pattern`（≤200 字符，`Pattern.compile` 校验）、`format`（`date/date-time`）、`items`、`default`、`readOnly`、`title`、`description`。**不支持** `$ref/allOf/oneOf/anyOf/not/if-then/patternProperties`。表单顶层必须 `type=object`。

**ui_schema_json**：`{"sections":[{"title":"","fields":[{"field":"amount","widget":"number","span":12,"placeholder":""}]}]}`；`widget` ∈ `text/textarea/number/select/radio/checkbox/date/datetime/switch`；未出现在 uiSchema 的字段按 schema 顺序默认渲染。字段顺序 = `properties` 顺序。

#### 3.7.2 绑定与快照

- 绑定：发布定义时按节点 `eaio:form templateKey` 解析为最新 `PUBLISHED` 模板 → 写 `process_form_binding(definition_id, node_key, form_template_id)`；`node_key='START'` 表示发起表单。节点未配 `form` 不绑。
- 实例运行期只认绑定快照的 `form_template_id`（冻结 `form_version`）；模板后续升级不影响旧实例。
- 表单数据：`form_data(instance_id, node_key, form_template_id, form_version, data_json)`；同一 `(instance_id, node_key)` **upsert**（保存最近一次提交；完整历史在 `approval_record.form_snapshot` 与 `process_action.detail`）。`START` 表单在发起时写入；用户任务表单在任务完成时写入。
- 变量合并：`data_json` 顶层字段扁平化后合并进流程变量（同名覆盖；类型变化 `23019`）；`readOnly` 字段忽略客户端值，取流程变量当前值；未声明字段拒绝（`23016`）。

#### 3.7.3 服务端校验器（`FormValidator`）

自研白名单校验器（不引第三方 JSON Schema 库，~150 行 + 单测），支持：必填、类型（含整数/数字区分、`date` 的 `yyyy-MM-dd`、`date-time` 的 ISO-8601）、枚举、数值区间、字符串长度、正则、数组元素类型、只读字段；未知字段 → 错误 `field` + `message`。输出 `FormValidationResult(valid, List<FormFieldError(field, message)>)`。**客户端校验只是体验，服务端必跑**：发起（`START` 绑定）与任务完成（节点绑定）时调用，不通过 → `23016` 并返回字段错误。`FormApi.validate(templateId, data)` 供前端预校验。

#### 3.7.4 表单 API 与页面

- `FormApi.getTemplate(id)`、`FormApi.getPage(query)`、`FormApi.save(cmd)`、`FormApi.publish(templateId, version)`、`FormApi.archive(templateId)`、`FormApi.getData(instanceId, nodeKey)`、`FormApi.validate(templateId, data)`。
- 表单设计器页面（前端）：P1 提供"JSON Schema + uiSchema 编辑 + 实时预览 + 发布/版本"；拖拽构建器为 P2（登记 7.6）。
- 审批表单渲染：按 `uiSchema` 布局渲染，字段只读/可编辑由节点与任务状态决定（待办可编辑、已办只读、详情只读）。

### 3.8 统一审批中心（approval）

#### 3.8.1 聚合口径

审批中心**不建任务表**，全部经 `workflow.api` 查询（`TaskQuery.source=APPROVAL` / `ProcessInstanceQuery.source=APPROVAL`）：

| 视图 | 数据源 | 说明 |
|---|---|---|
| 待办 | `TaskApi.getPending(query{source=APPROVAL, assignee=me})` | 含实例标题/摘要/发起人/当前节点/到期时间 |
| 已办 | `TaskApi.getDone(query{source=APPROVAL, assignee=me})` | 我完成的 `APPROVE/REJECT` 任务 |
| 我发起的 | `ProcessApi.getPage(query{source=APPROVAL, initiator=me})` | 状态/结果/当前节点/时间 |
| 详情 | `ProcessApi.get(instanceId)` + `TaskApi.getByInstance` + `FormApi.getTemplate` + `getTimeline` | 参与者（发起人/办理过/当前待办人/管理员）可读 |
| 时间线/回放 | `approval_record` + `process_action` 合并（3.8.4） | 按 `created_at, id` 排序 |
| 统计 | `TaskApi.stats(TaskStatsQuery{source=APPROVAL,...})` | 3.12 |

**管理员视图**：`approval:task:all` / `approval:instance:all` 可查全部（按当前组织子树过滤；`superAdmin` 可跨组织）；普通用户只能看自己相关实例（发起/办理/待办）。

#### 3.8.2 提交（`ApprovalApi.submit`）

1. 入参校验：`bizType/bizId/title/summary/bizUrl`；`bizId` 字符串；`amount`（可选，BigDecimal）；`applicantLevel`（可选，缺省取 `DirectoryApi.getUserPositionLevel(initiatorId)`，仍空则规则里职级条件求值为假）；`variables/formData`。
2. 规则匹配（3.9）→ `target_def_key`；无匹配 → `24004`；目标定义必须 `PUBLISHED` 且 `category=APPROVAL` → `24005`。
3. 调 `ProcessApi.start(source=APPROVAL, defKey, bizType, bizId, title, summary, bizUrl, variables, formData)`；返回 `instanceId`。
4. 写 `approval_record(instanceId, node_key='START', node_name='提交', action='SUBMIT', operator=me, comment, attachmentIds, form_snapshot=startFormData, detail={ruleCode, defKey, defVersion})`（`node_name` 取流程开始节点名或"提交"）。
5. 同一事务内写 `event_outbox`（仅当实例立即完成——首节点直接结束的罕见场景，写 `ApprovalCompletedEvent`）。
6. 重复提交：活动实例存在 → `24014`（由 `ProcessApi.start` 的 `23008` 转译，或提交前预查）。

**外部（非审批）流程**：业务模块直接调 `ProcessApi.start(source=DIRECT)`，不经过 approval，不产生审批记录与 `ApprovalCompletedEvent`；其完成事件由业务模块监听 `ProcessCompletedEvent` 处理。

#### 3.8.3 审批动作（`approve/reject/transfer/addSign/urge/withdraw`）

| 动作 | 前置校验 | 审批记录 | 委托 workflow |
|---|---|---|---|
| 同意 | 任务存在、`source=APPROVAL`、办理人=me、实例 `RUNNING`；节点绑定表单则 `formData` 校验；附件经 `FileApi.getMeta` 校验存在且上传人=me（或管理员） | `APPROVE`，comment 可选，`form_snapshot` 为提交的 `formData`，`attachment_ids` | `TaskApi.complete(action=APPROVE, comment, attachmentIds, formData, variables, version)` |
| 驳回 | 同上；**comment 必填**（`24008`） | `REJECT`，comment 必填 | `TaskApi.complete(action=REJECT, ...)` |
| 转办 | 任务同上；目标用户存在且 `ACTIVE`、≠me、无同节点待办 | `TRANSFER`，detail `{from,to}` | `TaskApi.transfer(taskId, targetUserId, comment)` |
| 加签 | 任务同上；目标用户同上 | `ADD_SIGN`，detail `{userId}` | `TaskApi.addSign(taskId, userId, comment)` |
| 催办 | 实例 `RUNNING`，我是发起人/已办人/管理员；同任务 10 分钟限一次 | `URGE` | `TaskApi.urge(taskId)`（对实例全部待办） |
| 撤回 | 仅发起人、`RUNNING`、无任务已完成 | `WITHDRAW` | `ProcessApi.withdraw(instanceId, reason)` |

**事务与顺序**：approval 动作在**同一本地事务**内：写 `approval_record` → 调 `workflow.api` → workflow 在事务内写自己的表与 `event_outbox` → 提交；任一失败整体回滚（记录不会"多出来"）。**幂等**：请求带 `Idempotency-Key`（platform 拦截），重复请求返回首次结果；`TaskApi.complete` 另有 `version` 乐观锁（`23011`）。**并发**：workflow 侧对实例行加锁串行化同节点多任务完成（3.6.4），approval 的 `approval_record` 写入与任务完成同事务，不会出现"记录写了任务没完成"。

**驳回 = 终止**：approval 不提供"退回"；`reject` 后实例 `TERMINATED(result=REJECTED)`，审批记录有 `REJECT`，时间线结束。**终止（管理员）**：由 workflow `terminate` 触发，approval 在监听 `ProcessCompletedEvent` 时补一条 `TERMINATE` 记录（3.10.2）。

#### 3.8.4 时间线与回放（FR-APR-06）

`ApprovalTimelineItem`：`seq`（响应内序号）、`nodeKey/nodeName`、`action`、`operatorId/operatorName`、`comment`、`attachmentIds`、`formSnapshot`、`occurredAt`、`origin`（`APPROVAL_RECORD`/`PROCESS_ACTION`）。合并规则：取实例全部 `approval_record` 与 `process_action`，按 `(created_at, id)` 升序；**丢弃**与 `approval_record` 重复的 `process_action`：`START` 对应 `SUBMIT`、`COMPLETE` 对应最终 `APPROVE/REJECT`、同一 `(task_id, action)` 对应 `approval_record`（以 `approval_record` 为准）；仅存在于 `process_action` 的 `URGE/REMIND/ESCALATE/TRANSFER/ADD_SIGN` 保留；`TERMINATE/WITHDRAW` 优先取 `approval_record`（无记录时取 `process_action`）。回放 = 按时间线顺序返回每一步的表单快照、意见、附件与操作人（数据回放，非动画）；`ApprovalApi.getTimeline(instanceId)`。**只读**：已结束实例的时间线不可变（记录只追加）。

#### 3.8.5 权限与可见性

- 待办/已办/我发起：仅本人（服务端强制 `assignee=me/initiator=me`，忽略入参中的他人 ID）。
- 详情/时间线：参与者（发起人、办理过该实例的人、当前待办人）或 `approval:instance:all`（按组织子树过滤）；否则 `24013`。
- 附件：时间线只返回 ID，下载走 platform `FileApi.download/getUrl`（权限由 FileApi 校验）。

### 3.9 分级审批规则（FR-APR-02）

#### 3.9.1 规则模型

`approval_rule`：`rule_code`（唯一）、`name`、`biz_type`、`org_id`（`0`=全局/集团默认）、`priority`（数值小优先，默认 100）、`condition_json`（结构化条件，3.3 同款求值器）、`target_def_key`、`enabled`。条件字段白名单：`amount`（number）、`applicantLevel`（number）、`orgId`（number，实际比较实例 `org_id`）。空条件 = 恒真。

#### 3.9.2 匹配算法

提交时按 `biz_type` 取 `enabled=true` 且未删除的规则：
1. 组织匹配：`rule.org_id = 0`（全局）恒匹配；否则实例 `org_id` 必须等于 `rule.org_id` 或为其后代（用 `OrgApi.get(orgId).path` 前缀比较：`ruleOrgPath + "/"` 前缀命中）；不匹配跳过。
2. 条件求值（3.3）：不通过跳过。
3. 排序：组织具体度（实例组织自身规则=3 > 祖先组织规则=2 > 全局规则=1）降序 → `priority` 升序 → `id` 升序；取第一条。
4. 命中记录 `rule_code` 写入 `approval_record(SUBMIT).detail`，并在 `ApprovalDetailDTO` 暴露；无命中 → `24004 APR_NO_RULE_MATCHED`。
5. 目标定义校验：存在、`PUBLISHED`、`category=APPROVAL`、`def_key` 在最新发布版本；否则 `24005`。

**缓存**：规则表小，P1 每次提交查库（`idx_approval_rule_biz`），不做缓存（避免规则变更后不一致）；若压测显示热点再评估（7.6）。

#### 3.9.3 规则管理

- 列表/分页/保存/删除：`approval:rule:list/save/del`；保存校验：`rule_code` 唯一（`24003`）、条件语法与字段白名单（`24002`）、目标定义（`24005`）、`org_id` 为用户可见组织（`OrgApi` 校验，否则 `24015`）。
- 删除为软删；被删除规则不影响已发起的实例（实例已绑定 `def_key`）。
- 规则变更写 `@AuditLog(action=CONFIG, mode=STRONG)`。

### 3.10 事件与业务回写

#### 3.10.1 Outbox 与发布器

两模块各建 `event_outbox`（与业务同事务写入，DDL 4.3.11）。发布器 `OutboxRelay`：`@Scheduled(fixedDelay=1000)` + ShedLock（锁名 `workflow:outbox:publish` / `approval:outbox:publish`，锁表 `eaio_platform.shedlock`）；每轮 `SELECT ... WHERE status='PENDING' AND next_retry_at <= now() ORDER BY id LIMIT 100 FOR UPDATE SKIP LOCKED`；调用进程内 `ApplicationEventPublisher.publishEvent`（同步）；成功置 `PUBLISHED`；异常 `retry_count+1`，退避 30s/2m/10m/1h/6h，第 5 次失败置 `DEAD`；`last_error` 记异常摘要。运维端点 `Event/GetPage`、`Event/Retry`（把 `DEAD` 重置为 `PENDING`、`retry_count=0`），权限 `workflow:event:list/retry`、`approval:event:list/retry`。`PUBLISHED` 保留 30 天后清理（P2 定时任务，登记 7.6）。

#### 3.10.2 `ProcessCompletedEvent` → approval 收口

- 载荷（5.4）：`eventId="process-completed:"+instanceId`、`instanceId`、`defKey/defVersion`、`bizType/bizId`、`source`、`status`、`result`、`initiatorId/orgId`、`operatorId`、`reason`、`endedAt`。
- 发布时机：实例进入 `COMPLETED/TERMINATED/WITHDRAWN` 的同一事务写 outbox。
- approval 监听（`@EventListener` + `@Transactional(REQUIRES_NEW)`，<100ms）：`source != APPROVAL` 忽略；先写 `event_consume_record(event_id, consumer='approval-completion', business_id=instanceId)`（唯一键冲突 → 已处理，跳过）；若 `status=TERMINATED` 且 `result IS NULL`（管理员终止）且该实例无 `TERMINATE` 记录 → 补 `approval_record(TERMINATE, operator=event.operatorId, comment=reason)`；若 `WITHDRAWN` 且无 `WITHDRAW` 记录（经 workflow API 撤回）→ 补 `WITHDRAW`；然后写 `ApprovalCompletedEvent` 到 approval outbox（`eventId="approval-completed:"+instanceId`，`ON CONFLICT (event_id) DO NOTHING`）。`COMPLETED(APPROVED)` 与 `TERMINATED(REJECTED)` 的收口记录已由审批动作写入，此处只补事件。

#### 3.10.3 `ApprovalCompletedEvent` → 业务模块回写

- 载荷（5.4）：`eventId`、`instanceId`、`bizType`、`bizId`、`result`（`APPROVED/REJECTED/WITHDRAWN/TERMINATED`）、`initiatorId/orgId`、`operatorId`、`completedAt`。
- 消费方（各业务模块）：同步监听、`REQUIRES_NEW`、先按 `event_id` 幂等（`event_consume_record` 或业务状态机校验），再推进单据状态；异常 → approval outbox 重试（3.10.1）。**业务模块不得直接调用 workflow 内部接口**，只认此事件与 `ApprovalApi` 查询。
- 顺序保证：同一实例的事件按 outbox `id` 递增发布；消费方幂等即可容忍重复；`eventId` 确定性，实例重提（新实例）产生新事件。
- **直接流程（`source=DIRECT`）**：业务模块监听 `ProcessCompletedEvent` 自行处理；approval 不参与。

### 3.11 超时升级与提醒（FR-WF-04 / FR-APR-05）

- 配置：节点 `eaio:timeout seconds action remindIntervalSeconds`；任务创建时 `due_at = now + seconds`。
- 扫描：`TimeoutScanService`，`@Scheduled(fixedDelay=60000, initialDelay=60000)` + ShedLock 锁名 `workflow:timeout:scan`（`lockAtMostFor=50s`）；每轮取 `process_task`：`status='PENDING' AND due_at <= now() AND deleted=false` 且所属实例 `status='RUNNING'`（**挂起实例跳过**），按 `due_at` 升序 `LIMIT 200`；逐条 try/catch 隔离。
- `REMIND`：`last_reminded_at` 为空或 `last_reminded_at + remindIntervalSeconds <= now()` → `NoticeApi.publish(NoticePublishCmd title="审批超时提醒", content=..., scopeType=USER, targetType=USER, targetIds=[assignee], publishTime=now, expireTime=now+7d)`；`remind_count+1`、`last_reminded_at=now`；写 `process_action(REMIND, operator=0, detail={assignee, remindCount})`。`remindIntervalSeconds` 为空 → 仅提醒一次（`last_reminded_at` 非空即不再提醒）。
- `ESCALATE`：仅 `escalation_level=0` 时执行一次：目标 = 当前办理人主组织的负责人（`DirectoryApi.getUserPrimaryOrgId` → `OrgApi.get(org).managerUserId`）；为空/停用/等于当前办理人 → 沿组织向上再找，直至根；仍无 → 写 `process_action(ESCALATE, detail={skipped:true, reason})`、`escalation_level=1`、WARN 日志，不再重试。目标有效时：SoD 校验（冲突则跳过并记 detail）；跨组织补 grant；更新本地任务 `assignee_id/assignee_org_id` + Flowable `setAssignee`；`escalation_level=1`；写 `ESCALATE detail={from,to}`；`NoticeApi` 通知新办理人。目标已在同节点有待办 → 跳过。
- 提醒/升级不改变任务 `due_at`、不自动同意/驳回；超时统计以 `due_at < now` 且 `PENDING` 计（3.12）。
- **挂起语义**：实例挂起期间不提醒/不升级（避免"挂起还催"）；恢复后若已超时，下一轮扫描处理。
- **平台调度**：使用 `@Scheduled` + ShedLock（与 iam OutboxPublisher 同款），不写入 platform `sys_job`（P1 任务可见性由日志与 `process_action` 承担；若需要平台任务面板统一管理，M8 后接入 `SchedulerApi.register`，登记 7.6）。

### 3.12 时效统计

`TaskApi.stats(TaskStatsQuery{bizType, defKey, orgId, from, to, source})` → `TaskStatsDTO(totalStarted, approved, rejected, withdrawn, terminated, pending, overdue, avgDurationSeconds, p95DurationSeconds, List<DefStatDTO> byDefinition)`；`DefStatDTO(defKey, defName, started, approved, pending, overdue, avgDurationSeconds)`。

- 口径：`totalStarted` = 时间窗内 `started_at` 的实例数（按 `source` 过滤）；`approved/rejected/withdrawn/terminated` = 对应 `status/result`；`pending` = `RUNNING`；`overdue` = `PENDING` 任务且 `due_at < now()`（当前时刻，不按时间窗）；`avgDurationSeconds` = 已结束实例（`ended_at - started_at`）均值；`p95DurationSeconds` = `percentile_cont(0.95)`（SQL，PG 17）；`byDefinition` 按 `def_key` 分组，取 Top 20（按 started 降序）。
- 组织过滤：`orgId` 为空按调用者数据范围（管理员按当前组织子树；`superAdmin` 不限）；普通用户只能查与自己相关（由 controller 强制传 `initiator/assignee=me` 或无权限）。
- 时间窗必填且 `to - from ≤ 366 天`（`24012`）；`from > to` → `24002`。
- 性能：走 `process_instance(started_at)`、`process_task(assignee_id,status)`、`process_task(due_at)` 索引；统计查询不进业务事务（只读）。

### 3.13 安全、审计与前端权限

#### 3.13.1 安全

| 风险 | 措施 |
|---|---|
| BPMN XML 注入/XXE/实体膨胀 | 禁用 DTD/外部实体（`DocumentBuilderFactory` 特性全关）、限 512 KB、元素白名单、id 与引用校验 |
| 表达式注入 | 业务条件不进 JUEL（3.1）；生成表达式只含 `__cond_<gwKey> == '<targetKey>'`，key 经 `[A-Za-z0-9_]+` 白名单 |
| 越权操作任务 | 服务端校验 `assignee=me`；管理员权限走 `@PreAuthorize` + 组织子树过滤；忽略入参中的他人 ID |
| 越权查看实例 | 参与者或 `*:instance:all`；按组织子树过滤；`bizType/bizId` 不参与鉴权（以 instanceId 查后判定） |
| 跨公司数据泄露 | 仅经 iam `access_grant`（business_id 粒度、24h 续期、结束撤销）；禁止直接放宽数据范围 |
| 表单正则 ReDoS | `pattern` ≤200 字符、`Pattern.compile` 校验；单字段值 ≤ 64 KB |
| 附件越权 | `FileApi.getMeta` 校验存在与上传人；下载走 FileApi 权限 |
| 幂等重放 | `Idempotency-Key` + 任务 `version` 乐观锁 + 事件 `event_id` 确定性 |

#### 3.13.2 审计（`@AuditLog`）

| 操作 | module | action | mode |
|---|---|---|---|
| 定义保存/发布/停用/启用 | workflow | `CREATE/UPDATE`（发布=UPDATE） | 发布 `STRONG`，其余 ASYNC |
| 定义归档/删除 | workflow | `ARCHIVE/DELETE` | ASYNC |
| 实例发起/挂起/恢复/终止/撤回 | workflow | `SUBMIT/UPDATE` | ASYNC |
| 任务同意/驳回/转办/加签/催办 | workflow | `APPROVE/REJECT/UPDATE` | ASYNC |
| 表单模板保存/发布/归档 | workflow | `CREATE/UPDATE/ARCHIVE` | 发布 `STRONG` |
| 审批提交/同意/驳回/转办/加签/催办/撤回 | approval | `SUBMIT/APPROVE/REJECT/UPDATE` | ASYNC |
| 审批规则保存/删除 | approval | `UPDATE/DELETE` | `STRONG` |
| Outbox 重投 | workflow/approval | `CONFIG` | `STRONG` |

`objectType`：`workflow_definition`、`workflow_instance`、`workflow_task`、`form_template`、`approval_record`、`approval_rule`；`objectId` 用 SpEL 取 `#cmd.id/#instanceId/#taskId/#ruleId`；`summary` 写业务可读摘要（如 `发布流程 expense_apply v3`）。不采集快照（`captureBefore/After=false`，P1 无对应 `AuditSnapshotProvider`；需要时 M8 后补）。审计失败不阻断业务（`AuditMode.ASYNC` 的既定语义）；`STRONG` 失败按 audit 册语义阻断。

#### 3.13.3 前端页面与权限点

| 页面 | 路由 | 权限（菜单/路由） | 说明 |
|---|---|---|---|
| 流程定义 | `/workflow/definition` | `workflow:definition:list` | 列表、新建/编辑（bpmn-js 画布 + 属性面板：审批人/会签或签/表单/超时/SoD）、校验错误、发布/停用/归档/版本对比 |
| 表单模板 | `/workflow/form` | `workflow:form:list` | 列表、JSON Schema/uiSchema 编辑、预览、发布/归档 |
| 流程实例 | `/workflow/instance` | `workflow:instance:list` | 查询、详情、时间线、挂起/恢复/终止/撤回 |
| 审批中心 | `/approval/center` | `approval:task:list` | 待办/已办/我发起 Tab；详情抽屉（表单、意见、附件、时间线）；同意/驳回/转办/加签/催办/撤回 |
| 审批规则 | `/approval/rule` | `approval:rule:list` | 规则 CRUD、条件编辑、优先级、启用 |
| 审批统计 | `/approval/stats` | `approval:stats:view` | 按定义/组织/时间窗统计、超时明细 |

- 按钮级权限用 iam `v-hasPermi`（P1-4 已提供）；按钮清单见 7.3；路由 `meta.permission` 与 iam 动态菜单一致。
- **移动端（FR-APR-07）**：审批中心页面做响应式适配（窄屏单列、详情全屏、底部操作栏），复用同一 REST 契约；小程序/原生壳为 P2。
- 前端依赖：`bpmn-js` 用于流程设计器（**新增前端依赖**，需按 tech-stack 登记并在 M5 评审；备选：P1 仅提供 BPMN XML 文本编辑 + 表单式属性配置，画布在 M8 后补，见 7.6）。

---

## 4. 数据结构设计

### 4.1 约定

- 全部表显式 Schema：`eaio_workflow.*`、`eaio_approval.*`；不建跨 Schema 外键，不跨 Schema 关联查询；表名/列名小写蛇形；主键 `BIGINT`（应用生成，Snowflake）；时间 `TIMESTAMPTZ`；JSON 用 `JSONB`。
- **统一列**（配置/主数据表）：`created_at TIMESTAMPTZ NOT NULL DEFAULT now()`、`created_by BIGINT NOT NULL DEFAULT 0`、`updated_at TIMESTAMPTZ NOT NULL DEFAULT now()`、`updated_by BIGINT NOT NULL DEFAULT 0`、`version INT NOT NULL DEFAULT 0`、`deleted BOOLEAN NOT NULL DEFAULT FALSE`（逻辑删除）。**派生表**（发布时重建的投影：`process_node`、`process_condition`、`process_form_binding`）**不带统一列**（仅 `created_at`），随定义发布整体重建。**只追加表**（`process_action`、`approval_record`）**不带** `updated_*`/`version`/`deleted`。**Outbox/消费记录**沿用 iam 同款列，不带统一列。
- 唯一约束用 `uk_<table>_<cols>`（部分唯一索引用 `CREATE UNIQUE INDEX ... WHERE deleted = FALSE`）；外键 `fk_<table>_<ref>`；检查 `ck_<table>_<col>`；普通索引 `idx_<table>_<cols>`。
- 所有表与关键列写 `COMMENT ON`；DDL 用 PostgreSQL 17 语法。

### 4.2 表清单

**`eaio_workflow`（9 张业务表 + 2 张事件表 + Flowable 表）**

| 表 | 职责 | 规模 | 保留 |
|---|---|---|---|
| `process_definition` | 流程定义版本（含 BPMN 原文与变量 Schema） | 千级 | 长期 |
| `process_node` | 定义投影：节点与审批人/超时/表单/SoD 配置 | 万级 | 随定义 |
| `process_condition` | 定义投影：网关出边条件 | 万级 | 随定义 |
| `process_instance` | 流程实例（业务单据绑定、状态、当前节点） | 百万级 | 在线 3 年（归档 P2） |
| `process_task` | 任务（会签/或签多任务、办理人、到期、提醒/升级） | 千万级/多年 | 在线 3 年 |
| `process_action` | 实例级动作流水（只追加） | 千万级/多年 | 在线 3 年 |
| `form_template` | 动态表单模板版本 | 千级 | 长期 |
| `form_data` | 实例表单数据（按节点最近提交） | 百万级 | 随实例 |
| `process_form_binding` | 定义投影：节点→表单模板快照 | 万级 | 随定义 |
| `event_outbox` | workflow 发件箱（`ProcessCompletedEvent`） | 流水 | PUBLISHED 30 天（清理 P2）；DEAD 长期 |
| `event_consume_record` | workflow 消费幂等（预留） | 流水 | 30 天 |

**`eaio_approval`（2 张业务表 + 2 张事件表）**

| 表 | 职责 | 规模 | 保留 |
|---|---|---|---|
| `approval_rule` | 分级审批规则（金额/职级/组织 → 目标定义） | 百级 | 长期 |
| `approval_record` | 审批记录（只追加：提交/同意/驳回/转办/加签/撤回/终止/催办） | 百万级/年 | 在线 3 年（归档 P2） |
| `event_outbox` | approval 发件箱（`ApprovalCompletedEvent`） | 流水 | 同 workflow |
| `event_consume_record` | approval 消费幂等（监听 `ProcessCompletedEvent`） | 流水 | 30 天 |

**Flowable 引擎表（`eaio_workflow` Schema，`ACT_` 前缀）**：按选定 Flowable 7.1.x 版本官方 PostgreSQL DDL 由 Flyway 建表（`ACT_RE_*`、`ACT_GE_*`、`ACT_RU_*`、`ACT_HI_*`、`ACT_EVT_*` 等 process 引擎必需表；若官方脚本包含 IDM 表且引擎启动校验需要则保留，但不启用 IDM 功能）。`flowable.database-schema-update=false`、`flowable.process.async-executor-activate=false`、`flowable.idm.enabled=false`；Flowable 使用**主 DataSource** + `flowable.database-table-prefix=eaio_workflow.`（保证与业务写同事务；若该属性不可用则回退为主连接 `search_path=eaio_workflow`，模块 mapper 仍全部显式 Schema）。升级 Flowable 时以官方 DDL 差异新增迁移脚本，不改已发布脚本。

### 4.3 DDL

#### 4.3.1 `V1__baseline.sql`

```sql
CREATE SCHEMA IF NOT EXISTS eaio_workflow;
COMMENT ON SCHEMA eaio_workflow IS 'e-aio 工作流引擎（workflow）：流程定义/实例/任务/动态表单 + Flowable 引擎表 + 发件箱';
```

#### 4.3.2 `V2__workflow_tables.sql`（9 张业务表）

```sql
CREATE TABLE eaio_workflow.process_definition (
  id BIGINT NOT NULL,
  def_key VARCHAR(64) NOT NULL,
  name VARCHAR(128) NOT NULL,
  category VARCHAR(16) NOT NULL DEFAULT 'GENERIC',
  def_version INT NOT NULL,
  status VARCHAR(16) NOT NULL DEFAULT 'DRAFT',
  flowable_def_id VARCHAR(64),
  bpmn_xml TEXT NOT NULL,
  variable_schema JSONB NOT NULL DEFAULT '{}'::jsonb,
  biz_resource_code VARCHAR(64),
  description VARCHAR(512),
  published_at TIMESTAMPTZ,
  published_by BIGINT,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  created_by BIGINT NOT NULL DEFAULT 0,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_by BIGINT NOT NULL DEFAULT 0,
  version INT NOT NULL DEFAULT 0,
  deleted BOOLEAN NOT NULL DEFAULT FALSE,
  CONSTRAINT pk_process_definition PRIMARY KEY (id),
  CONSTRAINT ck_process_definition_category CHECK (category IN ('GENERIC','APPROVAL')),
  CONSTRAINT ck_process_definition_status CHECK (status IN ('DRAFT','PUBLISHED','SUSPENDED','ARCHIVED'))
);
CREATE UNIQUE INDEX uk_process_definition_key_version ON eaio_workflow.process_definition (def_key, def_version) WHERE deleted = FALSE;
CREATE INDEX idx_process_definition_key_status ON eaio_workflow.process_definition (def_key, status);
COMMENT ON TABLE eaio_workflow.process_definition IS '流程定义版本：草稿可改、发布不可变；bpmn_xml 为含 eaio 扩展与结构化条件的原文';
COMMENT ON COLUMN eaio_workflow.process_definition.biz_resource_code IS '业务资源码（如 finance:payment），跨组织审批授权 access_grant.resource_code 用';
COMMENT ON COLUMN eaio_workflow.process_definition.variable_schema IS '流程变量 JSON Schema：发布时校验条件字段与类型';
COMMENT ON COLUMN eaio_workflow.process_definition.flowable_def_id IS 'Flowable 部署后的 processDefinitionId（发布时写入）';

CREATE TABLE eaio_workflow.process_node (
  id BIGINT NOT NULL,
  definition_id BIGINT NOT NULL,
  node_key VARCHAR(64) NOT NULL,
  node_name VARCHAR(128) NOT NULL,
  node_type VARCHAR(24) NOT NULL,
  parent_node_key VARCHAR(64),
  assignee_type VARCHAR(24),
  assignee_config JSONB,
  multi_instance_mode VARCHAR(8) NOT NULL DEFAULT 'NONE',
  form_template_id BIGINT,
  timeout_seconds INT,
  timeout_action VARCHAR(16),
  remind_interval_seconds INT,
  sod_permission_code VARCHAR(128),
  sort_order INT NOT NULL DEFAULT 0,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  CONSTRAINT pk_process_node PRIMARY KEY (id),
  CONSTRAINT fk_process_node_definition FOREIGN KEY (definition_id) REFERENCES eaio_workflow.process_definition (id),
  CONSTRAINT uk_process_node_definition_node UNIQUE (definition_id, node_key),
  CONSTRAINT ck_process_node_type CHECK (node_type IN ('START','USER_TASK','EXCLUSIVE_GATEWAY','PARALLEL_GATEWAY','SUB_PROCESS','END')),
  CONSTRAINT ck_process_node_mi CHECK (multi_instance_mode IN ('NONE','ALL','ANY')),
  CONSTRAINT ck_process_node_timeout_action CHECK (timeout_action IS NULL OR timeout_action IN ('REMIND','ESCALATE')),
  CONSTRAINT ck_process_node_timeout_seconds CHECK (timeout_seconds IS NULL OR timeout_seconds >= 60),
  CONSTRAINT ck_process_node_remind CHECK (remind_interval_seconds IS NULL OR remind_interval_seconds >= 60)
);
CREATE INDEX idx_process_node_definition ON eaio_workflow.process_node (definition_id, sort_order);
COMMENT ON TABLE eaio_workflow.process_node IS '定义投影（派生表）：发布时重建，无统一列';
COMMENT ON COLUMN eaio_workflow.process_node.parent_node_key IS '嵌入式子流程内节点指向子流程节点 key';
COMMENT ON COLUMN eaio_workflow.process_node.multi_instance_mode IS 'NONE=单任务/默认；ALL=会签；ANY=或签（本地任务层实现）';

CREATE TABLE eaio_workflow.process_condition (
  id BIGINT NOT NULL,
  definition_id BIGINT NOT NULL,
  source_node_key VARCHAR(64) NOT NULL,
  target_node_key VARCHAR(64) NOT NULL,
  condition_json JSONB NOT NULL,
  expr_text VARCHAR(256) NOT NULL,
  sort_order INT NOT NULL DEFAULT 0,
  is_default BOOLEAN NOT NULL DEFAULT FALSE,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  CONSTRAINT pk_process_condition PRIMARY KEY (id),
  CONSTRAINT fk_process_condition_definition FOREIGN KEY (definition_id) REFERENCES eaio_workflow.process_definition (id)
);
CREATE INDEX idx_process_condition_definition ON eaio_workflow.process_condition (definition_id, source_node_key, sort_order);
COMMENT ON TABLE eaio_workflow.process_condition IS '定义投影（派生表）：排他网关出边结构化条件 + 生成的等值表达式';
COMMENT ON COLUMN eaio_workflow.process_condition.condition_json IS '结构化条件：{"all|any":[{"field","op","value"}]}；默认边为 {"default":true}';
COMMENT ON COLUMN eaio_workflow.process_condition.expr_text IS '生成给 Flowable 的 JUEL 等值表达式：__cond_<gwKey> == <targetKey>';

CREATE TABLE eaio_workflow.process_instance (
  id BIGINT NOT NULL,
  definition_id BIGINT NOT NULL,
  def_key VARCHAR(64) NOT NULL,
  def_version INT NOT NULL,
  flowable_instance_id VARCHAR(64) NOT NULL,
  biz_type VARCHAR(64) NOT NULL,
  biz_id VARCHAR(64) NOT NULL,
  title VARCHAR(200) NOT NULL,
  summary JSONB,
  biz_url VARCHAR(512),
  source VARCHAR(16) NOT NULL DEFAULT 'DIRECT',
  initiator_id BIGINT NOT NULL,
  org_id BIGINT NOT NULL,
  status VARCHAR(16) NOT NULL DEFAULT 'RUNNING',
  result VARCHAR(16),
  current_node_key VARCHAR(64),
  current_node_name VARCHAR(128),
  started_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  ended_at TIMESTAMPTZ,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  created_by BIGINT NOT NULL DEFAULT 0,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_by BIGINT NOT NULL DEFAULT 0,
  version INT NOT NULL DEFAULT 0,
  deleted BOOLEAN NOT NULL DEFAULT FALSE,
  CONSTRAINT pk_process_instance PRIMARY KEY (id),
  CONSTRAINT ck_process_instance_source CHECK (source IN ('APPROVAL','DIRECT')),
  CONSTRAINT ck_process_instance_status CHECK (status IN ('RUNNING','SUSPENDED','COMPLETED','TERMINATED','WITHDRAWN')),
  CONSTRAINT ck_process_instance_result CHECK (
    (status = 'COMPLETED' AND result = 'APPROVED')
    OR (status = 'TERMINATED' AND (result IS NULL OR result = 'REJECTED'))
    OR (status IN ('RUNNING','SUSPENDED','WITHDRAWN') AND result IS NULL)
  ),
  CONSTRAINT ck_process_instance_ended CHECK ((status IN ('COMPLETED','TERMINATED','WITHDRAWN')) = (ended_at IS NOT NULL))
);
CREATE UNIQUE INDEX uk_process_instance_active_biz ON eaio_workflow.process_instance (biz_type, biz_id)
  WHERE status IN ('RUNNING','SUSPENDED') AND deleted = FALSE;
CREATE INDEX idx_process_instance_biz ON eaio_workflow.process_instance (biz_type, biz_id);
CREATE INDEX idx_process_instance_initiator ON eaio_workflow.process_instance (source, initiator_id, started_at DESC);
CREATE INDEX idx_process_instance_org ON eaio_workflow.process_instance (source, org_id, started_at DESC);
CREATE INDEX idx_process_instance_started ON eaio_workflow.process_instance (started_at);
COMMENT ON TABLE eaio_workflow.process_instance IS '流程实例：与业务单据 (biz_type,biz_id) 绑定；同一单据同时只允许一个活动实例';
COMMENT ON COLUMN eaio_workflow.process_instance.source IS 'APPROVAL=审批中心发起（产生审批记录与 ApprovalCompletedEvent）；DIRECT=业务直连通用流程';
COMMENT ON COLUMN eaio_workflow.process_instance.result IS 'COMPLETED 必为 APPROVED；TERMINATED 可空（管理员终止）或 REJECTED（驳回）';

CREATE TABLE eaio_workflow.process_task (
  id BIGINT NOT NULL,
  instance_id BIGINT NOT NULL,
  flowable_task_id VARCHAR(64) NOT NULL,
  node_key VARCHAR(64) NOT NULL,
  node_name VARCHAR(128) NOT NULL,
  assignee_id BIGINT NOT NULL,
  assignee_org_id BIGINT,
  status VARCHAR(16) NOT NULL DEFAULT 'PENDING',
  action VARCHAR(16),
  due_at TIMESTAMPTZ,
  remind_count INT NOT NULL DEFAULT 0,
  last_reminded_at TIMESTAMPTZ,
  escalation_level INT NOT NULL DEFAULT 0,
  completed_at TIMESTAMPTZ,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  created_by BIGINT NOT NULL DEFAULT 0,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_by BIGINT NOT NULL DEFAULT 0,
  version INT NOT NULL DEFAULT 0,
  deleted BOOLEAN NOT NULL DEFAULT FALSE,
  CONSTRAINT pk_process_task PRIMARY KEY (id),
  CONSTRAINT fk_process_task_instance FOREIGN KEY (instance_id) REFERENCES eaio_workflow.process_instance (id),
  CONSTRAINT ck_process_task_status CHECK (status IN ('PENDING','COMPLETED','CANCELLED')),
  CONSTRAINT ck_process_task_action CHECK (action IS NULL OR action IN ('APPROVE','REJECT','CANCEL'))
);
CREATE UNIQUE INDEX uk_process_task_pending_assignee ON eaio_workflow.process_task (instance_id, node_key, assignee_id)
  WHERE status = 'PENDING' AND deleted = FALSE;
CREATE INDEX idx_process_task_pending_assignee ON eaio_workflow.process_task (assignee_id, status, created_at DESC);
CREATE INDEX idx_process_task_instance ON eaio_workflow.process_task (instance_id, node_key);
CREATE INDEX idx_process_task_due ON eaio_workflow.process_task (due_at) WHERE status = 'PENDING' AND due_at IS NOT NULL AND deleted = FALSE;
COMMENT ON TABLE eaio_workflow.process_task IS '任务：会签/或签为同一 flowable_task_id 下的多条本地任务；同节点同办理人仅一条 PENDING';
COMMENT ON COLUMN eaio_workflow.process_task.flowable_task_id IS '共享的 Flowable 用户任务 ID（Flowable 侧始终单任务）';
COMMENT ON COLUMN eaio_workflow.process_task.action IS '完成动作：APPROVE/REJECT；CANCEL 为被或签抢单/实例终止取消';

CREATE TABLE eaio_workflow.process_action (
  id BIGINT NOT NULL,
  instance_id BIGINT NOT NULL,
  task_id BIGINT,
  action VARCHAR(16) NOT NULL,
  node_key VARCHAR(64),
  operator_id BIGINT NOT NULL DEFAULT 0,
  operator_org_id BIGINT,
  comment VARCHAR(1000),
  detail JSONB,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  CONSTRAINT pk_process_action PRIMARY KEY (id),
  CONSTRAINT fk_process_action_instance FOREIGN KEY (instance_id) REFERENCES eaio_workflow.process_instance (id),
  CONSTRAINT ck_process_action_action CHECK (action IN ('START','APPROVE','REJECT','TRANSFER','ADD_SIGN','WITHDRAW','TERMINATE','SUSPEND','RESUME','URGE','REMIND','ESCALATE','COMPLETE'))
);
CREATE INDEX idx_process_action_instance ON eaio_workflow.process_action (instance_id, created_at, id);
COMMENT ON TABLE eaio_workflow.process_action IS '实例动作流水（只追加，无统一列）；operator_id=0 表示系统动作（REMIND/ESCALATE）';

CREATE TABLE eaio_workflow.form_template (
  id BIGINT NOT NULL,
  form_key VARCHAR(64) NOT NULL,
  name VARCHAR(128) NOT NULL,
  form_version INT NOT NULL,
  status VARCHAR(16) NOT NULL DEFAULT 'DRAFT',
  schema_json JSONB NOT NULL,
  ui_schema_json JSONB,
  description VARCHAR(512),
  published_at TIMESTAMPTZ,
  published_by BIGINT,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  created_by BIGINT NOT NULL DEFAULT 0,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_by BIGINT NOT NULL DEFAULT 0,
  version INT NOT NULL DEFAULT 0,
  deleted BOOLEAN NOT NULL DEFAULT FALSE,
  CONSTRAINT pk_form_template PRIMARY KEY (id),
  CONSTRAINT ck_form_template_status CHECK (status IN ('DRAFT','PUBLISHED','ARCHIVED'))
);
CREATE UNIQUE INDEX uk_form_template_key_version ON eaio_workflow.form_template (form_key, form_version) WHERE deleted = FALSE;
COMMENT ON TABLE eaio_workflow.form_template IS '动态表单模板版本：JSON Schema 白名单子集 + uiSchema；发布不可变';

CREATE TABLE eaio_workflow.form_data (
  id BIGINT NOT NULL,
  instance_id BIGINT NOT NULL,
  node_key VARCHAR(64) NOT NULL,
  form_template_id BIGINT NOT NULL,
  form_version INT NOT NULL,
  data_json JSONB NOT NULL DEFAULT '{}'::jsonb,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  created_by BIGINT NOT NULL DEFAULT 0,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_by BIGINT NOT NULL DEFAULT 0,
  version INT NOT NULL DEFAULT 0,
  deleted BOOLEAN NOT NULL DEFAULT FALSE,
  CONSTRAINT pk_form_data PRIMARY KEY (id),
  CONSTRAINT fk_form_data_instance FOREIGN KEY (instance_id) REFERENCES eaio_workflow.process_instance (id)
);
CREATE UNIQUE INDEX uk_form_data_instance_node ON eaio_workflow.form_data (instance_id, node_key) WHERE deleted = FALSE;
COMMENT ON TABLE eaio_workflow.form_data IS '实例表单数据：同 (instance_id,node_key) upsert 最近一次；历史快照在 approval_record.form_snapshot';

CREATE TABLE eaio_workflow.process_form_binding (
  id BIGINT NOT NULL,
  definition_id BIGINT NOT NULL,
  node_key VARCHAR(64) NOT NULL,
  form_template_id BIGINT NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  CONSTRAINT pk_process_form_binding PRIMARY KEY (id),
  CONSTRAINT fk_process_form_binding_definition FOREIGN KEY (definition_id) REFERENCES eaio_workflow.process_definition (id),
  CONSTRAINT uk_process_form_binding_def_node UNIQUE (definition_id, node_key)
);
COMMENT ON TABLE eaio_workflow.process_form_binding IS '定义投影（派生表）：节点（含 START）→ 表单模板版本快照，发布时解析并冻结';
```

#### 4.3.3 `V3__flowable_engine.sql`

由 Flowable 7.1.x 官方 `flowable-engine` PostgreSQL 脚本生成：表名保持 `ACT_` 前缀、建在 `eaio_workflow` Schema（脚本内全部表名加 `eaio_workflow.` 前缀），包含 process 引擎必需的 `ACT_RE_*`、`ACT_GE_*`、`ACT_RU_*`、`ACT_HI_*`、`ACT_EVT_*` 表与索引。**纪律**：① 不手工改写官方列定义；② 不建外键到业务表；③ 引擎升级时对比官方 DDL 差异新增 `V5__flowable_upgrade_7_1_x.sql` 之类脚本；④ 本脚本只建表，不插数据（Flowable 自己的 property 行由引擎首次启动写入或官方脚本附带，按官方脚本原样保留）。

#### 4.3.4 `V4__event.sql`（workflow 事件表）

```sql
CREATE TABLE eaio_workflow.event_outbox (
  id BIGINT NOT NULL,
  event_id VARCHAR(64) NOT NULL,
  event_type VARCHAR(64) NOT NULL,
  aggregate_type VARCHAR(64),
  aggregate_id VARCHAR(64),
  payload_json TEXT NOT NULL,
  org_id BIGINT,
  operator_id BIGINT,
  status VARCHAR(16) NOT NULL DEFAULT 'PENDING',
  retry_count INT NOT NULL DEFAULT 0,
  next_retry_at TIMESTAMPTZ,
  last_error VARCHAR(512),
  awaiting_consumer BOOLEAN NOT NULL DEFAULT false,
  occurred_at TIMESTAMPTZ NOT NULL,
  published_at TIMESTAMPTZ,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  CONSTRAINT pk_event_outbox PRIMARY KEY (id),
  CONSTRAINT ck_event_outbox_status CHECK (status IN ('PENDING','PUBLISHED','DEAD'))
);
CREATE UNIQUE INDEX uk_event_outbox_event_id ON eaio_workflow.event_outbox (event_id);
CREATE INDEX idx_event_outbox_status ON eaio_workflow.event_outbox (status, next_retry_at);
CREATE INDEX idx_event_outbox_aggregate ON eaio_workflow.event_outbox (aggregate_type, aggregate_id);
COMMENT ON TABLE eaio_workflow.event_outbox IS '事务性发件箱（ProcessCompletedEvent）：与状态变更同事务写入；发布器 SKIP LOCKED 批量投递，5 次退避失败进 DEAD';

CREATE TABLE eaio_workflow.event_consume_record (
  id BIGINT NOT NULL,
  event_id VARCHAR(64) NOT NULL,
  consumer VARCHAR(64) NOT NULL,
  business_id VARCHAR(64),
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  CONSTRAINT pk_event_consume_record PRIMARY KEY (id)
);
CREATE UNIQUE INDEX uk_event_consume_record_dedupe ON eaio_workflow.event_consume_record (event_id, consumer, coalesce(business_id, ''));
CREATE INDEX idx_event_consume_record_created ON eaio_workflow.event_consume_record (created_at);
COMMENT ON TABLE eaio_workflow.event_consume_record IS '消费幂等记录（预留）：去重键 = 事件ID + 消费者 + 业务ID';
```

#### 4.3.5 `V1__baseline.sql`（approval）

```sql
CREATE SCHEMA IF NOT EXISTS eaio_approval;
COMMENT ON SCHEMA eaio_approval IS 'e-aio 统一审批中心（approval）：分级审批规则、审批记录（只追加）、发件箱';
```

#### 4.3.6 `V2__approval_tables.sql`

```sql
CREATE TABLE eaio_approval.approval_rule (
  id BIGINT NOT NULL,
  rule_code VARCHAR(64) NOT NULL,
  name VARCHAR(128) NOT NULL,
  biz_type VARCHAR(64) NOT NULL,
  org_id BIGINT NOT NULL DEFAULT 0,
  priority INT NOT NULL DEFAULT 100,
  condition_json JSONB NOT NULL DEFAULT '{}'::jsonb,
  target_def_key VARCHAR(64) NOT NULL,
  enabled BOOLEAN NOT NULL DEFAULT TRUE,
  description VARCHAR(512),
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  created_by BIGINT NOT NULL DEFAULT 0,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_by BIGINT NOT NULL DEFAULT 0,
  version INT NOT NULL DEFAULT 0,
  deleted BOOLEAN NOT NULL DEFAULT FALSE,
  CONSTRAINT pk_approval_rule PRIMARY KEY (id),
  CONSTRAINT ck_approval_rule_org CHECK (org_id >= 0),
  CONSTRAINT ck_approval_rule_priority CHECK (priority >= 0)
);
CREATE UNIQUE INDEX uk_approval_rule_code ON eaio_approval.approval_rule (rule_code) WHERE deleted = FALSE;
CREATE INDEX idx_approval_rule_biz ON eaio_approval.approval_rule (biz_type, org_id, priority) WHERE deleted = FALSE AND enabled = TRUE;
CREATE INDEX idx_approval_rule_target ON eaio_approval.approval_rule (target_def_key);
COMMENT ON TABLE eaio_approval.approval_rule IS '分级审批规则：按 biz_type + 组织（0=全局）+ 条件（金额/职级/组织）匹配目标流程定义';
COMMENT ON COLUMN eaio_approval.approval_rule.org_id IS '规则归属组织；0 表示全局/集团默认；匹配时按组织具体度（自身>祖先>全局）排序';
COMMENT ON COLUMN eaio_approval.approval_rule.condition_json IS '结构化条件：{"all|any":[{"field","op","value"}]}，字段白名单 amount/applicantLevel/orgId';

CREATE TABLE eaio_approval.approval_record (
  id BIGINT NOT NULL,
  instance_id BIGINT NOT NULL,
  task_id BIGINT,
  node_key VARCHAR(64) NOT NULL,
  node_name VARCHAR(128) NOT NULL,
  action VARCHAR(16) NOT NULL,
  operator_id BIGINT NOT NULL DEFAULT 0,
  operator_org_id BIGINT,
  comment VARCHAR(2000),
  attachment_ids JSONB,
  form_snapshot JSONB,
  detail JSONB,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  CONSTRAINT pk_approval_record PRIMARY KEY (id),
  CONSTRAINT ck_approval_record_action CHECK (action IN ('SUBMIT','APPROVE','REJECT','TRANSFER','ADD_SIGN','WITHDRAW','TERMINATE','URGE'))
);
CREATE INDEX idx_approval_record_instance ON eaio_approval.approval_record (instance_id, created_at, id);
CREATE INDEX idx_approval_record_operator ON eaio_approval.approval_record (operator_id, created_at DESC);
COMMENT ON TABLE eaio_approval.approval_record IS '审批记录（只追加，无统一列）：审批视角的提交/同意/驳回/转办/加签/撤回/终止/催办；instance_id 逻辑关联 workflow 实例（无跨 Schema 外键）';
COMMENT ON COLUMN eaio_approval.approval_record.form_snapshot IS '提交/审批时的表单数据快照（表单版本冻结）';
COMMENT ON COLUMN eaio_approval.approval_record.detail IS '扩展明细：SUBMIT 记 {ruleCode,defKey,defVersion}；TRANSFER/ADD_SIGN 记 from/to 或 userId';
```

#### 4.3.7 `V3__event.sql`（approval 事件表）

与 4.3.4 同构，Schema 换为 `eaio_approval`：`eaio_approval.event_outbox`（`ApprovalCompletedEvent`）、`eaio_approval.event_consume_record`。

### 4.4 迁移脚本组织

| 模块 | 版本 | 文件 | 内容 | 可重复性 |
|---|---|---|---|---|
| workflow | V1 | `db/migration/workflow/V1__baseline.sql` | 建 Schema `eaio_workflow` | 一次性 |
| workflow | V2 | `V2__workflow_tables.sql` | 9 张业务表（4.3.2） | 一次性 |
| workflow | V3 | `V3__flowable_engine.sql` | Flowable 7.1.x 官方 PostgreSQL DDL（加 Schema 前缀） | 一次性 |
| workflow | V4 | `V4__event.sql` | `event_outbox`、`event_consume_record` | 一次性 |
| approval | V1 | `db/migration/approval/V1__baseline.sql` | 建 Schema `eaio_approval` | 一次性 |
| approval | V2 | `V2__approval_tables.sql` | `approval_rule`、`approval_record` | 一次性 |
| approval | V3 | `V3__event.sql` | `event_outbox`、`event_consume_record` | 一次性 |

**纪律**：已发布迁移不可修改；建表与索引同脚本；Flowable 升级以新增脚本表达差异；CI 在 Testcontainers PG17 上真实执行（platform 册 6.2 阶段 5）。

### 4.5 种子数据

| 类别 | 内容 | 写入方式 |
|---|---|---|
| 权限点与菜单 | 7.3 的 `workflow:*` / `approval:*` 权限点（含 MENU/BUTTON/API）与菜单树 | **iam 侧**迁移或管理页登记（跨 Schema 写 `eaio_iam` 归属 iam；见 7.6） |
| 字典 | `workflow.node.type`、`workflow.task.status`、`workflow.instance.status`、`workflow.multi_instance.mode`、`workflow.timeout.action`、`approval.action` | platform `DictApi` 启动初始化器写入（各模块自己的 Initializer） |
| 示例定义/表单 | 无（生产不种示例）；dev profile 可选初始化器（不承诺） | dev 初始化器 |

### 4.6 Redis 键空间

本册**不新增独立 Redis 键**：幂等复用 platform 幂等键；分布式锁复用 `eaio_platform.shedlock`（ShedLock 锁名 `workflow:outbox:publish`、`workflow:timeout:scan`、`approval:outbox:publish`）；定义/规则不缓存（P1 直查）。Flowable 内部缓存由引擎管理（进程内）。

### 4.7 容量估算（假设：20 万单/年、5 节点、每节点 1.5 人）

| 表 | 年增行 | 3 年在线 | 说明 |
|---|---|---|---|
| `process_instance` | 20 万 | 60 万 | 单行 ~0.6 KB + 索引 |
| `process_task` | 150 万 | 450 万 | 单行 ~0.5 KB + 3 个索引 |
| `process_action` | ~200 万 | 600 万 | 单行 ~0.4 KB（JSONB detail） |
| `form_data` | ~30 万 | 90 万 | 单行 ~1–4 KB（表单 JSON） |
| `approval_record` | ~120 万 | 360 万 | 单行 ~0.8 KB（快照/附件 ID） |
| Flowable HI/RU 表 | ~3 倍任务量 | — | 引擎历史表随实例增长 |
| `event_outbox`（两模块） | ~40 万 | 清理后 30 天窗口 | PUBLISHED 30 天清理（P2 任务） |

总计 3 年业务表约 8–12 GB（含索引与 Flowable），单实例 PG 可承受；年单量 > 200 万时按 `process_instance.started_at` / `process_task.created_at` 月分区（P2，7.6）。

### 4.8 保留与归档

- 业务表在线保留 3 年（与 iam/audit 口径一致）；归档/冷存为 P2（登记 7.6）；P1 不自动删除。
- `event_outbox`：`PUBLISHED` 保留 30 天清理（P2 定时任务）；`DEAD` 长期保留待人工重投；`event_consume_record` 保留 30 天（P2 清理）。
- 逻辑删除：`process_definition`/`form_template`/`approval_rule` 可软删；`process_instance/task/action`、`approval_record` 不删（实例终止用状态，不删行）。

---

## 5. 接口契约（冻结 V1）

**通用约定**：所有 REST 路径前缀 `/api`；`POST` + JSON；响应 `Result<T>`（`code/message/data/traceId`）；分页 `PageResult<T>`（`list/total/pageNum/pageSize`）；错误码见 7.1；鉴权 `@PreAuthorize("hasAuthority('<权限点>')")`（权限点见 7.3）；写接口（提交/动作/保存/发布/删除/重试）**必须**带 `Idempotency-Key` 请求头（platform 幂等拦截，缺失 → 通用段 `10001`）；`cmd` 中不含 `operatorId/orgId/superAdmin`（从 `TenantCtxProvider` 取）；DTO 用 Java `record`。跨模块调用走 Java API（5.3），不经 REST。

### 5.1 REST 端点总览

#### 5.1.1 workflow（`/api/workflow/**`）

> `instance/Start` 固定 `source=DIRECT`（忽略客户端传入的 source）；`source=APPROVAL` 仅由 approval 内部经 `ProcessApi.start` 使用。`*:all` 权限的"全部"视图由控制器校验权限后按当前组织子树过滤（`superAdmin` 不限）。

| 端点 | 入参 | 出参 | 权限 | 幂等 |
|---|---|---|---|---|
| `definition/GetPage` | `DefinitionQuery` | `PageResult<ProcessDefinitionDTO>` | `workflow:definition:list` | — |
| `definition/Get` | `{id}` | `ProcessDefinitionDTO`（含 `bpmnXml`） | `workflow:definition:query` | — |
| `definition/Save` | `DefinitionSaveCmd` | `ProcessDefinitionDTO` | `workflow:definition:save` | 写 |
| `definition/Copy` | `{id}` | `ProcessDefinitionDTO`（新 DRAFT） | `workflow:definition:save` | 写 |
| `definition/Publish` | `{id}` | `ProcessDefinitionDTO` | `workflow:definition:publish` | 写 |
| `definition/State` | `{id, action}`（`SUSPEND/RESUME/ARCHIVE`） | `ProcessDefinitionDTO` | `workflow:definition:state` | 写 |
| `definition/Del` | `{id}` | — | `workflow:definition:del` | 写 |
| `definition/GetVersions` | `{defKey}` | `List<ProcessDefinitionDTO>` | `workflow:definition:list` | — |
| `definition/Diff` | `{fromId, toId}` | `DefinitionDiffDTO` | `workflow:definition:query` | — |
| `instance/Start` | `ProcessStartCmd` | `ProcessInstanceDTO` | `workflow:instance:start` | 写 |
| `instance/Get` | `{instanceId}` | `ProcessInstanceDTO` | `workflow:instance:query` | — |
| `instance/GetPage` | `ProcessInstanceQuery` | `PageResult<ProcessInstanceDTO>` | `workflow:instance:list` | — |
| `instance/Suspend` | `{instanceId, reason}` | `ProcessInstanceDTO` | `workflow:instance:suspend` | 写 |
| `instance/Resume` | `{instanceId}` | `ProcessInstanceDTO` | `workflow:instance:resume` | 写 |
| `instance/Terminate` | `{instanceId, reason}` | `ProcessInstanceDTO` | `workflow:instance:terminate` | 写 |
| `instance/Withdraw` | `{instanceId, reason}` | `ProcessInstanceDTO` | `workflow:instance:withdraw` | 写 |
| `instance/GetTimeline` | `{instanceId}` | `List<ProcessActionDTO>` | `workflow:instance:query` | — |
| `task/GetPending` | `TaskQuery` | `PageResult<TaskDTO>` | `workflow:task:list` | — |
| `task/GetDone` | `TaskQuery` | `PageResult<TaskDTO>` | `workflow:task:done` | — |
| `task/GetByInstance` | `{instanceId}` | `List<TaskDTO>` | `workflow:task:list` | — |
| `task/Get` | `{taskId}` | `TaskDTO` | `workflow:task:list` | — |
| `task/Complete` | `TaskCompleteCmd` | `TaskCompleteResult` | `workflow:task:complete` | 写 |
| `task/Transfer` | `TaskTransferCmd` | `TaskDTO` | `workflow:task:transfer` | 写 |
| `task/AddSign` | `TaskAddSignCmd` | `TaskDTO` | `workflow:task:addsign` | 写 |
| `task/Urge` | `{taskId}` | — | `workflow:task:urge` | 写 |
| `form/GetPage` | `FormTemplateQuery` | `PageResult<FormTemplateDTO>` | `workflow:form:list` | — |
| `form/Get` | `{id}` | `FormTemplateDTO` | `workflow:form:query` | — |
| `form/Save` | `FormTemplateSaveCmd` | `FormTemplateDTO` | `workflow:form:save` | 写 |
| `form/Publish` | `{id}` | `FormTemplateDTO` | `workflow:form:publish` | 写 |
| `form/Archive` | `{id}` | — | `workflow:form:archive` | 写 |
| `form/Validate` | `{templateId, data}` | `FormValidationResult` | `workflow:form:query` | — |
| `form/GetData` | `{instanceId, nodeKey}` | `FormDataDTO` | `workflow:instance:query` | — |
| `stats/Get` | `TaskStatsQuery` | `TaskStatsDTO` | `workflow:stats:view` | — |
| `event/GetPage` | `OutboxEventQuery` | `PageResult<OutboxEventDTO>` | `workflow:event:list` | — |
| `event/Retry` | `{id}` | — | `workflow:event:retry` | 写 |

#### 5.1.2 approval（`/api/approval/**`）

| 端点 | 入参 | 出参 | 权限 | 幂等 |
|---|---|---|---|---|
| `submit` | `ApprovalSubmitCmd` | `ApprovalSubmitResultDTO` | `approval:submit` | 写 |
| `task/GetPending` | `ApprovalTaskQuery` | `PageResult<ApprovalTaskDTO>` | `approval:task:list` | — |
| `task/GetDone` | `ApprovalTaskQuery` | `PageResult<ApprovalTaskDTO>` | `approval:task:done` | — |
| `task/Approve` | `ApprovalActionCmd` | `ApprovalActionResultDTO` | `approval:task:approve` | 写 |
| `task/Reject` | `ApprovalActionCmd` | `ApprovalActionResultDTO` | `approval:task:reject` | 写 |
| `task/Transfer` | `ApprovalTransferCmd` | — | `approval:task:transfer` | 写 |
| `task/AddSign` | `ApprovalAddSignCmd` | — | `approval:task:addsign` | 写 |
| `task/Urge` | `{taskId}` | — | `approval:task:urge` | 写 |
| `instance/GetInitiated` | `ApprovalInstanceQuery` | `PageResult<ApprovalInstanceDTO>` | `approval:instance:list` | — |
| `instance/GetDetail` | `{instanceId}` | `ApprovalDetailDTO` | `approval:instance:detail` | — |
| `instance/GetTimeline` | `{instanceId}` | `List<ApprovalTimelineItem>` | `approval:instance:detail` | — |
| `instance/Withdraw` | `{instanceId, reason}` | — | `approval:instance:withdraw` | 写 |
| `record/GetPage` | `ApprovalRecordQuery` | `PageResult<ApprovalRecordDTO>` | `approval:record:list` | — |
| `rule/GetPage` | `ApprovalRuleQuery` | `PageResult<ApprovalRuleDTO>` | `approval:rule:list` | — |
| `rule/Save` | `ApprovalRuleSaveCmd` | `ApprovalRuleDTO` | `approval:rule:save` | 写 |
| `rule/Del` | `{ruleId}` | — | `approval:rule:del` | 写 |
| `stats/Get` | `ApprovalStatsQuery` | `ApprovalStatsDTO` | `approval:stats:view` | — |
| `event/GetPage` | `OutboxEventQuery` | `PageResult<OutboxEventDTO>` | `approval:event:list` | — |
| `event/Retry` | `{id}` | — | `approval:event:retry` | 写 |

**`*:all` 权限**：`workflow:instance:all`、`workflow:task:all`、`approval:instance:all`、`approval:task:all` 允许查看全部（非 `superAdmin` 仍按当前组织子树过滤）。

### 5.2 DTO 定义（record）

```java
// ── workflow.api.dto ──
enum ProcessSource { APPROVAL, DIRECT }
enum TaskAction { APPROVE, REJECT }
enum MultiInstanceMode { NONE, ALL, ANY }

record ProcessStartCmd(@NotBlank String defKey, Integer defVersion,
                       @NotBlank String bizType, @NotBlank String bizId,
                       @NotBlank String title, Map<String,Object> summary, String bizUrl,
                       ProcessSource source, Map<String,Object> variables,
                       Map<String,Object> formData) {}

record ProcessInstanceDTO(Long id, String defKey, Integer defVersion, String bizType, String bizId,
                          String title, Map<String,Object> summary, String bizUrl, String source,
                          Long initiatorId, Long orgId, String status, String result,
                          String currentNodeKey, String currentNodeName,
                          Instant startedAt, Instant endedAt, Integer version) {}

record ProcessInstanceQuery(String bizType, String bizId, String defKey, String status,
                            Long initiatorId, Long orgId, String source, String keyword,
                            Instant startedFrom, Instant startedTo, int pageNum, int pageSize) {}

record TaskDTO(Long id, Long instanceId, String nodeKey, String nodeName,
               Long assigneeId, Long assigneeOrgId, String status, String action,
               Instant dueAt, Instant completedAt, Integer version,
               String defKey, Integer defVersion, String bizType, String bizId,
               String title, Map<String,Object> summary, String bizUrl, String source,
               Long initiatorId, Long orgId, Instant startedAt) {}

record TaskQuery(String bizType, String defKey, String status, String source,
                 Long assigneeId, Long orgId, String keyword, Boolean overdueOnly,
                 Instant createdFrom, Instant createdTo, int pageNum, int pageSize) {}

record TaskCompleteCmd(@NotNull Long taskId, @NotNull TaskAction action,
                       String comment, List<Long> attachmentIds,
                       Map<String,Object> formData, Map<String,Object> variables,
                       Integer version) {}

record TaskCompleteResult(Long instanceId, Long taskId, boolean instanceEnded,
                          String instanceStatus, String result) {}

record TaskTransferCmd(@NotNull Long taskId, @NotNull Long targetUserId, String comment, Integer version) {}
record TaskAddSignCmd(@NotNull Long taskId, @NotNull Long userId, String comment, Integer version) {}

record TaskStatsQuery(String bizType, String defKey, Long orgId, String source,
                      Instant from, Instant to) {}
record TaskStatsDTO(long totalStarted, long approved, long rejected, long withdrawn, long terminated,
                    long pending, long overdue, Double avgDurationSeconds, Double p95DurationSeconds,
                    List<DefStatDTO> byDefinition) {}
record DefStatDTO(String defKey, String name, long started, long approved, long pending,
                  long overdue, Double avgDurationSeconds) {}

record FormTemplateDTO(Long id, String formKey, String name, Integer formVersion, String status,
                       Map<String,Object> schemaJson, Map<String,Object> uiSchemaJson,
                       String description, Instant publishedAt, Integer version) {}
record FormTemplateQuery(String formKey, String status, String keyword, int pageNum, int pageSize) {}
record FormTemplateSaveCmd(Long id, @NotBlank String formKey, @NotBlank String name,
                           @NotEmpty Map<String,Object> schemaJson,
                           Map<String,Object> uiSchemaJson, String description) {}
record FormDataDTO(Long id, Long instanceId, String nodeKey, Long formTemplateId,
                   Integer formVersion, Map<String,Object> dataJson) {}
record FormDataSaveCmd(@NotNull Long instanceId, @NotBlank String nodeKey,
                       @NotNull Long formTemplateId, @NotNull Integer formVersion,
                       @NotNull Map<String,Object> dataJson) {}
record FormValidationResult(boolean valid, List<FormFieldError> errors) {}
record FormFieldError(String field, String message) {}

record ProcessActionDTO(Long id, String action, String nodeKey, Long operatorId,
                        String comment, Map<String,Object> detail, Instant createdAt) {}

record DefinitionQuery(String defKey, String category, String status, String keyword,
                       int pageNum, int pageSize) {}
record DefinitionSaveCmd(Long id, @NotBlank String defKey, @NotBlank String name,
                         String category, @NotBlank String bpmnXml,
                         Map<String,Object> variableSchema, String bizResourceCode,
                         String description) {}
record DefinitionStateCmd(@NotNull Long id, @NotBlank String action) {}
record DefinitionDiffDTO(ProcessDefinitionDTO from, ProcessDefinitionDTO to,
                         List<String> addedNodes, List<String> removedNodes,
                         List<String> changedNodes, List<String> changedBindings) {}
record InstanceActionCmd(@NotNull Long instanceId, String reason) {}

// ── workflow.api.events ──
record ProcessCompletedEvent(String eventId, Long instanceId, String defKey, Integer defVersion,
                             String bizType, String bizId, String source, String status,
                             String result, Long initiatorId, Long orgId,
                             Long operatorId, String reason, Instant endedAt) {}

record OutboxEventDTO(Long id, String eventId, String eventType, String status,
                      Integer retryCount, String lastError, Instant occurredAt,
                      Instant publishedAt) {}
record OutboxEventQuery(String eventType, String status, Instant from, Instant to,
                        int pageNum, int pageSize) {}

// ── approval.api.dto ──
record ApprovalSubmitCmd(@NotBlank String bizType, @NotBlank String bizId,
                         @NotBlank String title, Map<String,Object> summary, String bizUrl,
                         BigDecimal amount, Integer applicantLevel,
                         Map<String,Object> variables, Map<String,Object> formData) {}
record ApprovalSubmitResultDTO(Long instanceId) {}

record ApprovalTaskDTO(Long taskId, Long instanceId, String nodeKey, String nodeName,
                       String status, String action, Instant dueAt, Instant completedAt,
                       String bizType, String bizId, String title, Map<String,Object> summary,
                       String bizUrl, Long initiatorId, Long orgId, String source) {}
record ApprovalTaskQuery(String bizType, String title, Long orgId, Boolean overdueOnly,
                         Instant createdFrom, Instant createdTo, int pageNum, int pageSize) {}

record ApprovalActionCmd(@NotNull Long taskId, String comment, List<Long> attachmentIds,
                         Map<String,Object> formData, Map<String,Object> variables,
                         Integer version) {}
record ApprovalActionResultDTO(Long instanceId, Long taskId, boolean instanceEnded,
                               String instanceStatus, String result) {}
record ApprovalTransferCmd(@NotNull Long taskId, @NotNull Long targetUserId, String comment, Integer version) {}
record ApprovalAddSignCmd(@NotNull Long taskId, @NotNull Long userId, String comment, Integer version) {}

record ApprovalInstanceDTO(Long instanceId, String bizType, String bizId, String title,
                           Long orgId, Long initiatorId, String status, String result,
                           String currentNodeName, Instant startedAt, Instant endedAt) {}
record ApprovalInstanceQuery(String bizType, String title, String status,
                             Instant startedFrom, Instant startedTo, int pageNum, int pageSize) {}
record ApprovalDetailDTO(ApprovalInstanceDTO instance, List<ApprovalTaskDTO> tasks,
                         List<ApprovalTimelineItem> timeline, FormTemplateDTO formTemplate,
                         List<FormDataDTO> formData, String ruleCode, String defKey) {}

record ApprovalTimelineItem(int seq, String nodeKey, String nodeName, String action,
                            Long operatorId, String operatorName, String comment,
                            List<Long> attachmentIds, Map<String,Object> formSnapshot,
                            Instant occurredAt, String origin) {}
record ApprovalRecordDTO(Long id, Long instanceId, Long taskId, String nodeKey, String nodeName,
                         String action, Long operatorId, String comment,
                         List<Long> attachmentIds, Map<String,Object> formSnapshot,
                         Map<String,Object> detail, Instant createdAt) {}
record ApprovalRecordQuery(Long instanceId, String action, Long operatorId,
                           Instant from, Instant to, int pageNum, int pageSize) {}

record ApprovalRuleDTO(Long id, String ruleCode, String name, String bizType, Long orgId,
                       Integer priority, Map<String,Object> conditionJson, String targetDefKey,
                       Boolean enabled, String description, Integer version) {}
record ApprovalRuleSaveCmd(Long id, @NotBlank String ruleCode, @NotBlank String name,
                           @NotBlank String bizType, @NotNull Long orgId,
                           Integer priority, Map<String,Object> conditionJson,
                           @NotBlank String targetDefKey, Boolean enabled, String description) {}
record ApprovalRuleQuery(String bizType, String keyword, Boolean enabled, Long orgId,
                         int pageNum, int pageSize) {}
record ApprovalStatsQuery(String bizType, String defKey, Long orgId, Instant from, Instant to) {}
record ApprovalStatsDTO(long totalStarted, long approved, long rejected, long withdrawn,
                        long terminated, long pending, long overdue,
                        Double avgDurationSeconds, Double p95DurationSeconds,
                        List<DefStatDTO> byDefinition) {}

// ── approval.api.events ──
record ApprovalCompletedEvent(String eventId, Long instanceId, String bizType, String bizId,
                              String result, Long initiatorId, Long orgId,
                              Long operatorId, Instant completedAt) {}
```

> `ApprovalDetailDTO` 中的 `FormTemplateDTO/FormDataDTO/DefStatDTO` 复用 `workflow.api.dto`（approval 依赖 workflow.api 合法）。`DefStatDTO` 在 approval.api 侧以 `import` 引用，不重复定义。
> `ProcessStartCmd.source` 为空按 `DIRECT`；`ApprovalTaskQuery/ApprovalInstanceQuery` 不含 `source`（approval 固定只查 `APPROVAL`）；`TaskQuery.assigneeId` 仅管理员路径使用（普通路径忽略）。

### 5.3 Java API（`api` 包，冻结 V1）

#### 5.3.1 `workflow.api`

```java
public interface ProcessApi {
    long start(ProcessStartCmd cmd);                          // 返回 instanceId；source 由调用方设置
    ProcessInstanceDTO get(long instanceId);
    PageResult<ProcessInstanceDTO> getPage(ProcessInstanceQuery query);
    void suspend(long instanceId, String reason);
    void resume(long instanceId);
    void terminate(long instanceId, String reason);
    void withdraw(long instanceId, String reason);
}

public interface TaskApi {
    PageResult<TaskDTO> getPending(TaskQuery query);          // assignee 强制为当前用户（query.assigneeId 忽略）
    PageResult<TaskDTO> getDone(TaskQuery query);
    List<TaskDTO> getByInstance(long instanceId);
    TaskDTO get(long taskId);
    TaskCompleteResult complete(TaskCompleteCmd cmd);         // APPROVE/REJECT
    void transfer(TaskTransferCmd cmd);
    void addSign(TaskAddSignCmd cmd);
    void urge(long taskId);
    TaskStatsDTO stats(TaskStatsQuery query);
}

public interface FormApi {
    FormTemplateDTO getTemplate(long templateId);
    PageResult<FormTemplateDTO> getPage(FormTemplateQuery query);
    FormTemplateDTO save(FormTemplateSaveCmd cmd);
    FormTemplateDTO publish(long templateId);
    void archive(long templateId);
    FormDataDTO getData(long instanceId, String nodeKey);
    FormValidationResult validate(long templateId, Map<String,Object> data);
}
```

**语义**：① 所有方法在调用方事务内同步执行（`REQUIRED`），不吞异常；② 当前用户/组织从 `TenantCtxProvider` 取，入参不含 operator；③ `getPending/getDone` 的 `assignee` 永远取当前用户，`*:all` 权限的"全部"视图由 REST 控制器传入 `assigneeId` 仅管理员路径使用（控制器校验权限后走内部查询，不经 `TaskApi`）；④ `complete/transfer/addSign/urge` 幂等由请求键 + 任务 `version` 保证；⑤ `start` 的 `source=APPROVAL` 仅 approval 使用（`DIRECT` 默认），**REST `instance/Start` 强制 `DIRECT`（忽略客户端传入的 source）**；⑥ `stats` 只读，不开启事务（`NOT_SUPPORTED`）。

#### 5.3.2 `approval.api`

```java
public interface ApprovalApi {
    long submit(ApprovalSubmitCmd cmd);                       // 返回 instanceId
    PageResult<ApprovalTaskDTO> getPending(ApprovalTaskQuery query);
    PageResult<ApprovalTaskDTO> getDone(ApprovalTaskQuery query);
    PageResult<ApprovalInstanceDTO> getInitiated(ApprovalInstanceQuery query);
    ApprovalDetailDTO getDetail(long instanceId);
    List<ApprovalTimelineItem> getTimeline(long instanceId);
    ApprovalActionResultDTO approve(ApprovalActionCmd cmd);
    ApprovalActionResultDTO reject(ApprovalActionCmd cmd);
    void transfer(ApprovalTransferCmd cmd);
    void addSign(ApprovalAddSignCmd cmd);
    void urge(long taskId);
    void withdraw(long instanceId, String reason);
    PageResult<ApprovalRecordDTO> getRecords(ApprovalRecordQuery query);
    ApprovalRuleDTO saveRule(ApprovalRuleSaveCmd cmd);
    void deleteRule(long ruleId);
    PageResult<ApprovalRuleDTO> getRulePage(ApprovalRuleQuery query);
    ApprovalStatsDTO stats(ApprovalStatsQuery query);
}
```

**语义**：① `submit/approve/reject/transfer/addSign/urge/withdraw` 在调用方事务内执行，内部调 `workflow.api`；② `getPending/getDone/getInitiated` 强制当前用户，`*:all` 由控制器管理员路径处理；③ `approve/reject` 返回实例是否结束与结果；④ 业务模块只依赖 `ApprovalApi` 与 `ApprovalCompletedEvent`。

#### 5.3.3 上游增量契约需求（M5 门禁，iam 负责落地）

本册需要的两项 iam 能力在 P1-4 冻结的 `iam.api` 中**尚不存在**，M5 由 iam 侧增补（新增接口不破坏既有契约；workflow 经 `IamDirectoryAdapter`/`IamAccessGrantAdapter` 适配，签名变化只影响适配器）：

```java
// com.eaio.iam.api.AccessGrantApi（建议签名）
public interface AccessGrantApi {
    long grant(AccessGrantCmd cmd);                 // 幂等 upsert：同 (grantee, grantType, resourceCode, businessId) 有效记录续期
    int revoke(String resourceCode, String businessId);   // 实例结束：该单据全部有效 grant 置 EXPIRED/REVOKED，返回条数
}
record AccessGrantCmd(String grantType, long granteeUserId, String resourceCode,
                      String businessId, List<Long> orgIds, Instant validFrom, Instant validTo) {}

// com.eaio.iam.api.DirectoryApi（建议签名）
public interface DirectoryApi {
    List<Long> listUserIdsByRole(String roleCode, long orgId, boolean includeChildren);
    List<Long> listUserIdsByPositionLevel(long orgId, boolean includeChildren, short minLevel);
    short getUserPositionLevel(long userId);        // 0 = 无岗位/未设置
    Long getUserPrimaryOrgId(long userId);
}
```

**验收**：`AccessGrantApi` 写入的 `access_grant` 能被 `DataScopeApi.resolveDataScope` 生效（跨公司审批人可见该 `business_id`），`revoke` 后不可见；`DirectoryApi` 返回在职用户（`ACTIVE`）。若 iam 选择以其他签名提供，须在 iam 册登记并同步本册 7.6 与适配器。**Flowable 兼容性 spike**：M5 先验证 Flowable 7.1.x 与 Spring Boot 4.1.x / Java 21 启动、Flyway 建表、事务回滚与 `database-table-prefix`；不通过则按 2.4.1 回退手工装配或升级 Flowable 版本（需评审）。

### 5.4 事件契约

| 事件 | 发布方 | 载荷 | 触发时机 | eventId |
|---|---|---|---|---|
| `ProcessCompletedEvent` | workflow | `eventId, instanceId, defKey, defVersion, bizType, bizId, source, status, result, initiatorId, orgId, operatorId, reason, endedAt` | 实例进入 `COMPLETED/TERMINATED/WITHDRAWN` 的同一事务写 outbox | `process-completed:<instanceId>` |
| `ApprovalCompletedEvent` | approval | `eventId, instanceId, bizType, bizId, result(APPROVED/REJECTED/WITHDRAWN/TERMINATED), initiatorId, orgId, operatorId, completedAt` | approval 监听 `ProcessCompletedEvent(source=APPROVAL)` 后写 outbox（同事务 REQUIRES_NEW） | `approval-completed:<instanceId>` |

**载荷纪律**：只放 ID 与标量；不放评论/表单内容/附件（业务方按需查 `ApprovalApi.getDetail`）；字段只增不改；新增字段默认值向后兼容。**消费约定**：同步 `@EventListener` + `REQUIRES_NEW` + `<100ms` + 按 `event_id` 幂等（`event_consume_record` 或业务状态机）；异常抛出触发 outbox 重试；消费方不在发布方事务内。

### 5.5 前端调用约定

- `request` 封装：`baseURL=/api`；POST JSON；`Result.code === 0` 为成功；`code !== 0` 统一提示 `message`（字段校验类 `10000`/`23016` 可展开字段错误）。
- 写请求统一带 `Idempotency-Key: <uuid>`（提交、同意、驳回、转办、加签、催办、撤回、保存、发布、规则保存/删除、重试）。
- 附件：先调 platform `FileApi.upload` 得 `fileId`，动作提交 `attachmentIds`；不直传业务接口。
- 审批中心轮询/刷新：列表操作后重新拉取；待办角标可轮询（P1 无推送，登记 7.6）。
- 错误展示：`23011` 任务已处理 → 刷新列表；`23007` 实例状态不允许 → 刷新详情；`23010/24013` 无权限 → 提示并返回列表；`23012/23013` 无可用审批人 → 提示联系管理员。

### 5.6 幂等与错误语义

- 幂等键由 platform 拦截并缓存首次响应；本册写接口全部接入。
- 任务动作以 `task.version` 乐观锁 + 行锁双保险；并发同任务仅一个成功，其余 `23011`。
- 同一 `(bizType,bizId)` 活动实例唯一由 DB 部分唯一索引兜底（`23008`/`24014`）。
- 审批记录与任务动作同事务；事件与状态同事务（outbox）；**不存在**"记录成功但任务未完成"或"任务完成但无事件"的中间态。

---

## 6. 测试与验收

### 6.1 单元测试清单（Surefire，无容器）

| 用例 | 目标 | 关键断言 |
|---|---|---|
| UT-WF-01 | `ConditionEvaluator` 全部算符与嵌套组合 | EQ/NE/GT/GE/LT/LE/IN/NOT_IN/CONTAINS/IS_NULL/NOT_NULL/BETWEEN；缺失变量语义；类型不匹配为假 |
| UT-WF-02 | `BpmnValidator` 白名单/图校验 | 拒绝 serviceTask/timer/boundary/callActivity、多层子流程、不可达节点、无默认边的排他网关、重复 id、XXE/DTD、>512KB |
| UT-WF-03 | `GatewayRouter` 路由 | 条件命中顺序、默认边、并行 fork 分支、链式网关、`__cond_*` 变量生成 |
| UT-WF-04 | `AssigneeResolver` 五策略 | ORG_MANAGER 向上找/停用跳过/无候选人、ROLE/POSITION_LEVEL 委托 `DirectoryApi`、去重保序、SoD 剔除与全剔除 |
| UT-WF-05 | `TaskActionService` 策略 | NONE/ALL/ANY 完成与取消；ALL 中间同意不调 Flowable；ANY 首完成取消其余；加签后语义；驳回终止 |
| UT-WF-06 | 实例状态机 | 挂起/恢复/终止/撤回前置条件；撤回需无 APPROVE/REJECT；`23007/23027` |
| UT-WF-07 | `FormValidator` | 白名单子集全部关键字、未知字段拒绝、只读字段忽略、date/date-time/整数/正则/枚举/区间 |
| UT-WF-08 | 表单/定义版本 | 发布不可变、复制新版本、选版（最新 PUBLISHED）、停用不影响运行实例 |
| UT-WF-09 | `TimeoutScanService` | REMIND 间隔与一次提醒、ESCALATE 只一次、挂起实例跳过、跳过原因记录、单任务异常隔离 |
| UT-WF-10 | 错误映射 | 每个错误码至少一个触发路径（7.1 全表覆盖） |
| UT-APR-01 | `ApprovalRuleMatcher` | 组织具体度（自身>祖先>全局）→ priority → id；条件金额/职级/组织；无命中 `24004`；规则 org 路径前缀 |
| UT-APR-02 | `ApprovalTimelineService` 合并 | approval_record 与 process_action 排序；同 (task,action) 去重取记录；URGE/REMIND/ESCALATE 保留 |
| UT-APR-03 | 提交/动作前置校验 | 驳回 comment 必填、附件归属、重复提交、非参与者查看 `24013` |
| UT-APR-04 | 事件监听收口 | `ProcessCompletedEvent` 幂等（consume_record 冲突跳过）；终止补记录；非 APPROVAL 忽略 |
| UT-APR-05 | 统计口径 | 各状态计数、overdue 当前时刻、p95 与均值、时间窗校验 `24012` |

### 6.2 集成测试（Failsafe + Testcontainers PG17）

| 用例 | 场景 | 断言 |
|---|---|---|
| IT-WF-01 | 定义发布→发起→单节点同意→完成 | 实例 COMPLETED/APPROVED；任务/动作/outbox 行齐全；`ProcessCompletedEvent` 可被测试监听器收到 |
| IT-WF-02 | 条件分支（金额 ≥50000 走财务，否则经理） | 两分支各一用例；`process_condition` 与生成表达式生效；默认边 |
| IT-WF-03 | 会签 ALL 与或签 ANY | ALL：中间同意不流转、最后同意流转、任一驳回终止；ANY：首完成取消其余（CANCELLED） |
| IT-WF-04 | 跨组织（子公司发起 → 集团负责人审批） | `access_grant` 创建/续期；审批人可查该单据（经 iam）；完成后 grant 撤销 |
| IT-WF-05 | SoD 排除 | 冲突候选人被剔除；全剔除 `23013`；转办/加签同校验 |
| IT-WF-06 | 版本管理 | 旧版本实例继续按旧定义运行；新发起取最新 PUBLISHED；停用/归档后新发起 `23002` |
| IT-WF-07 | 动态表单 | START 表单校验与落库；节点表单快照；未知字段 `23016`；模板升级不影响旧实例 |
| IT-WF-08 | 超时 | REMIND 发通知（NoticeApi 测试替身）；ESCALATE 转给上级并通知；挂起跳过；重复扫描不重复提醒 |
| IT-WF-09 | 并发与幂等 | 同任务并发同意仅 1 成功（其余 `23011`）；同 `Idempotency-Key` 重放返回首次；会签并发完成判定串行化 |
| IT-WF-10 | 挂起/恢复/终止/撤回 | Flowable 状态与本地状态一致；待办动作被拒 `23007`；撤回后 `WITHDRAWN` 且事件 |
| IT-WF-11 | Outbox 可靠 | 业务回滚 → 无 outbox 行；投递失败退避→DEAD→Retry 重投；重复投递消费方幂等 |
| IT-APR-01 | 统一审批中心 | 业务模块 `ApprovalApi.submit` → 待办/已办/我发起/详情/时间线正确；`source=APPROVAL` 过滤 |
| IT-APR-02 | 分级规则 | 金额/职级/公司三维度各一用例；优先级与组织具体度；命中 ruleCode 写入记录 |
| IT-APR-03 | 审批动作编排 | approve/reject/transfer/addSign/urge/withdraw 记录与任务状态一致；驳回 comment 必填；事务回滚不留记录 |
| IT-APR-04 | 业务回写闭环 | 业务模块监听 `ApprovalCompletedEvent` 推进状态；重投不重复推进；REJECTED/WITHDRAWN/TERMINATED 各一用例 |
| IT-APR-05 | 时间线回放 | 记录 + 动作合并顺序正确；终止（workflow 管理员）补 TERMINATE 记录 |
| IT-APR-06 | 统计 | 与造数一致（含 overdue、p95）；时间窗边界 |

**测试替身**：`NoticeApi`/`FileApi`/`SoDCheckApi`/`AccessGrantApi`/`DirectoryApi` 以 `@TestConfiguration` 内存替身实现（同进程接口）；Flowable 用真实内嵌引擎 + PG17（不 mock 引擎）；每个 IT 用例开头显式设置 `TenantContext`（沿用 platform 册教训，避免上下文串味）。

### 6.3 架构测试（ArchUnit，CI 门禁）

| 规则 | 断言 |
|---|---|
| A1 模块边界 | 只有 `com.eaio.workflow.api..` / `com.eaio.approval.api..` 可被其他模块依赖；`workflow` 不依赖 `approval` 任何包；`approval` 只依赖 `workflow.api` |
| A2 分层 | `api` 不依赖 `application/domain/infrastructure`；`application` 不依赖 `infrastructure.web`；`domain` 不依赖 Spring Web/MyBatis |
| A3 模块登记 | `workflow`/`approval` 根包带 `@ApplicationModule`，`allowedDependencies` 与 2.1 一致 |
| A4 错误码 | 两模块抛出的业务异常码落在 23000–23999 / 24000–24999（P1-1 已有断言的延续） |
| A5 表名/Schema | 两模块 Mapper/实体引用的表全部带 `eaio_workflow.` / `eaio_approval.` 前缀；无跨 Schema 关联/写 |
| A6 事件 | 事件类在 `api.events` 包、为 record、字段仅 ID/标量/枚举；事件发布只经 outbox |
| A7 安全 | 控制器方法全部带 `@PreAuthorize`；写接口声明幂等；`@AuditLog` 覆盖 3.13.2 清单；无 `@InterceptorIgnore` |

### 6.4 安全专项

- BPMN XXE/实体膨胀：构造恶意 XML 断言拒绝且不解析外部实体（`23003`）。
- 表达式注入：条件值含 `${...}`/引号/分号 → 只作为 JSON 值存储与比较，不进入 JUEL；生成的 `expr_text` 只含白名单 key。
- 任务 IDOR：A 用户对 B 的任务调用 complete/transfer/addSign → `23010`/`24013`；管理员跨组织按子树限制。
- 跨公司：无 grant 时审批人查单据被 iam 拒绝；有 grant 仅该 `businessId` 可见；完成后不可见。
- 表单：未知字段、超长值（>64KB）、非法 pattern、只读字段篡改 → `23016`/`23015`。
- 附件：引用他人文件/不存在文件 → `24009`。
- 幂等：重复提交不产生第二实例（`23008/24014`）；重复动作不产生第二条审批记录。
- 审计：发布定义、规则变更、终止/撤回、同意/驳回产生审计事件（`@AuditLog` 断言，STRONG 项同步落库）。

### 6.5 性能目标（PG17，单实例，含索引）

| 场景 | 目标（P95） | 备注 |
|---|---|---|
| `ProcessApi.start`（含首节点解析与授权） | ≤ 300 ms | 不含业务侧校验 |
| `TaskApi.complete`（单任务） | ≤ 500 ms | 含 Flowable 完成 + 下一节点解析 + 事件 outbox |
| 待办分页（1000 万任务量级） | ≤ 300 ms | 命中 `idx_process_task_pending_assignee` |
| 审批详情 + 时间线（50 条） | ≤ 500 ms | 2–3 次查询 |
| 统计（366 天窗、百万实例） | ≤ 2 s | 走索引；必要时 M8 加汇总表（7.6） |
| 超时扫描 200 任务 | ≤ 5 s | 单轮上限 200，逐条隔离 |
| 并发 | 50 并发任务动作无死锁/重复 | 行锁顺序固定（实例→任务） |

### 6.6 验收清单（对照验收锚点）

| 锚点 | 验收方式 |
|---|---|
| A1 闭环 | IT-WF-01/02/03/04/08 + IT-APR-01/04 |
| A2 审批中心 | IT-APR-01/05 |
| A3 分级规则 | IT-APR-02 |
| A4 状态/事件一致 | IT-WF-06/10/11 + IT-APR-04 |
| A5 幂等并发 | IT-WF-09 + 6.4 幂等项 |
| A6 跨公司授权 | IT-WF-04 + 6.4 跨公司项 |
| A7 架构 | 6.3 A1–A7 全绿 |
| A8 性能 | 6.5 指标达标（压测脚本/报告入 M8 验收） |

### 6.7 里程碑与门禁（M5–M8）

| 里程碑 | 内容 | 门禁 |
|---|---|---|
| M5 | 契约冻结：`workflow.api`/`approval.api` 接口与 DTO/事件/错误码评审定稿；Flowable 兼容性 spike；iam 增补 `AccessGrantApi`/`DirectoryApi` 落地；`bpmn-js` 依赖评审 | 接口评审通过 + spike 报告 + iam 契约可用；未过则不进入实现 |
| M6 | 引擎接入与定义/实例/任务/审批人/跨组织/SoD/撤回终止 | UT-WF-01…06/10 + IT-WF-01…06/10 + A1–A7 |
| M7 | 动态表单、审批中心、分级规则、审批记录与时间线 | UT-WF-07/08 + UT-APR-01…03 + IT-WF-07 + IT-APR-01…03/05 |
| M8 | 超时提醒/升级、事件回写与 Outbox 收口、统计、安全专项、性能、前端页面（设计器/审批中心/规则/统计） | 6.4/6.5/6.6 全绿 + 6.7 清单关闭 |

---

## 7. 附录

### 7.1 错误码表

**workflow 段 `23000–23999`**（本册为唯一号源；空号不回收，预留）

| 码 | 常量 | 含义 | 触发 |
|---|---|---|---|
| 23000 | `WF_ERROR` | 工作流通用失败 | 兜底（保留） |
| 23001 | `WF_DEFINITION_NOT_FOUND` | 流程定义不存在 | Get/发起指定版本不存在 |
| 23002 | `WF_DEFINITION_STATUS_INVALID` | 定义状态不允许该操作 | 非 DRAFT 保存；停用/归档后发起；已发布再改 |
| 23003 | `WF_DEFINITION_VALIDATION_FAILED` | BPMN 校验失败 | 不支持元素/图不合法/XXE/超限 |
| 23004 | `WF_DEFINITION_VERSION_CONFLICT` | 定义版本号并发冲突 | 并发新建草稿撞 `(def_key,def_version)` |
| 23005 | （预留） | — | — |
| 23006 | `WF_INSTANCE_NOT_FOUND` | 流程实例不存在 | Get/动作指定实例不存在 |
| 23007 | `WF_INSTANCE_STATE_INVALID` | 实例状态不允许该操作 | 挂起态完成任务；已结束再操作 |
| 23008 | `WF_INSTANCE_ACTIVE_DUPLICATED` | 同一单据已有活动实例 | 发起重复；DB 部分唯一索引兜底 |
| 23009 | `WF_TASK_NOT_FOUND` | 任务不存在 | Get/动作指定任务不存在 |
| 23010 | `WF_TASK_NOT_ASSIGNEE` | 非当前办理人 | 他人任务 complete/transfer/addSign |
| 23011 | `WF_TASK_STATE_CONFLICT` | 任务状态冲突/已处理 | 版本不匹配；重复完成 |
| 23012 | `WF_NO_ELIGIBLE_APPROVER` | 无可选审批人 | 解析为空；用户全部停用 |
| 23013 | `WF_SOD_CONFLICT` | SoD 冲突导致无可用审批人 | 全部候选被剔除；转办/加签目标冲突 |
| 23014 | `WF_FORM_TEMPLATE_NOT_FOUND` | 表单模板不存在 | 绑定/引用不存在 |
| 23015 | `WF_FORM_SCHEMA_INVALID` | 表单 Schema 非法 | 非白名单关键字/结构错误 |
| 23016 | `WF_FORM_DATA_INVALID` | 表单数据校验失败 | 必填/类型/范围/未知字段 |
| 23017 | `WF_FORM_TEMPLATE_STATUS_INVALID` | 表单模板状态不允许 | 非 DRAFT 保存；非 DRAFT 发布 |
| 23018 | `WF_CONDITION_INVALID` | 条件非法 | 语法/字段未声明/类型不匹配/缺默认边 |
| 23019 | `WF_VARIABLE_INVALID` | 流程变量非法 | 未声明变量/类型变化/非标量 |
| 23020 | `WF_FLOWABLE_ERROR` | 引擎执行失败 | Flowable 异常（包装） |
| 23021 | `WF_ADD_SIGN_NOT_ALLOWED` | 当前节点不允许加签 | 非用户任务/实例非 RUNNING |
| 23022 | `WF_TRANSFER_TARGET_INVALID` | 转办目标非法 | 不存在/停用/本人/同节点已有待办 |
| 23023 | `WF_CROSS_ORG_GRANT_FAILED` | 跨组织授权失败 | iam `AccessGrantApi` 失败 |
| 23024 | （预留） | — | — |
| 23025 | `WF_URGE_TOO_FREQUENT` | 催办过于频繁 | 同任务 10 分钟内重复催办 |
| 23026 | `WF_BIZ_RESOURCE_REQUIRED` | 定义缺少业务资源码 | 跨组织候选但 `biz_resource_code` 为空 |
| 23027 | `WF_WITHDRAW_NOT_ALLOWED` | 不允许撤回 | 非发起人；已有任务完成；状态不符 |
| 23028 | （预留） | — | — |
| 23029 | （预留） | — | — |

**approval 段 `24000–24999`**（本册为唯一号源；空号不回收）

| 码 | 常量 | 含义 | 触发 |
|---|---|---|---|
| 24001 | `APR_RULE_NOT_FOUND` | 审批规则不存在 | 删除/更新不存在规则 |
| 24002 | `APR_RULE_INVALID` | 规则非法 | 条件语法/字段/类型/时间窗 `from>to` |
| 24003 | `APR_RULE_CODE_DUPLICATED` | 规则编码重复 | `rule_code` 已存在 |
| 24004 | `APR_NO_RULE_MATCHED` | 无匹配审批规则 | 提交时无规则命中 |
| 24005 | `APR_TARGET_DEFINITION_INVALID` | 规则目标定义非法 | 不存在/未发布/非 APPROVAL |
| 24006 | `APR_RECORD_NOT_FOUND` | 审批记录不存在 | 记录查询/操作不存在 |
| 24007 | `APR_RECORD_IMMUTABLE` | 审批记录不可修改 | 尝试更新/删除记录（只追加） |
| 24008 | `APR_COMMENT_REQUIRED` | 缺少审批意见 | 驳回未填 comment |
| 24009 | `APR_ATTACHMENT_INVALID` | 附件非法 | 不存在/非本人上传/数量超限 |
| 24010 | `APR_INSTANCE_NOT_FOUND` | 审批实例不存在 | 详情/时间线/撤回指定不存在或非 APPROVAL 来源 |
| 24011 | `APR_ACTION_NOT_ALLOWED` | 审批动作不允许 | 任务已处理/状态不符（包装 workflow 状态错误） |
| 24012 | `APR_STATS_RANGE_TOO_LARGE` | 统计时间窗过大 | 超过 366 天 |
| 24013 | `APR_VIEW_DENIED` | 无权查看审批详情 | 非参与者且无 `*:all` |
| 24014 | `APR_SUBMIT_DUPLICATED` | 重复提交审批 | 同一单据已有活动实例 |
| 24015 | `APR_RULE_ORG_INVALID` | 规则组织非法 | `org_id` 不存在/不在可见组织 |
| 24016 | （预留） | — | — |
| 24017 | （预留） | — | — |
| 24018 | （预留） | — | — |
| 24019 | （预留） | — | — |
| 24020 | （预留） | — | — |

**通用段复用**（platform 册 7.1）：入参非法 `10000`、幂等键缺失 `10001`、数据冲突 `10003`；本册不重复定义。

### 7.2 枚举与字典总表

| 枚举/字典 | 值 | 说明 |
|---|---|---|
| `process_definition.category` | `GENERIC / APPROVAL` | 审批中心只匹配 `APPROVAL` |
| `process_definition.status` | `DRAFT / PUBLISHED / SUSPENDED / ARCHIVED` | 见 3.2 |
| `process_node.node_type` | `START / USER_TASK / EXCLUSIVE_GATEWAY / PARALLEL_GATEWAY / SUB_PROCESS / END` | BPMN 子集 |
| `multi_instance_mode` | `NONE / ALL / ANY` | 单任务/会签/或签 |
| `timeout_action` | `REMIND / ESCALATE` | 超时动作 |
| `assignee_type` | `INITIATOR / ORG_MANAGER / USER / ROLE / POSITION_LEVEL` | 审批人策略 |
| `process_instance.status` | `RUNNING / SUSPENDED / COMPLETED / TERMINATED / WITHDRAWN` | 3.5 |
| `process_instance.result` | `APPROVED / REJECTED / NULL` | 与 status 联动（4.3.2 CHECK） |
| `process_instance.source` | `APPROVAL / DIRECT` | 审批中心/直连 |
| `process_task.status` | `PENDING / COMPLETED / CANCELLED` | — |
| `process_task.action` | `APPROVE / REJECT / CANCEL` | 完成动作 |
| `process_action.action` | `START / APPROVE / REJECT / TRANSFER / ADD_SIGN / WITHDRAW / TERMINATE / SUSPEND / RESUME / URGE / REMIND / ESCALATE / COMPLETE` | 实例动作流水 |
| `form_template.status` | `DRAFT / PUBLISHED / ARCHIVED` | 发布不可变 |
| `condition.op` | `EQ / NE / GT / GE / LT / LE / IN / NOT_IN / CONTAINS / IS_NULL / NOT_NULL / BETWEEN` | 条件求值器 |
| `approval_rule` 条件字段 | `amount / applicantLevel / orgId` | 金额/职级/组织 |
| `approval_record.action` | `SUBMIT / APPROVE / REJECT / TRANSFER / ADD_SIGN / WITHDRAW / TERMINATE / URGE` | 审批记录 |
| 事件类型 | `ProcessCompletedEvent / ApprovalCompletedEvent` | 5.4 |
| 审批结果 | `APPROVED / REJECTED / WITHDRAWN / TERMINATED` | `ApprovalCompletedEvent.result` |
| 数据字典（platform） | `workflow.node.type`、`workflow.task.status`、`workflow.instance.status`、`workflow.multi_instance.mode`、`workflow.timeout.action`、`approval.action` | 启动初始化器经 `DictApi` 写入 |

### 7.3 权限点总表

**workflow（29 个）**

| 权限点 | 类型 | 说明 |
|---|---|---|
| `workflow:definition:list` | MENU | 流程定义页/分页/版本列表 |
| `workflow:definition:query` | API | 定义详情/版本对比 |
| `workflow:definition:save` | BUTTON | 新建/保存草稿/复制版本 |
| `workflow:definition:publish` | BUTTON | 发布定义 |
| `workflow:definition:state` | BUTTON | 停用/启用/归档 |
| `workflow:definition:del` | BUTTON | 删除草稿 |
| `workflow:instance:list` | MENU | 流程实例页/分页 |
| `workflow:instance:query` | API | 实例详情/时间线/表单数据 |
| `workflow:instance:start` | BUTTON | 发起通用流程 |
| `workflow:instance:suspend` | BUTTON | 挂起 |
| `workflow:instance:resume` | BUTTON | 恢复 |
| `workflow:instance:terminate` | BUTTON | 终止 |
| `workflow:instance:withdraw` | BUTTON | 撤回 |
| `workflow:instance:all` | API | 查看全部实例（按组织子树过滤） |
| `workflow:task:list` | API | 待办列表/任务详情/按实例任务 |
| `workflow:task:done` | API | 已办列表 |
| `workflow:task:complete` | BUTTON | 通用流程任务同意/驳回 |
| `workflow:task:transfer` | BUTTON | 转办 |
| `workflow:task:addsign` | BUTTON | 加签 |
| `workflow:task:urge` | BUTTON | 催办 |
| `workflow:task:all` | API | 查看全部任务 |
| `workflow:form:list` | MENU | 表单模板页/分页 |
| `workflow:form:query` | API | 模板详情/校验/数据读取 |
| `workflow:form:save` | BUTTON | 保存表单模板 |
| `workflow:form:publish` | BUTTON | 发布表单模板 |
| `workflow:form:archive` | BUTTON | 归档表单模板 |
| `workflow:stats:view` | MENU | 流程统计 |
| `workflow:event:list` | API | 发件箱分页 |
| `workflow:event:retry` | BUTTON | 死信重投 |

**approval（20 个）**

| 权限点 | 类型 | 说明 |
|---|---|---|
| `approval:submit` | BUTTON | 提交审批（直接 REST；业务页通常走内部 API） |
| `approval:task:list` | MENU | 审批中心/待办列表 |
| `approval:task:done` | API | 已办列表 |
| `approval:task:approve` | BUTTON | 同意 |
| `approval:task:reject` | BUTTON | 驳回 |
| `approval:task:transfer` | BUTTON | 转办 |
| `approval:task:addsign` | BUTTON | 加签 |
| `approval:task:urge` | BUTTON | 催办 |
| `approval:task:all` | API | 查看全部待办/已办 |
| `approval:instance:list` | MENU | 我发起的 |
| `approval:instance:detail` | API | 详情/时间线 |
| `approval:instance:withdraw` | BUTTON | 撤回 |
| `approval:instance:all` | API | 查看全部审批实例 |
| `approval:record:list` | API | 审批记录分页 |
| `approval:rule:list` | MENU | 审批规则页/分页 |
| `approval:rule:save` | BUTTON | 保存规则 |
| `approval:rule:del` | BUTTON | 删除规则 |
| `approval:stats:view` | MENU | 审批统计 |
| `approval:event:list` | API | 发件箱分页 |
| `approval:event:retry` | BUTTON | 死信重投 |

> 权限点/菜单种子由 **iam 侧**迁移或管理页登记（跨 Schema 写 `eaio_iam` 归属 iam；本册不写 `eaio_iam` 脚本）。P1 首批至少授予 `SUPER_ADMIN`、`GROUP_ADMIN`、`COMPANY_ADMIN`、`BUSINESS_USER` 相应权限，具体映射在 iam 种子落地时确认（7.6 #3）。

### 7.4 上游落实对照

| 上游条目 | 本册落实 |
|---|---|
| HLD 5.4 Flowable 内嵌/同事务/同库 | 2.4.1、4.2（主 DataSource + `database-table-prefix`）、4.3.3 |
| HLD 4.1.3 实体清单 | 4.2（`process_definition/node/condition/instance/task/action/form_template/form_data/process_form_binding` + `approval_rule/approval_record`） |
| HLD 3.3 `ApprovalCompletedEvent` | 3.10.3、5.4（approval 发布；业务模块消费回写） |
| P1-4 3.6.5 跨公司审批 `access_grant(APPROVAL_CROSS_ORG)` | 3.4.4（business_id 粒度、续期、完成撤销）；5.3.3 要求 iam 增补 `AccessGrantApi` |
| P1-4 3.9.3 审批人 SoD 校验 `SoDCheckApi.check` | 3.4.3、3.6.3（转办/加签） |
| P1-4 3.6.3 `resolveDataScope` | 本册管理员视图不走 `resolveDataScope`，用 `OrgApi` 子树 + `*:all`（避免未登记资源 fail-open） |
| P1-3 `NoticeApi.publish` | 3.6.3 催办、3.11 提醒/升级（`scopeType=USER`） |
| P1-3 `FileApi` | 3.8.3 附件校验、5.5 上传流程 |
| P1-3 `SchedulerApi` | 本册超时扫描/Outbox 用 `@Scheduled` + ShedLock（与 iam 一致），未注册 `sys_job`（7.6 #9） |
| P1-5 `@AuditLog` / `AuditAction` | 3.13.2 清单（`SUBMIT/APPROVE/REJECT/CREATE/UPDATE/ARCHIVE/DELETE/CONFIG`） |
| P1-1 登记（Schema/错误码段/迁移目录/里程碑） | 1.2、4.4、7.1；M5–M8 见 6.7 |
| P1-1 A1–A7 架构测试 | 6.3（延续并加模块规则） |

### 7.5 与 `P1-未完成项` 台账的衔接

仓库中 `04-企业级一体化管理系统-e-aio-详细设计说明书-P1-未完成项.md`（114 行台账）**不是本册**；本册为 P1 分册六（workflow + approval）。该台账 frontmatter 标题仍写"分册六"，与本册重名，建议其维护者去掉标题中的"分册六"（**本册不改该文件**，避免并行改动冲突）。台账第四节"P1 队列 6–9 | workflow+approval…设计册待编写"在本册落地后应由台账维护者更新为"设计册已编写、代码未开始"；台账中与本册相关的条目（FE-01…FE-07 前端基线与 UI 遗留、platform/iam 的 M5 收口）在实施时按其原归属处理；本册 7.6 只登记 workflow/approval 自身的遗留。

### 7.6 遗留与后续分册承接

| # | 遗留/差异 | 类型 | 处置与承接 |
|---|---|---|---|
| 1 | **iam 缺 `AccessGrantApi` 与 `DirectoryApi`** | 上游缺口（M5 门禁） | 5.3.3 给出建议签名；iam 侧 M5 落地并登记；workflow 经适配器调用；未落地不进入 M6 |
| 2 | **Flowable 与 Spring Boot 4.1 兼容性未实测** | 技术风险 | M5 spike；不通过按 2.4.1 回退手工装配或升级 Flowable（需评审）；版本锁定后写入 tech-stack |
| 3 | **权限点/菜单种子归属 iam** | 跨模块写入归属 | 7.3 给出 49 个权限点；由 iam 迁移/管理页登记（不写 `eaio_iam` 脚本）；角色映射 M6 前确认 |
| 4 | **驳回 = 终止，不支持退回上一节点/任意节点** | 有意收窄 | P1 契约如此（3.6.2）；P2 以"驳回策略"扩展（增加 `process_condition`/策略配置），不改事件语义 |
| 5 | **并行网关复杂编排/CallActivity/多层子流程不支持** | 有意收窄 | 发布校验拒绝（3.1）；P2 评估 CallActivity 与嵌套子流程 |
| 6 | **表单仅支持 JSON Schema 白名单子集** | 有意收窄 | 3.7.1；`$ref/oneOf/anyOf` 等 P2 评估；表单拖拽构建器 P2 |
| 7 | **跨组织 grant 有效期口径与 P1-4 3.6.5 不同** | 有意收紧 | P1-4 写"完成+24h"，本册落地为"now+24h 续期 + 完成即撤销"（更严，不放松）；在 P1-4 下次修订同步措辞 |
| 8 | **流程归档/冷存与 outbox 清理任务未实现** | P2 | 4.7/4.8；数据量超 200 万单/年时按月分区；`PUBLISHED` 30 天清理任务 M8 后补 |
| 9 | **超时扫描/Outbox 未接入 platform `sys_job` 面板** | 有意简化 | 用 `@Scheduled` + ShedLock（与 iam 一致）；需要统一面板时 M8 后调 `SchedulerApi.register` |
| 10 | **`bpmn-js` 为新增前端依赖** | 依赖评审 | M5 按 tech-stack 评审；不通过则 P1 先提供 BPMN XML 文本编辑 + 表单式属性配置，画布后补 |
| 11 | **移动端仅响应式 Web，无原生/小程序壳** | 范围收窄 | FR-APR-07 由响应式 Web + 同一 REST 契约满足；原生壳 P2 |
| 12 | **审批委托/代理、动态增减审批人（除加签）** | P2 | 不实现；加签已覆盖"追加一人"；委托需 iam 代理模型协同 |
| 13 | **条件只能依赖流程变量，不能查外部实时数据** | 模型约束 | 3.3；如需实时查（如供应商额度）由业务模块在提交/同意前写入变量 |
| 14 | **业务模块回写实现不在本册** | 各业务册承接 | 业务模块按 3.10.3/5.4 监听 `ApprovalCompletedEvent` 并幂等推进；本册只冻结契约 |
| 15 | **统计 p95 依赖 PG `percentile_cont`** | 信创适配 | 迁移其他数据库时以等价窗口函数替换；统计接口语义不变 |
| 16 | **审批中心无推送（待办角标轮询）** | 体验项 | P1 轮询；WebSocket/站内推送 P2 |
| 17 | **`FileApi.getMeta` 上传人字段需 M5 确认** | 依赖确认 | 3.8.3 附件归属校验依赖上传人；若 P1-3 `FileDTO` 无上传人字段，M5 由 platform 补字段或改为绑定 `FileApi.bind` 到审批实例 |
| 18 | **示例数据/种子不提供** | 有意省略 | 4.5；dev 初始化器可选、不承诺 |
| 19 | **事件消费失败的重试归属** | 运行约束 | approval 监听 `ProcessCompletedEvent` 失败 → workflow outbox 重试；业务消费 `ApprovalCompletedEvent` 失败 → approval outbox 重试；跨模块不可回滚 |

---

### 修订记录

| 版本 | 日期 | 主要修订 |
|------|------|----------|
| V1.0 | 2026-12-21 | workflow + approval 分册初版：总体设计与 FR-WF-01…09 / FR-APR-01…07 对照（第 2 章）；详细设计 3.1–3.13（BPMN 子集与发布投影、定义版本、条件求值与网关路由、审批人解析/跨组织/SoD、实例与任务状态机、会签/或签/转办/加签/催办、动态表单、统一审批中心、分级规则、事件与回写、超时升级、统计、安全审计与前端权限）；数据结构 4.1–4.8（11+4 张表 DDL、Flowable 表、迁移清单、种子、Redis、容量、保留）；接口契约冻结 V1（REST 端点、DTO、Java API、iam 增量契约、事件、幂等）；测试与验收（单测/集成/架构 A1–A7/安全/性能/验收/里程碑 M5–M8）；附录（错误码 23000–23027 / 24000–24015 + 预留、枚举字典、49 个权限点、上游落实对照、台账衔接、19 条遗留） |

---

*本册为详细设计说明书 **第 P1 册（分册六）· workflow + approval**，覆盖 HLD 13.2 开发队列顺序 6（M5–M8）。上游缺口（iam `AccessGrantApi`/`DirectoryApi`、Flowable 兼容性、`bpmn-js` 依赖、权限点种子归属）已在 5.3.3、6.7、7.6 显式登记，不记入本册承诺；所有 DDL 为 PostgreSQL 17 语法，所有契约以本册第 5 章冻结版本为准。*
