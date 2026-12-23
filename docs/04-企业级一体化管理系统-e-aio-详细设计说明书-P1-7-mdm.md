---
title: 企业级一体化管理系统详细设计说明书 · 第 P1 册（分册七）· mdm（主数据管理）
type: 详细设计说明书（DD）· 分册
phase: 详细设计（P1）
version: V1.0
status: 待评审
date: 2026-12-21
tags:
  - e-aio
  - DD
  - P1
  - mdm
  - 主数据
  - 编码规则
  - 查重合并
aliases:
  - e-aio DD P1 mdm
  - e-aio DD P1 主数据管理
  - 详细设计说明书 P1 mdm
  - 主数据管理详细设计
related:
  - "[[04-企业级一体化管理系统-e-aio-详细设计说明书]]"
  - "[[04-企业级一体化管理系统-e-aio-详细设计说明书-P0-工程地基]]"
  - "[[04-企业级一体化管理系统-e-aio-详细设计说明书-P1-1-批次总册]]"
  - "[[04-企业级一体化管理系统-e-aio-详细设计说明书-P1-3-platform]]"
  - "[[04-企业级一体化管理系统-e-aio-详细设计说明书-P1-4-iam]]"
  - "[[04-企业级一体化管理系统-e-aio-详细设计说明书-P1-5-audit]]"
  - "[[04-企业级一体化管理系统-e-aio-详细设计说明书-P1-6-workflow-approval]]"
  - "[[03-企业级一体化管理系统-e-aio-概要设计说明书]]"
  - "[[02-企业级一体化管理系统-e-aio-软件需求规格说明书]]"
---

# 企业级一体化管理系统（e-aio）详细设计说明书 · 第 P1 册（分册七）· mdm（主数据管理）

> **项目名称**：企业级一体化管理系统（e-aio）
> **项目定位**：通用能力大一统 + 业务逻辑按企业定制的企业级开源系统
> **编制依据**：GB/T 8567-2006《计算机软件文档编制规范》、GB/T 9385-2008《计算机软件需求规格说明规范》
> **上游文档**：[[01-企业级一体化管理系统-e-aio-可行性研究报告|01-可行性研究报告]]、[[02-企业级一体化管理系统-e-aio-软件需求规格说明书|02-软件需求规格说明书（SRS）]]、[[03-企业级一体化管理系统-e-aio-概要设计说明书|03-概要设计说明书（HLD）]]、[[04-企业级一体化管理系统-e-aio-详细设计说明书-P0-工程地基|04-DD 第 P0 册 · 工程地基]]、[[04-企业级一体化管理系统-e-aio-详细设计说明书-P1-1-批次总册|04-DD P1 册 · 批次总册]]、[[04-企业级一体化管理系统-e-aio-详细设计说明书-P1-3-platform|04-DD P1 册 · platform]]、[[04-企业级一体化管理系统-e-aio-详细设计说明书-P1-4-iam|04-DD P1 册 · iam]]、[[04-企业级一体化管理系统-e-aio-详细设计说明书-P1-5-audit|04-DD P1 册 · audit]]、[[04-企业级一体化管理系统-e-aio-详细设计说明书-P1-6-workflow-approval|04-DD P1 册 · workflow + approval]]
> **版本**：V1.0（M6–M8 全量设计；M8 收口项见 6.7 与 7.6）
> **日期**：2026-12-21
> **分册归属**：本文档为详细设计说明书 **第 P1 册（分册七）· mdm**，覆盖 HLD 13.2 开发队列 **顺序 7**（主数据管理，M6–M8）。

---

## 核心结论（执行摘要）

| 设计主题 | 关键决策 | 落点 |
|---|---|---|
| 模块定位 | `mdm` 管**主数据定义与主数据实例**（类型/属性/分类/编码规则/生命周期/查重合并/共享访问/变更事件），不管业务交易数据、不管外部 HTTP 分发投递 | 2.1、2.6 |
| 数据模型 | 五类核心实体：`md_type`（类型）、`md_attribute`（属性）、`md_category`（分类）、`md_instance`（实例）、`md_change`（变更申请）；编码规则与序列独立成表；实例属性以 `JSONB` 存储、按类型属性定义动态校验 | 3.1、4.2 |
| 编码规则 | 模板 DSL（`{PREFIX}`/`{YYYYMM}`/`{YYYYMMDD}`/`{SEQ:n}`）解析为「字面量 + 日期段 + 序列段」；**DB 唯一约束 + `md_code_sequence` 原子自增（`INSERT ... ON CONFLICT ... RETURNING`）**保证唯一，不依赖分布式锁 | 3.2、4.3.5 |
| 生命周期与审批 | `DRAFT → PENDING → ACTIVE → DISABLED → ARCHIVED`（`MERGED` 为合并终态）；**新增/内容修改/合并**在 `approval_required=true` 时走 `md_change` + `ApprovalApi`，回写只认 `ApprovalCompletedEvent`；停用/启用/归档为受权限控制的管理动作 | 3.3、2.7 |
| 查重与合并 | 归一化（NFKC/小写/去空白与标点）后按 code 精确、name 精确、`dedup_keys` 全等、名称 bigram Jaccard（默认阈值 0.85）匹配；**合并用 `md_instance_alias` 重定向旧 ID**，不跨模块改业务表引用，属性按「保留者优先」迁移 | 3.4、4.3.7 |
| 共享访问 | 同进程、同库、**事务内强一致**：业务模块经 `MasterDataApi` 实时读取，不复制分发；**对外读方法只返回 `ACTIVE` 实例**，旧 ID 经别名链解析到保留者 | 3.5、5.3 |
| 分级维护 | `md_type.maintain_scope` 三值：`GLOBAL`（仅集团根组织）/`ORG`（仅本组织）/`ORG_AND_SUB`（本组织及下级）；实例可见性 `GLOBAL`（全组织）或 `ORG`（所属组织子树） | 3.5、4.3.2 |
| 变更事件 | 本地事务写 `md_outbox`，`@Scheduled` 中继（ShedLock）同步投递 `MasterDataChangedEvent` / `MasterDataTypeChangedEvent`；**至少一次 + 消费方按 `eventId` 幂等**；重试 6 次后 `DEAD` | 3.6、5.4 |
| 跨系统分发 | **P1 只做源侧**：`md_change_feed` 追加变更、`MdDistributionApi` 提供拉取/确认；**OpenAPI/Webhook 投递、失败重试、同步监控与一致性校验归 P3 `integration`**（P1-1 2.7） | 3.7、7.6 |
| 质量规则 | FR-MDM-09 质量规则引擎/报告为 **P2**；P1 只提供基础质量报告（各状态计数、必填缺失数、疑似重复组数） | 3.8、7.6 |
| 安全与审计 | REST 写操作 `@PreAuthorize` + 服务层组织/状态/版本校验；配置变更 `@AuditLog(CONFIG, STRONG)`、实例变更 `ASYNC`；敏感属性在 REST 返回与审计快照中掩码，更新传掩码值保留原值 | 3.10、7.3 |
| 上游缺口（M6 门禁） | `approval.api` 须在 M5 冻结（M6 起跑前提）；`iam` 需提供 `OrgApi.subtreeIds`/`get`/`pathOf` 与 `TenantCtxProvider`；权限点/菜单种子归 iam | 5.3.3、6.7、7.6 |

**验收锚点（本册承诺）**：A1 类型/属性/分类/编码规则可配置且校验生效，编码并发生成不重号；A2 生命周期与审批回写闭环（通过/驳回/撤回）；A3 查重命中与合并别名重定向正确；A4 业务模块经 `MasterDataApi` 事务内强一致读取且只拿到 `ACTIVE`；A5 分级维护与可见性越权被拒；A6 事件经 outbox 可靠投递、消费幂等；A7 审计留痕与敏感脱敏正确；A8 架构测试（A1–A7 + 模块规则）与性能达标（6.5）。

---

## 1. 引言

### 1.1 目的与范围

本册是 `mdm`（主数据管理）模块的详细设计说明书，覆盖 HLD 13.2 顺序 7、SRS 3.5 FR-MDM-01…09 中可落地的 P1 部分：

- **范围内**：主数据类型与属性建模（FR-MDM-01）、编码规则引擎（FR-MDM-03）、实例生命周期与变更审批（FR-MDM-02）、查重合并（FR-MDM-04）、模块内共享访问（FR-MDM-05）、变更事件发布（FR-MDM-06）、集团/子公司分级维护（FR-MDM-07）、跨系统分发的**源侧变更流**（FR-MDM-08 的 P1 部分）、基础质量报告（FR-MDM-09 的 P1 子集）。
- **范围外**：外部系统 HTTP/Webhook/OpenAPI 分发与重试监控（P3 `integration`）、质量规则引擎（P2）、批量导入导出（P2）、多语言（P3 `i18n`）。

### 1.2 上游约束与追溯

| 来源 | 约束 | 本册落点 |
|---|---|---|
| SRS 3.5 FR-MDM-01…09 | 类型建模、生命周期、编码规则、查重合并、共享访问、变更事件、分级维护、跨系统分发、质量规则与报告 | 1.5、2.2、第 3 章 |
| HLD 3.2 内部接口 | mdm 对外 `MasterDataApi`、`MdTypeApi`、`MdQualityApi`、`MdEvent` | 5.3、5.4 |
| HLD 3.3 / 11.2 | `MasterDataChangedEvent`（类型、ID、操作、组织），AFTER_COMMIT，消费方各模块缓存/integration/report/ai | 3.6、5.4 |
| HLD 4.1.2 / 4.2 / 5.5 | 主数据域实体、`eaio_mdm` Schema、共享访问不复制、编码唯一 DB 约束、合并迁移历史关联、分级维护、对外分发 | 3.1–3.7、4.2 |
| HLD 11.1 / 13.2 | mdm 依赖 iam、audit、workflow；被 crm/inventory/finance/scm/fund 依赖；顺序 7（M6–M8）；integration 顺序 21（P3） | 2.4、6.7 |
| P1-1 6.1 | 模块/Schema/错误码段/迁移目录登记（本册占用 25000–25999、`eaio_mdm`、`db/migration/mdm`） | 7.1、4.4 |
| P1-1 3.5 / 3.8 / 4.1 | 命名与 DDL 硬约定、安全底线、A1–A7 架构断言 | 4.1、3.10、6.3 |
| P1-4 3.6/5.3 | `TenantCtxProvider`、`OrgApi`（子树/路径）、`OrgApi.subtreeIds` | 2.4、3.5 |
| P1-5 3.1/3.3 | `@AuditLog`、`AuditAction`、`AuditSnapshotProvider`、STRONG/ASYNC 模式 | 3.10 |
| P1-6 5.3/5.4 | `ApprovalApi.submit/withdraw`、`ApprovalCompletedEvent` | 3.3、5.3 |

### 1.3 术语

| 术语 | 含义 |
|---|---|
| 主数据类型（md_type） | 一类主数据的定义，如物料、客户、供应商、会计科目、银行账户；包含维护范围、审批/查重开关与编码规则开关 |
| 属性（md_attribute） | 类型下的字段定义（编码、类型、必填、唯一、校验规则、敏感标记等）；实例属性值存于 `md_instance.attrs` JSONB |
| 主数据实例（md_instance） | 一条主数据记录；具有编码、名称、分类、所属组织、可见性、状态与动态属性 |
| 编码规则（md_code_rule） | 编码生成模板与序列参数；每个类型至多一条启用规则 |
| 变更申请（md_change） | 需审批的新增/修改/合并请求；保存前后快照与审批实例 ID |
| 别名（md_instance_alias） | 合并后旧实例 ID 指向保留者（survivor）的重定向记录 |
| 保留者 / 被合并者 | 合并时保留的实例（survivor）/ 被并入并标记 `MERGED` 的实例 |
| 分级维护 | 按组织控制谁能维护：集团统一（GLOBAL）、子公司局部（ORG）、上级管下级（ORG_AND_SUB） |
| 变更流（md_change_feed） | 追加式变更记录，供 P3 `integration` 拉取分发给外部系统 |
| 保留者优先 | 合并时保留者的属性不被覆盖；被合并者仅在保留者缺失该属性时补入 |

### 1.4 读者

后端开发（mdm 实现、消费 `mdm.api` 的业务模块开发）、前端开发（主数据管理页面）、测试、架构评审、运维（迁移/容量/排障）。

### 1.5 追溯矩阵（FR → 设计点）

| FR | 要求 | 设计点 | P1 承诺 |
|---|---|---|---|
| FR-MDM-01 | 类型建模（编码/属性/分类/校验规则） | 3.1、4.3.2–4.3.4、5.1、5.2 | 全量 |
| FR-MDM-02 | 生命周期（草稿→待审→生效→停用→归档） | 3.3、2.7、5.1 | 全量（含审批回写） |
| FR-MDM-03 | 编码规则引擎（自动/手动/分段/前缀，全局唯一） | 3.2、4.3.5、5.3 | 全量 |
| FR-MDM-04 | 查重合并（相似度检测、历史关联迁移） | 3.4、4.3.7、5.1、5.2 | 全量（别名重定向） |
| FR-MDM-05 | 共享访问（各模块经公共 API 实时读取，事务内强一致） | 3.5、5.3 | 全量 |
| FR-MDM-06 | 变更发布事件（缓存刷新/审计/通知/搜索/数仓同步） | 3.6、5.4 | 全量（outbox） |
| FR-MDM-07 | 分级维护（集团统一与子公司局部） | 3.5、4.3.2、4.3.6 | 全量 |
| FR-MDM-08 | 跨系统分发（对外异构系统，含同步监控/重试/一致性校验） | 3.7、5.3、5.4 | **源侧**（feed + pull/ack）；投递/重试/监控归 P3 integration |
| FR-MDM-09 | 质量规则与质量报告 | 3.8、5.3 | 基础报告；规则引擎 P2 |

---

## 2. 总体设计

### 2.1 模块定位与职责边界

| 模块 | 职责 | 不负责 |
|---|---|---|
| `mdm` | 类型/属性/分类/编码规则配置；实例 CRUD 与生命周期；属性动态校验；查重与合并（别名重定向）；共享读取 API；分级维护与可见性；变更审批（经 `approval.api`）；outbox 事件；变更流与分发拉取契约；基础质量报告 | 业务单据/交易数据；外部系统 HTTP 投递、重试与同步监控（P3 `integration`）；质量规则引擎（P2）；报表（P2 `report`） |
| 业务模块（crm/inventory/finance/scm/fund 等） | 经 `MasterDataApi` 读取 `ACTIVE` 主数据（同进程、事务内强一致）；订阅 `MasterDataChangedEvent` 做缓存失效/索引同步；业务表只存 `instanceId`（或编码） | 维护主数据定义与生命周期（经 mdm 页面/接口） |
| `approval` / `workflow` | 承载 `mdm.change` 审批流；发布 `ApprovalCompletedEvent` | 主数据状态机与校验 |
| `integration`（P3） | 拉取 `md_change_feed`，经 OpenAPI/Webhook 向外部系统分发，负责失败重试、同步监控与一致性校验 | 主数据建模与生命周期 |
| `iam` | 组织树（`OrgApi`）、用户/权限、`TenantCtxProvider`、权限点与菜单种子 | 主数据业务规则 |
| `audit` | `@AuditLog` 切面、审计落库、快照提供者注册 | 主数据存储 |
| `platform` | 基础设施（ShedLock 表、幂等组件、统一响应/异常、雪花 ID） | 主数据业务 |

**依赖方向（编译期）**：

```
业务模块 ──► mdm.api（MasterDataApi / MdTypeApi / MdQualityApi / MdDistributionApi / events）
mdm ──► iam.api（OrgApi、TenantCtxProvider）
mdm ──► audit.api（@AuditLog、AuditSnapshotProvider、AuditAction）
mdm ──► approval.api（ApprovalApi、ApprovalCompletedEvent；approval 内部再依赖 workflow.api）
mdm ──► common（IdGenerator、Result/PageResult、异常、幂等）
integration（P3）──► mdm.api（MdDistributionApi、MasterDataApi、events）
mdm ──✗ workflow.api 直接引用（审批能力只经 approval.api）
mdm ──✗ 任何业务模块；业务模块 ──✗ mdm 实现包
```

运行期：同进程内方法调用；跨模块只经 `api` 包与事件，不跨 Schema 写库（只读关联同样禁止）。`mdm` 不直接依赖 `platform.api`；ShedLock 复用 `eaio_platform.shedlock` 基础设施（与 P1-6 一致）。

### 2.2 能力清单与 FR 对照

| 能力 | 说明 | FR | 里程碑 |
|---|---|---|---|
| 类型建模 | 类型 CRUD、维护范围、审批/查重/编码开关 | FR-MDM-01 | M6 |
| 属性建模 | 属性 CRUD、数据类型、必填/唯一/可编辑/敏感/索引、校验规则 | FR-MDM-01 | M6 |
| 分类树 | 类型内分类树（父/子、路径、排序） | FR-MDM-01 | M6 |
| 编码规则 | 模板校验、序列生成、手工编码校验、并发唯一 | FR-MDM-03 | M6 |
| 实例管理 | 增改查、分页/属性过滤、历史、软删（仅草稿） | FR-MDM-02 | M6 |
| 生命周期 | 提交/审批/停用/启用/归档/合并；状态机与事件 | FR-MDM-02 | M6–M7 |
| 变更审批 | `md_change` + `ApprovalApi` + `ApprovalCompletedEvent` 回写 | FR-MDM-02 | M7 |
| 查重合并 | 归一化匹配 + 模糊相似度 + 合并 + 别名重定向 | FR-MDM-04 | M7 |
| 共享访问 | `MasterDataApi` 只返回 `ACTIVE`；别名解析；事务内强一致 | FR-MDM-05 | M6 |
| 分级维护 | `maintain_scope` + 可见性（GLOBAL/ORG）+ 组织校验 | FR-MDM-07 | M7 |
| 事件 | outbox 中继、`MasterDataChangedEvent`、`MasterDataTypeChangedEvent` | FR-MDM-06 | M7 |
| 分发源侧 | `md_change_feed` + `MdDistributionApi.pull/ack` | FR-MDM-08（P1 部分） | M7 |
| 质量报告 | 状态计数、必填缺失、疑似重复组数 | FR-MDM-09（基础） | M8 |
| 审计与脱敏 | `@AuditLog`、敏感属性掩码 | NFR-SEC | M7–M8 |

