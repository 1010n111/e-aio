<template>
  <el-card shadow="never">
    <template #header>
      <div class="wf-header">
        <span class="wf-header__title">流程实例</span>
        <el-button
          :disabled="loading"
          @click="loadPage"
        >
          刷新
        </el-button>
      </div>
    </template>

    <el-form
      inline
      :model="query"
      @submit.prevent
    >
      <el-form-item label="标题">
        <el-input
          v-model="query.keyword"
          placeholder="标题关键字"
          clearable
        />
      </el-form-item>
      <el-form-item label="流程键">
        <el-input
          v-model="query.defKey"
          placeholder="流程键（模糊）"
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
      <el-form-item label="来源">
        <el-select
          v-model="query.source"
          placeholder="全部"
          clearable
          class="wf-filter"
        >
          <el-option
            v-for="item in SOURCES"
            :key="item"
            :label="sourceLabel(item)"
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
      class="wf-alert"
    >
      <el-button
        link
        type="primary"
        @click="loadPage"
      >
        重试
      </el-button>
    </el-alert>

    <el-table
      v-loading="loading"
      :data="rows"
      border
      empty-text="暂无流程实例"
    >
      <el-table-column
        prop="id"
        label="实例 ID"
        width="90"
      />
      <el-table-column
        prop="title"
        label="标题"
        min-width="180"
        show-overflow-tooltip
      />
      <el-table-column
        prop="bizType"
        label="业务类型"
        width="120"
      />
      <el-table-column
        prop="bizId"
        label="业务 ID"
        width="130"
        show-overflow-tooltip
      />
      <el-table-column
        label="流程定义"
        width="170"
        show-overflow-tooltip
      >
        <template #default="{ row }">
          {{ row.defKey }} v{{ row.defVersion }}
        </template>
      </el-table-column>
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
        label="当前节点"
        width="140"
        show-overflow-tooltip
      >
        <template #default="{ row }">
          {{ row.currentNodeName || row.currentNodeKey || '-' }}
        </template>
      </el-table-column>
      <el-table-column
        prop="initiatorId"
        label="发起人"
        width="90"
      />
      <el-table-column
        prop="startedAt"
        label="发起时间"
        min-width="170"
      >
        <template #default="{ row }">
          {{ formatTime(row.startedAt) }}
        </template>
      </el-table-column>
      <el-table-column
        label="操作"
        width="280"
        fixed="right"
      >
        <template #default="{ row }">
          <el-button
            v-hasPermi="[PERMISSIONS.query]"
            link
            type="primary"
            @click="openDetail(row)"
          >
            详情
          </el-button>
          <el-button
            v-if="row.status === 'RUNNING' && canSuspendInstance(row, currentUserId)"
            link
            type="warning"
            @click="handleAction(row, 'suspend')"
          >
            挂起
          </el-button>
          <el-button
            v-if="row.status === 'SUSPENDED' && canResumeInstance(row, currentUserId)"
            link
            type="success"
            @click="handleAction(row, 'resume')"
          >
            恢复
          </el-button>
          <el-button
            v-if="row.status === 'RUNNING' || row.status === 'SUSPENDED'"
            v-hasPermi="[PERMISSIONS.terminate]"
            link
            type="danger"
            @click="handleAction(row, 'terminate')"
          >
            终止
          </el-button>
          <el-button
            v-if="row.status === 'RUNNING'"
            v-hasPermi="[PERMISSIONS.withdraw]"
            link
            type="danger"
            @click="handleAction(row, 'withdraw')"
          >
            撤回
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
      v-model="detail.visible"
      :title="`流程实例详情 #${detail.data?.id ?? ''}`"
      width="860px"
    >
      <div v-loading="detail.loading">
        <el-alert
          v-if="detail.error"
          type="error"
          :closable="false"
          :title="detail.error"
        />
        <el-descriptions
          v-if="detail.data"
          :column="2"
          border
        >
          <el-descriptions-item label="标题">
            {{ detail.data.title }}
          </el-descriptions-item>
          <el-descriptions-item label="状态">
            <el-tag :type="statusTag(detail.data.status)">
              {{ statusLabel(detail.data.status) }}
            </el-tag>
          </el-descriptions-item>
          <el-descriptions-item label="流程定义">
            {{ detail.data.defKey }} v{{ detail.data.defVersion }}
          </el-descriptions-item>
          <el-descriptions-item label="当前节点">
            {{ detail.data.currentNodeName || detail.data.currentNodeKey || '-' }}
          </el-descriptions-item>
          <el-descriptions-item label="业务">
            {{ detail.data.bizType }} / {{ detail.data.bizId }}
          </el-descriptions-item>
          <el-descriptions-item label="来源">
            {{ sourceLabel(detail.data.source) }}
          </el-descriptions-item>
          <el-descriptions-item label="发起人">
            {{ detail.data.initiatorId }}
          </el-descriptions-item>
          <el-descriptions-item label="发起时间">
            {{ formatTime(detail.data.startedAt) }}
          </el-descriptions-item>
          <el-descriptions-item label="结束时间">
            {{ formatTime(detail.data.endedAt) }}
          </el-descriptions-item>
          <el-descriptions-item label="结果">
            {{ detail.data.result || '-' }}
          </el-descriptions-item>
          <el-descriptions-item
            label="业务链接"
            :span="2"
          >
            {{ detail.data.bizUrl || '-' }}
          </el-descriptions-item>
          <el-descriptions-item
            label="跨组织授权"
            :span="2"
          >
            {{ grantSummary }}
            <div
              v-for="(item, index) in grantRecords"
              :key="`detail-grant-${index}`"
              class="wf-grant-detail"
            >
              用户 {{ item.granteeUserId }} → {{ item.resourceCode }}（单据 {{ item.businessId }}），有效至 {{ formatTime(item.validTo) }}
            </div>
          </el-descriptions-item>
        </el-descriptions>

        <div class="wf-timeline">
          <div class="wf-timeline__title">节点任务与候选人</div>
          <el-alert
            v-if="detail.taskError"
            type="error"
            :closable="false"
            :title="detail.taskError"
            class="wf-alert"
          />
          <el-table
            v-loading="detail.tasksLoading"
            :data="detail.tasks"
            border
            empty-text="暂无任务"
          >
            <el-table-column
              label="节点"
              min-width="140"
              show-overflow-tooltip
            >
              <template #default="{ row }">
                {{ row.nodeName || row.nodeKey || '-' }}
              </template>
            </el-table-column>
            <el-table-column
              prop="assigneeId"
              label="候选人/办理人"
              width="130"
            />
            <el-table-column
              label="状态"
              width="100"
            >
              <template #default="{ row }">
                <el-tag :type="taskStatusTag(row.status)">
                  {{ taskStatusLabel(row.status) }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column
              label="到期时间"
              min-width="170"
            >
              <template #default="{ row }">
                {{ formatTime(row.dueAt) }}<span v-if="isOverdue(row)">（已超时）</span>
              </template>
            </el-table-column>
            <el-table-column
              label="动作结果"
              width="110"
            >
              <template #default="{ row }">
                {{ row.action ? actionLabel(row.action) : '-' }}
              </template>
            </el-table-column>
            <el-table-column
              label="完成时间"
              min-width="170"
            >
              <template #default="{ row }">
                {{ formatTime(row.completedAt) }}
              </template>
            </el-table-column>
            <el-table-column
              label="操作"
              width="340"
              fixed="right"
            >
              <template #default="{ row }">
                <template v-if="row.status === 'PENDING'">
                  <el-button
                    v-hasPermi="[TASK_PERMISSIONS.complete]"
                    link
                    type="primary"
                    :disabled="taskActionLoading"
                    @click="handleCompleteTask(row, 'APPROVE')"
                  >
                    同意
                  </el-button>
                  <el-button
                    v-hasPermi="[TASK_PERMISSIONS.complete]"
                    link
                    type="danger"
                    :disabled="taskActionLoading"
                    @click="handleCompleteTask(row, 'REJECT')"
                  >
                    驳回
                  </el-button>
                  <el-button
                    v-hasPermi="[TASK_PERMISSIONS.transfer]"
                    link
                    type="warning"
                    :disabled="taskActionLoading"
                    @click="handleTransferTask(row)"
                  >
                    转办
                  </el-button>
                  <el-button
                    v-hasPermi="[TASK_PERMISSIONS.addSign]"
                    link
                    type="primary"
                    :disabled="taskActionLoading"
                    @click="handleAddSignTask(row)"
                  >
                    加签
                  </el-button>
                  <el-button
                    v-hasPermi="[TASK_PERMISSIONS.urge]"
                    link
                    type="warning"
                    :disabled="taskActionLoading"
                    @click="handleUrgeTask(row)"
                  >
                    催办
                  </el-button>
                </template>
                <span v-else>-</span>
              </template>
            </el-table-column>
          </el-table>
        </div>

        <div class="wf-timeline">
          <div class="wf-timeline__title">动作时间线</div>
          <el-table
            v-loading="detail.timelineLoading"
            :data="detail.timeline"
            border
            empty-text="暂无动作记录"
          >
            <el-table-column
              label="动作"
              width="120"
            >
              <template #default="{ row }">
                {{ actionLabel(row.action) }}
              </template>
            </el-table-column>
            <el-table-column
              prop="nodeKey"
              label="节点"
              width="140"
            />
            <el-table-column
              label="解析详情"
              min-width="260"
            >
              <template #default="{ row }">
                <div
                  v-if="row.detail?.route?.length || row.detail?.assignments?.length || rowGrants(row).length || timeoutDetail(row)"
                  class="wf-resolve-detail"
                >
                  <div v-if="timeoutDetail(row)">
                    {{ timeoutDetail(row) }}
                  </div>
                  <div
                    v-for="(item, index) in row.detail.route ?? []"
                    :key="`route-${index}`"
                  >
                    条件命中：{{ item.gatewayKey }} → {{ item.targetNodeKey }}{{ item.defaultBranch ? '（默认）' : '' }}
                  </div>
                  <div
                    v-for="(item, index) in row.detail.assignments ?? []"
                    :key="`assign-${index}`"
                  >
                    办理人：{{ item.nodeKey }} 候选 {{ formatIds(item.candidates) }}<template v-if="item.excluded?.length">，SoD 排除 {{ formatIds(item.excluded) }}</template>
                  </div>
                  <div
                    v-for="(item, index) in rowGrants(row)"
                    :key="`grant-${index}`"
                  >
                    临时授权：用户 {{ item.granteeUserId }} → {{ item.resourceCode }}（{{ item.grantType }}，有效至 {{ formatTime(item.validTo) }}）
                  </div>
                </div>
                <span v-else>-</span>
              </template>
            </el-table-column>
            <el-table-column
              prop="operatorId"
              label="操作人"
              width="100"
            />
            <el-table-column
              prop="comment"
              label="意见"
              min-width="180"
              show-overflow-tooltip
            />
            <el-table-column
              prop="createdAt"
              label="时间"
              min-width="170"
            >
              <template #default="{ row }">
                {{ formatTime(row.createdAt) }}
              </template>
            </el-table-column>
          </el-table>
        </div>
      </div>
    </el-dialog>
  </el-card>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'

import { newIdempotencyScope } from '@/api/idempotency'
import {
  INSTANCE_PERMISSIONS as PERMISSIONS,
  INSTANCE_SOURCES as SOURCES,
  INSTANCE_STATUSES as STATUSES,
  canResumeInstance,
  canSuspendInstance,
  describeFailure,
  get,
  getPage,
  getTimeline,
  resume,
  suspend,
  terminate,
  withdraw,
} from '@/api/workflow/instance'
import {
  TASK_PERMISSIONS,
  addSign as addSignTask,
  complete as completeTask,
  describeTaskFailure,
  getByInstance,
  transfer as transferTask,
  urge as urgeTask,
} from '@/api/workflow/task'
import { authState, getProfile, hasPermission } from '@/auth/session'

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
const SOURCE_LABELS = { APPROVAL: '审批中心', DIRECT: '直接发起' }
const ACTION_LABELS = {
  START: '发起',
  APPROVE: '同意',
  REJECT: '驳回',
  CANCEL: '取消',
  TRANSFER: '转办',
  ADD_SIGN: '加签',
  WITHDRAW: '撤回',
  TERMINATE: '终止',
  SUSPEND: '挂起',
  RESUME: '恢复',
  COMPLETE: '完成',
  URGE: '催办',
  REMIND: '超时提醒',
  ESCALATE: '超时升级',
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

const query = reactive({ keyword: '', defKey: '', bizType: '', source: null, status: null })
const page = reactive({ pageNum: 1, pageSize: 10, total: 0 })
const rows = ref([])
const loading = ref(false)
const error = ref('')
const submitScope = newIdempotencyScope()
const taskSubmitScope = newIdempotencyScope()
const taskActionLoading = ref(false)
const currentUserId = computed(() => authState.profile?.id ?? getProfile()?.id ?? null)

const detail = reactive({
  visible: false,
  loading: false,
  timelineLoading: false,
  data: null,
  timeline: [],
  tasks: [],
  tasksLoading: false,
  taskError: '',
  error: '',
})

function statusLabel(value) {
  return STATUS_LABELS[value] ?? value ?? '-'
}

function statusTag(value) {
  return STATUS_TAGS[value] ?? 'info'
}

function sourceLabel(value) {
  return SOURCE_LABELS[value] ?? value ?? '-'
}

function actionLabel(value) {
  return ACTION_LABELS[value] ?? value ?? '-'
}

function taskStatusLabel(value) {
  return TASK_STATUS_LABELS[value] ?? value ?? '-'
}

function taskStatusTag(value) {
  return TASK_STATUS_TAGS[value] ?? 'info'
}

function formatTime(value) {
  if (!value) {
    return '-'
  }
  const at = new Date(value)
  return Number.isNaN(at.getTime()) ? String(value) : at.toLocaleString()
}

function formatIds(ids) {
  return Array.isArray(ids) && ids.length > 0 ? ids.join('、') : '无'
}

function isOverdue(row) {
  return row?.status === 'PENDING' && row?.dueAt && new Date(row.dueAt).getTime() < Date.now()
}

function timeoutDetail(row) {
  const info = row?.detail
  if (!info) {
    return ''
  }
  if (row.action === 'REMIND' && info.remindCount != null) {
    return `超时提醒：用户 ${info.assignee ?? '-'}（第 ${info.remindCount} 次）`
  }
  if (row.action === 'ESCALATE') {
    if (info.skipped) {
      return `升级跳过：${info.reason ?? '-'}`
    }
    if (info.from != null || info.to != null) {
      return `超时升级：用户 ${info.from ?? '-'} → 用户 ${info.to ?? '-'}`
    }
  }
  return ''
}

function rowGrants(row) {
  const grants = []
  if (row?.detail?.grant) {
    grants.push(row.detail.grant)
  }
  for (const assignment of row?.detail?.assignments ?? []) {
    for (const grant of assignment?.grants ?? []) {
      grants.push(grant)
    }
  }
  return grants
}

const grantRecords = computed(() => detail.timeline.flatMap((row) => rowGrants(row)))

const grantSummary = computed(() => {
  if (grantRecords.value.length === 0) {
    return '无跨组织临时授权'
  }
  const ended = ['COMPLETED', 'TERMINATED', 'WITHDRAWN'].includes(detail.data?.status)
  return ended
    ? `已撤销（共 ${grantRecords.value.length} 条临时授权）`
    : `生效中（共 ${grantRecords.value.length} 条临时授权，流程结束自动撤销）`
})

async function loadPage() {
  loading.value = true
  error.value = ''
  try {
    const { data } = await getPage({ ...query, pageNum: page.pageNum, pageSize: page.pageSize })
    rows.value = data?.records ?? []
    page.total = data?.total ?? 0
  } catch (err) {
    rows.value = []
    page.total = 0
    error.value = describeFailure(err)
  } finally {
    loading.value = false
  }
}

function handleQuery() {
  page.pageNum = 1
  loadPage()
}

function handleReset() {
  query.keyword = ''
  query.defKey = ''
  query.bizType = ''
  query.source = null
  query.status = null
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

async function openDetail(row) {
  detail.visible = true
  detail.data = null
  detail.timeline = []
  detail.tasks = []
  detail.error = ''
  detail.taskError = ''
  await loadDetail(row.id)
}

async function loadTasks(instanceId) {
  if (!hasPermission(TASK_PERMISSIONS.list)) {
    detail.tasks = []
    return
  }
  detail.tasksLoading = true
  try {
    const { data } = await getByInstance(instanceId)
    detail.tasks = data ?? []
  } catch (err) {
    detail.tasks = []
    detail.taskError = describeTaskFailure(err)
  } finally {
    detail.tasksLoading = false
  }
}

async function loadDetail(instanceId) {
  detail.loading = true
  detail.error = ''
  detail.taskError = ''
  try {
    const { data } = await get(instanceId)
    detail.data = data
  } catch (err) {
    detail.error = describeFailure(err)
  } finally {
    detail.loading = false
  }
  detail.timelineLoading = true
  try {
    const { data } = await getTimeline(instanceId)
    detail.timeline = data ?? []
  } catch (err) {
    detail.timeline = []
    detail.error = detail.error || describeFailure(err)
  } finally {
    detail.timelineLoading = false
  }
  await loadTasks(instanceId)
}

const ACTION_META = {
  suspend: { label: '挂起', success: '已挂起', execute: (id, key, reason) => suspend(id, reason, { idempotencyKey: key }) },
  resume: { label: '恢复', success: '已恢复', execute: (id, key) => resume(id, { idempotencyKey: key }) },
  terminate: { label: '终止', success: '已终止', execute: (id, key, reason) => terminate(id, reason, { idempotencyKey: key }) },
  withdraw: { label: '撤回', success: '已撤回', execute: (id, key, reason) => withdraw(id, reason, { idempotencyKey: key }) },
}

async function handleAction(row, action) {
  const meta = ACTION_META[action]
  let reason
  try {
    if (action === 'resume') {
      await ElMessageBox.confirm(`确认恢复流程实例「${row.title}」？`, `${meta.label}流程实例`, {
        type: 'warning',
      })
    } else {
      const { value } = await ElMessageBox.prompt(`确认${meta.label}流程实例「${row.title}」？可填写原因`, `${meta.label}流程实例`, {
        type: 'warning',
        inputPlaceholder: '原因（可选）',
        inputValidator: () => true,
      })
      reason = value || undefined
    }
  } catch {
    return
  }
  const attempt = submitScope.next({ action, instanceId: row.id })
  try {
    await meta.execute(row.id, attempt.key, reason)
    submitScope.reset()
    ElMessage.success(meta.success)
    await loadPage()
  } catch (err) {
    ElMessage.error(describeFailure(err))
  }
}

async function refreshAfterTaskAction() {
  const instanceId = detail.data?.id
  if (instanceId !== undefined && instanceId !== null) {
    await loadDetail(instanceId)
  }
  await loadPage()
}

async function handleCompleteTask(task, decision) {
  const meta = decision === 'APPROVE'
    ? { label: '同意', success: '已同意' }
    : { label: '驳回', success: '已驳回' }
  let comment
  try {
    const { value } = await ElMessageBox.prompt(`确认${meta.label}节点「${task.nodeName || task.nodeKey}」的任务？可填写意见`, `${meta.label}任务`, {
      inputPlaceholder: '意见（可选）',
      inputValidator: () => true,
    })
    comment = value || undefined
  } catch {
    return
  }
  const attempt = taskSubmitScope.next({ action: decision, taskId: task.id })
  taskActionLoading.value = true
  try {
    await completeTask({ taskId: task.id, action: decision, comment, version: task.version }, { idempotencyKey: attempt.key })
    taskSubmitScope.reset()
    ElMessage.success(meta.success)
    await refreshAfterTaskAction()
  } catch (err) {
    ElMessage.error(describeTaskFailure(err))
  } finally {
    taskActionLoading.value = false
  }
}

async function handleTransferTask(task) {
  let targetUserId
  try {
    const { value } = await ElMessageBox.prompt(`将节点「${task.nodeName || task.nodeKey}」的任务转办给其他用户`, '转办任务', {
      inputPlaceholder: '目标用户 ID（正整数）',
      inputValidator: (input) => /^[1-9]\d*$/.test(String(input ?? '').trim()) || '请输入正整数用户 ID',
    })
    targetUserId = Number(value)
  } catch {
    return
  }
  let comment
  try {
    const { value } = await ElMessageBox.prompt(`确认转办给用户 ${targetUserId}？可填写转办说明`, '转办任务', {
      inputPlaceholder: '转办说明（可选）',
      inputValidator: () => true,
    })
    comment = value || undefined
  } catch {
    return
  }
  const attempt = taskSubmitScope.next({ action: 'transfer', taskId: task.id, targetUserId })
  taskActionLoading.value = true
  try {
    await transferTask({ taskId: task.id, targetUserId, comment, version: task.version }, { idempotencyKey: attempt.key })
    taskSubmitScope.reset()
    ElMessage.success('已转办')
    await refreshAfterTaskAction()
  } catch (err) {
    ElMessage.error(describeTaskFailure(err))
  } finally {
    taskActionLoading.value = false
  }
}

async function handleAddSignTask(task) {
  let userId
  try {
    const { value } = await ElMessageBox.prompt(`为节点「${task.nodeName || task.nodeKey}」加签其他用户`, '加签', {
      inputPlaceholder: '加签用户 ID（正整数）',
      inputValidator: (input) => /^[1-9]\d*$/.test(String(input ?? '').trim()) || '请输入正整数用户 ID',
    })
    userId = Number(value)
  } catch {
    return
  }
  let comment
  try {
    const { value } = await ElMessageBox.prompt(`确认加签用户 ${userId}？可填写加签说明`, '加签', {
      inputPlaceholder: '加签说明（可选）',
      inputValidator: () => true,
    })
    comment = value || undefined
  } catch {
    return
  }
  const attempt = taskSubmitScope.next({ action: 'addSign', taskId: task.id, userId })
  taskActionLoading.value = true
  try {
    await addSignTask({ taskId: task.id, userId, comment, version: task.version }, { idempotencyKey: attempt.key })
    taskSubmitScope.reset()
    ElMessage.success('已加签')
    await refreshAfterTaskAction()
  } catch (err) {
    ElMessage.error(describeTaskFailure(err))
  } finally {
    taskActionLoading.value = false
  }
}

async function handleUrgeTask(task) {
  try {
    await ElMessageBox.confirm(`确认催办节点「${task.nodeName || task.nodeKey}」的待办人？10 分钟内不可重复催办`, '催办任务', {
      type: 'warning',
    })
  } catch {
    return
  }
  const attempt = taskSubmitScope.next({ action: 'urge', taskId: task.id })
  taskActionLoading.value = true
  try {
    await urgeTask(task.id, { idempotencyKey: attempt.key })
    taskSubmitScope.reset()
    ElMessage.success('已催办')
    await refreshAfterTaskAction()
  } catch (err) {
    ElMessage.error(describeTaskFailure(err))
  } finally {
    taskActionLoading.value = false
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

.wf-alert {
  margin-bottom: 12px;
}

.wf-pager {
  margin-top: 16px;
  justify-content: flex-end;
}

.wf-timeline {
  margin-top: 20px;
}

.wf-timeline__title {
  font-weight: 600;
  margin-bottom: 8px;
}

.wf-resolve-detail {
  font-size: 12px;
  line-height: 1.6;
}

.wf-grant-detail {
  font-size: 12px;
  line-height: 1.6;
}

@media (max-width: 768px) {
  .wf-header {
    align-items: flex-start;
    flex-direction: column;
    gap: 8px;
  }

  .wf-filter {
    width: 100%;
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
