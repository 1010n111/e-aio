<template>
  <div class="app-container as-page">
    <el-card shadow="never">
      <template #header>
        <div class="as-header">
          <div>
            <span class="as-title">审批统计</span>
            <span class="as-subtitle">按流程定义、组织与时间窗统计审批发起、办结与超时情况</span>
          </div>
          <el-button
            :disabled="loading"
            @click="load"
          >
            刷新
          </el-button>
        </div>
      </template>

      <el-form
        :model="query"
        inline
        class="as-filter"
        @submit.prevent="load"
      >
        <el-form-item label="业务类型">
          <el-input
            v-model="query.bizType"
            placeholder="如 expense"
            clearable
          />
        </el-form-item>
        <el-form-item label="流程定义">
          <el-input
            v-model="query.defKey"
            placeholder="defKey"
            clearable
          />
        </el-form-item>
        <el-form-item label="组织 ID">
          <el-input
            v-model="query.orgId"
            placeholder="按组织筛选"
            clearable
            class="as-filter__select"
          />
        </el-form-item>
        <el-form-item label="时间窗">
          <el-date-picker
            v-model="query.dateRange"
            type="datetimerange"
            value-format="YYYY-MM-DDTHH:mm:ss"
            start-placeholder="开始时间"
            end-placeholder="结束时间"
            range-separator="至"
            class="as-filter__range"
          />
        </el-form-item>
        <el-form-item>
          <el-button
            type="primary"
            :loading="loading"
            @click="load"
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
        class="as-alert"
      >
        <el-button
          link
          type="primary"
          @click="load"
        >
          重试
        </el-button>
      </el-alert>

      <div
        v-loading="loading"
        class="as-summary"
      >
        <div
          v-for="item in summaryItems"
          :key="item.key"
          class="as-summary__item"
        >
          <div class="as-summary__label">
            {{ item.label }}
          </div>
          <div
            class="as-summary__value"
            :class="{ 'as-overdue': item.danger }"
          >
            {{ item.value }}
          </div>
        </div>
      </div>

      <el-table
        v-loading="loading"
        :data="rows"
        row-key="defKey"
        border
        empty-text="当前时间窗内暂无审批统计"
        class="as-table"
      >
        <el-table-column
          prop="defKey"
          label="流程定义"
          min-width="160"
          show-overflow-tooltip
        />
        <el-table-column
          prop="name"
          label="定义名称"
          min-width="160"
          show-overflow-tooltip
        >
          <template #default="{ row }">{{ row.name || '-' }}</template>
        </el-table-column>
        <el-table-column
          prop="started"
          label="发起数"
          width="100"
        />
        <el-table-column
          prop="approved"
          label="通过数"
          width="100"
        />
        <el-table-column
          prop="pending"
          label="办理中"
          width="100"
        />
        <el-table-column
          label="超时"
          width="100"
        >
          <template #default="{ row }">
            <span :class="{ 'as-overdue': row.overdue > 0 }">{{ row.overdue }}</span>
          </template>
        </el-table-column>
        <el-table-column
          label="平均耗时"
          width="130"
        >
          <template #default="{ row }">{{ formatDuration(row.avgDurationSeconds) }}</template>
        </el-table-column>
      </el-table>
    </el-card>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'

import { describeStatsFailure, getStats } from '@/api/approval/stats'

const DAY_MS = 24 * 60 * 60 * 1000
const DEFAULT_RANGE_DAYS = 30

function defaultRange() {
  const now = new Date()
  return [new Date(now.getTime() - DEFAULT_RANGE_DAYS * DAY_MS), now]
}

const query = reactive({
  bizType: '',
  defKey: '',
  orgId: '',
  dateRange: defaultRange(),
})
const rows = ref([])
const stats = ref(null)
const loading = ref(false)
const error = ref('')

const summaryItems = computed(() => {
  const data = stats.value ?? {}
  return [
    { key: 'totalStarted', label: '发起总数', value: data.totalStarted ?? 0 },
    { key: 'approved', label: '通过', value: data.approved ?? 0 },
    { key: 'rejected', label: '驳回', value: data.rejected ?? 0 },
    { key: 'withdrawn', label: '撤回', value: data.withdrawn ?? 0 },
    { key: 'terminated', label: '终止', value: data.terminated ?? 0 },
    { key: 'pending', label: '办理中', value: data.pending ?? 0 },
    { key: 'overdue', label: '超时', value: data.overdue ?? 0, danger: (data.overdue ?? 0) > 0 },
    { key: 'avg', label: '平均耗时', value: formatDuration(data.avgDurationSeconds) },
    { key: 'p95', label: 'P95 耗时', value: formatDuration(data.p95DurationSeconds) },
  ]
})

function formatDuration(value) {
  if (value === null || value === undefined || Number.isNaN(Number(value))) {
    return '-'
  }
  const seconds = Number(value)
  if (seconds < 60) {
    return `${seconds.toFixed(1)} 秒`
  }
  if (seconds < 3600) {
    return `${(seconds / 60).toFixed(1)} 分钟`
  }
  return `${(seconds / 3600).toFixed(1)} 小时`
}

function buildPayload() {
  const range = Array.isArray(query.dateRange) ? query.dateRange : []
  return {
    bizType: query.bizType,
    defKey: query.defKey,
    orgId: query.orgId,
    from: range[0],
    to: range[1],
  }
}

async function load() {
  const payload = buildPayload()
  if (!payload.from || !payload.to) {
    error.value = '请选择统计时间窗'
    return
  }
  loading.value = true
  error.value = ''
  try {
    const { data } = await getStats(payload)
    stats.value = data ?? null
    rows.value = Array.isArray(data?.byDefinition) ? data.byDefinition : []
  } catch (err) {
    stats.value = null
    rows.value = []
    error.value = describeStatsFailure(err)
  } finally {
    loading.value = false
  }
}

function handleReset() {
  query.bizType = ''
  query.defKey = ''
  query.orgId = ''
  query.dateRange = defaultRange()
  load()
}

onMounted(load)
</script>

<style scoped>
.as-page {
  padding: 16px;
}

.as-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.as-title {
  font-size: 18px;
  font-weight: 600;
}

.as-subtitle {
  margin-left: 12px;
  font-size: 13px;
  color: var(--el-text-color-secondary);
}

.as-filter {
  margin-bottom: 4px;
}

.as-filter__select {
  width: 180px;
}

.as-filter__range {
  width: 380px;
}

.as-alert {
  margin-bottom: 12px;
}

.as-summary {
  display: grid;
  grid-template-columns: repeat(5, minmax(120px, 1fr));
  gap: 12px;
  margin-bottom: 16px;
}

.as-summary__item {
  padding: 12px 14px;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 6px;
}

.as-summary__label {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.as-summary__value {
  margin-top: 6px;
  font-size: 20px;
  font-weight: 600;
}

.as-overdue {
  color: var(--el-color-danger);
  font-weight: 600;
}

.as-table {
  width: 100%;
}

@media (max-width: 768px) {
  .as-page {
    padding: 8px;
  }

  .as-header {
    align-items: flex-start;
    flex-direction: column;
  }

  .as-subtitle {
    display: block;
    margin-left: 0;
    margin-top: 4px;
  }

  .as-filter .el-form-item {
    width: 100%;
    margin-right: 0;
  }

  .as-filter .el-input,
  .as-filter__select,
  .as-filter__range {
    width: 100%;
  }

  .as-summary {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
</style>