### 2.3 分包结构

```
com.eaio.mdm
├── api/                          @NamedInterface("api")
│   ├── MasterDataApi  MdTypeApi  MdQualityApi  MdDistributionApi
│   ├── dto/                      （全量见 5.2）
│   │   ├── MdTypeDTO MdTypeSaveCmd MdAttributeDTO MdAttributeSaveCmd
│   │   ├── MdCategoryDTO MdCategorySaveCmd MdCategoryTreeDTO
│   │   ├── MdCodeRuleDTO MdCodeRuleSaveCmd
│   │   ├── MasterDataDTO MasterDataCreateCmd MasterDataUpdateCmd MasterDataQuery
│   │   ├── MasterDataUpdateResultDTO MasterDataMergeCmd MasterDataMergeResultDTO
│   │   ├── DuplicateDetectCmd DuplicateCandidateDTO
│   │   ├── MasterDataChangeDTO MasterDataChangeQuery MasterDataHistoryDTO
│   │   ├── MdQualityReportDTO MdChangeFeedQuery MdChangeFeedPageDTO MdChangeFeedAckCmd
│   │   └── 枚举：MaintainScope MdVisibility MdInstanceStatus MdChangeStatus MdChangeType MdOperation MdAttrDataType
│   └── events/                   MasterDataChangedEvent MasterDataTypeChangedEvent
├── application/
│   ├── type/       MdTypeService MdAttributeService MdCategoryService MdCodeRuleService CodeGenerator
│   ├── instance/   MasterDataService InstanceLifecycleService AttributeValidator DedupService MergeService
│   ├── change/     MdChangeService ApprovalResultListener
│   ├── query/      MasterDataQueryService MdQualityService
│   ├── event/      MdmEventPublisher OutboxRelay MdmEventPayloads FeedService
│   ├── org/        MdmOrgGuard
│   └── support/    MdSensitiveMasker
├── domain/                       实体/枚举/值对象/仓储接口（MdType MdAttribute MdCategory MdCodeRule MdCodeSequence MdInstance MdInstanceKey MdInstanceAlias MdChange MdChangeLog MdOutbox MdChangeFeed MdDistributionCursor）
└── infrastructure/
    ├── persistence/  mapper/* + MetaObjectHandler + MdmAuditSnapshotProvider
    ├── web/          MdTypeController MdAttributeController MdCategoryController MdCodeRuleController
    │                 MasterDataController MdChangeController MdQualityController MetaController
    ├── scheduler/    MdmSchedules（OutboxRelay / FeedCleanup）
    └── integration/  IamOrgAdapter ApprovalAdapter
```

### 2.4 依赖与契约

| 依赖 | 用途 | 契约/说明 |
|---|---|---|
| `iam.api` | 组织树、当前组织上下文 | `OrgApi.get/subtreeIds/pathOf`、`TenantCtxProvider.currentOrgId()`；无上下文按系统上下文处理（仅 GLOBAL 可写） |
| `audit.api` | 操作审计 | `@AuditLog`、`AuditAction`（`CREATE/UPDATE/DELETE/SUBMIT/APPROVE/REJECT/ARCHIVE/CONFIG`）、`AuditSnapshotProvider` |
| `approval.api` | 变更审批提交/撤回/结果回调 | `ApprovalApi.submit/withdraw`、`ApprovalCompletedEvent`；`bizType="mdm.change"`、`bizId=changeId` |
| `common` | 雪花 ID、`Result`/`PageResult`、异常、幂等组件 | P0 契约 V1 不变 |
| `platform`（基础设施） | ShedLock 锁表 `eaio_platform.shedlock` | 仅调度互斥；不调用 platform.api；不写 platform 业务表 |
| `integration`（P3） | 消费变更流 | 经 `MdDistributionApi`；P1 不实现 |

**关键约束**：

1. `mdm` 不直接依赖 `workflow.api`；审批能力只经 `approval.api`。`approval` 依赖 `workflow.api` 的方向不变，无环。
2. `mdm` 不依赖任何业务模块；业务模块只依赖 `mdm.api`。
3. 不跨 Schema 读写：组织/用户信息只经 `iam.api`；审计写入只经 `audit.api` 切面；审批只经 `approval.api`。
4. `mdm` 无独立缓存：共享读取走 DB（事务内强一致）；消费方缓存由事件失效（FR-MDM-06）。

### 2.5 主链路总览

```
配置链路：管理员 → MdTypeApi/页面 → 类型/属性/分类/编码规则（校验 + 版本）
                                    └─ 发 MasterDataTypeChangedEvent（outbox）

创建链路：调用方（页面/业务模块）→ MasterDataApi.create(cmd)
   │ 组织校验（TenantCtx + maintain_scope）→ 属性校验（类型/必填/唯一/REF）
   │ 编码：手工（allow_manual）或规则生成（md_code_sequence 原子自增）
   │ 写 md_instance(DRAFT) + md_instance_key(唯一属性) + md_change_log(CREATE)
   │ 若 type.approval_required：ApprovalApi.submit(mdm.change) → status=PENDING + md_change(PENDING)
   │ 否则：status=ACTIVE + outbox(MasterDataChangedEvent) + feed
   ▼ 审批人 → approval 审批 → ApprovalCompletedEvent(bizType=mdm.change)
   │ mdm 监听：APPROVED → 应用变更（DRAFT→ACTIVE / UPDATE / MERGE）→ 日志 + outbox + feed
   │            REJECTED/TERMINATED/WITHDRAWN → 回退（CREATE→DRAFT；UPDATE/MERGE 不变）
   ▼ 业务模块监听 MasterDataChangedEvent → 缓存失效/索引同步（按 eventId 幂等）

读取链路：业务模块 → MasterDataApi.getActive/getActiveByCode/batchGetActive/listActive
   │ 别名解析（MERGED → survivor）→ 可见性过滤（GLOBAL / ORG 子树）→ 只返回 ACTIVE
   ▼ 事务内强一致读取（无缓存、无复制）

合并链路：MdQualityApi.detectDuplicates → MasterDataApi.merge(survivor, mergedIds)
   │ 校验（同类型、ACTIVE、同组织维护范围）→ 审批或直接应用
   ▼ 属性「保留者优先」迁移 → md_instance_key 重建 → 被合并者 status=MERGED + md_instance_alias(old→survivor)
   ▼ 写日志/outbox（MERGE，含 mergedIntoId）/feed
```

### 2.6 非目标（P1 不做，登记 7.6）

- 外部系统 HTTP/Webhook/OpenAPI 投递、失败重试、同步监控、一致性校验（归 P3 `integration`）；P1 只提供 `md_change_feed` 与 `MdDistributionApi`。
- 质量规则引擎、质量规则配置与质量报告编排（FR-MDM-09，P2）；P1 仅基础质量报告。
- 批量导入导出（P2，经 platform `ExcelApi`）。
- 合并撤销/拆分、属性类型或唯一约束变更的历史数据迁移（P2）。
- 上级组织代下级新建实例（P1 仅支持上级维护下级已有实例，见 7.6）。
- 多语言/多币种（P3 `i18n`）；属性名与枚举值仅中文。
- 数据权限 `data_scope` 资源登记（共享主数据不按 `data_scope` 过滤；维护权限按组织与 `maintain_scope` 判定，见 3.5）。

### 2.7 状态机总览

**实例状态（`md_instance.status`）**：

```
DRAFT ──submit（approval_required）──► PENDING ──APPROVED──► ACTIVE
  │                                       │──REJECTED/TERMINATED/WITHDRAWN──► DRAFT
  │──submit（无需审批）────────────────────────────────────────► ACTIVE
  │──delete（软删）──► deleted=true（仅 DRAFT 允许）
ACTIVE ──disable──► DISABLED ──enable──► ACTIVE
DISABLED ──archive──► ARCHIVED（终态）
ACTIVE/DISABLED ──merge（被合并者）──► MERGED（终态，别名指向 survivor）
ACTIVE ──update（approval_required）──► 仍 ACTIVE，生成 md_change(PENDING)；审批通过后应用新值
```

**变更申请状态（`md_change.status`）**：`PENDING → APPLIED / REJECTED / WITHDRAWN / FAILED`（`FAILED` 为审批通过但应用时版本/状态冲突，不重试，需重新提交）。

**outbox 状态（`md_outbox.status`）**：`PENDING → DELIVERED`；失败 `PENDING/FAILED → FAILED`（重试）；达到上限 `DEAD`。

---

## 3. 详细设计

### 3.1 类型与属性模型（FR-MDM-01）

#### 3.1.1 类型（`md_type`）

| 字段 | 说明 | 约束 |
|---|---|---|
| `code` | 类型编码（如 `material`） | 创建后不可改；`^[a-z][a-z0-9_]{1,31}$`；全局唯一（未删除） |
| `name` / `description` | 展示名/说明 | 长度 ≤128 / ≤500 |
| `maintain_scope` | `GLOBAL` / `ORG` / `ORG_AND_SUB` | 见 3.5；创建后不可改（改动影响历史数据归属） |
| `approval_required` | 新增/修改/合并是否需审批 | 可改；只影响后续操作 |
| `dedup_enabled` / `dedup_keys` | 是否启用查重 / 参与查重的属性编码数组 | `dedup_keys` 中每个编码必须是该类型已启用属性；最多 5 个 |
| `code_rule_enabled` | 是否启用编码规则 | 启用时必须有 `md_code_rule`；关闭时只能手工编码 |
| `status` | `ENABLED` / `DISABLED` | `DISABLED` 禁止新建实例与修改，已有实例仍可读 |

**类型删除**：仅当无实例（含软删/合并行）且无变更申请时允许软删（`deleted=true`）；否则 `25004`。`code` 软删后可复用（唯一索引带 `WHERE deleted=false`）。

**内置类型（V5 种子）**：

| code | 名称 | maintain_scope | 审批 | 查重 | 编码规则 |
|---|---|---|---|---|---|
| `material` | 物料 | `ORG_AND_SUB` | 是 | 是（`spec`、`unit`） | `MAT{YYYYMM}{SEQ:4}` |
| `customer` | 客户 | `ORG` | 是 | 是（`tax_no`） | `CUS{YYYYMM}{SEQ:4}` |
| `supplier` | 供应商 | `ORG` | 是 | 是（`tax_no`） | `SUP{YYYYMM}{SEQ:4}` |
| `account_subject` | 会计科目 | `GLOBAL` | 否 | 否 | 手工（如 `1001`） |
| `bank_account` | 银行账户 | `ORG` | 是 | 否 | 手工 |

#### 3.1.2 属性（`md_attribute`）

| 字段 | 说明 | 约束 |
|---|---|---|
| `attr_code` | 属性编码 | 类型内唯一（未删除）；`^[a-z][a-z0-9_]{1,47}$`；创建后不可改 |
| `data_type` | `STRING` / `TEXT` / `NUMBER` / `DECIMAL` / `DATE` / `DATETIME` / `BOOL` / `ENUM` / `REF` / `JSON` | 已有实例时不可改类型（`25008`） |
| `required` | 必填 | 已有实例时新增必填属性必须带 `default_value`，否则 `25007` |
| `unique_flag` | 唯一（按类型全局唯一） | 已有实例时不可改（`25007`）；唯一值维护于 `md_instance_key` |
| `editable` | 可编辑（展示/表单提示；服务端不强制不可变） | — |
| `default_value` | 默认值（字符串形式，按类型解析） | 必须通过自身校验 |
| `validation` | JSONB：`regex`/`min`/`max`/`minLength`/`maxLength`/`enumValues`/`refTypeCode`/`scale` | 按数据类型适用项校验 |
| `unit` | 单位（展示） | ≤32 |
| `sensitive` | 敏感（REST 返回与审计快照掩码） | 见 3.10 |
| `indexed` | 检索提示（非唯一属性走 JSONB GIN；`unique_flag=true` 走 `md_instance_key`） | — |
| `sort_order` | 排序 | — |
| `status` | `ENABLED` / `DISABLED` | `DISABLED` 属性不参与校验，但历史值保留在 `attrs` 中 |

**属性删除**：仅当无实例在 `attrs` 中带有该属性（非 null/非缺失）时允许软删；否则 `25007`。属性改名/校验规则变更不回溯校验已有实例，仅对后续写入生效。

**数据类型与校验**：

| 类型 | 存储形态（JSONB） | 校验 |
|---|---|---|
| `STRING` | 字符串 | `minLength`/`maxLength`/`regex`；默认长度 ≤500 |
| `TEXT` | 字符串 | `maxLength`（≤10000） |
| `NUMBER` | 整数 | `min`/`max` |
| `DECIMAL` | 数字（`BigDecimal`） | `min`/`max`/`scale`（默认 2，最大 6） |
| `DATE` | `yyyy-MM-dd` 字符串 | 可解析日期 |
| `DATETIME` | ISO-8601 字符串（带时区） | 可解析时间 |
| `BOOL` | 布尔 | — |
| `ENUM` | 字符串 | 值 ∈ `enumValues`（≤50 个） |
| `REF` | 字符串（实例 ID 的十进制串） | 目标实例存在、`ACTIVE`、类型等于 `refTypeCode`、调用方可读；否则 `25040` |
| `JSON` | 对象/数组 | 合法 JSON；大小 ≤16KB |

**动态校验顺序**（`AttributeValidator`）：① 未知属性（不在已启用属性集）→ `25035`；② 必填缺失/空串/null → `25036`；③ 类型不匹配/不可解析 → `25037`；④ 规则（regex/范围/枚举/长度）→ `25038`；⑤ 唯一冲突 → `25039`（写 `md_instance_key` 时捕获唯一索引冲突）；⑥ REF 校验 → `25040`。全部错误一次性收集返回（`25034` 汇总 + 字段明细），前端按字段展示。

#### 3.1.3 分类（`md_category`）

- 分类树按类型隔离；`parent_id` 为空为根；`path` 为 `/id1/id2/.../`（写入时由父路径拼接），最大深度 8。
- `code` 类型内唯一（未删除）；`status` `ENABLED`/`DISABLED`；删除要求无子分类（`25011`）且无实例引用（`25012`）。
- 实例 `category_id` 必须属于同一类型（`25013`）且存在（`25009`）。

### 3.2 编码规则引擎（FR-MDM-03）

#### 3.2.1 模板 DSL

| 片段 | 含义 | 次数 |
|---|---|---|
| `{PREFIX}` | 规则前缀 `prefix`（`[A-Z0-9_-]{1,16}`） | 0..1 |
| `{YYYY}` / `{YYYYMM}` / `{YYYYMMDD}` | 日期段（按 `Asia/Shanghai` 取日期） | 0..1 |
| `{SEQ:n}` | 序列段，n ∈ 1..12，左侧补零 | 必须 1 次 |
| 字面量 | `[A-Z0-9_-]` | 任意 |

- 校验（保存规则时）：只允许上述片段与字面量；`{SEQ:n}` 恰好一个；`n` ∈ 1..12；总长度（按最长日期/前缀/序列）≤64；至少一个非字面量片段；`type.code_rule_enabled=true` 时必须有启用规则。
- 示例：`MAT-{YYYYMM}-{SEQ:4}` → `MAT-202612-0001`；`{PREFIX}{YYYY}{SEQ:5}`，prefix=`CUS` → `CUS202600001`。

#### 3.2.2 生成与并发唯一

- 事务内生成（`MasterDataService.create` 内）：
  1. `period_key`：按日期片段取值（`YYYY`→`2026`、`YYYYMM`→`202612`、`YYYYMMDD`→`20261221`；无日期片段→`NONE`）。
  2. 原子取号（单条 SQL，PostgreSQL 17）：

```sql
INSERT INTO eaio_mdm.md_code_sequence (id, rule_id, period_key, current_value, created_at, updated_at)
VALUES (:id, :ruleId, :periodKey, :seqStart, now(), now())
ON CONFLICT (rule_id, period_key)
DO UPDATE SET current_value = eaio_mdm.md_code_sequence.current_value + :seqStep,
              version = eaio_mdm.md_code_sequence.version + 1,
              updated_at = now()
RETURNING current_value;
```

  3. 渲染编码；写 `md_instance`。
- **唯一性兜底**：`uk_md_instance_type_code (type_id, code) WHERE deleted=false`；并发下若唯一冲突（手工编码或历史撞号）返回 `25023`；生成路径撞号时自动重试取号最多 3 次，仍失败返回 `25024`。
- **不使用 Redis 分布式锁**：`md_code_sequence` 的行锁 + 唯一约束在单库下已提供集群级互斥；`ON CONFLICT` 原子自增避免「先查后加」竞态。分库场景的号段服务登记 7.6。
- 序列只增不减；`seq_start` 修改仅对未使用的新 `period_key` 生效；`period_key` 变更（如改日期片段）视为新序列，旧序列保留。

#### 3.2.3 手工编码

- `cmd.code` 为空：必须启用编码规则，否则 `25021`。
- `cmd.code` 非空：要求 `allow_manual=true`，否则 `25025`；格式 `^[A-Za-z0-9][A-Za-z0-9_.-]{0,63}$`；不得与已存在（未删除）实例同类型同码，否则 `25023`。
- 手工编码**不校验是否匹配规则模板**（允许历史/外部编码）；规则模板只约束自动生成。

### 3.3 生命周期与变更审批（FR-MDM-02）

#### 3.3.1 状态迁移表

