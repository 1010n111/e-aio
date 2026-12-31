<template>
  <el-card shadow="never">
    <template #header>
      <PageHeader title="待办中心">
        <template #actions>
          <el-button
            v-hasPermi="[TODO_PERMISSIONS.create]"
            type="primary"
            @click="openCreate"
          >
            写入外部待办
          </el-button>
        </template>
      </PageHeader>
    </template>

    <el-row
      :gutter="12"
      class="todo-counts"
    >
      <el-col
        v-for="card in countCards"
        :key="card.key"
        :span="3"
      >
        <el-card
          shadow="hover"
          :class="['todo-count-card', { 'is-active': query.sourceType === card.key }]"
          @click="toggleSource(card.key)"
        >
          <div class="todo-count-card__label">{{ card.label }}</div>
          <div class="todo-count-card__value">{{ card.count }}</div>
        </el-card>
      </el-col>
    </el-row>

    <FilterBar
      class="oa-filter"
      :loading="loading"
      @query="handleQuery"
      @reset="handleReset"
    >
      <el-form-item label="状态">
        <el-select
          v-model="query.status"
          clearable
          placeholder="全部状态"
          style="width: 140px"
        >
          <el-option
            v-for="status in TODO_STATUSES"
            :key="status"
            :label="statusLabel(status)"
            :value="status"
          />
        </el-select>
      </el-form-item>
      <el-form-item label="来源">
        <el-select
          v-model="query.sourceType"
          clearable
          placeholder="全部来源"
          style="width: 140px"
        >
          <el-option
            v-for="source in TODO_SOURCE_TYPES"
            :key="source"
            :label="TODO_SOURCE_LABELS[source]"
            :value="source"
          />
        </el-select>
      </el-form-item>
      <el-form-item label="关键字">
        <el-input
          v-model="query.keyword"
          clearable
          placeholder="标题/内容"
          style="width: 200px"
          @keyup.enter="handleQuery"
        />
      </el-form-item>
    </FilterBar>

    <PageError
      v-if="pageError"
      :message="pageError"
      @retry="loadPage"
    />
    <el-table
      v-else
      v-loading="loading"
      :data="rows"
      border
    >
      <el-table-column
        label="标题"
        min-width="220"
      >
        <template #default="{ row }">
          <el-link
            v-if="row.sourceType === 'APPROVAL'"
            type="primary"
            :underline="false"
            @click="goApproval(row)"
          >
            {{ row.title }}
          </el-link>
          <span v-else>{{ row.title }}</span>
          <el-tooltip
            v-if="row.approvalTruncated"
            content="审批内容较长，已截断展示，请前往审批中心查看完整内容"
            placement="top"
          >
            <el-tag
              size="small"
              type="warning"
              class="todo-truncated"
            >
              内容截断
            </el-tag>
          </el-tooltip>
        </template>
      </el-table-column>
      <el-table-column
        label="来源"
        width="100"
      >
        <template #default="{ row }">
          <el-tag size="small">{{ TODO_SOURCE_LABELS[row.sourceType] ?? row.sourceType }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column
        prop="priority"
        label="优先级"
        width="90"
      >
        <template #default="{ row }">
          <el-tag
            v-if="row.priority"
            size="small"
            :type="priorityType(row.priority)"
          >
            {{ priorityLabel(row.priority) }}
          </el-tag>
          <span v-else>-</span>
        </template>
      </el-table-column>
      <el-table-column
        label="截止时间"
        width="170"
      >
        <template #default="{ row }">{{ formatDateTime(row.dueAt) }}</template>
      </el-table-column>
      <el-table-column
        label="状态"
        width="100"
      >
        <template #default="{ row }">
          <el-tag
            size="small"
            :type="statusType(row.status)"
          >
            {{ statusLabel(row.status) }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column
        label="完成时间"
        width="170"
      >
        <template #default="{ row }">{{ formatDateTime(row.completedAt) }}</template>
      </el-table-column>
      <el-table-column
        label="操作"
        width="200"
        fixed="right"
      >
        <template #default="{ row }">
          <template v-if="row.sourceType === 'APPROVAL'">
            <el-button
              link
              type="primary"
              @click="goApproval(row)"
            >
              前往审批
            </el-button>
          </template>
          <template v-else-if="row.status === 'PENDING'">
            <el-button
              v-hasPermi="[TODO_PERMISSIONS.complete]"
              link
              type="success"
              :loading="actingId === row.id"
              @click="handleComplete(row)"
            >
              完成
            </el-button>
            <el-button
              v-hasPermi="[TODO_PERMISSIONS.cancel]"
              link
              type="danger"
              :loading="actingId === row.id"
              @click="handleCancel(row)"
            >
              取消
            </el-button>
          </template>
          <span
            v-else
            class="oa-muted"
          >-</span>
        </template>
      </el-table-column>
      <template #empty>
        <PageEmpty
          :description="emptyState.description"
          :hint="emptyState.hint"
        >
          <template #action>
            <el-button
              v-if="hasActiveFilter(query)"
              @click="handleReset"
            >
              清空筛选
            </el-button>
          </template>
        </PageEmpty>
      </template>
    </el-table>

    <el-pagination
      v-model:current-page="page.pageNum"
      v-model:page-size="page.pageSize"
      class="oa-pager"
      :total="page.total"
      :page-sizes="[10, 20, 50, 100]"
      layout="total, sizes, prev, pager, next"
      @change="loadPage"
    />

    <el-dialog
      v-model="createVisible"
      title="写入外部待办"
      width="560px"
    >
      <el-form
        :model="createForm"
        label-width="92px"
      >
        <el-form-item
          label="用户 ID"
          required
        >
          <el-input-number
            v-model="createForm.userId"
            :min="1"
            :controls="false"
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item
          label="来源类型"
          required
        >
          <el-select
            v-model="createForm.sourceType"
            style="width: 100%"
          >
            <el-option
              v-for="source in TODO_SOURCE_TYPES.filter((item) => item !== 'APPROVAL')"
              :key="source"
              :label="TODO_SOURCE_LABELS[source]"
              :value="source"
            />
          </el-select>
        </el-form-item>
        <el-form-item
          label="来源 ID"
          required
        >
          <el-input v-model="createForm.sourceId" />
        </el-form-item>
        <el-form-item
          label="标题"
          required
        >
          <el-input v-model="createForm.title" />
        </el-form-item>
        <el-form-item label="内容">
          <el-input
            v-model="createForm.content"
            type="textarea"
            :rows="3"
          />
        </el-form-item>
        <el-form-item label="跳转链接">
          <el-input v-model="createForm.link" />
        </el-form-item>
        <el-row :gutter="12">
          <el-col :span="12">
            <el-form-item label="业务类型">
              <el-input v-model="createForm.bizType" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="业务 ID">
              <el-input-number
                v-model="createForm.bizId"
                :min="1"
                :controls="false"
                style="width: 100%"
              />
            </el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="12">
          <el-col :span="12">
            <el-form-item label="优先级">
              <el-select
                v-model="createForm.priority"
                clearable
                style="width: 100%"
              >
                <el-option
                  label="高"
                  value="HIGH"
                />
                <el-option
                  label="中"
                  value="MEDIUM"
                />
                <el-option
                  label="低"
                  value="LOW"
                />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="截止时间">
              <el-date-picker
                v-model="createForm.dueAt"
                type="datetime"
                value-format="YYYY-MM-DDTHH:mm:ss.SSSZ"
                placeholder="选择截止时间"
                style="width: 100%"
              />
            </el-form-item>
          </el-col>
        </el-row>
      </el-form>
      <template #footer>
        <el-button @click="createVisible = false">
          取消
        </el-button>
        <el-button
          type="primary"
          :loading="creating"
          @click="submitCreate"
        >
          确定写入
        </el-button>
      </template>
    </el-dialog>
  </el-card>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'

import {
  TODO_PERMISSIONS,
  TODO_SOURCE_LABELS,
  TODO_SOURCE_TYPES,
  TODO_STATUSES,
  cancelTodo,
  completeTodo,
  createExternalTodo,
  getMyTodos,
  getTodoCounts,
} from '@/api/oa/todo'
import FilterBar from '@/components/FilterBar.vue'
import PageEmpty from '@/components/PageEmpty.vue'
import PageError from '@/components/PageError.vue'
import PageHeader from '@/components/PageHeader.vue'
import { emptyStateFor, hasActiveFilter } from '@/components/pageState'
import { formatDateTime } from '../oa-utils'

const router = useRouter()

const loading = ref(false)
const pageError = ref('')
const actingId = ref(null)
const rows = ref([])
const counts = ref([])
const page = reactive({ pageNum: 1, pageSize: 10, total: 0 })
const query = reactive({ status: '', sourceType: '', keyword: '' })
const emptyState = computed(() => emptyStateFor('待办', hasActiveFilter(query)))

const createVisible = ref(false)
const creating = ref(false)
const createForm = reactive({
  userId: undefined,
  sourceType: 'EXTERNAL',
  sourceId: '',
  title: '',
  content: '',
  link: '',
  bizType: '',
  bizId: undefined,
  priority: 'MEDIUM',
  dueAt: '',
})

const countCards = computed(() => {
  const countMap = new Map(counts.value.map((item) => [item.sourceType, Number(item.count) || 0]))
  const cards = [{ key: '', label: '全部', count: [...countMap.values()].reduce((sum, value) => sum + value, 0) }]
  for (const source of TODO_SOURCE_TYPES) {
    cards.push({ key: source, label: TODO_SOURCE_LABELS[source], count: countMap.get(source) ?? 0 })
  }
  return cards
})

function statusLabel(status) {
  return { PENDING: '待处理', COMPLETED: '已完成', CANCELED: '已取消' }[status] ?? status ?? '-'
}

function statusType(status) {
  return { PENDING: 'warning', COMPLETED: 'success', CANCELED: 'info' }[status] ?? 'info'
}

function priorityLabel(priority) {
  return { HIGH: '高', MEDIUM: '中', LOW: '低' }[priority] ?? priority
}

function priorityType(priority) {
  return { HIGH: 'danger', MEDIUM: 'warning', LOW: 'info' }[priority] ?? 'info'
}

async function loadPage() {
  loading.value = true
  pageError.value = ''
  try {
    const { data } = await getMyTodos({
      status: query.status || undefined,
      sourceType: query.sourceType || undefined,
      keyword: query.keyword || undefined,
      pageNum: page.pageNum,
      pageSize: page.pageSize,
    })
    rows.value = data?.records ?? []
    page.total = data?.total ?? 0
  } catch (error) {
    rows.value = []
    page.total = 0
    pageError.value = error?.message ?? '待办加载失败'
  } finally {
    loading.value = false
  }
}

async function loadCounts() {
  try {
    const { data } = await getTodoCounts()
    counts.value = Array.isArray(data) ? data : []
  } catch {
    counts.value = []
  }
}

function handleQuery() {
  page.pageNum = 1
  loadPage()
}

function handleReset() {
  query.status = ''
  query.sourceType = ''
  query.keyword = ''
  page.pageNum = 1
  loadPage()
}

function toggleSource(source) {
  query.sourceType = query.sourceType === source ? '' : source
  page.pageNum = 1
  loadPage()
}

function goApproval() {
  router.push('/approval/center')
}

async function handleComplete(row) {
  try {
    await ElMessageBox.confirm(`确认完成待办「${row.title}」？`, '完成待办', { type: 'warning' })
  } catch {
    return
  }
  actingId.value = row.id
  try {
    await completeTodo(row.sourceType, row.sourceId)
    ElMessage.success('待办已完成')
    await Promise.all([loadPage(), loadCounts()])
  } catch (error) {
    ElMessage.error(error?.message ?? '操作失败')
  } finally {
    actingId.value = null
  }
}

async function handleCancel(row) {
  try {
    await ElMessageBox.confirm(`确认取消待办「${row.title}」？`, '取消待办', { type: 'warning' })
  } catch {
    return
  }
  actingId.value = row.id
  try {
    await cancelTodo(row.sourceType, row.sourceId)
    ElMessage.success('待办已取消')
    await Promise.all([loadPage(), loadCounts()])
  } catch (error) {
    ElMessage.error(error?.message ?? '操作失败')
  } finally {
    actingId.value = null
  }
}

function openCreate() {
  Object.assign(createForm, {
    userId: undefined,
    sourceType: 'EXTERNAL',
    sourceId: '',
    title: '',
    content: '',
    link: '',
    bizType: '',
    bizId: undefined,
    priority: 'MEDIUM',
    dueAt: '',
  })
  createVisible.value = true
}

async function submitCreate() {
  if (!createForm.userId || !createForm.sourceId || !createForm.title) {
    ElMessage.warning('请填写用户 ID、来源 ID 与标题')
    return
  }
  creating.value = true
  try {
    await createExternalTodo({
      userId: createForm.userId,
      sourceType: createForm.sourceType,
      sourceId: createForm.sourceId,
      title: createForm.title,
      content: createForm.content || undefined,
      link: createForm.link || undefined,
      bizType: createForm.bizType || undefined,
      bizId: createForm.bizId || undefined,
      priority: createForm.priority || undefined,
      dueAt: createForm.dueAt || undefined,
    })
    ElMessage.success('外部待办已写入')
    createVisible.value = false
    await Promise.all([loadPage(), loadCounts()])
  } catch (error) {
    ElMessage.error(error?.message ?? '写入失败')
  } finally {
    creating.value = false
  }
}

onMounted(() => {
  loadPage()
  loadCounts()
})
</script>

<style scoped>
.oa-header {
  display: flex;
  align-items: center;
  gap: 8px;
}

.oa-header__title {
  flex: 1;
  font-weight: 600;
}

.oa-filter {
  margin-top: 4px;
}

.oa-pager {
  margin-top: 12px;
  justify-content: flex-end;
}

.oa-muted {
  color: var(--el-text-color-secondary);
}

.todo-counts {
  margin-bottom: 12px;
}

.todo-count-card {
  cursor: pointer;
  text-align: center;
}

.todo-count-card.is-active {
  border-color: var(--el-color-primary);
  box-shadow: 0 0 0 1px var(--el-color-primary) inset;
}

.todo-count-card__label {
  font-size: 13px;
  color: var(--el-text-color-secondary);
}

.todo-count-card__value {
  margin-top: 4px;
  font-size: 22px;
  font-weight: 600;
}

.todo-truncated {
  margin-left: 8px;
}
</style>
