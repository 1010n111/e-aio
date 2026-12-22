<template>
  <div class="app-container ac-page">
    <el-card shadow="never">
      <template #header>
        <div class="ac-header">
          <div>
            <span class="ac-title">审批中心</span>
            <span class="ac-subtitle">查看待办、已办与我发起的审批，处理审批动作并回放时间线</span>
          </div>
          <el-button
            :disabled="loading"
            @click="refresh"
          >
            刷新
          </el-button>
        </div>
      </template>

      <el-tabs
        v-model="activeTab"
        class="ac-tabs"
        @tab-change="handleTabChange"
      >
        <el-tab-pane
          v-for="tab in TABS"
          :key="tab.name"
          :label="tab.label"
          :name="tab.name"
        />
      </el-tabs>

      <el-form
        :model="query"
        inline
        class="ac-filter"
        @submit.prevent="handleQuery"
      >
        <el-form-item label="标题">
          <el-input
            v-model="query.title"
            placeholder="标题关键字"
            clearable
          />
        </el-form-item>
        <el-form-item label="业务类型">
          <el-input
            v-model="query.bizType"
            placeholder="如 expense"
            clearable
          />
        </el-form-item>
        <el-form-item
          v-if="activeTab === 'initiated'"
          label="状态"
        >
          <el-select
            v-model="query.status"
            placeholder="全部状态"
            clearable
            class="ac-filter__select"
          >
            <el-option
              v-for="item in CENTER_STATUSES"
              :key="item"
              :label="statusLabel(item)"
              :value="item"
            />
          </el-select>
        </el-form-item>
        <el-form-item
          v-else
          label="组织 ID"
        >
          <el-input
            v-model="query.orgId"
            placeholder="按组织筛选"
            clearable
            class="ac-filter__select"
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

      <el-alert
        v-if="error"
        type="error"
        :closable="false"
        :title="error"
        class="ac-alert"
      >
        <el-button
          link
          type="primary"
          @click="loadCurrent"
        >
          重试
        </el-button>
      </el-alert>

      <el-table
        v-loading="loading"
        :data="rows"
        :row-key="activeTab === 'initiated' ? 'instanceId' : 'taskId'"
        border
        :empty-text="emptyText"
        class="ac-table"
        @row-click="openDetail"
      >
        <template v-if="activeTab !== 'initiated'">
          <el-table-column
            prop="taskId"
            label="任务 ID"
            width="100"
          />
          <el-table-column
            prop="title"
            label="标题"
            min-width="180"
            show-overflow-tooltip
          />
          <el-table-column
            label="业务"
            min-width="150"
          >
            <template #default="{ row }">{{ bizText(row) }}</template>
          </el-table-column>
          <el-table-column
            label="当前节点"
            min-width="130"
          >
            <template #default="{ row }">{{ row.nodeName || row.nodeKey || '-' }}</template>
          </el-table-column>
          <el-table-column
            label="状态"
            width="100"
          >
            <template #default="{ row }">
              <el-tag :type="taskStatusTag(row.status)">{{ taskStatusLabel(row.status) }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column
            v-if="activeTab === 'pending'"
            label="到期时间"
            min-width="170"
          >
            <template #default="{ row }">
              <span :class="{ 'ac-overdue': isOverdue(row) }">{{ formatTime(row.dueAt) }}</span>
            </template>
          </el-table-column>
          <el-table-column
            v-else
            label="完成时间"
            min-width="170"
          >
            <template #default="{ row }">{{ formatTime(row.completedAt) }}</template>
          </el-table-column>
          <el-table-column
            label="动作"
            width="100"
          >
            <template #default="{ row }">{{ actionLabel(row.action) }}</template>
          </el-table-column>
        </template>
        <template v-else>
          <el-table-column
            prop="instanceId"
            label="实例 ID"
            width="100"
          />
          <el-table-column
            prop="title"
            label="标题"
            min-width="180"
            show-overflow-tooltip
          />
          <el-table-column
            label="业务"
            min-width="150"
          >
            <template #default="{ row }">{{ bizText(row) }}</template>
          </el-table-column>
          <el-table-column
            label="状态"
            width="100"
          >
            <template #default="{ row }">
              <el-tag :type="statusTag(row.status)">{{ statusLabel(row.status) }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column
            label="结果"
            width="100"
          >
            <template #default="{ row }">{{ resultLabel(row.result) }}</template>
          </el-table-column>
          <el-table-column
            label="当前节点"
            min-width="130"
          >
            <template #default="{ row }">{{ row.currentNodeName || '-' }}</template>
          </el-table-column>
          <el-table-column
            label="发起时间"
            min-width="170"
          >
            <template #default="{ row }">{{ formatTime(row.startedAt) }}</template>
          </el-table-column>
          <el-table-column
            label="结束时间"
            min-width="170"
          >
            <template #default="{ row }">{{ formatTime(row.endedAt) }}</template>
          </el-table-column>
        </template>
        <el-table-column
          label="操作"
          width="100"
          fixed="right"
        >
          <template #default="{ row }">
            <el-button
              link
              type="primary"
              @click.stop="openDetail(row)"
            >
              查看详情
            </el-button>
          </template>
        </el-table-column>
      </el-table>

      <div class="ac-pagination">
        <el-pagination
          v-model:current-page="page.pageNum"
          v-model:page-size="page.pageSize"
          :total="page.total"
          :page-sizes="[10, 20, 50, 100]"
          layout="total, sizes, prev, pager, next"
          @size-change="handleSizeChange"
          @current-change="loadCurrent"
        />
      </div>
    </el-card>

    <el-drawer
      v-model="detail.visible"
      :title="drawerTitle"
      :size="drawerSize"
      :fullscreen="isMobile"
      destroy-on-close
    >
      <div
        v-loading="detail.loading"
        class="ac-detail"
      >
        <el-alert
          v-if="detail.error"
          type="error"
          :closable="false"
          :title="detail.error"
          class="ac-alert"
        >
          <el-button
            link
            type="primary"
            @click="loadDetail(detail.instanceId)"
          >
            重试
          </el-button>
        </el-alert>

        <template v-else-if="detail.data">
          <section class="ac-section">
            <h4>流程信息</h4>
            <el-descriptions
              :column="descColumn"
              border
            >
              <el-descriptions-item label="标题">{{ detail.data.instance?.title || '-' }}</el-descriptions-item>
              <el-descriptions-item label="业务">{{ bizText(detail.data.instance) }}</el-descriptions-item>
              <el-descriptions-item label="状态">
                <el-tag :type="statusTag(detail.data.instance?.status)">
                  {{ statusLabel(detail.data.instance?.status) }}
                </el-tag>
              </el-descriptions-item>
              <el-descriptions-item label="结果">{{ resultLabel(detail.data.instance?.result) }}</el-descriptions-item>
              <el-descriptions-item label="当前节点">{{ detail.data.instance?.currentNodeName || '-' }}</el-descriptions-item>
              <el-descriptions-item label="发起人">{{ detail.data.instance?.initiatorId ?? '-' }}</el-descriptions-item>
              <el-descriptions-item label="组织">{{ detail.data.instance?.orgId ?? '-' }}</el-descriptions-item>
              <el-descriptions-item label="发起时间">{{ formatTime(detail.data.instance?.startedAt) }}</el-descriptions-item>
              <el-descriptions-item label="结束时间">{{ formatTime(detail.data.instance?.endedAt) }}</el-descriptions-item>
              <el-descriptions-item label="流程键">{{ detail.data.defKey || '-' }}</el-descriptions-item>
              <el-descriptions-item label="命中规则">{{ detail.data.ruleCode || '-' }}</el-descriptions-item>
            </el-descriptions>
          </section>

          <section class="ac-section">
            <h4>
              表单信息
              <span
                v-if="detail.data.formTemplate"
                class="ac-section__hint"
              >
                {{ detail.data.formTemplate.name || detail.data.formTemplate.formKey }} · v{{ detail.data.formTemplate.formVersion ?? '-' }}
              </span>
            </h4>
            <div v-if="formSections.length > 0">
              <div
                v-for="section in formSections"
                :key="section.key"
                class="ac-form-block"
              >
                <div
                  v-if="section.nodeKey"
                  class="ac-form-block__title"
                >
                  节点 {{ section.nodeKey }}
                </div>
                <el-descriptions
                  :column="descColumn"
                  border
                >
                  <el-descriptions-item
                    v-for="entry in section.entries"
                    :key="entry.key"
                    :label="entry.label"
                  >
                    {{ entry.value }}
                  </el-descriptions-item>
                </el-descriptions>
              </div>
            </div>
            <el-empty
              v-else
              description="暂无表单数据"
              :image-size="60"
            />
          </section>

          <section class="ac-section">
            <h4>审批任务</h4>
            <el-table
              :data="detail.data.tasks || []"
              size="small"
              border
              empty-text="暂无任务"
            >
              <el-table-column
                prop="taskId"
                label="任务 ID"
                width="90"
              />
              <el-table-column
                label="节点"
                min-width="120"
              >
                <template #default="{ row }">{{ row.nodeName || row.nodeKey || '-' }}</template>
              </el-table-column>
              <el-table-column
                label="状态"
                width="90"
              >
                <template #default="{ row }">
                  <el-tag :type="taskStatusTag(row.status)">{{ taskStatusLabel(row.status) }}</el-tag>
                </template>
              </el-table-column>
              <el-table-column
                label="动作"
                width="90"
              >
                <template #default="{ row }">{{ actionLabel(row.action) }}</template>
              </el-table-column>
              <el-table-column
                label="到期时间"
                min-width="160"
              >
                <template #default="{ row }">{{ formatTime(row.dueAt) }}</template>
              </el-table-column>
              <el-table-column
                label="完成时间"
                min-width="160"
              >
                <template #default="{ row }">{{ formatTime(row.completedAt) }}</template>
              </el-table-column>
            </el-table>
          </section>

          <section
            v-if="showActionArea"
            class="ac-section"
          >
            <h4>审批操作</h4>
            <div
              v-if="activeTasks.length > 1"
              class="ac-task-pick"
            >
              <span class="ac-task-pick__label">操作任务</span>
              <el-select
                v-model="detail.actionTaskId"
                placeholder="选择待处理任务"
                class="ac-task-pick__select"
              >
                <el-option
                  v-for="task in activeTasks"
                  :key="task.taskId"
                  :label="`#${task.taskId} ${task.nodeName || task.nodeKey || ''}`"
                  :value="task.taskId"
                />
              </el-select>
            </div>
            <div class="ac-actions">
              <el-button
                v-hasPermi="[CENTER_PERMISSIONS.approve]"
                type="success"
                :loading="actionLoading"
                :disabled="activeTasks.length === 0"
                @click="handleApprove"
              >
                同意
              </el-button>
              <el-button
                v-hasPermi="[CENTER_PERMISSIONS.reject]"
                type="danger"
                :loading="actionLoading"
                :disabled="activeTasks.length === 0"
                @click="handleReject"
              >
                驳回
              </el-button>
              <el-button
                v-hasPermi="[CENTER_PERMISSIONS.transfer]"
                :loading="actionLoading"
                :disabled="activeTasks.length === 0"
                @click="handleTransfer"
              >
                转办
              </el-button>
              <el-button
                v-hasPermi="[CENTER_PERMISSIONS.addSign]"
                :loading="actionLoading"
                :disabled="activeTasks.length === 0"
                @click="handleAddSign"
              >
                加签
              </el-button>
              <el-button
                v-hasPermi="[CENTER_PERMISSIONS.urge]"
                :loading="actionLoading"
                :disabled="activeTasks.length === 0"
                @click="handleUrge"
              >
                催办
              </el-button>
              <el-button
                v-hasPermi="[CENTER_PERMISSIONS.withdraw]"
                type="warning"
                :loading="actionLoading"
                :disabled="!canWithdraw"
                @click="handleWithdraw"
              >
                撤回
              </el-button>
            </div>
          </section>

          <section class="ac-section">
            <h4>时间线</h4>
            <el-empty
              v-if="!detail.data.timeline || detail.data.timeline.length === 0"
              description="暂无时间线"
              :image-size="60"
            />
            <el-timeline v-else>
              <el-timeline-item
                v-for="item in detail.data.timeline"
                :key="item.seq"
                :timestamp="formatTime(item.occurredAt)"
                placement="top"
              >
                <div class="ac-timeline__head">
                  <strong>{{ actionLabel(item.action) }}</strong>
                  <span>{{ item.nodeName || item.nodeKey || '-' }}</span>
                  <el-tag
                    size="small"
                    :type="item.origin === 'APPROVAL_RECORD' ? 'success' : 'info'"
                  >
                    {{ item.origin === 'APPROVAL_RECORD' ? '审批记录' : '流程动作' }}
                  </el-tag>
                </div>
                <div class="ac-timeline__body">
                  <div>操作人：{{ item.operatorName || item.operatorId || '-' }}</div>
                  <div v-if="item.comment">意见：{{ item.comment }}</div>
                  <div v-if="item.attachmentIds && item.attachmentIds.length > 0">
                    附件：
                    <el-button
                      v-for="fileId in item.attachmentIds"
                      :key="fileId"
                      link
                      type="primary"
                      @click="handleDownloadAttachment(fileId)"
                    >
                      #{{ fileId }}
                    </el-button>
                  </div>
                  <div
                    v-if="item.formSnapshot && Object.keys(item.formSnapshot).length > 0"
                    class="ac-timeline__form"
                  >
                    表单快照：
                    <el-descriptions
                      :column="descColumn"
                      size="small"
                      border
                    >
                      <el-descriptions-item
                        v-for="entry in snapshotEntries(item.formSnapshot)"
                        :key="entry.key"
                        :label="entry.label"
                      >
                        {{ entry.value }}
                      </el-descriptions-item>
                    </el-descriptions>
                  </div>
                </div>
              </el-timeline-item>
            </el-timeline>
          </section>
        </template>

        <el-empty
          v-else-if="!detail.loading"
          description="暂无详情"
          :image-size="60"
        />
      </div>
      <template #footer>
        <div class="ac-drawer-footer">
          <el-button @click="detail.visible = false">
            关闭
          </el-button>
        </div>
      </template>
    </el-drawer>
  </div>
</template>

<script setup>
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'

import { authState, getProfile, hasPermission } from '@/auth/session'
import { download as downloadFile, triggerBrowserDownload } from '@/api/platform/file'
import {
  CENTER_PERMISSIONS,
  CENTER_STATUSES,
  addSign,
  approve,
  describeCenterFailure,
  getDetail,
  getDone,
  getInitiated,
  getPending,
  reject,
  transfer,
  urge,
  withdraw,
} from '@/api/approval/center'

const TABS = [
  { name: 'pending', label: '待办' },
  { name: 'done', label: '已办' },
  { name: 'initiated', label: '我发起的' },
]

const STATUS_LABELS = {
  RUNNING: '运行中',
  SUSPENDED: '已挂起',
  COMPLETED: '已完成',
  TERMINATED: '已终止',
  WITHDRAWN: '已撤回',
}
const STATUS_TAGS = {
  RUNNING: 'primary',
  SUSPENDED: 'warning',
  COMPLETED: 'success',
  TERMINATED: 'danger',
  WITHDRAWN: 'info',
}
const RESULT_LABELS = {
  APPROVED: '通过',
  REJECTED: '驳回',
  TERMINATED: '终止',
  WITHDRAWN: '撤回',
}
const TASK_STATUS_LABELS = {
  PENDING: '待处理',
  COMPLETED: '已完成',
  CANCELLED: '已取消',
}
const TASK_STATUS_TAGS = {
  PENDING: 'warning',
  COMPLETED: 'success',
  CANCELLED: 'info',
}
const ACTION_LABELS = {
  START: '发起',
  SUBMIT: '提交',
  APPROVE: '同意',
  REJECT: '驳回',
  TRANSFER: '转办',
  ADD_SIGN: '加签',
  URGE: '催办',
  WITHDRAW: '撤回',
  TERMINATE: '终止',
  COMPLETE: '完成',
  REMIND: '超时提醒',
  ESCALATE: '超时升级',
}

const activeTab = ref('pending')
const query = reactive({ title: '', bizType: '', orgId: '', status: '' })
const page = reactive({ pageNum: 1, pageSize: 10, total: 0 })
const rows = ref([])
const loading = ref(false)
const error = ref('')
const actionLoading = ref(false)
const viewportWidth = ref(typeof window === 'undefined' ? 1280 : window.innerWidth)
const detail = reactive({
  visible: false,
  instanceId: null,
  loading: false,
  error: '',
  data: null,
  actionTaskId: null,
})

const isMobile = computed(() => viewportWidth.value <= 768)
const descColumn = computed(() => (isMobile.value ? 1 : 2))
const drawerSize = computed(() => (isMobile.value ? '100%' : '760px'))
const currentUserId = computed(() => authState.profile?.id ?? getProfile()?.id ?? null)
const emptyText = computed(() => {
  if (activeTab.value === 'pending') {
    return '暂无待办'
  }
  if (activeTab.value === 'done') {
    return '暂无已办'
  }
  return '暂无我发起的审批'
})
const drawerTitle = computed(() => {
  const title = detail.data?.instance?.title
  if (title) {
    return `审批详情：${title}`
  }
  return detail.instanceId ? `审批详情 #${detail.instanceId}` : '审批详情'
})
const activeTasks = computed(() => {
  const tasks = detail.data?.tasks
  return Array.isArray(tasks) ? tasks.filter((task) => task.status === 'PENDING') : []
})
const canWithdraw = computed(() => {
  const instance = detail.data?.instance
  if (!instance || !currentUserId.value) {
    return false
  }
  return instance.status === 'RUNNING' && Number(instance.initiatorId) === Number(currentUserId.value)
})
const actionPermissions = [
  CENTER_PERMISSIONS.approve,
  CENTER_PERMISSIONS.reject,
  CENTER_PERMISSIONS.transfer,
  CENTER_PERMISSIONS.addSign,
  CENTER_PERMISSIONS.urge,
  CENTER_PERMISSIONS.withdraw,
]
const showActionArea = computed(() => {
  if (activeTasks.value.length === 0 && !canWithdraw.value) {
    return false
  }
  return actionPermissions.some((permission) => hasPermission(permission))
})
const schemaFields = computed(() => {
  const properties = detail.data?.formTemplate?.schemaJson?.properties
  if (!properties || typeof properties !== 'object') {
    return {}
  }
  return properties
})
const formSections = computed(() => {
  const records = detail.data?.formData
  if (!Array.isArray(records)) {
    return []
  }
  return records
    .map((record, index) => ({
      key: record.id ?? `${record.nodeKey ?? 'form'}-${index}`,
      nodeKey: record.nodeKey,
      entries: entriesOf(record.dataJson),
    }))
    .filter((section) => section.entries.length > 0)
})

function fieldLabel(key) {
  const field = schemaFields.value[key]
  const label = field && (field.title || field.label || field.description)
  return label || key
}

function formatValue(value) {
  if (value === null || value === undefined || value === '') {
    return '-'
  }
  if (Array.isArray(value)) {
    return value.map((item) => formatValue(item)).join('、')
  }
  if (typeof value === 'object') {
    return JSON.stringify(value)
  }
  if (typeof value === 'boolean') {
    return value ? '是' : '否'
  }
  return String(value)
}

function entriesOf(snapshot) {
  if (!snapshot || typeof snapshot !== 'object' || Array.isArray(snapshot)) {
    return []
  }
  return Object.entries(snapshot).map(([key, value]) => ({
    key,
    label: fieldLabel(key),
    value: formatValue(value),
  }))
}

function snapshotEntries(snapshot) {
  return entriesOf(snapshot)
}

function statusLabel(value) {
  return STATUS_LABELS[value] ?? value ?? '-'
}

function statusTag(value) {
  return STATUS_TAGS[value] ?? 'info'
}

function resultLabel(value) {
  return RESULT_LABELS[value] ?? value ?? '-'
}

function taskStatusLabel(value) {
  return TASK_STATUS_LABELS[value] ?? value ?? '-'
}

function taskStatusTag(value) {
  return TASK_STATUS_TAGS[value] ?? 'info'
}

function actionLabel(value) {
  return ACTION_LABELS[value] ?? value ?? '-'
}

function formatTime(value) {
  if (!value) {
    return '-'
  }
  const at = new Date(value)
  return Number.isNaN(at.getTime()) ? String(value) : at.toLocaleString()
}

function bizText(row) {
  if (!row || !row.bizType) {
    return '-'
  }
  return row.bizId ? `${row.bizType} / ${row.bizId}` : row.bizType
}

function isOverdue(row) {
  return Boolean(row?.dueAt) && new Date(row.dueAt).getTime() < Date.now()
}

function buildTaskQuery() {
  return {
    title: query.title,
    bizType: query.bizType,
    orgId: query.orgId,
    pageNum: page.pageNum,
    pageSize: page.pageSize,
  }
}

function buildInstanceQuery() {
  return {
    title: query.title,
    bizType: query.bizType,
    status: query.status,
    pageNum: page.pageNum,
    pageSize: page.pageSize,
  }
}

async function loadCurrent() {
  loading.value = true
  error.value = ''
  try {
    let result
    if (activeTab.value === 'pending') {
      result = await getPending(buildTaskQuery())
    } else if (activeTab.value === 'done') {
      result = await getDone(buildTaskQuery())
    } else {
      result = await getInitiated(buildInstanceQuery())
    }
    rows.value = Array.isArray(result?.records) ? result.records : []
    page.total = Number(result?.total ?? 0)
    page.pageNum = Number(result?.pageNum ?? page.pageNum)
    page.pageSize = Number(result?.pageSize ?? page.pageSize)
  } catch (failure) {
    rows.value = []
    page.total = 0
    error.value = describeCenterFailure(failure)
  } finally {
    loading.value = false
  }
}

function handleTabChange() {
  page.pageNum = 1
  loadCurrent()
}

function handleQuery() {
  page.pageNum = 1
  loadCurrent()
}

function handleReset() {
  query.title = ''
  query.bizType = ''
  query.orgId = ''
  query.status = ''
  page.pageNum = 1
  loadCurrent()
}

function handleSizeChange(size) {
  page.pageSize = size
  page.pageNum = 1
  loadCurrent()
}

async function loadDetail(instanceId) {
  if (!instanceId) {
    return
  }
  detail.instanceId = instanceId
  detail.loading = true
  detail.error = ''
  try {
    const data = await getDetail(instanceId)
    detail.data = data ?? null
    detail.actionTaskId = activeTasks.value[0]?.taskId ?? null
  } catch (failure) {
    detail.data = null
    detail.error = describeCenterFailure(failure)
  } finally {
    detail.loading = false
  }
}

function openDetail(row) {
  const instanceId = row?.instanceId
  if (!instanceId) {
    return
  }
  detail.visible = true
  detail.data = null
  detail.error = ''
  detail.actionTaskId = null
  loadDetail(instanceId)
}

async function refresh() {
  await loadCurrent()
  if (detail.visible && detail.instanceId) {
    await loadDetail(detail.instanceId)
  }
}

async function refreshAfterAction() {
  await loadCurrent()
  if (detail.visible && detail.instanceId) {
    await loadDetail(detail.instanceId)
  }
}

function resolveTaskId() {
  if (activeTasks.value.length === 0) {
    ElMessage.warning('当前详情没有待处理任务')
    return null
  }
  if (activeTasks.value.length === 1) {
    return activeTasks.value[0].taskId
  }
  const chosen = activeTasks.value.find((task) => task.taskId === detail.actionTaskId)
  if (chosen) {
    return chosen.taskId
  }
  ElMessage.warning('请选择要操作的任务')
  return null
}

async function promptText(title, message, { required = false } = {}) {
  try {
    const result = await ElMessageBox.prompt(message, title, {
      confirmButtonText: '确定',
      cancelButtonText: '取消',
      inputType: 'textarea',
      inputPlaceholder: required ? '必填' : '可选',
      inputValidator: required
        ? (value) => (typeof value === 'string' && value.trim() ? true : '请填写内容')
        : undefined,
    })
    return typeof result?.value === 'string' ? result.value.trim() : ''
  } catch {
    return null
  }
}

async function promptUserId(title, message) {
  try {
    const result = await ElMessageBox.prompt(message, title, {
      confirmButtonText: '确定',
      cancelButtonText: '取消',
      inputPattern: /^[1-9]\d*$/,
      inputErrorMessage: '请输入正整数用户 ID',
    })
    return Number(result.value)
  } catch {
    return null
  }
}

async function confirmAction(message, title) {
  try {
    await ElMessageBox.confirm(message, title, {
      confirmButtonText: '确定',
      cancelButtonText: '取消',
      type: 'warning',
    })
    return true
  } catch {
    return false
  }
}

async function submitAction(run, message) {
  if (actionLoading.value) {
    return
  }
  actionLoading.value = true
  try {
    await run()
    ElMessage.success(message)
  } catch (failure) {
    ElMessage.error(describeCenterFailure(failure))
  } finally {
    actionLoading.value = false
  }
  await refreshAfterAction()
}

async function handleApprove() {
  const taskId = resolveTaskId()
  if (!taskId) {
    return
  }
  const comment = await promptText('同意审批', '审批意见')
  if (comment === null) {
    return
  }
  await submitAction(() => approve({ taskId, comment: comment || undefined }), '已同意')
}

async function handleReject() {
  const taskId = resolveTaskId()
  if (!taskId) {
    return
  }
  const comment = await promptText('驳回审批', '驳回意见', { required: true })
  if (comment === null) {
    return
  }
  await submitAction(() => reject({ taskId, comment }), '已驳回')
}

async function handleTransfer() {
  const taskId = resolveTaskId()
  if (!taskId) {
    return
  }
  const targetUserId = await promptUserId('转办任务', '目标用户 ID')
  if (!targetUserId) {
    return
  }
  const comment = await promptText('转办任务', '转办说明')
  if (comment === null) {
    return
  }
  await submitAction(
    () => transfer({ taskId, targetUserId, comment: comment || undefined }),
    '已转办',
  )
}

async function handleAddSign() {
  const taskId = resolveTaskId()
  if (!taskId) {
    return
  }
  const userId = await promptUserId('加签任务', '加签用户 ID')
  if (!userId) {
    return
  }
  const comment = await promptText('加签任务', '加签说明')
  if (comment === null) {
    return
  }
  await submitAction(() => addSign({ taskId, userId, comment: comment || undefined }), '已加签')
}

async function handleUrge() {
  const taskId = resolveTaskId()
  if (!taskId) {
    return
  }
  const confirmed = await confirmAction('确认催办该审批任务？同一任务 10 分钟内只能催办一次。', '催办确认')
  if (!confirmed) {
    return
  }
  await submitAction(() => urge(taskId), '已催办')
}

async function handleWithdraw() {
  if (!detail.instanceId) {
    return
  }
  const confirmed = await confirmAction('确认撤回该审批？撤回后流程终止且不可继续审批。', '撤回确认')
  if (!confirmed) {
    return
  }
  const reason = await promptText('撤回审批', '撤回原因')
  if (reason === null) {
    return
  }
  await submitAction(() => withdraw(detail.instanceId, reason || undefined), '已撤回')
}

async function handleDownloadAttachment(fileId) {
  try {
    const result = await downloadFile(fileId)
    triggerBrowserDownload(result)
  } catch (failure) {
    ElMessage.error(describeCenterFailure(failure))
  }
}

function handleResize() {
  viewportWidth.value = window.innerWidth
}

onMounted(() => {
  window.addEventListener('resize', handleResize)
  loadCurrent()
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', handleResize)
})
</script>

<style scoped>
.ac-page {
  padding: 16px;
}

.ac-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.ac-title {
  font-size: 16px;
  font-weight: 600;
}

.ac-subtitle {
  margin-left: 12px;
  color: var(--el-text-color-secondary);
  font-size: 12px;
}

.ac-tabs {
  margin-bottom: 4px;
}

.ac-filter {
  margin-bottom: 8px;
}

.ac-filter .el-form-item {
  margin-bottom: 12px;
}

.ac-filter__select {
  width: 160px;
}

.ac-alert {
  margin-bottom: 12px;
}

.ac-pagination {
  display: flex;
  justify-content: flex-end;
  margin-top: 16px;
}

.ac-detail {
  min-height: 120px;
}

.ac-section {
  margin-bottom: 20px;
}

.ac-section h4 {
  margin: 0 0 10px;
  font-size: 14px;
}

.ac-section__hint {
  margin-left: 8px;
  color: var(--el-text-color-secondary);
  font-size: 12px;
  font-weight: 400;
}

.ac-form-block {
  margin-bottom: 12px;
}

.ac-form-block__title {
  margin-bottom: 6px;
  color: var(--el-text-color-secondary);
  font-size: 12px;
}

.ac-task-pick {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 12px;
}

.ac-task-pick__label {
  font-size: 13px;
  color: var(--el-text-color-secondary);
}

.ac-task-pick__select {
  width: 220px;
}

.ac-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.ac-timeline__head {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  margin-bottom: 6px;
}

.ac-timeline__body {
  color: var(--el-text-color-regular);
  font-size: 13px;
  line-height: 1.8;
}

.ac-timeline__form {
  margin-top: 6px;
}

.ac-overdue {
  color: var(--el-color-danger);
  font-weight: 600;
}

.ac-drawer-footer {
  display: flex;
  justify-content: flex-end;
}

.ac-table {
  width: 100%;
}

@media (max-width: 768px) {
  .ac-page {
    padding: 8px;
  }

  .ac-header {
    align-items: flex-start;
    flex-direction: column;
  }

  .ac-subtitle {
    display: block;
    margin-left: 0;
    margin-top: 4px;
  }

  .ac-filter .el-form-item {
    width: 100%;
    margin-right: 0;
  }

  .ac-filter .el-input,
  .ac-filter__select {
    width: 100%;
  }

  .ac-pagination {
    justify-content: flex-start;
    overflow-x: auto;
  }

  .ac-task-pick {
    align-items: flex-start;
    flex-direction: column;
  }

  .ac-task-pick__select {
    width: 100%;
  }

  .ac-actions {
    position: sticky;
    bottom: 0;
    padding: 10px 0;
    background: var(--el-bg-color);
    z-index: 2;
  }

  .ac-actions .el-button {
    flex: 1 1 auto;
    margin-left: 0;
  }
}
</style>