| 当前状态 | 动作 | 前置条件 | 结果 | 副作用 |
|---|---|---|---|---|
| — | `create` | 类型 `ENABLED`；组织/维护范围校验；属性校验；编码合法 | `DRAFT`（`approval_required=false` 时提交即 `ACTIVE`，见下） | 日志 CREATE；`DRAFT` 不发事件 |
| `DRAFT` | `update` | 维护范围；版本匹配 | 原地更新，`version+1` | 日志 UPDATE；无事件 |
| `DRAFT` | `delete` | 维护范围 | `deleted=true` | 删除 `md_instance_key`；无事件 |
| `DRAFT` | `submit` | `approval_required=true` | `PENDING` + `md_change(CREATE, PENDING)` + `ApprovalApi.submit` | 审批实例 ID 落库 |
| `DRAFT` | `submit` | `approval_required=false` | `ACTIVE`，`effective_at=now()` | 日志 CREATE；outbox `MasterDataChangedEvent(CREATE)`；feed |
| `PENDING` | 审批 `APPROVED` | `md_change` 仍 `PENDING` | `ACTIVE`（CREATE）/ 应用新值（UPDATE）/ 合并（MERGE） | `md_change=APPLIED`；日志；outbox；feed |
| `PENDING` | 审批 `REJECTED` / `TERMINATED` | 同上 | `CREATE` → `DRAFT`；`UPDATE`/`MERGE` → 实例不变 | `md_change=REJECTED`；无事件 |
| `PENDING` | `withdraw` | 申请人为发起人 | 同 REJECTED 的回退 | `md_change=WITHDRAWN`；调用 `ApprovalApi.withdraw` |
| `ACTIVE` | `update` | 维护范围；版本匹配 | `approval_required=true` → 生成 `md_change(UPDATE, PENDING)`，实例仍为旧值；否则直接应用 | 直接应用：`version+1`、日志 UPDATE、outbox、feed |
| `ACTIVE` | `disable` | 维护范围 | `DISABLED` | 日志 DISABLE；outbox；feed |
| `DISABLED` | `enable` | 维护范围 | `ACTIVE` | 日志 ENABLE；outbox；feed |
| `DISABLED` | `archive` | 维护范围 | `ARCHIVED` | 日志 ARCHIVE；outbox；feed |
| `ACTIVE` | `merge`（被合并者） | 同类型、ACTIVE、同维护范围 | `MERGED` + 别名 | 见 3.4；outbox(MERGE)；feed |
| `ARCHIVED` / `MERGED` | 任何写 | — | `25032` | — |

> **审批范围**：只覆盖「新增 / 内容修改 / 合并」。停用、启用、归档是管理动作，由 `mdm:instance:disable/enable/archive` 权限 + 组织校验 + 审计控制，不生成 `md_change`（减少审批噪音；如需审批可在 P2 扩展为类型开关）。

#### 3.3.2 变更申请（`md_change`）

- `change_type`：`CREATE` / `UPDATE` / `MERGE`。
- `before_json`：CREATE 为 `null`；UPDATE 为实例快照（`code`/`name`/`categoryId`/`attrs`/`status`/`version`）；MERGE 为 `{survivorId, mergedIds, survivorSnapshot}`。
- `after_json`：CREATE/UPDATE 为拟应用的完整快照；MERGE 为 `{survivorId, mergedIds, copyAttributes, aliasMap}`。
- `approval_instance_id`：`ApprovalApi.submit` 返回的实例 ID；唯一索引（部分唯一）保证一个审批实例只对应一条变更。
- 提交审批参数：

```java
ApprovalSubmitCmd cmd = new ApprovalSubmitCmd(
    "mdm.change",
    String.valueOf(changeId),
    "主数据变更-" + typeCode + "-" + code,
    Map.of("typeCode", typeCode, "changeType", changeType.name(), "instanceId", instanceId),
    "/mdm/change/" + changeId,
    null, null,
    Map.of("mdmTypeCode", typeCode, "mdmChangeType", changeType.name(), "mdmInstanceId", instanceId),
    null);
long approvalInstanceId = approvalApi.submit(cmd);
```

- 审批结果回写（`ApprovalResultListener`，`@EventListener` + `@Transactional(REQUIRES_NEW)`）：
  1. 按 `approvalInstanceId` 查 `md_change`；不存在或 `status != PENDING` → 忽略（幂等）。
  2. `APPROVED`：在事务内应用变更；若实例版本/状态不满足（如期间被停用/归档/并发修改）→ `md_change=FAILED`，不应用，写 WARN；否则 `APPLIED`，`applied_at=now()`，实例更新，写日志/outbox/feed。
  3. `REJECTED` / `TERMINATED` / `WITHDRAWN`：`md_change=REJECTED`（`TERMINATED` 含管理员终止，按驳回处理）或 `WITHDRAWN`；CREATE 时实例回到 `DRAFT`；UPDATE/MERGE 实例不变；不写 outbox。
  4. 失败异常：事务回滚，`md_change` 保持 `PENDING`；由 approval outbox 重试事件（至少一次）；消费幂等由「状态非 PENDING 忽略」保证。
- `withdrawChange(changeId, reason)`：校验申请人/状态 `PENDING`；调用 `ApprovalApi.withdraw(approvalInstanceId, reason)`；若 approval 已产生 `WITHDRAWN` 事件则监听器收口；若调用返回后事件延迟，仍以事件为准（幂等）。审批不可用 → `25091`，不改变本地状态。

### 3.4 查重与合并（FR-MDM-04）

#### 3.4.1 归一化与匹配

- 归一化（`DedupService`）：`NFKC` 归一 → `trim` → `toLowerCase` → 去除空白与标点/符号（`[\s\p{P}\p{S}]`）。实例落库时保存 `name_norm`（`md_instance.name_norm`）。
- 匹配项与权重：

| 匹配 | 条件 | 分数 | `matchedBy` |
|---|---|---|---|
| 编码精确 | `code` 相同（区分大小写，按原码） | 1.0 | `CODE` |
| 名称归一精确 | `name_norm` 相同 | 0.95 | `NAME` |
| 关键属性全等 | `dedup_keys` 每个属性归一值相同（非空） | 0.90 | `KEYS` |
| 名称模糊 | 名称 bigram Jaccard ≥ `eaio.mdm.dedup.threshold`（默认 0.85） | Jaccard 值 | `FUZZY` |

- 候选范围：同类型、`deleted=false`、状态 ∈ `{DRAFT, PENDING, ACTIVE, DISABLED}`、对调用方可见、排除自身。
- 查询策略：`CODE` 走唯一索引；`NAME` 走 `(type_id, name_norm)` 索引；`KEYS` 走 `md_instance_key`（仅唯一属性）或 JSONB 等值；`FUZZY` 取同类型最近更新的 ≤2000 条候选在 Java 计算 bigram Jaccard（**上限 2000**，超出时只保留精确/关键属性匹配，登记 7.6）。结果按分数降序、最多返回 50 条。
- 阈值从 `application.yml` 读取：`eaio.mdm.dedup.threshold`（0.5–1.0，默认 0.85）；不写入 platform 参数表。

#### 3.4.2 合并流程

输入：`survivorId`（保留者）、`mergedIds`（被合并者，非空、去重、不含保留者）、`copyAttributes`（是否迁移保留者缺失的属性）、`reason`。

1. 校验：保留者与被合并者同类型；均 `ACTIVE`；均在调用方维护范围内；被合并者未 `MERGED`；否则 `25061`–`25064`。按实例 ID 升序加锁（`SELECT ... FOR UPDATE`）避免死锁。
2. 若 `type.approval_required=true`：写 `md_change(MERGE, PENDING)` + `ApprovalApi.submit`，返回 `changeId`、`applied=false`；不修改实例/别名。审批通过后在应用阶段执行第 3–5 步。
3. 属性迁移（`copyAttributes=true`）：对每个被合并者，把保留者 `attrs` 中缺失或为 `null` 的属性值补入；**保留者已有非空值不覆盖**。`name`/`categoryId`/`code` 不迁移（保留者优先）。
4. 唯一键：删除被合并者的 `md_instance_key`；保留者若缺少被合并者带唯一值的属性且补入成功，则为其重建 key；冲突（保留者已有不同值）时保留者胜出、跳过该 key。
5. 写 `md_instance_alias(old_instance_id=被合并者, new_instance_id=survivor, merged_at, merged_by, reason)`；被合并者 `status=MERGED`、`version+1`；保留者 `version+1`；写 `md_change_log(MERGE)`；outbox 事件：
   - 保留者：`MasterDataChangedEvent(MERGE, instanceId=survivor, mergedIntoId=null)`；
   - 每个被合并者：`MasterDataChangedEvent(MERGE, instanceId=merged, mergedIntoId=survivor)`；
   - feed 同步追加。
6. 结果 `MasterDataMergeResultDTO(survivorId, mergedIds, aliasMap, changeId, applied)`。

**别名解析**：`getActive(orgId, typeCode, id)` 若实例 `MERGED`，沿 `md_instance_alias` 解析到最终保留者（最多 5 跳，超过视为数据异常返回空）；`getActiveByCode` 先按 `(type_id, code)` 查（含 `MERGED`），命中 `MERGED` 再解析。合并不可撤销（P1）；别名链在合并时收敛为直接指向最终保留者（写入新别名时若被合并者已有别名指向它，则旧别名改指向新保留者）。**不跨模块改写业务表**：业务表只存 `instanceId`，读取时自动解析；已停用的旧 ID 仍可解析到保留者。

### 3.5 共享访问与分级维护（FR-MDM-05 / FR-MDM-07）

#### 3.5.1 共享读取（事务内强一致）

- `MasterDataApi` 的 `getActive` / `getActiveByCode` / `batchGetActive` / `listActive` **只返回 `ACTIVE` 实例**；非 `ACTIVE`（草稿/待审/停用/归档/合并行本身）对业务模块不可见（`Optional.empty()` 或从批量结果中省略）。需要管理员视图的调用走 `get` / `getPage`（REST 管理页）。
- **无缓存、无复制**：每次读取直查 `md_instance`（主键/唯一索引）；与调用方在同一本地事务内，满足「事务内强一致」。消费方如自行缓存（如本地 Caffeine），必须订阅 `MasterDataChangedEvent` 失效；`mdm` 不提供缓存。
- **组织可见性**（`MdmOrgGuard.visible`）：`orgId` 为调用方上下文（可为 `null` 表示系统上下文/全可见）。
  - `visibility=GLOBAL`：所有组织可见。
  - `visibility=ORG`：`orgId != null` 且 `instance.org_id ∈ OrgApi.subtreeIds(orgId)`（含自身）；`orgId == null` 时全可见（系统任务）。
  - 不可见时 `getActive` 返回空、`get` 返回 `25031`（不泄露存在性）；`getPage` 过滤掉。
  - `OrgApi.subtreeIds` 返回的列表直接作为 SQL `IN` 参数；P1 假设单组织树子树规模 ≤10k（7.6）。

#### 3.5.2 分级维护（写校验）

写操作（`create`/`update`/`delete`/`submit`/`disable`/`enable`/`archive`/`merge`）的当前组织 `curOrgId = TenantCtxProvider.currentOrgId().orElse(null)`：

| `maintain_scope` | 创建 | 维护已有实例 | 说明 |
|---|---|---|---|
| `GLOBAL` | `curOrgId == null` 或 `OrgApi.get(curOrgId).map(n -> n.parentId() == null).orElse(false)`（集团根） | 同左（仅集团根） | 实例强制 `org_id=NULL`、`visibility=GLOBAL` |
| `ORG` | `curOrgId != null` | `curOrgId == instance.org_id` | 实例 `org_id=curOrgId`；`visibility` 默认 `ORG` |
| `ORG_AND_SUB` | `curOrgId != null` | `curOrgId == instance.org_id` 或 `instance.org_id ∈ OrgApi.subtreeIds(curOrgId)`（上级可维护下级已有实例） | 创建归属当前组织；不支持父组织代建（7.6） |

- 违反：`25071 MDM_ORG_FORBIDDEN`；`ORG`/`ORG_AND_SUB` 创建时无组织上下文：`25072 MDM_ORG_REQUIRED`。
- `visibility` 在创建时确定：`ORG` 类型的实例默认 `ORG`；仅集团根/系统上下文可创建 `GLOBAL` 实例（`25073 MDM_VISIBILITY_FORBIDDEN` 否则）。**`visibility` 创建后不可改**（P1；登记 7.6）。
- 不登记 `data_scope_resource`：主数据默认共享，不按 `resolveDataScope` 过滤；维护权限由本节校验。若未来需要「按组织过滤列表」，由业务侧在 `MasterDataQuery` 增加显式 `orgId` 条件或另行登记资源（7.6）。

#### 3.5.3 系统上下文

`TenantCtxProvider.currentOrgId().isEmpty()`（定时任务/系统初始化）视为系统上下文：读全可见；写仅允许 `GLOBAL` 类型/实例或后台维护任务；`ORG`/`ORG_AND_SUB` 写入返回 `25072`。所有写操作在 `@Transactional` 内执行；无上下文不自动回退为默认组织。

### 3.6 事件与发件箱（FR-MDM-06）

#### 3.6.1 事件模型

- 发布事件（`com.eaio.mdm.api.events`）：
  - `MasterDataChangedEvent`：实例级生效变更（`CREATE`/`UPDATE`/`DISABLE`/`ENABLE`/`ARCHIVE`/`MERGE`）；`eventId` 形如 `mdm-changed:{instanceId}:{changeLogId}`；`traceId` 取 MDC；`operatorId` 取 `TenantCtx`。
  - `MasterDataTypeChangedEvent`：类型/属性/分类/编码规则变更（`TYPE_CREATED`/`TYPE_UPDATED`/`TYPE_DISABLED`/`ATTRIBUTE_CHANGED`/`CATEGORY_CHANGED`/`CODE_RULE_CHANGED`）；`eventId` 形如 `mdm-type:{typeCode}:{version}`。
- 不发布事件：`DRAFT` 创建/修改/删除、`PENDING` 提交、审批驳回/撤回、`FAILED`。
- 事件载荷字段见 5.4。

#### 3.6.2 事务性发件箱与中继

- 业务写与 `md_outbox` 插入**同一事务**；业务提交后由中继异步投递（至少一次）。
- 中继（`OutboxRelay`）：`@Scheduled(fixedDelayString="${eaio.mdm.outbox.relay-interval-ms:5000}")` + ShedLock 锁名 `mdm:outbox:relay`；每批最多 100 条：
  ```sql
  SELECT * FROM eaio_mdm.md_outbox
  WHERE status IN ('PENDING','FAILED')
    AND (next_retry_at IS NULL OR next_retry_at <= now())
  ORDER BY id
  LIMIT 100
  FOR UPDATE SKIP LOCKED;
  ```
  逐条 `ApplicationEventPublisher.publishEvent(event)`（同步调用本进程监听器），成功后 `status=DELIVERED, delivered_at=now()`；异常则 `attempts+1`、`last_error`（截断 1000）、`status=FAILED`、`next_retry_at = now + backoff(attempts)`；`attempts >= 6` → `DEAD`。退避：1m、5m、30m、2h、6h。
- 顺序：中继按 `id` 升序串行投递，同一实例的变更按日志顺序到达；消费者并发处理时按 `eventId` 幂等。
- 投递语义：**至少一次**；消费者必须按 `eventId` 幂等（本地消费记录/业务唯一键）；跨模块监听器使用 `@EventListener` + 自开事务（`REQUIRES_NEW`）或幂等写入，不能假设与业务事务同事务。`mdm` 不提供跨模块回滚。
- 中继崩溃/未标记 `DELIVERED` 时行仍为 `PENDING`，下次重投（重复由消费方幂等吸收）。

### 3.7 跨系统分发与变更订阅（FR-MDM-08 的 P1 部分）

- **P1 只做源侧**：每次实例生效变更（与 outbox 同事务）追加一条 `md_change_feed`，字段含 `event_id`、`type_code`、`instance_id`、`code`、`operation`、`org_id`、`payload_json`（完整事件 JSON）、`occurred_at`。
- `MdDistributionApi`（P3 `integration` 调用；同进程 Java API，不暴露 REST）：
  - `pull(MdChangeFeedQuery{targetCode, cursorId, limit})`：`limit` 1..500（默认 200）；若 `cursorId == null` 用 `md_distribution_cursor` 中该 target 的 `last_feed_id`（无则 0）；按 `id > cursor` 升序返回；返回 `items`、`nextCursorId`（本页最后一条 id，空页为 cursor 原值）、`hasMore`。不自动推进游标。
  - `ack(MdChangeFeedAckCmd{targetCode, cursorId})`：单调更新游标（只前进）；`cursorId > 当前 feed 最大 id` → `25081`；`cursorId < 当前游标` → 忽略（幂等）；target 为空/非法 → `25082`。
- **外部投递、失败重试、同步监控、一致性校验**：P3 `integration` 实现（OpenAPI/Webhook/鉴权/限流）；P1 不发起任何外部 HTTP 请求（P1-1 2.7）。`integration` 的一致性校验以 `MasterDataApi.getActive` / `getByCode` 对比外部系统快照。
- 保留：`md_change_feed` 默认保留 90 天（`eaio.mdm.feed.retention-days`）；P1 每日清理任务（`@Scheduled` + ShedLock `mdm:feed:cleanup`）分批删除 `created_at < now() - retention`（每批 5000）。`md_outbox` 清理 P2（7.6）。
- `md_distribution_cursor` 每 target 一行；target 由 `integration` 注册（P3），P1 仅提供表与 API。

### 3.8 查询、分页与质量报告

- `getPage(orgId, query)`：
  - 过滤：`typeCode`、`code`（精确）、`keyword`（`code`/`name` 的 `ILIKE`，转义 `%`/`_`）、`categoryId`（含子分类：按 `path` 前缀，分类树在 mdm 内）、`status`、`attrFilters`（`Map<attrCode, value>`，最多 5 个；值为归一化字符串，等值匹配；`unique_flag` 属性走 `md_instance_key`，其余走 `attrs @> '{"attr":"value"}'::jsonb`，键必须为已启用属性，否则 `25035`）。
  - 排序白名单：`created_at`/`updated_at`/`code`/`name`；默认 `updated_at DESC, id DESC`；`pageSize` ≤ 200（默认 20）。
  - 可见性过滤见 3.5.1；管理员可传 `orgId` 为当前组织；系统上下文全可见。
- `get(orgId, instanceId)`：管理视图，返回任意状态（含 `MERGED` 及其 `mergedIntoId`），受可见性约束。
- `history(orgId, instanceId)`：`md_change_log` 按 `created_at DESC, id DESC` 返回最近 200 条；合并后旧 ID 返回其历史（UI 显示已合并至保留者）。
- 基础质量报告 `qualityReport(typeCode, orgId)`：返回 `total`/`active`/`disabled`/`draft`/`pending`/`archived`/`merged` 计数、`missingRequired`（至少缺一个必填属性键的未归档/未合并实例数，`attrs ?& requiredKeys` 取反）、`duplicateCandidates`（同类型 `name_norm` 重复组数，按可见范围）、`generatedAt`。规则引擎/评分/整改建议为 P2（FR-MDM-09）。

