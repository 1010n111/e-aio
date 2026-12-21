<template>
  <el-card shadow="never">
    <template #header>
      <span class="iam-header__title">事件发件箱</span>
    </template>

    <el-form
      inline
      @submit.prevent
    >
      <el-form-item label="状态">
        <el-input
          v-model="query.status"
          placeholder="如 FAILED"
          clearable
        />
      </el-form-item>
      <el-form-item label="事件类型">
        <el-input
          v-model="query.eventType"
          placeholder="可选"
          clearable
        />
      </el-form-item>
      <el-form-item label="开始时间">
        <el-input
          v-model="query.from"
          placeholder="ISO 时间"
          clearable
        />
      </el-form-item>
      <el-form-item label="结束时间">
        <el-input
          v-model="query.to"
          placeholder="ISO 时间"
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
      empty-text="暂无事件"
    >
      <el-table-column
        prop="eventId"
        label="事件 ID"
        min-width="150"
      />
      <el-table-column
        prop="eventType"
        label="事件类型"
        min-width="160"
      />
      <el-table-column
        prop="aggregateType"
        label="聚合类型"
        width="130"
      />
      <el-table-column
        prop="aggregateId"
        label="聚合 ID"
        width="110"
      />
      <el-table-column
        prop="status"
        label="状态"
        width="100"
      />
      <el-table-column
        prop="retryCount"
        label="重试次数"
        width="90"
      />
      <el-table-column
        prop="occurredAt"
        label="发生时间"
        min-width="170"
      />
      <el-table-column
        prop="lastError"
        label="最后错误"
        min-width="200"
        show-overflow-tooltip
      />
      <el-table-column
        label="操作"
        width="110"
        fixed="right"
      >
        <template #default="{ row }">
          <el-button
            v-hasPermi="['iam:event:retry']"
            link
            type="primary"
            :disabled="!canRetry(row)"
            @click="handleRetry(row)"
          >
            重投
          </el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-pagination
      v-model:current-page="page.pageNum"
      v-model:page-size="page.pageSize"
      class="iam-pager"
      :total="page.total"
      :page-sizes="[10, 20, 50, 100]"
      layout="total, sizes, prev, pager, next"
      @change="loadPage"
    />
  </el-card>
</template>

<script setup>
import { reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'

import { getPage, retry } from '@/api/iam/event'
import { describeIamFailure } from '@/api/iam/shared'

const query = reactive({ status: '', eventType: '', from: '', to: '' })
const page = reactive({ pageNum: 1, pageSize: 20, total: 0 })
const rows = ref([])
const loading = ref(false)

function canRetry(row) {
  return row.status === 'FAILED' || row.status === 'DEAD' || row.status === 'DLQ'
}

async function loadPage() {
  loading.value = true
  try {
    const { data } = await getPage({
      ...query,
      status: query.status || undefined,
      eventType: query.eventType || undefined,
      from: query.from || undefined,
      to: query.to || undefined,
      pageNum: page.pageNum,
      pageSize: page.pageSize,
    })
    rows.value = data?.records ?? []
    page.total = data?.total ?? 0
  } catch (error) {
    rows.value = []
    page.total = 0
    ElMessage.error(describeIamFailure(error))
  } finally {
    loading.value = false
  }
}

function handleQuery() {
  page.pageNum = 1
  loadPage()
}

function handleReset() {
  query.status = ''
  query.eventType = ''
  query.from = ''
  query.to = ''
  page.pageSize = 20
  handleQuery()
}

async function handleRetry(row) {
  try {
    await retry(row.eventId)
    ElMessage.success('已提交重投')
    await loadPage()
  } catch (error) {
    ElMessage.error(describeIamFailure(error))
  }
}

loadPage()
</script>

<style scoped>
.iam-header__title {
  font-weight: 600;
}

.iam-pager {
  margin-top: 12px;
  justify-content: flex-end;
}
</style>
