<template>
  <el-card shadow="never">
    <template #header>
      <div class="wf-header">
        <span class="wf-header__title">流程定义</span>
        <el-button
          v-hasPermi="[PERMISSIONS.save]"
          type="primary"
          :disabled="loading"
          @click="openAdd"
        >
          新增流程定义
        </el-button>
      </div>
    </template>

    <el-form
      inline
      :model="query"
      @submit.prevent
    >
      <el-form-item label="流程键">
        <el-input
          v-model="query.defKey"
          placeholder="流程键（模糊）"
          clearable
        />
      </el-form-item>
      <el-form-item label="分类">
        <el-select
          v-model="query.category"
          placeholder="全部"
          clearable
          class="wf-filter"
        >
          <el-option
            v-for="item in CATEGORIES"
            :key="item"
            :label="categoryLabel(item)"
            :value="item"
          />
        </el-select>
      </el-form-item>
      <el-form-item label="状态">
        <el-select
          v-model="query.status"
          placeholder="全部"
          clearable
          class="wf-filter"
        >
          <el-option
            v-for="item in STATUSES"
            :key="item"
            :label="statusLabel(item)"
            :value="item"
          />
        </el-select>
      </el-form-item>
      <el-form-item label="关键字">
        <el-input
          v-model="query.keyword"
          placeholder="名称 / 流程键"
          clearable
        />
      </el-form-item>
      <el-form-item>
        <el-button
          type="primary"
          :loading="loading"
          @click="handleQuery"
        >
          查询
        </el-button>
        <el-button
          :disabled="loading"
          @click="handleReset"
        >
          重置
        </el-button>
      </el-form-item>
    </el-form>

    <el-table
      v-loading="loading"
      :data="rows"
      border
      row-key="id"
      empty-text="暂无流程定义"
    >
      <el-table-column
        prop="defKey"
        label="流程键"
        min-width="150"
      />
      <el-table-column
        prop="name"
        label="名称"
        min-width="160"
      />
      <el-table-column
        prop="category"
        label="分类"
        width="100"
      >
        <template #default="{ row }">
          {{ categoryLabel(row.category) }}
        </template>
      </el-table-column>
      <el-table-column
        prop="defVersion"
        label="版本"
        width="80"
      />
      <el-table-column
        prop="status"
        label="状态"
        width="100"
      >
        <template #default="{ row }">
          <el-tag :type="statusTag(row.status)">
            {{ statusLabel(row.status) }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column
        prop="updatedAt"
        label="更新时间"
        min-width="170"
      >
        <template #default="{ row }">
          {{ formatTime(row.updatedAt) }}
        </template>
      </el-table-column>
      <el-table-column
        label="操作"
        width="440"
        fixed="right"
      >
        <template #default="{ row }">
          <el-button
            v-if="row.status === 'DRAFT'"
            v-hasPermi="[PERMISSIONS.save]"
            link
            type="primary"
            @click="openEdit(row)"
          >
            编辑
          </el-button>
          <el-button
            v-if="row.status === 'DRAFT'"
            v-hasPermi="[PERMISSIONS.publish]"
            link
            type="primary"
            @click="handlePublish(row)"
          >
            发布
          </el-button>
          <el-button
            v-hasPermi="[PERMISSIONS.save]"
            link
            type="primary"
            @click="handleCopy(row)"
          >
            复制
          </el-button>
          <el-button
            v-if="row.status === 'PUBLISHED'"
            v-hasPermi="[PERMISSIONS.state]"
            link
            type="warning"
            @click="handleState(row, 'SUSPEND')"
          >
            停用
          </el-button>
          <el-button
            v-if="row.status === 'SUSPENDED'"
            v-hasPermi="[PERMISSIONS.state]"
            link
            type="success"
            @click="handleState(row, 'RESUME')"
          >
            启用
          </el-button>
          <el-button
            v-if="row.status === 'PUBLISHED' || row.status === 'SUSPENDED'"
            v-hasPermi="[PERMISSIONS.state]"
            link
            type="warning"
            @click="handleState(row, 'ARCHIVE')"
          >
            归档
          </el-button>
          <el-button
            v-hasPermi="[PERMISSIONS.list]"
            link
            type="primary"
            @click="openVersions(row)"
          >
            版本
          </el-button>
          <el-button
            v-hasPermi="[PERMISSIONS.query]"
            link
            type="primary"
            @click="openDiff(row)"
          >
            对比
          </el-button>
          <el-button
            v-if="row.status === 'DRAFT'"
            v-hasPermi="[PERMISSIONS.del]"
            link
            type="danger"
            @click="handleDelete(row)"
          >
            删除
          </el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-pagination
      class="wf-pager"
      layout="total, sizes, prev, pager, next"
      :total="page.total"
      :current-page="page.pageNum"
      :page-size="page.pageSize"
      :page-sizes="[10, 20, 50, 100]"
      @current-change="handlePageChange"
      @size-change="handleSizeChange"
    />

    <el-dialog
      v-model="editor.visible"
      :title="editor.id ? '编辑流程定义（草稿）' : '新增流程定义'"
      width="760px"
      :close-on-click-modal="false"
    >
      <el-form
        ref="editorFormRef"
        :model="editor.form"
        :rules="RULES"
        label-width="120px"
      >
        <el-form-item
          label="流程键"
          prop="defKey"
        >
          <el-input
            v-model="editor.form.defKey"
            :disabled="Boolean(editor.id)"
            placeholder="如 expense_apply"
          />
        </el-form-item>
        <el-form-item
          label="名称"
          prop="name"
        >
          <el-input v-model="editor.form.name" />
        </el-form-item>
        <el-form-item
          label="分类"
          prop="category"
        >
          <el-select v-model="editor.form.category">
            <el-option
              v-for="item in CATEGORIES"
              :key="item"
              :label="categoryLabel(item)"
              :value="item"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="业务资源编码">
          <el-input
            v-model="editor.form.bizResourceCode"
            placeholder="可选，如 approval"
          />
        </el-form-item>
        <el-form-item label="描述">
          <el-input
            v-model="editor.form.description"
            type="textarea"
            :rows="2"
          />
        </el-form-item>
        <el-form-item
          label="变量 Schema"
          prop="variableSchemaText"
        >
          <el-input
            v-model="editor.form.variableSchemaText"
            type="textarea"
            :rows="4"
            :placeholder="variableSchemaPlaceholder"
          />
        </el-form-item>
        <el-form-item
          label="BPMN XML"
          prop="bpmnXml"
        >
          <el-input
            v-model="editor.form.bpmnXml"
            type="textarea"
            :rows="14"
            placeholder="粘贴 BPMN 2.0 XML"
          />
        </el-form-item>
      </el-form>
      <el-divider content-position="left">流程配置（条件与审批人）</el-divider>
      <div class="wf-config">
        <el-alert
          v-if="parsedConfig.errors.length"
          type="warning"
          :closable="false"
          title="BPMN 配置校验未通过"
        >
          <ul class="wf-config-errors">
            <li
              v-for="(item, index) in parsedConfig.errors"
              :key="index"
            >
              {{ item }}
            </li>
          </ul>
        </el-alert>
        <div class="wf-config-section">
          <div class="wf-config-title">网关与分支条件</div>
          <el-form
            inline
            size="small"
            @submit.prevent
          >
            <el-form-item label="网关">
              <el-select
                v-model="configState.gatewayId"
                class="wf-config-select"
                placeholder="选择网关"
                @change="handleGatewayChange"
              >
                <el-option
                  v-for="item in parsedConfig.gateways"
                  :key="item.id"
                  :label="`${item.id}（${GATEWAY_TYPE_LABELS[item.type]}）`"
                  :value="item.id"
                />
              </el-select>
            </el-form-item>
            <el-form-item label="类型">
              <el-select
                v-model="configState.gatewayType"
                class="wf-config-select"
                :disabled="!configState.gatewayId"
              >
                <el-option
                  v-for="item in GATEWAY_TYPES"
                  :key="item"
                  :label="GATEWAY_TYPE_LABELS[item]"
                  :value="item"
                />
              </el-select>
              <el-button
                :disabled="!configState.gatewayId"
                @click="applyGatewayType"
              >
                应用类型
              </el-button>
            </el-form-item>
            <el-form-item label="分支">
              <el-select
                v-model="configState.target"
                class="wf-config-select"
                placeholder="选择分支"
                :disabled="!configState.gatewayId"
                @change="handleTargetChange"
              >
                <el-option
                  v-for="item in currentGateway?.branches ?? []"
                  :key="item.flowId"
                  :label="`${item.targetNodeKey}${item.isDefault ? '（默认）' : ''}`"
                  :value="item.targetNodeKey"
                />
              </el-select>
            </el-form-item>
          </el-form>
          <div
            v-if="!configState.gatewayId"
            class="wf-config-empty"
          >
            暂无网关
          </div>
          <template v-else-if="configState.target">
            <el-alert
              v-if="currentBranch?.isDefault"
              type="info"
              :closable="false"
              title="默认分支无需条件；如需配置条件请先清除默认分支或切换其他分支"
            />
            <template v-else-if="currentGateway?.type === 'exclusiveGateway'">
              <div class="wf-config-subtitle">条件树（AND/OR/NOT，最多 3 层）</div>
              <ConditionTreeEditor
                :node="configState.conditionNode"
                :fields="schemaFields"
                @update:node="handleConditionNodeUpdate"
              />
              <el-alert
                v-if="configState.conditionError"
                type="error"
                :closable="false"
                :title="configState.conditionError"
              />
              <div class="wf-config-actions">
                <el-button
                  type="primary"
                  size="small"
                  :disabled="Boolean(configState.conditionError)"
                  @click="applyCondition"
                >
                  写入分支条件
                </el-button>
                <el-button
                  size="small"
                  :disabled="currentGateway?.type !== 'exclusiveGateway'"
                  @click="applyDefaultBranch"
                >
                  设为默认分支
                </el-button>
              </div>
            </template>
            <el-alert
              v-else
              type="info"
              :closable="false"
              title="并行网关无需分支条件"
            />
          </template>
          <div class="wf-config-actions">
            <el-button
              size="small"
              :disabled="!configState.gatewayId"
              @click="clearDefaultBranch"
            >
              清除默认分支
            </el-button>
          </div>
        </div>
        <div class="wf-config-section">
          <div class="wf-config-title">审批节点办理人</div>
          <el-form
            inline
            size="small"
            @submit.prevent
          >
            <el-form-item label="节点">
              <el-select
                v-model="configState.approverId"
                class="wf-config-select"
                placeholder="选择审批节点"
                @change="handleApproverChange"
              >
                <el-option
                  v-for="item in parsedConfig.approvers"
                  :key="item.id"
                  :label="`${item.id}（${item.name || '未命名'}）`"
                  :value="item.id"
                />
              </el-select>
            </el-form-item>
            <el-form-item label="策略">
              <el-select
                v-model="configState.approverType"
                class="wf-config-select"
                :disabled="!configState.approverId"
                @change="handleApproverTypeChange"
              >
                <el-option
                  v-for="item in ASSIGNEE_TYPES"
                  :key="item"
                  :label="ASSIGNEE_TYPE_LABELS[item]"
                  :value="item"
                />
              </el-select>
            </el-form-item>
          </el-form>
          <div
            v-if="!configState.approverId"
            class="wf-config-empty"
          >
            暂无审批节点
          </div>
          <div
            v-else
            class="wf-approver-config"
          >
            <template v-if="configState.approverType === 'ORG_MANAGER'">
              <el-input-number
                v-model="configState.approverConfig.levelsUp"
                :min="1"
                :max="6"
                size="small"
              />
              <span>向上层级（1-6）</span>
            </template>
            <template v-else-if="configState.approverType === 'USER'">
              <el-input
                v-model="configState.approverConfig.userIdsText"
                size="small"
                class="wf-config-input"
                placeholder="用户 ID，逗号分隔"
              />
            </template>
            <template v-else-if="configState.approverType === 'ROLE'">
              <el-input
                v-model="configState.approverConfig.roleCode"
                size="small"
                class="wf-config-input"
                placeholder="角色编码"
              />
              <el-select
                v-model="configState.approverConfig.orgScope"
                size="small"
                class="wf-config-select"
              >
                <el-option
                  v-for="item in ORG_SCOPES"
                  :key="item"
                  :label="ORG_SCOPE_LABELS[item]"
                  :value="item"
                />
              </el-select>
            </template>
            <template v-else-if="configState.approverType === 'POSITION_LEVEL'">
              <el-input-number
                v-model="configState.approverConfig.minLevel"
                :min="1"
                :max="99"
                size="small"
              />
              <span>最低级别（1-99）</span>
              <el-select
                v-model="configState.approverConfig.orgScope"
                size="small"
                class="wf-config-select"
              >
                <el-option
                  v-for="item in ORG_SCOPES"
                  :key="item"
                  :label="ORG_SCOPE_LABELS[item]"
                  :value="item"
                />
              </el-select>
            </template>
            <span v-else>无需额外配置</span>
            <el-button
              type="primary"
              size="small"
              @click="applyApprover"
            >
              写入办理人配置
            </el-button>
            <el-alert
              v-if="configState.approverError"
              type="error"
              :closable="false"
              :title="configState.approverError"
            />
          </div>
        </div>
        <el-button
          link
          type="primary"
          @click="reloadConfigState"
        >
          重新加载 BPMN 配置
        </el-button>
      </div>
      <template #footer>
        <el-button
          :disabled="saving"
          @click="editor.visible = false"
        >
          取消
        </el-button>
        <el-button
          type="primary"
          :loading="saving"
          @click="handleSave"
        >
          保存草稿
        </el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-model="versions.visible"
      :title="`版本列表：${versions.defKey ?? ''}`"
      width="860px"
    >
      <el-table
        v-loading="versions.loading"
        :data="versions.rows"
        border
        empty-text="暂无版本"
      >
        <el-table-column
          prop="defVersion"
          label="版本"
          width="80"
        />
        <el-table-column
          prop="status"
          label="状态"
          width="110"
        >
          <template #default="{ row }">
            <el-tag :type="statusTag(row.status)">
              {{ statusLabel(row.status) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column
          prop="publishedAt"
          label="发布时间"
          min-width="170"
        >
          <template #default="{ row }">
            {{ formatTime(row.publishedAt) }}
          </template>
        </el-table-column>
        <el-table-column
          label="操作"
          width="160"
        >
          <template #default="{ row }">
            <el-button
              v-hasPermi="[PERMISSIONS.save]"
              link
              type="primary"
              @click="handleCopy(row)"
            >
              复制为新草稿
            </el-button>
            <el-button
              v-hasPermi="[PERMISSIONS.query]"
              link
              type="primary"
              @click="openDiff(row)"
            >
              对比
            </el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-dialog>

    <el-dialog
      v-model="diffState.visible"
      title="流程定义版本对比"
      width="860px"
    >
      <el-form
        inline
        @submit.prevent
      >
        <el-form-item label="基准版本">
          <el-select
            v-model="diffState.fromId"
            placeholder="选择版本"
            class="wf-diff-select"
          >
            <el-option
              v-for="item in diffState.options"
              :key="item.id"
              :label="`v${item.defVersion}（${statusLabel(item.status)}）`"
              :value="item.id"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="目标版本">
          <el-select
            v-model="diffState.toId"
            placeholder="选择版本"
            class="wf-diff-select"
          >
            <el-option
              v-for="item in diffState.options"
              :key="item.id"
              :label="`v${item.defVersion}（${statusLabel(item.status)}）`"
              :value="item.id"
            />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button
            type="primary"
            :loading="diffState.loading"
            :disabled="!diffState.fromId || !diffState.toId"
            @click="runDiff"
          >
            对比
          </el-button>
        </el-form-item>
      </el-form>
      <el-alert
        v-if="diffState.error"
        type="error"
        :closable="false"
        :title="diffState.error"
      />
      <div
        v-if="diffState.result"
        class="wf-diff"
      >
        <p>新增节点：{{ listText(diffState.result.addedNodes) }}</p>
        <p>删除节点：{{ listText(diffState.result.removedNodes) }}</p>
        <p>变更节点：{{ listText(diffState.result.changedNodes) }}</p>
        <p>表单绑定变更：{{ listText(diffState.result.changedBindings) }}</p>
      </div>
    </el-dialog>
  </el-card>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'

import { newIdempotencyScope } from '@/api/idempotency'
import {
  ASSIGNEE_TYPES,
  ASSIGNEE_TYPE_LABELS,
  GATEWAY_TYPES,
  GATEWAY_TYPE_LABELS,
  ORG_SCOPES,
  ORG_SCOPE_LABELS,
  clearGatewayDefault,
  createGroup,
  groupKind,
  parseBpmnConfig,
  parseSchemaFields,
  setAssigneeConfig,
  setGatewayCondition,
  setGatewayDefault,
  setGatewayType,
  validateAssigneeConfig,
  validateConditionNode,
} from '@/api/workflow/config'
import {
  DEFINITION_CATEGORIES as CATEGORIES,
  DEFINITION_PERMISSIONS as PERMISSIONS,
  DEFINITION_STATUSES as STATUSES,
  changeState,
  copy,
  del,
  describeFailure,
  diff,
  get,
  getPage,
  getVersions,
  publish,
  save,
} from '@/api/workflow/definition'
import ConditionTreeEditor from './ConditionTreeEditor.vue'

const CATEGORY_LABELS = { GENERIC: '通用', APPROVAL: '审批' }
const STATUS_LABELS = { DRAFT: '草稿', PUBLISHED: '已发布', SUSPENDED: '已停用', ARCHIVED: '已归档' }
const STATUS_TAGS = { DRAFT: 'info', PUBLISHED: 'success', SUSPENDED: 'warning', ARCHIVED: 'danger' }

const query = reactive({ defKey: '', category: null, status: null, keyword: '' })
const page = reactive({ pageNum: 1, pageSize: 10, total: 0 })
const rows = ref([])
const loading = ref(false)
const saving = ref(false)
const editorFormRef = ref(null)
const submitScope = newIdempotencyScope()

const editor = reactive({
  visible: false,
  id: null,
  form: emptyEditor(),
})

const configState = reactive({
  gatewayId: '',
  gatewayType: 'exclusiveGateway',
  target: '',
  conditionNode: { all: [] },
  conditionError: '',
  approverId: '',
  approverType: 'INITIATOR',
  approverConfig: {
    levelsUp: 1,
    userIdsText: '',
    roleCode: '',
    minLevel: 1,
    orgScope: 'ORG',
  },
  approverError: '',
})

const parsedConfig = computed(() => parseBpmnConfig(editor.form.bpmnXml, editor.form.variableSchemaText))
const schemaFields = computed(() => parseSchemaFields(editor.form.variableSchemaText))
const currentGateway = computed(() => parsedConfig.value.gateways.find((item) => item.id === configState.gatewayId) ?? null)
const currentBranch = computed(
  () => currentGateway.value?.branches.find((item) => item.targetNodeKey === configState.target) ?? null,
)

const versions = reactive({
  visible: false,
  defKey: null,
  loading: false,
  rows: [],
})

const diffState = reactive({
  visible: false,
  loading: false,
  fromId: null,
  toId: null,
  options: [],
  result: null,
  error: '',
})

const variableSchemaPlaceholder =
  'JSON 对象，如 {"type":"object","properties":{"amount":{"type":"number"}}}'

const RULES = {
  defKey: [
    { required: true, message: '流程键必填', trigger: 'blur' },
    { pattern: /^[A-Za-z0-9_]+$/, message: '仅允许字母、数字、下划线', trigger: 'blur' },
  ],
  name: [{ required: true, message: '名称必填', trigger: 'blur' }],
  category: [{ required: true, message: '分类必填', trigger: 'change' }],
  bpmnXml: [{ required: true, message: 'BPMN XML 必填', trigger: 'blur' }],
  variableSchemaText: [
    {
      validator: (_rule, value, callback) => {
        try {
          const parsed = JSON.parse(value || '{}')
          if (!parsed || typeof parsed !== 'object' || Array.isArray(parsed)) {
            callback(new Error('变量 Schema 必须是 JSON 对象'))
            return
          }
          callback()
        } catch {
          callback(new Error('变量 Schema 不是合法 JSON'))
        }
      },
      trigger: 'blur',
    },
  ],
}

function emptyEditor() {
  return {
    defKey: '',
    name: '',
    category: 'GENERIC',
    bizResourceCode: '',
    description: '',
    variableSchemaText: '{}',
    bpmnXml: '',
  }
}

function categoryLabel(value) {
  return CATEGORY_LABELS[value] ?? value ?? '-'
}

function statusLabel(value) {
  return STATUS_LABELS[value] ?? value ?? '-'
}

function statusTag(value) {
  return STATUS_TAGS[value] ?? 'info'
}

function formatTime(value) {
  if (!value) {
    return '-'
  }
  const at = new Date(value)
  return Number.isNaN(at.getTime()) ? String(value) : at.toLocaleString()
}

function listText(items) {
  return items?.length ? items.join('、') : '无'
}

async function loadPage() {
  loading.value = true
  try {
    const { data } = await getPage({ ...query, pageNum: page.pageNum, pageSize: page.pageSize })
    rows.value = data?.records ?? []
    page.total = data?.total ?? 0
  } catch (error) {
    rows.value = []
    page.total = 0
    ElMessage.error(describeFailure(error))
  } finally {
    loading.value = false
  }
}

function handleQuery() {
  page.pageNum = 1
  loadPage()
}

function handleReset() {
  query.defKey = ''
  query.category = null
  query.status = null
  query.keyword = ''
  page.pageSize = 10
  handleQuery()
}

function handlePageChange(value) {
  page.pageNum = value
  loadPage()
}

function handleSizeChange(value) {
  page.pageSize = value
  page.pageNum = 1
  loadPage()
}

function openAdd() {
  editor.id = null
  editor.form = emptyEditor()
  editor.visible = true
  initConfigState()
}

async function openEdit(row) {
  try {
    const { data } = await get(row.id)
    editor.id = row.id
    editor.form = {
      defKey: data?.defKey ?? '',
      name: data?.name ?? '',
      category: data?.category ?? 'GENERIC',
      bizResourceCode: data?.bizResourceCode ?? '',
      description: data?.description ?? '',
      variableSchemaText: JSON.stringify(data?.variableSchema ?? {}, null, 2),
      bpmnXml: data?.bpmnXml ?? '',
    }
    editor.visible = true
    initConfigState()
  } catch (error) {
    ElMessage.error(describeFailure(error))
  }
}

function cloneCondition(value) {
  return JSON.parse(JSON.stringify(value))
}

function normalizeConditionNode(value) {
  return groupKind(value) ? cloneCondition(value) : { all: [cloneCondition(value)] }
}

function loadCondition() {
  const fields = schemaFields.value
  const branch = currentBranch.value
  if (!branch || branch.isDefault) {
    configState.conditionNode = createGroup('all', fields)
    configState.conditionError = ''
    return
  }
  if (branch.error) {
    configState.conditionNode = createGroup('all', fields)
    configState.conditionError = branch.error
    return
  }
  if (branch.conditionJson && typeof branch.conditionJson === 'object') {
    configState.conditionNode = normalizeConditionNode(branch.conditionJson)
    configState.conditionError = validateConditionNode(configState.conditionNode, fields) ?? ''
    return
  }
  if (branch.conditionJson === undefined) {
    configState.conditionNode = createGroup('all', fields)
    configState.conditionError = '现有条件 JSON 格式非法，请重新配置'
    return
  }
  configState.conditionNode = createGroup('all', fields)
  configState.conditionError = ''
}

function handleConditionNodeUpdate(node) {
  configState.conditionNode = node
  configState.conditionError = validateConditionNode(node, schemaFields.value) ?? ''
}

function handleGatewayChange() {
  const gateway = currentGateway.value
  configState.gatewayType = gateway?.type ?? 'exclusiveGateway'
  configState.target = gateway?.branches[0]?.targetNodeKey ?? ''
  configState.conditionError = ''
  loadCondition()
}

function handleTargetChange() {
  configState.conditionError = ''
  loadCondition()
}

function applyGatewayType() {
  try {
    editor.form.bpmnXml = setGatewayType(editor.form.bpmnXml, configState.gatewayId, configState.gatewayType)
    configState.conditionError = ''
    loadCondition()
    ElMessage.success('网关类型已写入 BPMN')
  } catch (error) {
    ElMessage.error(error.message)
  }
}

function applyCondition() {
  const error = validateConditionNode(configState.conditionNode, schemaFields.value)
  if (error) {
    configState.conditionError = error
    return
  }
  try {
    editor.form.bpmnXml = setGatewayCondition(
      editor.form.bpmnXml,
      configState.gatewayId,
      configState.target,
      configState.conditionNode,
      editor.form.variableSchemaText,
    )
    loadCondition()
    ElMessage.success('分支条件已写入 BPMN')
  } catch (failure) {
    configState.conditionError = failure.message
  }
}

function applyDefaultBranch() {
  try {
    editor.form.bpmnXml = setGatewayDefault(editor.form.bpmnXml, configState.gatewayId, configState.target)
    loadCondition()
    ElMessage.success('默认分支已写入 BPMN')
  } catch (error) {
    ElMessage.error(error.message)
  }
}

function clearDefaultBranch() {
  try {
    editor.form.bpmnXml = clearGatewayDefault(editor.form.bpmnXml, configState.gatewayId)
    loadCondition()
    ElMessage.success('默认分支已清除')
  } catch (error) {
    ElMessage.error(error.message)
  }
}

function loadApproverDraft() {
  const approver = parsedConfig.value.approvers.find((item) => item.id === configState.approverId)
  if (!approver) {
    return
  }
  configState.approverType = ASSIGNEE_TYPES.includes(approver.assigneeType) ? approver.assigneeType : 'INITIATOR'
  const config = approver.config ?? {}
  configState.approverConfig.levelsUp = Number.isInteger(config.levelsUp) ? config.levelsUp : 1
  configState.approverConfig.userIdsText = Array.isArray(config.userIds) ? config.userIds.join(',') : ''
  configState.approverConfig.roleCode = config.roleCode ?? ''
  configState.approverConfig.minLevel = Number.isInteger(config.minLevel) ? config.minLevel : 1
  configState.approverConfig.orgScope = ORG_SCOPES.includes(config.orgScope) ? config.orgScope : 'ORG'
}

function handleApproverChange() {
  configState.approverError = ''
  loadApproverDraft()
}

function handleApproverTypeChange() {
  configState.approverError = ''
  if (configState.approverType === 'ORG_MANAGER') {
    configState.approverConfig.levelsUp = 1
  }
  if (configState.approverType === 'POSITION_LEVEL') {
    configState.approverConfig.minLevel = 1
  }
}

function buildApproverConfig() {
  const type = configState.approverType
  if (type === 'INITIATOR') {
    return null
  }
  if (type === 'ORG_MANAGER') {
    return { levelsUp: Number(configState.approverConfig.levelsUp) }
  }
  if (type === 'USER') {
    const userIds = String(configState.approverConfig.userIdsText ?? '')
      .split(',')
      .map((item) => item.trim())
      .filter((item) => item !== '')
      .map((item) => Number(item))
    return { userIds }
  }
  if (type === 'ROLE') {
    return { roleCode: configState.approverConfig.roleCode, orgScope: configState.approverConfig.orgScope }
  }
  return { minLevel: Number(configState.approverConfig.minLevel), orgScope: configState.approverConfig.orgScope }
}

function applyApprover() {
  const config = buildApproverConfig()
  const error = validateAssigneeConfig(configState.approverType, config)
  if (error) {
    configState.approverError = error
    return
  }
  try {
    editor.form.bpmnXml = setAssigneeConfig(
      editor.form.bpmnXml,
      configState.approverId,
      configState.approverType,
      config,
    )
    configState.approverError = ''
    loadApproverDraft()
    ElMessage.success('办理人配置已写入 BPMN')
  } catch (failure) {
    configState.approverError = failure.message
  }
}

function initConfigState() {
  const gateway = parsedConfig.value.gateways[0]
  configState.gatewayId = gateway?.id ?? ''
  configState.gatewayType = gateway?.type ?? 'exclusiveGateway'
  configState.target = gateway?.branches[0]?.targetNodeKey ?? ''
  configState.conditionError = ''
  loadCondition()
  const approver = parsedConfig.value.approvers[0]
  configState.approverId = approver?.id ?? ''
  configState.approverError = ''
  loadApproverDraft()
}

function reloadConfigState() {
  initConfigState()
  ElMessage.success('已重新加载 BPMN 配置')
}

async function handleSave() {
  try {
    await editorFormRef.value?.validate()
  } catch {
    return
  }
  const configCheck = parseBpmnConfig(editor.form.bpmnXml, editor.form.variableSchemaText)
  if (configCheck.errors.length > 0) {
    ElMessage.error(`BPMN 配置校验未通过：${configCheck.errors[0]}`)
    return
  }
  saving.value = true
  try {
    const payload = {
      id: editor.id ?? undefined,
      defKey: editor.form.defKey,
      name: editor.form.name,
      category: editor.form.category,
      bizResourceCode: editor.form.bizResourceCode,
      description: editor.form.description,
      variableSchema: JSON.parse(editor.form.variableSchemaText || '{}'),
      bpmnXml: editor.form.bpmnXml,
    }
    const attempt = submitScope.next(payload)
    await save(payload, { idempotencyKey: attempt.key })
    submitScope.reset()
    ElMessage.success('保存成功')
    editor.visible = false
    await loadPage()
  } catch (error) {
    ElMessage.error(describeFailure(error))
  } finally {
    saving.value = false
  }
}

async function handlePublish(row) {
  try {
    await ElMessageBox.confirm(`发布后将冻结为 v${row.defVersion}，不可再修改，确认发布？`, '发布流程定义', {
      type: 'warning',
    })
  } catch {
    return
  }
  await runWrite(() => publish(row.id), '发布成功')
}

async function handleCopy(row) {
  await runWrite(() => copy(row.id), '已复制为新草稿')
}

async function handleState(row, action) {
  const label = { SUSPEND: '停用', RESUME: '启用', ARCHIVE: '归档' }[action] ?? action
  try {
    await ElMessageBox.confirm(`确认${label}流程定义 ${row.defKey} v${row.defVersion}？`, `${label}流程定义`, {
      type: 'warning',
    })
  } catch {
    return
  }
  await runWrite(() => changeState(row.id, action), `${label}成功`)
}

async function handleDelete(row) {
  try {
    await ElMessageBox.confirm(`确认删除草稿 ${row.defKey} v${row.defVersion}？`, '删除流程定义', {
      type: 'warning',
    })
  } catch {
    return
  }
  await runWrite(() => del(row.id), '删除成功')
}

async function runWrite(execute, successMessage) {
  try {
    const attempt = submitScope.next({ action: successMessage })
    await execute(attempt.key)
    submitScope.reset()
    ElMessage.success(successMessage)
    await loadPage()
  } catch (error) {
    ElMessage.error(describeFailure(error))
  }
}

async function openVersions(row) {
  versions.defKey = row.defKey
  versions.visible = true
  versions.loading = true
  try {
    const { data } = await getVersions(row.defKey)
    versions.rows = data ?? []
  } catch (error) {
    versions.rows = []
    ElMessage.error(describeFailure(error))
  } finally {
    versions.loading = false
  }
}

async function openDiff(row) {
  try {
    const { data } = await getVersions(row.defKey)
    const options = data ?? []
    diffState.options = options
    diffState.result = null
    diffState.error = ''
    const other = options.find((item) => item.id !== row.id)
    diffState.fromId = other?.id ?? row.id
    diffState.toId = row.id
    diffState.visible = true
    if (diffState.fromId && diffState.toId) {
      await runDiff()
    }
  } catch (error) {
    ElMessage.error(describeFailure(error))
  }
}

async function runDiff() {
  diffState.loading = true
  diffState.result = null
  diffState.error = ''
  try {
    const { data } = await diff(diffState.fromId, diffState.toId)
    diffState.result = data
  } catch (error) {
    diffState.error = describeFailure(error)
  } finally {
    diffState.loading = false
  }
}

onMounted(loadPage)
</script>

<style scoped>
.wf-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.wf-header__title {
  font-weight: 600;
}

.wf-filter {
  width: 140px;
}

.wf-pager {
  margin-top: 16px;
  justify-content: flex-end;
}

.wf-diff-select {
  width: 200px;
}

.wf-diff {
  margin-top: 16px;
  line-height: 1.8;
}

.wf-config {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.wf-config-errors {
  margin: 4px 0 0;
  padding-left: 18px;
}

.wf-config-section {
  padding: 10px 12px;
  border: 1px solid #ebeef5;
  border-radius: 4px;
}

.wf-config-title {
  margin-bottom: 8px;
  font-weight: 600;
}

.wf-config-subtitle {
  margin: 6px 0;
  color: #606266;
  font-size: 13px;
}

.wf-config-select {
  width: 200px;
}

.wf-config-input {
  width: 200px;
}

.wf-config-actions {
  display: flex;
  gap: 8px;
  margin-top: 8px;
}

.wf-config-empty {
  color: #909399;
  font-size: 13px;
}

.wf-approver-config {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
}

@media (max-width: 768px) {
  .wf-header {
    align-items: flex-start;
    flex-direction: column;
    gap: 8px;
  }

  .wf-filter,
  .wf-diff-select,
  .wf-config-select,
  .wf-config-input {
    width: 100%;
  }

  .wf-config-actions {
    flex-wrap: wrap;
  }

  .wf-pager {
    justify-content: flex-start;
    overflow-x: auto;
  }

  :deep(.el-form--inline .el-form-item) {
    display: flex;
    width: 100%;
    margin-right: 0;
  }

  :deep(.el-form--inline .el-form-item__content) {
    flex: 1;
  }

  :deep(.el-form--inline .el-input),
  :deep(.el-form--inline .el-select) {
    width: 100%;
  }
}
</style>