### 3.9 并发控制与幂等

- **乐观锁**：`update`/`merge`/审批应用均校验 `version`；不匹配 `25041 MDM_VERSION_CONFLICT`。合并/审批应用对涉及实例按 id 升序 `SELECT ... FOR UPDATE`。
- **唯一约束兜底**：编码 `uk_md_instance_type_code`；唯一属性 `uk_md_instance_key_value`；别名 `uk_md_instance_alias_old`；审批实例 `uk_md_change_approval`。
- **幂等键**：写接口由前端/调用方带 `Idempotency-Key`（P1-1 3.3）；重复提交返回 `10501`；幂等组件不可用 `10502`（fail-closed）。同键不同载荷按 common 幂等语义拒绝。查询接口不带。
- **重复审批事件**：监听器按 `md_change.status == PENDING` 判定，非 PENDING 忽略；`approval_instance_id` 唯一索引防并发建两条变更。
- **并发合并**：同一被合并者被并发合并时，后到者因 `status != ACTIVE` 得 `25062`/`25063`；别名唯一索引兜底。
- **并发创建同码**：唯一索引冲突返回 `25023`；自动生成路径内部重试取号最多 3 次。

### 3.10 安全、审计与脱敏

#### 3.10.1 权限与越权防线

- REST 端点 `@PreAuthorize("hasAuthority('mdm:...')")`；服务层再做组织/状态/版本校验（不依赖前端隐藏）；数据层可见性过滤（SQL 条件）。两道防线：权限点 + 服务层/查询过滤。
- 写操作不接受 `orgId`/`createdBy`/`superAdmin` 字段（Cmd 不含）；组织取自 `TenantCtx`，创建人取自上下文。
- 查询参数全部绑定变量；`attrFilters` 的键必须命中类型属性（防 JSON 路径注入）；`sort` 走白名单；`keyword` 转义通配符。
- 不跨 Schema 查询/写入；组织信息只经 `OrgApi`；不直接访问 `eaio_iam` 表。
- 认证/鉴权失败恒 HTTP 200 + `10401`/`10403`（P1-1 3.8）；业务错误按 `Result.code` 判定。

#### 3.10.2 审计清单（`@AuditLog`，module=`mdm`）

| 操作 | action | objectType | 模式 | captureBefore/After | 说明 |
|---|---|---|---|---|---|
| 类型新增/修改/停用/启用/删除 | `CONFIG` | `mdm_type` | `STRONG` | true/true | 配置变更 |
| 属性新增/修改/删除 | `CONFIG` | `mdm_attribute` | `STRONG` | true/true | 配置变更 |
| 分类新增/修改/删除 | `CONFIG` | `mdm_category` | `STRONG` | true/true | 配置变更 |
| 编码规则保存 | `CONFIG` | `mdm_code_rule` | `STRONG` | true/true | 配置变更 |
| 实例新增 | `CREATE` | `mdm_instance` | `ASYNC` | false/true | 草稿/生效均记录；`objectId` 用新建实例 id（`#result.id()`，与 `mdm_instance` 快照 provider 对齐） |
| 实例修改 | `UPDATE` | `mdm_instance` | `ASYNC` | true/true | 直接应用或生成变更申请 |
| 实例提交 | `SUBMIT` | `mdm_instance` | `ASYNC` | false/true | 提交审批/直接生效 |
| 实例停用/启用 | `UPDATE` | `mdm_instance` | `ASYNC` | true/true | — |
| 实例归档 | `ARCHIVE` | `mdm_instance` | `ASYNC` | true/true | — |
| 实例删除（草稿） | `DELETE` | `mdm_instance` | `ASYNC` | true/false | 软删 |
| 合并 | `UPDATE` | `mdm_instance` | `ASYNC` | true/true | `objectId=#cmd.survivorId`；摘要含 mergedIds |
| 变更撤回 | `UPDATE` | `mdm_change` | `ASYNC` | true/true | `objectId=#changeId` |
| 审批结果应用 | `APPROVE`/`REJECT` | `mdm_change` | `ASYNC` | false/true | 由监听器调用 `AuditApi.record`（无 HTTP 上下文）或经切面；结果含 `APPROVED/REJECTED/TERMINATED/WITHDRAWN/FAILED` |

- 快照提供者：按 `objectType` 分别注册 Spring Bean（实现 `AuditSnapshotProvider`，`objectType()` 返回 `mdm_instance` / `mdm_type` / `mdm_attribute` / `mdm_category` / `mdm_code_rule` / `mdm_change` 之一），`snapshot(objectId)` 返回脱敏后的可序列化快照；`@AuditLog` 的 `captureBefore/After` 依赖对应 provider。审批结果无请求上下文时由监听器显式调用 `AuditApi.record`（`operatorId` 取审批事件 `operatorId`）。
- 审计写入失败：`STRONG` 阻断业务（配置变更）；`ASYNC` 记 ERROR 不阻断（P1-5 语义）。

#### 3.10.3 敏感属性

- `md_attribute.sensitive=true` 的属性值在**REST 响应**与**审计快照**中替换为固定掩码 `******`（长度固定，不泄露原值长度）；`MasterDataApi` 进程内返回原文（同进程受信，供业务计算/展示由前端脱敏）。
- 更新时若传入值等于掩码 `******`，视为「不变更」，保留原值；传入空串/null 按普通校验（必填则 `25036`）。
- 日志不打印敏感值；错误消息不包含原值。

### 3.11 前端页面与权限

| 页面/路由 | 内容 | 权限 |
|---|---|---|
| `/mdm/type` | 类型列表 + 属性配置 + 分类树 + 编码规则（Tabs/抽屉） | `mdm:type:list`（菜单）；按钮按 7.3 |
| `/mdm/instance` | 实例列表（类型/状态/关键字/属性过滤）、详情、新增/编辑、提交、停用/启用/归档、历史、查重与合并 | `mdm:instance:list`（菜单） |
| `/mdm/change` | 变更申请列表/详情/撤回（显示审批状态与审批链接） | `mdm:change:list`（菜单） |
| `/mdm/quality` | 基础质量报告（状态计数、必填缺失、疑似重复组数） | `mdm:quality:report`（按钮/菜单） |

- 权限驱动渲染：按钮 `v-hasPermi`、路由 `meta.permission`；前端不硬编码权限，隐藏按钮不是安全边界（后端照常判定）。
- 错误按 `Result.code` 分支（`10401` 跳登录、`10403` 无权限、`250xx` 显示业务 message），不对中文文案做匹配。
- 表单：动态属性按 `MdTypeApi.listAttributes` 渲染；敏感属性输入框不回显原文（占位「已设置，留空不变」），提交空值或 `******` 均保留原值；类型变更后刷新属性表单。
- 幂等：新增/编辑/提交/合并/停用/归档/启用/撤回按钮生成 `Idempotency-Key`，同一表单复用同键，成功/明确失败后更换。
- 组织切换：`X-Org-Id` 变化后刷新实例列表与可见性；越权切换由后端拒绝（`25071`/`10403`），前端不静默回退。
- 枚举：通过 `POST /api/mdm/meta/Enums` 获取（登录即可），不写 platform 字典表（P1-5 口径）。

### 3.12 容量与性能

- 假设：10 个类型、50 万实例（3 年）、每实例属性 ~1KB、变更日志 ~5 倍、事件 30 天窗口、feed 90 天。
- 关键路径目标（单实例 PG17，4C8G，测试数据 10 万实例）：
  - `getActive`（主键/别名）p95 < 10ms；`getActiveByCode` p95 < 10ms；
  - `getPage`（含 1 个属性过滤）p95 < 100ms；
  - `create`（含编码生成）p95 < 100ms；50 并发创建同类型不重号、不失败（重试 ≤3）；
  - `detectDuplicates`（精确 + 模糊，10 万实例）p95 < 800ms；模糊候选上限 2000；
  - outbox 投递延迟 ≤ 5s（中继间隔）+ 监听耗时；feed pull 500 条 p95 < 200ms。
- 索引：见 4.3；JSONB GIN `jsonb_path_ops`；`md_instance` 唯一索引、`(type_id, name_norm)`、`(type_code, status)`、`(type_code, org_id, status)`。
- 大类型（>10 万实例）或组织树 >10k 的退化路径登记 7.6。

---

## 4. 数据结构

### 4.1 约定

- 全部表显式 schema `eaio_mdm`；不建跨 Schema 外键/不跨 Schema 关联查询；模块内也不建外键（逻辑关联 + 索引，与 P1-6 一致）。
- 主键 `id BIGINT`（雪花 `IdGenerator`，种子数据除外）；时间 `TIMESTAMPTZ`（UTC 存储）；统一列 `created_at`/`created_by`/`updated_at`/`updated_by`/`version`/`deleted`（仅业务主表/配置表）。
- 只追加/派生表声明例外：`md_change_log`、`md_change_feed` 无 `updated_*`/`version`/`deleted`；`md_instance_alias` 无 `created_*`/`updated_*`/`version`/`deleted`（用 `merged_at`/`merged_by` 记录合并动作）；`md_outbox` 无 `updated_*`/`version`/`deleted`/`created_by`/`updated_by`（状态更新用 `status`/`attempts`/`delivered_at`）；`md_code_sequence` 无 `created_by`/`updated_by`/`deleted`；`md_instance_key` 无 `created_by`/`updated_by`/`updated_*`/`version`/`deleted`（仅 `created_at`）；`md_change` 无 `deleted`；`md_distribution_cursor` 无 `created_*`/`version`/`deleted`（仅 `updated_at`）。
- 枚举用 `VARCHAR(32)` + `CHECK`；JSONB 用于属性值、快照、事件载荷；布尔用 `BOOLEAN`。
- 命名：`uk_<table>_<cols>`、`idx_<table>_<cols>`、`ck_<table>_<purpose>`；所有表与关键列 `COMMENT ON` 中文。
- 迁移只新增不改已发布脚本；脚本头注释反向 SQL/补偿方案；DDL 为 PostgreSQL 17 语法。

### 4.2 表清单（13 张）

| # | 表 | 用途 | 统一列 |
|---|---|---|---|
| 1 | `md_type` | 主数据类型定义 | 全 |
| 2 | `md_attribute` | 类型属性定义 | 全 |
| 3 | `md_category` | 类型内分类树 | 全 |
| 4 | `md_code_rule` | 编码规则 | 全 |
| 5 | `md_code_sequence` | 编码序列（按规则+周期） | 派生（无 created_by/updated_by/deleted） |
| 6 | `md_instance` | 主数据实例 | 全 |
| 7 | `md_instance_key` | 唯一属性键（唯一性约束） | 派生（仅 created_at） |
| 8 | `md_instance_alias` | 合并别名（旧 ID → 保留者） | 只追加（无 created_*/updated_*） |
| 9 | `md_change` | 变更申请（审批） | 无 deleted |
| 10 | `md_change_log` | 实例变更日志（历史） | 只追加 |
| 11 | `md_outbox` | 事件发件箱 | 只追加式（状态更新；无 updated_*/version/deleted） |
| 12 | `md_change_feed` | 外部变更流 | 只追加 |
| 13 | `md_distribution_cursor` | 分发游标（按 target） | 派生（仅 updated_at） |

### 4.3 DDL

#### 4.3.1 `V1__baseline.sql`

```sql
CREATE SCHEMA IF NOT EXISTS eaio_mdm;
COMMENT ON SCHEMA eaio_mdm IS 'e-aio 主数据管理（mdm）模块 Schema';
```

#### 4.3.2 `V2__mdm_config.sql`（类型/属性/分类/编码规则/序列）

```sql
CREATE TABLE eaio_mdm.md_type (
    id BIGINT PRIMARY KEY,
    code VARCHAR(64) NOT NULL,
    name VARCHAR(128) NOT NULL,
    description VARCHAR(500),
    maintain_scope VARCHAR(32) NOT NULL,
    approval_required BOOLEAN NOT NULL DEFAULT false,
    dedup_enabled BOOLEAN NOT NULL DEFAULT false,
    dedup_keys JSONB NOT NULL DEFAULT '[]'::jsonb,
    code_rule_enabled BOOLEAN NOT NULL DEFAULT false,
    status VARCHAR(32) NOT NULL DEFAULT 'ENABLED',
    version INT NOT NULL DEFAULT 0,
    deleted BOOLEAN NOT NULL DEFAULT false,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    created_by BIGINT NOT NULL DEFAULT 0,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_by BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT ck_md_type_maintain_scope CHECK (maintain_scope IN ('GLOBAL','ORG','ORG_AND_SUB')),
    CONSTRAINT ck_md_type_status CHECK (status IN ('ENABLED','DISABLED'))
);
CREATE UNIQUE INDEX uk_md_type_code ON eaio_mdm.md_type (code) WHERE deleted = false;
COMMENT ON TABLE eaio_mdm.md_type IS '主数据类型定义：维护范围、审批/查重/编码规则开关';
COMMENT ON COLUMN eaio_mdm.md_type.maintain_scope IS 'GLOBAL=仅集团根组织；ORG=仅本组织；ORG_AND_SUB=本组织及下级';
COMMENT ON COLUMN eaio_mdm.md_type.dedup_keys IS '参与查重的属性编码数组（JSONB 字符串数组，最多 5 个）';

CREATE TABLE eaio_mdm.md_attribute (
    id BIGINT PRIMARY KEY,
    type_id BIGINT NOT NULL,
    type_code VARCHAR(64) NOT NULL,
    attr_code VARCHAR(64) NOT NULL,
    name VARCHAR(128) NOT NULL,
    data_type VARCHAR(32) NOT NULL,
    required BOOLEAN NOT NULL DEFAULT false,
    unique_flag BOOLEAN NOT NULL DEFAULT false,
    editable BOOLEAN NOT NULL DEFAULT true,
    default_value VARCHAR(500),
    validation JSONB NOT NULL DEFAULT '{}'::jsonb,
    unit VARCHAR(32),
    sensitive BOOLEAN NOT NULL DEFAULT false,
    indexed BOOLEAN NOT NULL DEFAULT false,
    sort_order INT NOT NULL DEFAULT 0,
    status VARCHAR(32) NOT NULL DEFAULT 'ENABLED',
    version INT NOT NULL DEFAULT 0,
    deleted BOOLEAN NOT NULL DEFAULT false,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    created_by BIGINT NOT NULL DEFAULT 0,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_by BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT ck_md_attribute_data_type CHECK (data_type IN ('STRING','TEXT','NUMBER','DECIMAL','DATE','DATETIME','BOOL','ENUM','REF','JSON')),
    CONSTRAINT ck_md_attribute_status CHECK (status IN ('ENABLED','DISABLED'))
);
CREATE UNIQUE INDEX uk_md_attribute_type_code ON eaio_mdm.md_attribute (type_id, attr_code) WHERE deleted = false;
CREATE INDEX idx_md_attribute_type ON eaio_mdm.md_attribute (type_id, sort_order, id);
COMMENT ON TABLE eaio_mdm.md_attribute IS '主数据类型属性定义（动态属性的校验规则与展示配置）';
COMMENT ON COLUMN eaio_mdm.md_attribute.validation IS 'JSONB 校验规则：regex/min/max/minLength/maxLength/enumValues/refTypeCode/scale';

CREATE TABLE eaio_mdm.md_category (
    id BIGINT PRIMARY KEY,
    type_id BIGINT NOT NULL,
    type_code VARCHAR(64) NOT NULL,
    parent_id BIGINT,
    code VARCHAR(64) NOT NULL,
    name VARCHAR(128) NOT NULL,
    path VARCHAR(500) NOT NULL,
    sort_order INT NOT NULL DEFAULT 0,
    status VARCHAR(32) NOT NULL DEFAULT 'ENABLED',
    version INT NOT NULL DEFAULT 0,
    deleted BOOLEAN NOT NULL DEFAULT false,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    created_by BIGINT NOT NULL DEFAULT 0,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_by BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT ck_md_category_status CHECK (status IN ('ENABLED','DISABLED'))
);
CREATE UNIQUE INDEX uk_md_category_type_code ON eaio_mdm.md_category (type_id, code) WHERE deleted = false;
CREATE INDEX idx_md_category_parent ON eaio_mdm.md_category (type_id, parent_id);
CREATE INDEX idx_md_category_path ON eaio_mdm.md_category (type_id, path);
COMMENT ON TABLE eaio_mdm.md_category IS '主数据类型内分类树（path 为 /id1/id2/.../，深度 ≤ 8）';

CREATE TABLE eaio_mdm.md_code_rule (
    id BIGINT PRIMARY KEY,
    type_id BIGINT NOT NULL,
    type_code VARCHAR(64) NOT NULL,
    pattern VARCHAR(64) NOT NULL,
    prefix VARCHAR(32),
    date_format VARCHAR(16),
    seq_length INT NOT NULL,
    seq_start BIGINT NOT NULL DEFAULT 1,
    seq_step INT NOT NULL DEFAULT 1,
    allow_manual BOOLEAN NOT NULL DEFAULT false,
    status VARCHAR(32) NOT NULL DEFAULT 'ENABLED',
    version INT NOT NULL DEFAULT 0,
    deleted BOOLEAN NOT NULL DEFAULT false,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    created_by BIGINT NOT NULL DEFAULT 0,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_by BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT ck_md_code_rule_seq_length CHECK (seq_length BETWEEN 1 AND 12),
    CONSTRAINT ck_md_code_rule_seq_step CHECK (seq_step > 0),
    CONSTRAINT ck_md_code_rule_status CHECK (status IN ('ENABLED','DISABLED'))
);
CREATE UNIQUE INDEX uk_md_code_rule_type ON eaio_mdm.md_code_rule (type_id) WHERE deleted = false;
COMMENT ON TABLE eaio_mdm.md_code_rule IS '编码规则：每个类型至多一条未删除规则；pattern 含 {PREFIX}/{YYYY...}/{SEQ:n}';
COMMENT ON COLUMN eaio_mdm.md_code_rule.date_format IS '序列周期：YYYY/YYYYMM/YYYYMMDD/NONE（由 pattern 日期片段推导）';

CREATE TABLE eaio_mdm.md_code_sequence (
    id BIGINT PRIMARY KEY,
    rule_id BIGINT NOT NULL,
    period_key VARCHAR(16) NOT NULL,
    current_value BIGINT NOT NULL,
    version INT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX uk_md_code_sequence_rule_period ON eaio_mdm.md_code_sequence (rule_id, period_key);
COMMENT ON TABLE eaio_mdm.md_code_sequence IS '编码序列（派生表）：按规则+周期原子自增，行锁提供集群级互斥';
COMMENT ON COLUMN eaio_mdm.md_code_sequence.period_key IS '周期键：YYYY/YYYYMM/YYYYMMDD 或 NONE';
```

