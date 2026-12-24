<template>
  <el-card shadow="never">
    <template #header>
      <div class="mdm-header">
        <span>变更申请</span>
      </div>
    </template>

    <el-form
      inline
      :model="query"
      @submit.prevent
    >
      <el-form-item label="类型">
        <el-select
          v-model="query.typeCode"
          placeholder="全部"
          clearable
          class="mdm-filter"
        >
          <el-option
            v-for="type in types"
            :key="type.code"
            :label="`${type.name}（${type.code}）`"
            :value="type.code"
          />
        </el-select>
      </el-form-item>
      <el-form-item label="实例 ID">
        <el-input
          v-model="query.instanceId"
          placeholder="精确匹配"
          clearable
          class="mdm-filter-sm"
        />
      </el-form-item>
      <el-form-item label="状态">
        <el-select
          v-model="query.status"
          placeholder="全部"
          clearable
          class="mdm-filter"
        >
          <el-option
            v-for="status in changeStatuses"
            :key="status"
            :label="changeStatusLabel(status)"
            :value="status"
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

    <el-table
      v-loading="loading"
      :data="records"
      border
    >
      <el-table-column
        prop="id"
        label="变更单号"
        width="110"
      />
      <el-table-column
        prop="instanceId"
        label="实例 ID"
        width="110"
      />
      <el-table-column
        prop="typeCode"
        label="类型"
        min-width="120"
      />
      <el-table-column
        label="变更类型"
        width="100"
      >
        <template #default="{ row }">
          {{ changeTypeLabel(row.changeType) }}
        </template>
      </el-table-column>
      <el-table-column
        label="状态"
        width="100"
      >
        <template #default="{ row }">
          <el-tag :type="changeStatusTag(row.status)">
            {{ changeStatusLabel(row.status) }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column
        prop="version"
        label="版本"
        width="80"
      />
      <el-table-column
        prop="applicantId"
        label="申请人"
        width="110"
      />
      <el-table-column
        prop="reason"
        label="变更原因"
        min-width="160"
      />
      <el-table-column
        label="创建时间"
        min-width="170"
      >
        <template #default="{ row }">
          {{ formatTime(row.createdAt) }}
        </template>
      </el-table-column>
      <el-table-column
        label="操作"
        width="160"
        fixed="right"
      >
        <template #default="{ row }">
          <el-button
            v-hasPermi="['mdm:change:view']"
            link
            type="primary"
            @click="openDetail(row)"
          >
            查看
          </el-button>
          <el-button
            v-if="row.status === 'PENDING' && canWithdraw(row)"
            v-hasPermi="['mdm:change:withdraw']"
            link
            type="warning"
            @click="handleWithdraw(row)"
          >
            撤回
          </el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-pagination
      class="mdm-pagination"
      background
      layout="total, sizes, prev, pager, next, jumper"
      :total="pagination.total"
      :current-page="pagination.pageNum"
      :page-size="pagination.pageSize"
      :page-sizes="[10, 20, 50, 100]"
      @current-change="handlePageChange"
      @size-change="handleSizeChange"
    />

    <el-dialog
      v-model="detailDialog.visible"
      :title="`变更申请详情 #${detailDialog.data?.id ?? ''}`"
      width="760px"
    >
      <div
        v-if="detailDialog.data"
        v-loading="detailDialog.loading"
      >
        <el-descriptions
          :column="2"
          border
        >
          <el-descriptions-item label="实例 ID">
            {{ detailDialog.data.instanceId }}
          </el-descriptions-item>
          <el-descriptions-item label="类型">
            {{ detailDialog.data.typeCode }}
          </el-descriptions-item>
          <el-descriptions-item label="变更类型">
            {{ changeTypeLabel(detailDialog.data.changeType) }}
          </el-descriptions-item>
          <el-descriptions-item label="状态">
            {{ changeStatusLabel(detailDialog.data.status) }}
          </el-descriptions-item>
          <el-descriptions-item label="申请版本">
            {{ detailDialog.data.version }}
          </el-descriptions-item>
          <el-descriptions-item label="申请人">
            {{ detailDialog.data.applicantId }}
          </el-descriptions-item>
          <el-descriptions-item label="审批实例 ID">
            {{ detailDialog.data.approvalInstanceId ?? '-' }}
          </el-descriptions-item>
          <el-descriptions-item label="生效时间">
            {{ formatTime(detailDialog.data.appliedAt) }}
          </el-descriptions-item>
          <el-descriptions-item
            label="变更原因"
            :span="2"
          >
            {{ detailDialog.data.reason || '-' }}
          </el-descriptions-item>
        </el-descriptions>
        <el-divider content-position="left">
          变更差异
        </el-divider>
        <el-table
          v-if="diffRows.length > 0"
          :data="diffRows"
          border
        >
          <el-table-column
            prop="label"
            label="字段"
            width="160"
          />
          <el-table-column
            label="变更前"
            min-width="220"
          >
            <template #default="{ row }">
              {{ displayValue(row.before) }}
            </template>
          </el-table-column>
          <el-table-column
            label="变更后"
            min-width="220"
          >
            <template #default="{ row }">
              {{ displayValue(row.after) }}
            </template>
          </el-table-column>
        </el-table>
        <el-empty
          v-else
          description="无变更差异"
          :image-size="60"
        />
      </div>
      <template #footer>
        <el-button @click="detailDialog.visible = false">
          关闭
        </el-button>
      </template>
    </el-dialog>
  </el-card>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'

import {
  MDM_CHANGE_STATUSES,
  describeMdmFailure,
  typePage,
} from '@/api/mdm/config'
import { changePage, getChange, withdrawChange } from '@/api/mdm/instance'
import { authState, getProfile } from '@/auth/session'
import { newIdempotencyScope } from '@/api/idempotency'

const route = useRoute()
const submitScope = newIdempotencyScope()
const changeStatuses = [...MDM_CHANGE_STATUSES]
const loading = ref(false)
const records = ref([])
const types = ref([])
const pagination = reactive({ pageNum: 1, pageSize: 10, total: 0 })
const query = reactive({
  typeCode: '',
  instanceId: '',
  status: '',
})
const detailDialog = reactive({ visible: false, loading: false, data: null })
const currentUserId = computed(() => authState.profile?.id ?? getProfile()?.id ?? null)

const changeStatusLabels = {
  PENDING: '审批中',
  APPLIED: '已生效',
  REJECTED: '已驳回',
  WITHDRAWN: '已撤回',
  FAILED: '失败',
}

const changeTypeLabels = {
  CREATE: '创建',
  UPDATE: '修改',
  MERGE: '合并',
}

const fieldLabels = {
  code: '编码',
  name: '名称',
  categoryId: '分类',
  status: '状态',
  version: '版本',
}

const diffRows = computed(() => {
  const data = detailDialog.data
  if (!data) {
    return []
  }
  const before = data.before ?? {}
  const after = data.after ?? {}
  if (!data.before && !data.after) {
    return []
  }
  const rows = []
  for (const key of ['code', 'name', 'categoryId', 'status', 'version']) {
    if (JSON.stringify(before[key]) !== JSON.stringify(after[key])) {
      rows.push({
        label: fieldLabels[key] ?? key,
        before: before[key],
        after: after[key],
      })
    }
  }
  const beforeAttrs = before.attrs ?? {}
  const afterAttrs = after.attrs ?? {}
  const keys = new Set([...Object.keys(beforeAttrs), ...Object.keys(afterAttrs)])
  for (const key of keys) {
    if (JSON.stringify(beforeAttrs[key]) !== JSON.stringify(afterAttrs[key])) {
      rows.push({
        label: `属性 ${key}`,
        before: beforeAttrs[key],
        after: afterAttrs[key],
      })
    }
  }
  return rows
})

function changeStatusLabel(status) {
  return changeStatusLabels[status] ?? status
}

function changeStatusTag(status) {
  return (
    {
      PENDING: 'warning',
      APPLIED: 'success',
      REJECTED: 'danger',
      WITHDRAWN: 'info',
      FAILED: 'danger',
    }[status] ?? 'info'
  )
}

function changeTypeLabel(changeType) {
  return changeTypeLabels[changeType] ?? changeType
}

function formatTime(value) {
  if (!value) {
    return '-'
  }
  return String(value).replace('T', ' ').slice(0, 19)
}

function displayValue(value) {
  if (value === null || value === undefined || value === '') {
    return '-'
  }
  return typeof value === 'object' ? JSON.stringify(value) : String(value)
}

function canWithdraw(row) {
  if (currentUserId.value === null || currentUserId.value === undefined) {
    return true
  }
  return Number(row.applicantId) === Number(currentUserId.value)
}

function messageOf(error) {
  return describeMdmFailure(error)
}

async function loadTypes() {
  try {
    const { data } = await typePage({ pageNum: 1, pageSize: 200 })
    types.value = data?.records ?? []
  } catch (e) {
    ElMessage.error(messageOf(e))
  }
}

async function loadPage() {
  loading.value = true
  try {
    const { data } = await changePage({
      ...query,
      instanceId: query.instanceId === '' ? undefined : query.instanceId,
      pageNum: pagination.pageNum,
      pageSize: pagination.pageSize,
    })
    records.value = data?.records ?? []
    pagination.total = Number(data?.total ?? 0)
  } catch (e) {
    ElMessage.error(messageOf(e))
  } finally {
    loading.value = false
  }
}

function handleQuery() {
  pagination.pageNum = 1
  loadPage()
}

function handleReset() {
  query.typeCode = ''
  query.instanceId = ''
  query.status = ''
  pagination.pageNum = 1
  loadPage()
}

function handlePageChange(page) {
  pagination.pageNum = page
  loadPage()
}

function handleSizeChange(size) {
  pagination.pageSize = size
  pagination.pageNum = 1
  loadPage()
}

async function openDetail(row) {
  detailDialog.visible = true
  detailDialog.loading = true
  detailDialog.data = null
  try {
    const { data } = await getChange(row.id)
    detailDialog.data = data
  } catch (e) {
    detailDialog.visible = false
    ElMessage.error(messageOf(e))
  } finally {
    detailDialog.loading = false
  }
}

async function handleWithdraw(row) {
  let reason
  try {
    const result = await ElMessageBox.prompt(
      `确认撤回变更申请 #${row.id}？审批撤回完成后状态会更新。`,
      '撤回变更申请',
      {
        confirmButtonText: '确定',
        cancelButtonText: '取消',
        inputPlaceholder: '撤回原因（可选）',
      },
    )
    reason = result.value ?? ''
  } catch {
    return
  }
  const payload = { id: row.id, reason }
  const attempt = submitScope.next(payload)
  try {
    await withdrawChange(payload, { idempotencyKey: attempt.key })
    submitScope.reset()
    ElMessage.success('撤回申请已提交')
    await loadPage()
  } catch (e) {
    if (e?.code !== undefined && e.code !== -1) {
      submitScope.reset()
    }
    ElMessage.error(messageOf(e))
  }
}

onMounted(async () => {
  const instanceId = route.query.instanceId
  if (instanceId !== undefined && instanceId !== null && instanceId !== '') {
    query.instanceId = String(instanceId)
  }
  await loadTypes()
  await loadPage()
})
</script>

<style scoped>
.mdm-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.mdm-filter {
  width: 180px;
}

.mdm-filter-sm {
  width: 120px;
}

.mdm-pagination {
  margin-top: 12px;
  justify-content: flex-end;
}
</style>