#### 4.3.3 `V3__mdm_instance.sql`（实例/唯一键/别名/变更/日志）

```sql
CREATE TABLE eaio_mdm.md_instance (
    id BIGINT PRIMARY KEY,
    type_id BIGINT NOT NULL,
    type_code VARCHAR(64) NOT NULL,
    code VARCHAR(64) NOT NULL,
    name VARCHAR(256) NOT NULL,
    name_norm VARCHAR(256) NOT NULL,
    category_id BIGINT,
    org_id BIGINT,
    visibility VARCHAR(32) NOT NULL,
    status VARCHAR(32) NOT NULL DEFAULT 'DRAFT',
    attrs JSONB NOT NULL DEFAULT '{}'::jsonb,
    effective_at TIMESTAMPTZ,
    archived_at TIMESTAMPTZ,
    version INT NOT NULL DEFAULT 0,
    deleted BOOLEAN NOT NULL DEFAULT false,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    created_by BIGINT NOT NULL DEFAULT 0,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_by BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT ck_md_instance_visibility CHECK ((visibility = 'GLOBAL' AND org_id IS NULL) OR (visibility = 'ORG' AND org_id IS NOT NULL)),
    CONSTRAINT ck_md_instance_status CHECK (status IN ('DRAFT','PENDING','ACTIVE','DISABLED','ARCHIVED','MERGED'))
);
CREATE UNIQUE INDEX uk_md_instance_type_code ON eaio_mdm.md_instance (type_id, code) WHERE deleted = false;
CREATE INDEX idx_md_instance_type_status ON eaio_mdm.md_instance (type_code, status);
CREATE INDEX idx_md_instance_org ON eaio_mdm.md_instance (type_code, org_id, status);
CREATE INDEX idx_md_instance_category ON eaio_mdm.md_instance (type_id, category_id);
CREATE INDEX idx_md_instance_name_norm ON eaio_mdm.md_instance (type_id, name_norm);
CREATE INDEX idx_md_instance_attrs ON eaio_mdm.md_instance USING GIN (attrs jsonb_path_ops);
COMMENT ON TABLE eaio_mdm.md_instance IS '主数据实例：编码、名称、分类、所属组织、可见性、状态与动态属性（attrs JSONB）';
COMMENT ON COLUMN eaio_mdm.md_instance.org_id IS '所属组织；visibility=GLOBAL 时为 NULL（集团统一）';
COMMENT ON COLUMN eaio_mdm.md_instance.visibility IS 'GLOBAL=全组织可见；ORG=所属组织及其子树可见';
COMMENT ON COLUMN eaio_mdm.md_instance.name_norm IS '查重归一化名称（NFKC/小写/去空白与标点）';
COMMENT ON COLUMN eaio_mdm.md_instance.attrs IS '动态属性值（键为 attr_code，值为按属性类型解析后的 JSON）';

CREATE TABLE eaio_mdm.md_instance_key (
    id BIGINT PRIMARY KEY,
    type_id BIGINT NOT NULL,
    instance_id BIGINT NOT NULL,
    attr_code VARCHAR(64) NOT NULL,
    value_norm VARCHAR(512) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX uk_md_instance_key_value ON eaio_mdm.md_instance_key (type_id, attr_code, value_norm);
CREATE INDEX idx_md_instance_key_instance ON eaio_mdm.md_instance_key (instance_id);
COMMENT ON TABLE eaio_mdm.md_instance_key IS '唯一属性键（派生表）：仅 unique_flag=true 的属性写入，唯一索引保证按类型全局唯一';
COMMENT ON COLUMN eaio_mdm.md_instance_key.value_norm IS '归一化值（字符串 trim/lower/压缩空白；数值去尾零；日期 ISO）';

CREATE TABLE eaio_mdm.md_instance_alias (
    id BIGINT PRIMARY KEY,
    old_instance_id BIGINT NOT NULL,
    new_instance_id BIGINT NOT NULL,
    merged_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    merged_by BIGINT,
    reason VARCHAR(500)
);
CREATE UNIQUE INDEX uk_md_instance_alias_old ON eaio_mdm.md_instance_alias (old_instance_id);
CREATE INDEX idx_md_instance_alias_new ON eaio_mdm.md_instance_alias (new_instance_id);
COMMENT ON TABLE eaio_mdm.md_instance_alias IS '合并别名（只追加）：旧实例 ID 重定向到保留者；读取时沿链解析';

CREATE TABLE eaio_mdm.md_change (
    id BIGINT PRIMARY KEY,
    type_id BIGINT NOT NULL,
    type_code VARCHAR(64) NOT NULL,
    instance_id BIGINT NOT NULL,
    change_type VARCHAR(32) NOT NULL,
    before_json JSONB,
    after_json JSONB NOT NULL,
    reason VARCHAR(500),
    status VARCHAR(32) NOT NULL DEFAULT 'PENDING',
    approval_instance_id BIGINT,
    applicant_id BIGINT NOT NULL,
    org_id BIGINT,
    applied_at TIMESTAMPTZ,
    version INT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    created_by BIGINT NOT NULL DEFAULT 0,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_by BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT ck_md_change_type CHECK (change_type IN ('CREATE','UPDATE','MERGE')),
    CONSTRAINT ck_md_change_status CHECK (status IN ('PENDING','APPLIED','REJECTED','WITHDRAWN','FAILED'))
);
CREATE UNIQUE INDEX uk_md_change_approval ON eaio_mdm.md_change (approval_instance_id) WHERE approval_instance_id IS NOT NULL;
CREATE INDEX idx_md_change_instance ON eaio_mdm.md_change (instance_id, created_at DESC);
CREATE INDEX idx_md_change_status ON eaio_mdm.md_change (status, created_at);
COMMENT ON TABLE eaio_mdm.md_change IS '变更申请（审批）：新增/修改/合并的前后快照与审批实例 ID；审批回写只认 ApprovalCompletedEvent';
COMMENT ON COLUMN eaio_mdm.md_change.after_json IS '拟应用的完整快照（CREATE/UPDATE）或合并计划（MERGE）';

CREATE TABLE eaio_mdm.md_change_log (
    id BIGINT PRIMARY KEY,
    type_id BIGINT NOT NULL,
    type_code VARCHAR(64) NOT NULL,
    instance_id BIGINT NOT NULL,
    change_type VARCHAR(32) NOT NULL,
    before_json JSONB,
    after_json JSONB,
    operator_id BIGINT,
    org_id BIGINT,
    reason VARCHAR(500),
    trace_id VARCHAR(64),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_md_change_log_type CHECK (change_type IN ('CREATE','UPDATE','DISABLE','ENABLE','ARCHIVE','MERGE'))
);
CREATE INDEX idx_md_change_log_instance ON eaio_mdm.md_change_log (instance_id, created_at DESC, id DESC);
COMMENT ON TABLE eaio_mdm.md_change_log IS '实例变更日志（只追加）：历史查询与审计辅助；不跨模块关联';
COMMENT ON COLUMN eaio_mdm.md_change_log.trace_id IS '链路追踪 ID（MDC）';
```

#### 4.3.4 `V4__mdm_event.sql`（发件箱/变更流/分发游标）

```sql
CREATE TABLE eaio_mdm.md_outbox (
    id BIGINT PRIMARY KEY,
    event_id VARCHAR(128) NOT NULL,
    event_type VARCHAR(64) NOT NULL,
    aggregate_type VARCHAR(32) NOT NULL,
    aggregate_id BIGINT,
    payload_json JSONB NOT NULL,
    status VARCHAR(32) NOT NULL DEFAULT 'PENDING',
    attempts INT NOT NULL DEFAULT 0,
    next_retry_at TIMESTAMPTZ,
    last_error VARCHAR(1000),
    occurred_at TIMESTAMPTZ NOT NULL,
    delivered_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_md_outbox_status CHECK (status IN ('PENDING','FAILED','DELIVERED','DEAD'))
);
CREATE UNIQUE INDEX uk_md_outbox_event_id ON eaio_mdm.md_outbox (event_id);
CREATE INDEX idx_md_outbox_pending ON eaio_mdm.md_outbox (status, next_retry_at, id);
COMMENT ON TABLE eaio_mdm.md_outbox IS '事件发件箱：业务事务内写入，中继至少一次投递；6 次失败后 DEAD';
COMMENT ON COLUMN eaio_mdm.md_outbox.event_type IS 'MasterDataChangedEvent / MasterDataTypeChangedEvent';

CREATE TABLE eaio_mdm.md_change_feed (
    id BIGINT PRIMARY KEY,
    event_id VARCHAR(128) NOT NULL,
    type_code VARCHAR(64) NOT NULL,
    instance_id BIGINT,
    code VARCHAR(64),
    operation VARCHAR(32) NOT NULL,
    org_id BIGINT,
    payload_json JSONB NOT NULL,
    occurred_at TIMESTAMPTZ NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX uk_md_change_feed_event ON eaio_mdm.md_change_feed (event_id);
CREATE INDEX idx_md_change_feed_time ON eaio_mdm.md_change_feed (occurred_at, id);
COMMENT ON TABLE eaio_mdm.md_change_feed IS '外部变更流（只追加）：P3 integration 按游标拉取；默认保留 90 天';
COMMENT ON COLUMN eaio_mdm.md_change_feed.payload_json IS 'MasterDataChangedEvent 完整 JSON 载荷';

CREATE TABLE eaio_mdm.md_distribution_cursor (
    id BIGINT PRIMARY KEY,
    target_code VARCHAR(64) NOT NULL,
    last_feed_id BIGINT NOT NULL DEFAULT 0,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX uk_md_distribution_cursor_target ON eaio_mdm.md_distribution_cursor (target_code);
COMMENT ON TABLE eaio_mdm.md_distribution_cursor IS '分发游标（按 target 单调前进）：由 MdDistributionApi.ack 更新';
COMMENT ON COLUMN eaio_mdm.md_distribution_cursor.last_feed_id IS '已确认消费到的 md_change_feed.id';
```

### 4.4 迁移脚本组织

| 版本 | 文件 | 内容 | 可重复性 |
|---|---|---|---|
| V1 | `db/migration/mdm/V1__baseline.sql` | 建 Schema `eaio_mdm` | 一次性 |
| V2 | `V2__mdm_config.sql` | `md_type`、`md_attribute`、`md_category`、`md_code_rule`、`md_code_sequence`（4.3.2） | 一次性 |
| V3 | `V3__mdm_instance.sql` | `md_instance`、`md_instance_key`、`md_instance_alias`、`md_change`、`md_change_log`（4.3.3） | 一次性 |
| V4 | `V4__mdm_event.sql` | `md_outbox`、`md_change_feed`、`md_distribution_cursor`（4.3.4） | 一次性 |
| V5 | `V5__seed_builtin_types.sql` | 5 个内置类型、属性、编码规则（4.5） | 一次性（`ON CONFLICT DO NOTHING`） |

**纪律**：已发布迁移不可修改；建表与索引同脚本；CI 在 Testcontainers PG17 上真实执行；每个脚本头注释反向 SQL/补偿方案。**回滚**：V2–V5 反向为 `DROP TABLE ...`（仅开发/测试环境；生产按 ADR-0002 不做自动回滚，采用前滚修复）。

### 4.5 种子数据

#### 4.5.1 内置类型/属性/编码规则（`V5__seed_builtin_types.sql`）

```sql
INSERT INTO eaio_mdm.md_type
    (id, code, name, description, maintain_scope, approval_required, dedup_enabled, dedup_keys, code_rule_enabled, status, created_by)
VALUES
    (1, 'material', '物料', '物料主数据（内置示例类型）', 'ORG_AND_SUB', TRUE, TRUE, '["spec","unit"]'::jsonb, TRUE, 'ENABLED', 0),
    (2, 'customer', '客户', '客户主数据', 'ORG', TRUE, TRUE, '["tax_no"]'::jsonb, TRUE, 'ENABLED', 0),
    (3, 'supplier', '供应商', '供应商主数据', 'ORG', TRUE, TRUE, '["tax_no"]'::jsonb, TRUE, 'ENABLED', 0),
    (4, 'account_subject', '会计科目', '会计科目主数据（集团统一维护）', 'GLOBAL', FALSE, FALSE, '[]'::jsonb, FALSE, 'ENABLED', 0),
    (5, 'bank_account', '银行账户', '银行账户主数据', 'ORG', TRUE, FALSE, '[]'::jsonb, FALSE, 'ENABLED', 0)
ON CONFLICT (id) DO NOTHING;

INSERT INTO eaio_mdm.md_attribute
    (id, type_id, type_code, attr_code, name, data_type, required, unique_flag, editable, validation, sensitive, indexed, sort_order, status, created_by)
VALUES
    (1001, 1, 'material', 'spec', '规格', 'STRING', TRUE, FALSE, TRUE, '{}'::jsonb, FALSE, TRUE, 10, 'ENABLED', 0),
    (1002, 1, 'material', 'unit', '单位', 'STRING', TRUE, FALSE, TRUE, '{}'::jsonb, FALSE, TRUE, 20, 'ENABLED', 0),
    (1003, 1, 'material', 'barcode', '条码', 'STRING', FALSE, TRUE, TRUE, '{}'::jsonb, FALSE, TRUE, 30, 'ENABLED', 0),
    (1004, 1, 'material', 'brand', '品牌', 'STRING', FALSE, FALSE, TRUE, '{}'::jsonb, FALSE, FALSE, 40, 'ENABLED', 0),
    (1011, 2, 'customer', 'tax_no', '税号', 'STRING', FALSE, TRUE, TRUE, '{}'::jsonb, FALSE, TRUE, 10, 'ENABLED', 0),
    (1012, 2, 'customer', 'contact', '联系人', 'STRING', FALSE, FALSE, TRUE, '{}'::jsonb, FALSE, FALSE, 20, 'ENABLED', 0),
    (1013, 2, 'customer', 'phone', '电话', 'STRING', FALSE, FALSE, TRUE, '{}'::jsonb, TRUE, FALSE, 30, 'ENABLED', 0),
    (1021, 3, 'supplier', 'tax_no', '税号', 'STRING', FALSE, TRUE, TRUE, '{}'::jsonb, FALSE, TRUE, 10, 'ENABLED', 0),
    (1022, 3, 'supplier', 'contact', '联系人', 'STRING', FALSE, FALSE, TRUE, '{}'::jsonb, FALSE, FALSE, 20, 'ENABLED', 0),
    (1031, 4, 'account_subject', 'subject_type', '科目类型', 'ENUM', TRUE, FALSE, TRUE,
     '{"enumValues":["ASSET","LIABILITY","EQUITY","COST","PROFIT_LOSS"]}'::jsonb, FALSE, TRUE, 10, 'ENABLED', 0),
    (1032, 4, 'account_subject', 'direction', '余额方向', 'ENUM', TRUE, FALSE, TRUE,
     '{"enumValues":["DEBIT","CREDIT"]}'::jsonb, FALSE, TRUE, 20, 'ENABLED', 0),
    (1041, 5, 'bank_account', 'bank_name', '开户行', 'STRING', TRUE, FALSE, TRUE, '{}'::jsonb, FALSE, FALSE, 10, 'ENABLED', 0),
    (1042, 5, 'bank_account', 'account_no', '账号', 'STRING', TRUE, FALSE, TRUE, '{}'::jsonb, TRUE, FALSE, 20, 'ENABLED', 0),
    (1043, 5, 'bank_account', 'currency', '币种', 'STRING', TRUE, FALSE, TRUE, '{}'::jsonb, FALSE, FALSE, 30, 'ENABLED', 0)
ON CONFLICT (id) DO NOTHING;

INSERT INTO eaio_mdm.md_code_rule
    (id, type_id, type_code, pattern, prefix, date_format, seq_length, seq_start, seq_step, allow_manual, status, created_by)
VALUES
    (2001, 1, 'material', '{PREFIX}{YYYYMM}{SEQ:4}', 'MAT', 'YYYYMM', 4, 1, 1, TRUE, 'ENABLED', 0),
    (2002, 2, 'customer', '{PREFIX}{YYYYMM}{SEQ:4}', 'CUS', 'YYYYMM', 4, 1, 1, TRUE, 'ENABLED', 0),
    (2003, 3, 'supplier', '{PREFIX}{YYYYMM}{SEQ:4}', 'SUP', 'YYYYMM', 4, 1, 1, TRUE, 'ENABLED', 0)
ON CONFLICT (id) DO NOTHING;
```

> 种子 ID 使用小整数保留段（1–9999），不参与雪花 ID 生成；`ON CONFLICT (id) DO NOTHING` 保证重复执行安全。内置类型仅最小可用配置，生产可按需扩展属性。

#### 4.5.2 枚举与字典

- 枚举（7.2）**以代码枚举 + 表 `CHECK` 约束为准**，不写入 platform 字典表（与 P1-5 口径一致）；前端通过 `POST /api/mdm/meta/Enums` 获取（登录即可）。
- 权限点与菜单（7.3）由 **iam 侧**迁移/管理页登记（不写 `eaio_iam` 脚本，见 7.6）。
- 默认配置（`application.yml`，非参数中心）：

| 配置 | 默认 | 说明 |
|---|---|---|
| `eaio.mdm.dedup.threshold` | `0.85` | 名称模糊查重阈值（0.5–1.0） |
| `eaio.mdm.dedup.fuzzy-candidate-limit` | `2000` | 模糊查重候选上限 |
| `eaio.mdm.outbox.relay-interval-ms` | `5000` | outbox 中继间隔 |
| `eaio.mdm.outbox.max-attempts` | `6` | 中继最大重试次数 |
| `eaio.mdm.feed.retention-days` | `90` | 变更流保留天数 |

### 4.6 Redis 键空间

本册**不新增业务 Redis 键**：无主数据缓存（事务内强一致）；幂等键复用 common 幂等组件；分布式互斥仅 ShedLock（锁名 `mdm:outbox:relay`、`mdm:feed:cleanup`，复用 `eaio_platform.shedlock` 表，与 P1-6 一致）。编码序列不使用 Redis 锁（3.2.2）。

### 4.7 容量估算（假设：10 类型、50 万实例、3 年在线）

| 表 | 年增行 | 3 年在线 | 说明 |
|---|---|---|---|
| `md_type` / `md_attribute` / `md_category` / `md_code_rule` | 百级 | 千级 | 配置表，可忽略 |
| `md_code_sequence` | 规则 × 周期（月/日） | 万级 | 小表 |
| `md_instance` | ~17 万 | 50 万 | 单行 ~1.2 KB（含 JSONB）+ 索引 |
| `md_instance_key` | 唯一属性 × 实例 | ≤ 50 万 | 仅唯一属性 |
| `md_instance_alias` | 合并数 | 万级 | 只追加 |
| `md_change` | 审批变更 ~10 万 | 30 万 | 前后快照 JSONB |
| `md_change_log` | ~30 万 | 90 万 | 单行 ~1 KB |
| `md_outbox` | ~30 万 | 30 天窗口 | 已投递清理 P2；当前保留增长 |
| `md_change_feed` | ~30 万 | 90 天窗口 | 每日清理 |

总计 3 年业务表约 3–5 GB（含索引），单实例 PG 可承受；单类型 >50 万实例或总实例 >500 万时按 `type_id` 或时间分区（P2，7.6）。

### 4.8 保留与归档

- 业务表在线保留 3 年；归档/冷存 P2；P1 不自动删除实例/日志。
- `md_change_feed` 保留 90 天（每日清理任务）；`md_outbox`：`DELIVERED` 保留 30 天后清理（P2 任务）；`DEAD` 长期保留待人工处理（P2 管理端）。
- 逻辑删除仅草稿实例；`md_change_log`/`md_instance_alias`/`md_change_feed` 只追加不删；合并实例保留 `MERGED` 行供别名与历史查询。

---

## 5. 接口契约

### 5.1 REST 端点（`/api/mdm/**`）

> 全部 `POST + JSON`；路径 `/api/mdm/<resource>/<Action>`；返回 `Result<T>` 或 `Result<PageResult<T>>`；HTTP 恒 200；除 `meta/Enums` 外均需权限；写接口（`Add`/`Up`/`Del`/`Submit`/`Disable`/`Enable`/`Archive`/`Merge`/`Withdraw`/`Save`）要求 `Idempotency-Key`（重复提交 `10501`，幂等不可用 `10502`）。

| 端点 | 入参 | 出参 | 权限 | 幂等 |
|---|---|---|---|---|
| `type/GetPage` | `MdTypeQuery` | `PageResult<MdTypeDTO>` | `mdm:type:list` | — |
| `type/Get` | `{code}` | `MdTypeDTO` | `mdm:type:view` | — |
| `type/Add` | `MdTypeSaveCmd` | `MdTypeDTO` | `mdm:type:add` | 写 |
| `type/Up` | `MdTypeSaveCmd`（含 id） | `MdTypeDTO` | `mdm:type:up` | 写 |
| `type/Disable` / `type/Enable` | `{code}` | `MdTypeDTO` | `mdm:type:up` | 写 |
| `type/Del` | `{code}` | — | `mdm:type:del` | 写 |
| `attribute/GetPage` | `MdAttributeQuery` | `PageResult<MdAttributeDTO>` | `mdm:attribute:list` | — |
| `attribute/Add` | `MdAttributeSaveCmd` | `MdAttributeDTO` | `mdm:attribute:add` | 写 |
| `attribute/Up` | `MdAttributeSaveCmd`（含 id） | `MdAttributeDTO` | `mdm:attribute:up` | 写 |
| `attribute/Del` | `{typeCode, attrCode}` | — | `mdm:attribute:del` | 写 |
| `category/Tree` | `{typeCode}` | `MdCategoryTreeDTO` | `mdm:category:list` | — |
| `category/Add` | `MdCategorySaveCmd` | `MdCategoryDTO` | `mdm:category:add` | 写 |
| `category/Up` | `MdCategorySaveCmd`（含 id） | `MdCategoryDTO` | `mdm:category:up` | 写 |
| `category/Del` | `{id}` | — | `mdm:category:del` | 写 |
| `codeRule/Get` | `{typeCode}` | `MdCodeRuleDTO`（无则 `null`） | `mdm:code:view` | — |
| `codeRule/Save` | `MdCodeRuleSaveCmd` | `MdCodeRuleDTO` | `mdm:code:save` | 写 |
| `instance/GetPage` | `MasterDataQuery` | `PageResult<MasterDataDTO>` | `mdm:instance:list` | — |
| `instance/Get` | `{id}` | `MasterDataDTO`（任意状态） | `mdm:instance:view` | — |
| `instance/Add` | `MasterDataCreateCmd` | `MasterDataDTO` | `mdm:instance:add` | 写 |
| `instance/Up` | `MasterDataUpdateCmd` | `MasterDataUpdateResultDTO` | `mdm:instance:up` | 写 |
| `instance/Submit` | `{instanceId, comment}` | `MasterDataDTO` | `mdm:instance:submit` | 写 |
| `instance/Disable` | `{instanceId, reason}` | `MasterDataDTO` | `mdm:instance:disable` | 写 |
| `instance/Enable` | `{instanceId}` | `MasterDataDTO` | `mdm:instance:enable` | 写 |
| `instance/Archive` | `{instanceId, reason}` | `MasterDataDTO` | `mdm:instance:archive` | 写 |
| `instance/Del` | `{instanceId}` | — | `mdm:instance:del` | 写 |
| `instance/Merge` | `MasterDataMergeCmd` | `MasterDataMergeResultDTO` | `mdm:instance:merge` | 写 |
| `instance/DetectDuplicates` | `DuplicateDetectCmd` | `List<DuplicateCandidateDTO>` | `mdm:dedup:detect` | — |
| `instance/History` | `{instanceId}` | `List<MasterDataHistoryDTO>` | `mdm:instance:view` | — |
| `change/GetPage` | `MasterDataChangeQuery` | `PageResult<MasterDataChangeDTO>` | `mdm:change:list` | — |
| `change/Get` | `{id}` | `MasterDataChangeDTO` | `mdm:change:view` | — |
| `change/Withdraw` | `{id, reason}` | `MasterDataChangeDTO` | `mdm:change:withdraw` | 写 |
| `quality/Report` | `{typeCode}` | `MdQualityReportDTO` | `mdm:quality:report` | — |
| `meta/Enums` | `{}` | `Map<String, List<String>>` | 登录即可 | — |

**说明**：

- `instance/GetPage` 的 `orgId` 取 `X-Org-Id`/`TenantCtx`（不放在请求体）；`MasterDataQuery` 不包含 `orgId`。`instance/DetectDuplicates` 的组织范围同样取上下文。
- 写接口的 `orgId`/`createdBy` 不在请求体中；服务层从 `TenantCtx` 取。
- `instance/Add`/`Up` 的响应按 3.10.3 脱敏；敏感属性输入为 `******` 时保留原值。
- `change/Withdraw` 仅申请人可调用；审批状态以 `ApprovalCompletedEvent` 回写为准。
- 无长任务（导入导出 P2），全部同步返回。

### 5.2 DTO 定义（`com.eaio.mdm.api.dto`，全部 `record`）

```java
public record MdTypeDTO(Long id, String code, String name, String description, MaintainScope maintainScope,
                        boolean approvalRequired, boolean dedupEnabled, List<String> dedupKeys,
                        boolean codeRuleEnabled, String status, int version, Instant updatedAt) {}

public record MdTypeSaveCmd(Long id, @NotBlank @Pattern(regexp = "^[a-z][a-z0-9_]{1,31}$") String code,
                            @NotBlank String name, String description, @NotNull MaintainScope maintainScope,
                            boolean approvalRequired, boolean dedupEnabled, List<String> dedupKeys,
                            boolean codeRuleEnabled) {}

public record MdTypeQuery(String keyword, String status, int pageNum, int pageSize) {}

public record MdAttributeDTO(Long id, String typeCode, String attrCode, String name, MdAttrDataType dataType,
                             boolean required, boolean uniqueFlag, boolean editable, String defaultValue,
                             Map<String, Object> validation, String unit, boolean sensitive, boolean indexed,
                             int sortOrder, String status, int version) {}

public record MdAttributeSaveCmd(Long id, @NotBlank String typeCode,
                                 @NotBlank @Pattern(regexp = "^[a-z][a-z0-9_]{1,47}$") String attrCode,
                                 @NotBlank String name, @NotNull MdAttrDataType dataType, boolean required,
                                 boolean uniqueFlag, boolean editable, String defaultValue,
                                 Map<String, Object> validation, String unit, boolean sensitive, boolean indexed,
                                 int sortOrder) {}

public record MdAttributeQuery(@NotBlank String typeCode, int pageNum, int pageSize) {}

public record MdCategoryDTO(Long id, String typeCode, Long parentId, String code, String name, String path,
                            int sortOrder, String status, int version) {}

public record MdCategorySaveCmd(Long id, @NotBlank String typeCode, Long parentId,
                                @NotBlank String code, @NotBlank String name, int sortOrder) {}

public record MdCategoryTreeDTO(String typeCode, List<MdCategoryDTO> nodes) {}

public record MdCodeRuleDTO(Long id, String typeCode, String pattern, String prefix, String dateFormat,
                            int seqLength, long seqStart, int seqStep, boolean allowManual, String status) {}

public record MdCodeRuleSaveCmd(Long id, @NotBlank String typeCode, @NotBlank String pattern, String prefix,
                                String dateFormat, @Min(1) @Max(12) int seqLength, long seqStart,
                                @Min(1) int seqStep, boolean allowManual) {}

public record MasterDataDTO(Long id, String typeCode, String code, String name, Long categoryId, Long orgId,
                            MdVisibility visibility, MdInstanceStatus status, Map<String, Object> attributes,
                            int version, Instant effectiveAt, Instant updatedAt, Long mergedIntoId) {}

public record MasterDataCreateCmd(@NotBlank String typeCode, String code, @NotBlank String name, Long categoryId,
                                  @NotNull MdVisibility visibility, Map<String, Object> attributes, String reason) {}

public record MasterDataUpdateCmd(@NotNull Long instanceId, @NotNull Integer version, @NotBlank String name,
                                  Long categoryId, Map<String, Object> attributes, String reason) {}

public record MasterDataUpdateResultDTO(Long changeId, boolean applied, int version) {}

public record MasterDataQuery(String typeCode, String code, String keyword, Long categoryId,
                              MdInstanceStatus status, Map<String, String> attrFilters,
                              String sortBy, String sortOrder, int pageNum, int pageSize) {}

public record MasterDataMergeCmd(@NotNull Long survivorId, @NotEmpty List<Long> mergedIds,
                                 boolean copyAttributes, @NotBlank String reason) {}

public record MasterDataMergeResultDTO(Long survivorId, List<Long> mergedIds, Map<Long, Long> aliasMap,
                                       Long changeId, boolean applied) {}

public record DuplicateDetectCmd(@NotBlank String typeCode, Long instanceId, String code, String name,
                                 Map<String, Object> attributes, boolean fuzzy) {}

public record DuplicateCandidateDTO(Long instanceId, String code, String name, String matchedBy,
                                    double score, MdInstanceStatus status) {}

public record MasterDataChangeDTO(Long id, Long instanceId, String typeCode, MdChangeType changeType,
                                  MdChangeStatus status, String reason, Long approvalInstanceId,
                                  Long applicantId, Long orgId, Instant appliedAt, int version,
                                  Instant createdAt) {}

public record MasterDataChangeQuery(String typeCode, Long instanceId, MdChangeStatus status,
                                    int pageNum, int pageSize) {}

public record MasterDataHistoryDTO(Long id, Long instanceId, String changeType, Map<String, Object> before,
                                   Map<String, Object> after, Long operatorId, String reason, Instant createdAt) {}

public record MdQualityReportDTO(String typeCode, long total, long active, long disabled, long draft,
                                 long pending, long archived, long merged, long missingRequired,
                                 long duplicateCandidates, Instant generatedAt) {}

public record MdChangeFeedQuery(@NotBlank String targetCode, Long cursorId, Integer limit) {}

public record MdChangeFeedItemDTO(Long feedId, String eventId, String typeCode, Long instanceId, String code,
                                  MdOperation operation, Long orgId, Map<String, Object> payload,
                                  Instant occurredAt) {}

public record MdChangeFeedPageDTO(List<MdChangeFeedItemDTO> items, Long nextCursorId, boolean hasMore) {}

public record MdChangeFeedAckCmd(@NotBlank String targetCode, @NotNull Long cursorId) {}
```

**枚举（`com.eaio.mdm.api.dto` 或 `com.eaio.mdm.api`）**：

```java
public enum MaintainScope { GLOBAL, ORG, ORG_AND_SUB }
public enum MdVisibility { GLOBAL, ORG }
public enum MdInstanceStatus { DRAFT, PENDING, ACTIVE, DISABLED, ARCHIVED, MERGED }
public enum MdChangeStatus { PENDING, APPLIED, REJECTED, WITHDRAWN, FAILED }
public enum MdChangeType { CREATE, UPDATE, MERGE }
public enum MdOperation { CREATE, UPDATE, DISABLE, ENABLE, ARCHIVE, MERGE }
public enum MdAttrDataType { STRING, TEXT, NUMBER, DECIMAL, DATE, DATETIME, BOOL, ENUM, REF, JSON }
```

> `MasterDataDTO.attributes` 在 Java API 中为原文；REST 响应由控制器按 3.10.3 脱敏。`MasterDataQuery.sortBy` 仅允许 `created_at`/`updated_at`/`code`/`name`，`sortOrder` 为 `ASC`/`DESC`。

### 5.3 Java API（`com.eaio.mdm.api`）

#### 5.3.1 契约冻结 V1

```java
public interface MasterDataApi {

    Optional<MasterDataDTO> getActive(Long orgId, String typeCode, Long instanceId);
    Optional<MasterDataDTO> getActiveByCode(Long orgId, String typeCode, String code);
    List<MasterDataDTO> batchGetActive(Long orgId, String typeCode, Collection<Long> instanceIds);
    List<MasterDataDTO> listActive(Long orgId, String typeCode);

    MasterDataDTO get(Long orgId, Long instanceId);
    PageResult<MasterDataDTO> getPage(Long orgId, MasterDataQuery query);

    MasterDataDTO create(MasterDataCreateCmd cmd);
    MasterDataUpdateResultDTO update(MasterDataUpdateCmd cmd);
    void delete(Long instanceId);
    MasterDataDTO submit(Long instanceId, String comment);
    MasterDataDTO disable(Long instanceId, String reason);
    MasterDataDTO enable(Long instanceId);
    MasterDataDTO archive(Long instanceId, String reason);

    MasterDataMergeResultDTO merge(MasterDataMergeCmd cmd);
    List<DuplicateCandidateDTO> detectDuplicates(Long orgId, DuplicateDetectCmd cmd);
    List<MasterDataHistoryDTO> history(Long orgId, Long instanceId);

    PageResult<MasterDataChangeDTO> changePage(Long orgId, MasterDataChangeQuery query);
    MasterDataChangeDTO getChange(Long orgId, Long changeId);
    MasterDataChangeDTO withdrawChange(Long changeId, String reason);
}

public interface MdTypeApi {
    Optional<MdTypeDTO> getType(String typeCode);
    List<MdTypeDTO> listTypes(boolean includeDisabled);
    List<MdAttributeDTO> listAttributes(String typeCode);
    Optional<MdCodeRuleDTO> getCodeRule(String typeCode);
    MdCategoryTreeDTO categoryTree(String typeCode);

    long saveType(MdTypeSaveCmd cmd);
    void setTypeStatus(String typeCode, boolean enabled);
    long saveAttribute(MdAttributeSaveCmd cmd);
    void deleteAttribute(String typeCode, String attrCode);
    long saveCategory(MdCategorySaveCmd cmd);
    void deleteCategory(long categoryId);
}

public interface MdQualityApi {
    MdQualityReportDTO qualityReport(String typeCode, Long orgId);
    List<DuplicateCandidateDTO> detectDuplicates(Long orgId, DuplicateDetectCmd cmd);
}

public interface MdDistributionApi {
    MdChangeFeedPageDTO pull(MdChangeFeedQuery query);
    void ack(MdChangeFeedAckCmd cmd);
}
```

**语义与纪律**：

- 全部方法在调用方事务内同步执行（`REQUIRED`）；`MasterDataApi` 的读方法不缓存。
- `*Active` 读方法只返回 `ACTIVE` 实例；别名解析后返回保留者（`MasterDataDTO.id` 为保留者 id）。
- 写方法从 `TenantCtxProvider` 取操作人与组织；`cmd` 不含 `orgId`/`createdBy`/`superAdmin`。
- 方法只增不改；新增方法须向后兼容；`api` 包只放接口/record/枚举，不引用 `application`/`domain`/`infrastructure`（ArchUnit A6）。
- `MdQualityApi.detectDuplicates` 与 `MasterDataApi.detectDuplicates` 同语义（保留两处入口以贴合 HLD 的 `MdQualityApi` 分组；实现同一服务）。
- `MdDistributionApi` 仅 P3 `integration` 使用；P1 测试可直接调用。

#### 5.3.2 上游依赖（已冻结契约）

| 依赖 | 使用 | 来源 |
|---|---|---|
| `TenantCtxProvider.currentOrgId()` / `require()` | 组织上下文 | P1-4 5.3.1 |
| `OrgApi.get(long)` / `subtreeIds(long)` / `pathOf(long)` | 维护范围与可见性 | P1-4 5.3.1 |
| `ApprovalApi.submit(ApprovalSubmitCmd)` / `withdraw(long, String)` | 变更审批 | P1-6 5.3.1 |
| `ApprovalCompletedEvent` | 审批结果回写 | P1-6 5.4 |
| `@AuditLog` / `AuditSnapshotProvider` / `AuditApi.record` | 审计 | P1-5 5.3 |
| ShedLock（`eaio_platform.shedlock`） | 中继/清理互斥 | P1-6 4.6 |

#### 5.3.3 上游缺口（M6 门禁）

| # | 缺口 | 影响 | 处置 |
|---|---|---|---|
| 1 | `approval.api` 尚未实现（P1-6 设计已冻结，代码 M5–M8） | 审批回写无法联调 | M5 冻结 `approval.api`，M6 起 mdm 以 `ObjectProvider<ApprovalApi>` 注入；缺席时 `approval_required=true` 的提交返回 `25091`（不降级直通） |
| 2 | iam 需确认 `OrgApi.subtreeIds` 返回含自身、`OrgApi.get` 含 `parentId` | 维护/可见性判定 | M6 联调前核对 P1-4 实现；不一致以 P1-4 修订为准 |
| 3 | 权限点/菜单种子归 iam | 页面按钮无权限数据 | 7.3 给出 31 个权限点；由 iam 迁移/管理页登记（7.6） |
| 4 | audit 需接受 `mdm_*` objectType 与快照提供者 | 审计快照缺失 | mdm 侧按 `objectType` 注册 `AuditSnapshotProvider` Bean，audit 按 `objectType` 汇总；M6 联调确认 |
| 5 | 无外部分发 | FR-MDM-08 全量未闭环 | P3 `integration` 承接；P1 提供 feed + pull/ack 并验收源侧（6.6 A6） |

### 5.4 事件契约（`com.eaio.mdm.api.events`）

```java
public record MasterDataChangedEvent(
    String eventId, String typeCode, Long instanceId, String code,
    MdOperation operation, Long orgId, Long mergedIntoId, Long operatorId,
    String traceId, int version, Instant occurredAt) {}

public record MasterDataTypeChangedEvent(
    String eventId, String typeCode, MdTypeChangeType changeType,
    Long orgId, Long operatorId, Instant occurredAt) {}

public enum MdTypeChangeType { TYPE_CREATED, TYPE_UPDATED, TYPE_DISABLED, ATTRIBUTE_CHANGED, CATEGORY_CHANGED, CODE_RULE_CHANGED }
```

| 事件 | 触发 | `eventId` | 消费方 |
|---|---|---|---|
| `MasterDataChangedEvent` | 实例生效变更（CREATE/UPDATE/DISABLE/ENABLE/ARCHIVE/MERGE） | `mdm-changed:{instanceId}:{changeLogId}` | 各模块缓存失效/索引同步、integration、report、ai（HLD 11.2） |
| `MasterDataTypeChangedEvent` | 类型/属性/分类/编码规则变更 | `mdm-type:{typeCode}:{typeVersion}` | 各模块元数据缓存失效、前端（按需） |

**消费约定**：

- 至少一次投递；按 `eventId` 幂等；`operation=MERGE` 时被合并者事件带 `mergedIntoId`，消费方可直接更新本地引用或调用 `getActive` 解析。
- 事件在业务事务提交后由 outbox 中继投递（不是业务事务内同步）；消费方不得假设与 mdm 同事务。
- 事件载荷不含敏感属性原文（`attrs` 不放进事件；消费方按需经 `MasterDataApi.getActive` 读取）。
- `MasterDataTypeChangedEvent` 为新增事件（HLD 11.2 只列 `MasterDataChangedEvent`），已在 7.4 登记；如评审要求严格遵循 HLD 事件清单，可删除此事件并让消费方按需查询类型（7.6）。

### 5.5 前端契约

| 页面 | 调用端点 | 说明 |
|---|---|---|
| `/mdm/type` | `type/GetPage`、`type/Add`、`type/Up`、`type/Disable`、`type/Enable`、`type/Del`、`attribute/*`、`category/*`、`codeRule/Get`、`codeRule/Save` | 类型详情 Tab：属性/分类/编码规则；保存后刷新 |
| `/mdm/instance` | `instance/GetPage`、`instance/Get`、`instance/Add`、`instance/Up`、`instance/Submit`、`instance/Disable`、`instance/Enable`、`instance/Archive`、`instance/Del`、`instance/History`、`instance/DetectDuplicates`、`instance/Merge`、`meta/Enums` | 动态属性表单；查重抽屉；合并确认弹窗（显示被合并者与保留者） |
| `/mdm/change` | `change/GetPage`、`change/Get`、`change/Withdraw` | 审批状态展示；审批详情跳转 approval 页面（若可用） |
| `/mdm/quality` | `quality/Report` | 基础报告卡片 |

- 敏感属性：列表/详情显示 `******`；编辑时输入框为空或 `******` 表示不变更；不提供「查看明文」按钮（P1）。
- 查重：`instance/DetectDuplicates` 返回候选按 `score` 降序；`matchedBy` 映射为中文标签（编码/名称/关键属性/模糊）；合并前二次确认。
- 审批中实例在列表标 `PENDING`；`MERGED` 行显示「已合并至 #id」并可跳转保留者。
- 路由与按钮权限按 7.3；不新增前端依赖（沿用 Element Plus）。

### 5.6 幂等与错误码使用

- 写端点要求 `Idempotency-Key`（P1-1 3.3）：同一表单复用同键；成功或明确失败（`code != 0`）后更换。重复提交返回 `10501`；幂等组件不可用返回 `10502`（fail-closed）。
- 查询/枚举/质量报告不带幂等键。
- 错误码按 7.1；通用段（`10000`/`10001`/`10002`/`10003`/`10401`/`10403`/`10500`/`10501`/`10502`）不得被 mdm 重定义。
- `10501` 提示「请勿重复提交」；`10502` 提示「稍后重试」；`250xx` 按 `message` 展示（前端不得按中文文案分支）。

---

## 6. 测试与验收

### 6.1 单元测试

| 用例 | 覆盖 |
|---|---|
| `CodeRuleParserTest` | 合法/非法模板、`{SEQ:n}` 数量、长度上限、字面量、日期片段推导 `period_key` |
| `AttributeValidatorTest` | 10 种数据类型、必填/长度/正则/范围/枚举/REF/未知属性、错误汇总、敏感值不进入错误消息 |
| `DedupServiceTest` | 归一化（全角/大小写/空白/标点）、bigram Jaccard、阈值边界、匹配优先级与分数、候选上限 |
| `MergeServiceTest` | 保留者优先、`copyAttributes` 开关、唯一键迁移/冲突、别名链收敛、状态校验 |
| `InstanceLifecycleTest` | 状态迁移表全部分支、审批开关、直接应用 vs 变更申请、版本冲突、草稿软删 |
| `MdmOrgGuardTest` | GLOBAL/ORG/ORG_AND_SUB 创建与维护校验、系统上下文、可见性（GLOBAL/ORG 子树） |
| `MasterDataQueryServiceTest` | 属性过滤键校验、分类子树前缀、关键字转义、排序白名单、分页上限 |
| `QualityReportTest` | 状态计数、必填缺失、重复组数、组织范围 |

### 6.2 集成测试（Testcontainers PG17 + Redis 7）

| 用例 | 断言 |
|---|---|
| `MdmMigrationIT` | 空库/重复 migrate 成功；13 张表、索引、约束、注释存在 |
| `MdmCodeConcurrencyIT` | 50 并发创建同类型，编码唯一且连续；手工编码冲突 `25023`；生成撞号重试 |
| `MdmLifecycleIT` | DRAFT→PENDING→ACTIVE（审批通过）、驳回回 DRAFT、撤回回 DRAFT、停用/启用/归档；审批不可用 `25091` |
| `MdmChangeIT` | UPDATE 生成 `md_change`，实例保持旧值；审批通过应用新值；版本冲突 `FAILED`；重复事件幂等 |
| `MdmMergeIT` | 查重命中四类；合并后别名解析、`getActiveByCode` 旧码解析、唯一键迁移；`MERGED` 行不可写 |
| `MdmSharedReadIT` | 业务模块经 `MasterDataApi` 只读 `ACTIVE`；`ORG` 可见性按子树；系统上下文全可见；无跨 Schema 查询 |
| `MdmEventIT` | outbox 同事务写入；中继投递 `MasterDataChangedEvent`；监听器抛异常重试 6 次后 `DEAD`；消费幂等 |
| `MdmFeedIT` | feed 追加；pull 分页/游标/`hasMore`；ack 单调；非法游标 `25081`；保留清理 |
| `MdmAuditIT` | 配置变更 STRONG 阻断；实例变更 ASYNC；敏感属性快照掩码；审批结果审计 |
| `MdmOrgIT` | 集团根维护 GLOBAL；子公司维护 ORG；上级维护下级（ORG_AND_SUB）；越权 `25071`/`25072`/`25073` |

### 6.3 架构测试（A1–A7 + 模块规则）

| 断言 | 判据 |
|---|---|
| A1 模块登记 | `com.eaio.mdm` 根包 `@ApplicationModule` 与 P1-1 6.1 一致 |
| A2 错误码落段 | `MdmErrorCode` 全部在 25000–25999，互不重号，枚举存在 |
| A3–A5 | 沿用 P1-1（`TenantCtxProvider` 接口性、装配例外、`internal` 不可跨模块） |
| A6 `api` 签名 | `com.eaio.mdm.api` 不引用 `application`/`domain`/`infrastructure` |
| A7 依赖方向 | `mdm` 不引用任何业务模块、不引用 `workflow.api`；`platform` 不引用 `mdm` |
| 新增 | 业务模块只依赖 `mdm.api`；`mdm` 不写 `eaio_iam`/`eaio_audit`/`eaio_approval` 表（无跨 Schema SQL） |

### 6.4 安全测试

| 用例 | 断言 |
|---|---|
| 越权维护 | 无 `mdm:instance:up` 调 `instance/Up` → `10403`；子公司改他司实例 → `25071` |
| 可见性泄露 | 不可见实例 `get` → `25031`、`getActive` → 空；列表不出现 |
| 敏感属性 | REST 返回 `******`；审计快照 `******`；更新传 `******` 保留原值；日志无明文 |
| 注入 | `attrFilters` 非法键 → `25035`；`keyword` 含 `%`/`_` 转义；`sortBy` 非白名单 → `10000` |
| 幂等 | 重复写返回 `10501`；Redis 不可用 `10502` |
| 编码 | 手工编码并发冲突 `25023`；越权改类型配置 `10403` |

### 6.5 性能测试

按 3.12 目标：`getActive` p95 < 10ms、`getActiveByCode` p95 < 10ms、`getPage` p95 < 100ms、`create` p95 < 100ms、`detectDuplicates` p95 < 800ms（10 万实例）、outbox 延迟 ≤ 5s、feed pull 500 条 p95 < 200ms。测试数据：10 类型 × 1 万实例，含唯一属性与分类；记录 p95/p99 与索引命中。

### 6.6 验收标准

| # | 验收项 | 证据 |
|---|---|---|
| A1 | 类型/属性/分类/编码规则配置与校验；编码并发不重号 | 6.1、6.2（`MdmCodeConcurrencyIT`） |
| A2 | 生命周期与审批回写闭环（通过/驳回/撤回/失败） | 6.2（`MdmLifecycleIT`、`MdmChangeIT`） |
| A3 | 查重命中与合并别名重定向正确 | 6.1、6.2（`MdmMergeIT`） |
| A4 | 业务模块事务内强一致读取且只拿到 `ACTIVE` | 6.2（`MdmSharedReadIT`） |
| A5 | 分级维护与可见性越权被拒 | 6.2（`MdmOrgIT`）、6.4 |
| A6 | 事件经 outbox 可靠投递、消费幂等；feed pull/ack | 6.2（`MdmEventIT`、`MdmFeedIT`） |
| A7 | 审计留痕与敏感脱敏正确 | 6.2（`MdmAuditIT`）、6.4 |
| A8 | 架构测试与性能达标 | 6.3、6.5 |

#### 6.6.1 M8 收口验收记录（2026-12-23）

- 后端门禁：`mvn -B -o verify -DskipITs` BUILD SUCCESS，720 个单测全绿（含 `ArchitectureTest` 21、`PermissionCodeContractTest` 3、`MdmPermissionSeedScriptTest` 3、`IdempotencyFilterTest` 16）。
- 前端门禁：`npm run lint`、`npm test`（16 文件 / 177 用例）、`npm run build` 全部通过。
- A1：`MdmCodeGeneratorTest`、`MdCodeRuleTemplateTest`、`MdmAttributeValidatorTest`；`MdmCodeConcurrencyIT` 待容器环境执行。
- A2：`MdmInstanceLifecycleTest`、`MdmChangeServiceTest`；`MdmInstanceLifecycleIT` 待容器环境执行。
- A3：`MdmDedupServiceTest`、`MergeServiceTest`；`MdmMergeIT` 待容器环境执行。
- A4：`MdmInstanceServiceReadTest`；`MdmInstanceQueryIT` 待容器环境执行。
- A5：`MdmInstanceServiceOrgGuardTest`、`MdmInstanceServiceReadTest`；`MdmPermissionSeedIT` 待容器环境执行。
- A6：`MdmEventPublisherTest`、`OutboxRelayTest`、`FeedServiceTest`；`MdmEventIT`、`MdmFeedIT` 待容器环境执行。
- A7：`MdmAuditContractTest`、`MdmAuditSnapshotProviderTest`、`MdmInstanceServiceMaskingTest`、`MdmInstanceControllerTest` 已覆盖审计注解契约、快照脱敏与 REST 脱敏；`MdmAuditIT` 待容器环境补齐。
- A8：`ArchitectureTest`、`PermissionCodeContractTest` 全绿；性能由 `MdmPerformanceIT` 覆盖（10 万实例、500 条 feed、p95/p99 与阈值断言），本机无 Docker 未执行，偏差登记 7.6 #26。

### 6.7 里程碑（M6–M8）

| 里程碑 | 交付 | 门禁 |
|---|---|---|
| M6 | 类型/属性/分类/编码规则；实例 CRUD/校验/编码；迁移 V1–V5；`MasterDataApi` 基础读/写；`MdTypeApi`；审计切面接入 | 单测 + 迁移 IT + 编码并发 IT；`approval.api` 已冻结（M5） |
| M7 | 生命周期与审批回写；查重合并；分级维护；outbox 事件与 feed；前端页面 | 生命周期/审批/合并/事件/组织 IT；安全测试 |
| M8 | 基础质量报告；性能与容量；验收；文档收口 | A1–A8 全绿；遗留登记 7.6 |

---

## 7. 附录

### 7.1 错误码（段 25000–25999）

| 码 | 常量 | 含义 | 触发 |
|---|---|---|---|
| 25001 | `MDM_TYPE_NOT_FOUND` | 类型不存在 | 类型编码查不到（未删除） |
| 25002 | `MDM_TYPE_CODE_DUPLICATE` | 类型编码重复 | 新增/修改类型编码冲突 |
| 25003 | `MDM_TYPE_DISABLED` | 类型已停用 | 对停用类型新建/修改实例 |
| 25004 | `MDM_TYPE_HAS_INSTANCE` | 类型下存在实例 | 删除类型时仍有实例/变更 |
| 25005 | `MDM_ATTRIBUTE_NOT_FOUND` | 属性不存在 | attrCode 不存在或已删除 |
| 25006 | `MDM_ATTRIBUTE_CODE_DUPLICATE` | 属性编码重复 | 类型内 attrCode 冲突 |
| 25007 | `MDM_ATTRIBUTE_IN_USE` | 属性被使用/约束冲突 | 有实例时删属性、改唯一、加必填无默认 |
| 25008 | `MDM_ATTRIBUTE_TYPE_CHANGE_FORBIDDEN` | 属性类型不可改 | 有实例时改 `dataType` |
| 25009 | `MDM_CATEGORY_NOT_FOUND` | 分类不存在 | categoryId 不存在 |
| 25010 | `MDM_CATEGORY_CODE_DUPLICATE` | 分类编码重复 | 类型内 code 冲突 |
| 25011 | `MDM_CATEGORY_HAS_CHILDREN` | 分类有子节点 | 删除非叶子分类 |
| 25012 | `MDM_CATEGORY_HAS_INSTANCE` | 分类被实例引用 | 删除被引用分类 |
| 25013 | `MDM_CATEGORY_TYPE_MISMATCH` | 分类与类型不匹配 | categoryId 属于其他类型 |
| 25021 | `MDM_CODE_RULE_NOT_FOUND` | 编码规则不存在 | 需要生成但无启用规则 |
| 25022 | `MDM_CODE_RULE_INVALID` | 编码规则非法 | 模板/长度/序列参数非法 |
| 25023 | `MDM_CODE_DUPLICATE` | 编码重复 | 手工编码/历史撞号 |
| 25024 | `MDM_CODE_GENERATE_FAILED` | 编码生成失败 | 重试 3 次仍冲突/序列异常 |
| 25025 | `MDM_CODE_MANUAL_NOT_ALLOWED` | 不允许手工编码 | `allow_manual=false` 且传 code |
| 25031 | `MDM_INSTANCE_NOT_FOUND` | 实例不存在/不可见 | 实例不存在或对调用方不可见 |
| 25032 | `MDM_INSTANCE_STATUS_INVALID` | 实例状态不允许该操作 | 非法迁移（如归档后修改） |
| 25033 | `MDM_INSTANCE_NOT_DELETABLE` | 仅草稿可删除 | 非 DRAFT 调 delete |
| 25034 | `MDM_INSTANCE_VALIDATION_FAILED` | 实例校验失败（汇总） | 属性校验错误汇总 |
| 25035 | `MDM_ATTRIBUTE_UNKNOWN` | 未知属性 | attrs/过滤含未定义或停用属性 |
| 25036 | `MDM_ATTRIBUTE_REQUIRED_MISSING` | 必填缺失 | required 属性缺失/空 |
| 25037 | `MDM_ATTRIBUTE_TYPE_MISMATCH` | 属性类型不匹配 | 值无法按 dataType 解析 |
| 25038 | `MDM_ATTRIBUTE_VALUE_INVALID` | 属性值不合规则 | regex/范围/长度/枚举失败 |
| 25039 | `MDM_ATTRIBUTE_UNIQUE_DUPLICATE` | 属性值重复 | 唯一属性冲突 |
| 25040 | `MDM_ATTRIBUTE_REF_INVALID` | 引用属性无效 | REF 目标不存在/非 ACTIVE/类型不符 |
| 25041 | `MDM_VERSION_CONFLICT` | 版本冲突 | 乐观锁 version 不匹配 |
| 25051 | `MDM_CHANGE_NOT_FOUND` | 变更申请不存在 | changeId 不存在/不可见 |
| 25052 | `MDM_CHANGE_STATUS_INVALID` | 变更状态不允许 | 非 PENDING 撤回/重复处理 |
| 25053 | `MDM_CHANGE_APPROVAL_MISSING` | 审批实例缺失 | PENDING 变更无 approvalInstanceId |
| 25054 | `MDM_CHANGE_APPLY_FAILED` | 变更应用失败 | 审批通过时实例版本/状态已变 |
| 25055 | `MDM_CHANGE_NOT_WITHDRAWABLE` | 不可撤回 | 非申请人或非 PENDING |
| 25061 | `MDM_MERGE_SELF` | 保留者与被合并者相同 | survivorId ∈ mergedIds |
| 25062 | `MDM_MERGE_STATUS_INVALID` | 合并对象状态不允许 | 非 ACTIVE 参与合并 |
| 25063 | `MDM_MERGE_ALREADY_MERGED` | 已被合并 | 被合并者已 MERGED |
| 25064 | `MDM_MERGE_SURVIVOR_NOT_ACTIVE` | 保留者非 ACTIVE | survivor 非 ACTIVE |
| 25065 | `MDM_DEDUP_QUERY_INVALID` | 查重参数非法 | 无 instanceId 且无 code/name/attributes |
| 25071 | `MDM_ORG_FORBIDDEN` | 组织无权维护 | maintain_scope/可见性越权 |
| 25072 | `MDM_ORG_REQUIRED` | 缺少组织上下文 | ORG/ORG_AND_SUB 写且无上下文 |
| 25073 | `MDM_VISIBILITY_FORBIDDEN` | 可见性不允许 | 非集团根创建 GLOBAL 实例 |
| 25081 | `MDM_FEED_CURSOR_INVALID` | 分发游标非法 | cursorId 超过最大 feed id |
| 25082 | `MDM_FEED_TARGET_INVALID` | 分发目标非法 | targetCode 为空/格式错 |
| 25091 | `MDM_APPROVAL_UNAVAILABLE` | 审批服务不可用 | `ApprovalApi` 缺席/调用失败 |
| 25092 | `MDM_IAM_UNAVAILABLE` | 组织服务不可用 | `OrgApi` 调用失败 |
| 25093 | `MDM_OUTBOX_DEAD` | 事件死信（查询/运维用） | 中继 6 次失败后标记 DEAD |

**预留**：25014–25020、25026–25030、25042–25050、25056–25060、25066–25070、25074–25080、25083–25090、25094–25999。空号不回收。

**通用段复用（不算 mdm 的号）**：`10000`（参数校验失败）、`10001`（缺少必要参数）、`10002`（数据不存在）、`10003`（数据冲突）、`10403`（无权限）、`10500`（系统内部错误）、`10501`（重复提交）、`10502`（幂等校验不可用）；mdm 不得重定义。

### 7.2 枚举字典

| 枚举 | 值 | 落点 |
|---|---|---|
| `MaintainScope` | `GLOBAL`、`ORG`、`ORG_AND_SUB` | `md_type.maintain_scope` + CHECK |
| `MdVisibility` | `GLOBAL`、`ORG` | `md_instance.visibility` + CHECK |
| `MdInstanceStatus` | `DRAFT`、`PENDING`、`ACTIVE`、`DISABLED`、`ARCHIVED`、`MERGED` | `md_instance.status` + CHECK |
| `MdChangeStatus` | `PENDING`、`APPLIED`、`REJECTED`、`WITHDRAWN`、`FAILED` | `md_change.status` + CHECK |
| `MdChangeType` | `CREATE`、`UPDATE`、`MERGE` | `md_change.change_type` + CHECK |
| `MdOperation` | `CREATE`、`UPDATE`、`DISABLE`、`ENABLE`、`ARCHIVE`、`MERGE` | 事件/feed/日志 |
| `MdAttrDataType` | `STRING`、`TEXT`、`NUMBER`、`DECIMAL`、`DATE`、`DATETIME`、`BOOL`、`ENUM`、`REF`、`JSON` | `md_attribute.data_type` + CHECK |
| `MdTypeChangeType` | `TYPE_CREATED`、`TYPE_UPDATED`、`TYPE_DISABLED`、`ATTRIBUTE_CHANGED`、`CATEGORY_CHANGED`、`CODE_RULE_CHANGED` | `MasterDataTypeChangedEvent` |
| `MdCodeRuleStatus` | `ENABLED`、`DISABLED` | `md_code_rule.status` + CHECK |

### 7.3 权限点（31 个，由 iam 登记）

| 权限点 | 类型 | 说明 |
|---|---|---|
| `mdm:type:list` | MENU/API | 类型列表/菜单 |
| `mdm:type:view` | API | 类型详情 |
| `mdm:type:add` | BUTTON/API | 新增类型 |
| `mdm:type:up` | BUTTON/API | 修改/停用/启用类型 |
| `mdm:type:del` | BUTTON/API | 删除类型 |
| `mdm:attribute:list` | API | 属性列表 |
| `mdm:attribute:add` | BUTTON/API | 新增属性 |
| `mdm:attribute:up` | BUTTON/API | 修改属性 |
| `mdm:attribute:del` | BUTTON/API | 删除属性 |
| `mdm:category:list` | API | 分类树 |
| `mdm:category:add` | BUTTON/API | 新增分类 |
| `mdm:category:up` | BUTTON/API | 修改分类 |
| `mdm:category:del` | BUTTON/API | 删除分类 |
| `mdm:code:view` | API | 查看编码规则 |
| `mdm:code:save` | BUTTON/API | 保存编码规则 |
| `mdm:instance:list` | MENU/API | 实例列表/菜单 |
| `mdm:instance:view` | API | 实例详情/历史 |
| `mdm:instance:add` | BUTTON/API | 新增实例 |
| `mdm:instance:up` | BUTTON/API | 修改实例 |
| `mdm:instance:del` | BUTTON/API | 删除草稿实例 |
| `mdm:instance:submit` | BUTTON/API | 提交实例（审批/生效） |
| `mdm:instance:disable` | BUTTON/API | 停用实例 |
| `mdm:instance:enable` | BUTTON/API | 启用实例 |
| `mdm:instance:archive` | BUTTON/API | 归档实例 |
| `mdm:instance:merge` | BUTTON/API | 合并实例 |
| `mdm:change:list` | MENU/API | 变更申请列表/菜单 |
| `mdm:change:view` | API | 变更详情 |
| `mdm:change:withdraw` | BUTTON/API | 撤回变更申请 |
| `mdm:dedup:detect` | BUTTON/API | 查重检测 |
| `mdm:quality:report` | MENU/API | 基础质量报告 |
| `mdm:feed:pull` | API | 分发拉取/确认（仅 integration） |

> 权限点/菜单种子由 **iam 侧**迁移或管理页登记（不写 `eaio_iam` 脚本）；首批至少授予 `SUPER_ADMIN`、`GROUP_ADMIN`、`COMPANY_ADMIN`、`BUSINESS_USER` 相应权限，映射在 iam 种子落地时确认（7.6）。菜单 3 个：`mdm:type:list`（主数据类型）、`mdm:instance:list`（主数据实例）、`mdm:change:list`（变更申请）；质量报告可挂在实例页按钮或单独菜单（`mdm:quality:report`）。

### 7.4 上游落实对照

| 上游条目 | 本册落实 |
|---|---|
| SRS FR-MDM-01 类型建模 | 3.1、4.3.2–4.3.4、5.1、5.2 |
| SRS FR-MDM-02 生命周期 | 2.7、3.3、5.1 |
| SRS FR-MDM-03 编码规则 | 3.2、4.3.5、6.2 |
| SRS FR-MDM-04 查重合并 | 3.4、4.3.7、5.2 |
| SRS FR-MDM-05 共享访问 | 3.5.1、5.3.1 |
| SRS FR-MDM-06 变更事件 | 3.6、5.4 |
| SRS FR-MDM-07 分级维护 | 3.5.2、4.3.2 |
| SRS FR-MDM-08 跨系统分发 | 3.7、5.3.1（P1 源侧；P3 integration 投递） |
| SRS FR-MDM-09 质量规则与报告 | 3.8、5.3.1（基础报告；规则引擎 P2） |
| HLD 3.2 `MasterDataApi`/`MdTypeApi`/`MdQualityApi`/`MdEvent` | 5.3.1、5.4 |
| HLD 3.3 / 11.2 `MasterDataChangedEvent` | 3.6、5.4 |
| HLD 4.1.2 实体（md_type/attribute/instance/category/change_log） | 4.2、4.3 |
| HLD 4.2 `eaio_mdm` | 4.1、4.4 |
| HLD 5.5 共享访问不复制/事务内强一致 | 3.5.1、2.1 |
| HLD 5.5 编码唯一 DB 约束 + 分布式锁 | 3.2.2（以 DB 行锁 + 唯一约束替代 Redis 锁） |
| HLD 5.5 合并迁移历史关联 | 3.4.2（别名重定向，不改业务表） |
| HLD 5.5 分级维护 | 3.5.2 |
| HLD 5.5 对外分发（监控/重试/一致性校验） | 3.7、5.3.1、7.6 #1（P3） |
| HLD 11.1 依赖矩阵（iam/audit/workflow） | 2.4（经 approval.api 使用 workflow 能力，不直接依赖 workflow.api） |
| HLD 13.2 顺序 7 / M6–M8 | 6.7 |
| P1-1 3.5 命名与 DDL 硬约定 | 4.1、4.3 |
| P1-1 3.8 安全底线 | 3.10 |
| P1-1 4.1 A1–A7 | 6.3 |
| P1-1 6.1 模块登记（mdm 行） | 已同步登记：`mdm` / `e-aio-mdm` / `com.eaio.mdm` / `eaio_mdm` / 25000–25999 / `classpath:db/migration/mdm` |
| P1-4 `TenantCtxProvider`/`OrgApi` | 3.5、5.3.2 |
| P1-5 `@AuditLog`/`AuditSnapshotProvider` | 3.10.2 |
| P1-6 `ApprovalApi`/`ApprovalCompletedEvent` | 3.3.2、5.3.2 |
| P1-1 3.3 前端落地口径 | 3.11、5.5 |

### 7.5 与 `P1-未完成项` 台账的衔接

仓库中 `04-企业级一体化管理系统-e-aio-详细设计说明书-P1-未完成项.md`（114 行台账）**不是本册**；本册为 P1 分册七（mdm）。台账第四节「P1 队列 6–9」中 `mdm` 行在本册落地后应更新为「设计册已编写、代码未开始」；台账中 FE-01…FE-07 前端基线与 UI 遗留、platform/iam 的 M5 收口在实施时按原归属处理；本册 7.6 只登记 mdm 自身遗留。**本册不改该台账文件**，避免并行改动冲突。

### 7.6 遗留与后续分册承接

| # | 遗留/差异 | 类型 | 处置与承接 |
|---|---|---|---|
| 1 | **外部跨系统分发未实现**（HTTP/Webhook/OpenAPI、失败重试、同步监控、一致性校验） | 范围收窄（P3） | 3.7、5.3.1 提供 feed + `MdDistributionApi.pull/ack`；P3 `integration` 实现投递、重试、监控与校验；P1 验收只到源侧 |
| 2 | **质量规则引擎/质量规则配置/整改建议未实现**（FR-MDM-09） | P2 | 3.8 仅基础报告；P2 在 `MdQualityApi` 新增 `runQualityCheck`/`listRules`（方法只增） |
| 3 | **上级组织代下级新建实例不支持** | 有意收窄 | `ORG_AND_SUB` 仅允许上级维护下级已有实例；如需代建，P2 在创建 Cmd 增加受校验的 `targetOrgId` |
| 4 | **批量导入导出不支持** | P2 | 经 platform `ExcelApi` 提供 `taskId` 轮询；P1 无长任务 |
| 5 | **合并不可撤销/拆分** | P1 约束 | 别名只追加；P2 评估拆分（需重写别名与引用，风险高） |
| 6 | **不登记 `data_scope` 资源** | 有意收窄 | 主数据默认共享；维护权限按组织与 `maintain_scope`；如需按组织过滤列表，另行登记资源并配规则 |
| 7 | **`visibility` 创建后不可改** | 有意收窄 | 改动会影响历史数据可见性；P2 如需变更走迁移任务 |
| 8 | **属性类型/唯一约束变更不迁移历史数据** | 有意收窄 | 有实例时拒绝改类型/唯一（25007/25008）；P2 提供迁移工具 |
| 9 | **模糊查重候选上限 2000** | 性能取舍 | 超出时退化为精确/关键属性匹配；P2 引入 `pg_trgm` 或离线质量任务 |
| 10 | **编码序列依赖 DB 行锁（单库）** | 架构约束 | 分库/分表时改用号段服务（P3）；P1 单库满足 |
| 11 | **组织子树过滤用 `OrgApi.subtreeIds` 列表** | 性能取舍 | 子树 >10k 时改为路径前缀或新增 `OrgApi.subtreePredicate`；P1 假设 ≤10k |
| 12 | **`md_outbox` 清理任务未实现** | P2 | `DELIVERED` 30 天清理；`DEAD` 保留待人工处理；P2 补管理端重投 |
| 13 | **事件死信无管理端重投** | P2 | P1 通过 SQL/运维处理 `DEAD`；P2 提供管理端重投（`mdm:event:retry` 权限） |
| 14 | **前端动态属性表单为基础实现** | 有意简化 | 按类型属性渲染；复杂布局/联动 P2 |
| 15 | **`mdm_*` objectType 与快照提供者需 audit 侧接受** | 联调项 | 3.10.2；M6 联调确认 audit 汇总各模块 provider |
| 16 | **权限点/菜单种子归 iam** | 跨模块归属 | 7.3 给出 31 个点；由 iam 迁移/管理页登记；角色映射 M6 前确认 |
| 17 | **内置类型仅 5 类最小配置** | 种子范围 | 生产按需扩展属性/分类；不承诺全行业模板 |
| 18 | **`MasterDataDTO.attributes` 进程内返回原文** | 安全约定 | 同进程受信；REST 与审计脱敏；跨进程/外部经 integration 时由 integration 按授权脱敏 |
| 19 | **`MasterDataTypeChangedEvent` 为 HLD 未列事件** | 契约扩展 | 用于元数据缓存失效；如评审要求严格遵循 HLD 11.2，可删除并让消费方按需查询类型 |
| 20 | **多语言/多币种未实现** | P3 i18n | 属性名/枚举值/错误消息仅中文；i18n 分册承接 |
| 21 | **审批不可用时不降级直通** | 有意 fail-closed | `approval_required=true` 且 `ApprovalApi` 不可用 → `25091`，不自动生效 |
| 22 | **种子 ID 使用小整数保留段** | 有意例外 | 1–9999 预留给内置配置；业务实例仍用雪花 ID |
| 23 | **`md_change` 审批只走 `approval`，不支持自定义流程** | 范围 | 如类型需要专用审批流，P2 在 `ApprovalSubmitCmd` 增加 `defKey`/规则参数（方法只增） |
| 24 | **3.2/3.9 唯一冲突误写 `25028`** | 笔误澄清 | 7.1 预留段无 `25028`，唯一冲突统一返回 `25023`（`MDM_CODE_DUPLICATE`），已在 3.2/3.9 修正 |
| 25 | **实例新增审计 `objectId` 取 `#result.id()`** | 实现澄清 | `mdm_instance` 快照 provider 按实例 id 查询，且手工编码可为空；新增审计记录 `objectId` 为新建实例 id，与 3.10.2 对齐 |
| 26 | **性能抽验与容器集成测试本机未执行** | 环境限制/待回填 | 本机无 Docker，`MdmPerformanceIT`（10 万实例，阈值见 6.5）及容器 IT 未执行；需在具备 PG17 + Redis 7 的 CI/环境运行并回填 p95/p99 与索引命中，不改变 P1 契约 |

---

### 修订记录

| 版本 | 日期 | 主要修订 |
|------|------|----------|
| V1.0 | 2026-12-21 | mdm 分册初版：总体设计与 FR-MDM-01…09 对照（第 2 章）；详细设计 3.1–3.12（类型/属性/分类模型、编码规则与并发唯一、生命周期与审批回写、查重合并与别名重定向、共享访问与分级维护、outbox 事件、变更流与分发源侧、查询与质量报告、并发幂等、安全审计脱敏、前端页面、容量性能）；数据结构 4.1–4.8（13 张表 DDL、迁移 V1–V5、内置类型种子、配置项、容量、保留）；接口契约冻结 V1（REST 端点、DTO、Java API、上游依赖、事件、幂等）；测试与验收（单测/集成/架构 A1–A7/安全/性能/验收/里程碑 M6–M8）；附录（错误码 25000–25093 + 预留、枚举字典、31 个权限点、上游落实对照、台账衔接、23 条遗留） |
| V1.1 | 2026-12-23 | M8 收口澄清：唯一冲突统一 `25023`（3.2/3.9 原 `25028` 为笔误）；实例新增审计 `objectId` 取 `#result.id()`；7.6 增补第 24–26 条；6.6.1 增补 M8 验收记录与性能抽验环境偏差 |

---

*本册为详细设计说明书 **第 P1 册（分册七）· mdm**，覆盖 HLD 13.2 开发队列顺序 7（M6–M8）。上游缺口（`approval.api` 冻结、iam 组织契约确认、权限点种子归属、audit objectType 联调、P3 integration 外部分发）已在 5.3.3、6.7、7.6 显式登记，不记入本册承诺；所有 DDL 为 PostgreSQL 17 语法，所有契约以本册第 5 章冻结版本为准。*
