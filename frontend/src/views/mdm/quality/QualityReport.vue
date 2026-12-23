<template>
  <el-card shadow="never">
    <template #header>
      <div class="mdm-header">
        <span>主数据质量</span>
        <el-button
          type="primary"
          :loading="loading"
          :disabled="loading || loadingTypes || !typeCode"
          @click="handleRefresh"
        >
          刷新
        </el-button>
      </div>
    </template>

    <el-form
      inline
      @submit.prevent
    >
      <el-form-item label="类型">
        <el-select
          v-model="typeCode"
          placeholder="请选择类型"
          class="mdm-filter"
          :disabled="loading || loadingTypes"
          @change="handleTypeChange"
        >
          <el-option
            v-for="type in types"
            :key="type.code"
            :label="`${type.name}（${type.code}）`"
            :value="type.code"
          />
        </el-select>
      </el-form-item>
    </el-form>

    <el-alert
      v-if="typesError"
      type="error"
      :title="typesError"
      :closable="false"
      show-icon
    />
    <el-skeleton
      v-else-if="loadingTypes"
      :rows="3"
      animated
    />
    <el-empty
      v-else-if="types.length === 0"
      description="暂无可统计的主数据类型"
    />
    <template v-else>
      <el-alert
        v-if="reportError"
        type="error"
        :title="reportError"
        :closable="false"
        show-icon
      />
      <el-skeleton
        v-else-if="loading"
        :rows="4"
        animated
      />
      <el-empty
        v-else-if="!report"
        description="请选择主数据类型查看质量报告"
      />
      <el-empty
        v-else-if="report.total === 0"
        description="该类型暂无实例数据"
      />
      <el-descriptions
        v-else
        :column="3"
        border
      >
        <el-descriptions-item label="实例总数">
          {{ report.total }}
        </el-descriptions-item>
        <el-descriptions-item label="生效">
          {{ report.active }}
        </el-descriptions-item>
        <el-descriptions-item label="停用">
          {{ report.disabled }}
        </el-descriptions-item>
        <el-descriptions-item label="草稿">
          {{ report.draft }}
        </el-descriptions-item>
        <el-descriptions-item label="待审">
          {{ report.pending }}
        </el-descriptions-item>
        <el-descriptions-item label="已归档">
          {{ report.archived }}
        </el-descriptions-item>
        <el-descriptions-item label="已合并">
          {{ report.merged }}
        </el-descriptions-item>
        <el-descriptions-item label="必填属性缺失">
          {{ report.missingRequired }}
        </el-descriptions-item>
        <el-descriptions-item label="疑似重复名称分组">
          {{ report.duplicateCandidates }}
        </el-descriptions-item>
        <el-descriptions-item
          label="生成时间"
          :span="3"
        >
          {{ formatTime(report.generatedAt) }}
        </el-descriptions-item>
      </el-descriptions>
    </template>
  </el-card>
</template>

<script setup>
import { onMounted, ref, watch } from 'vue'

import { describeMdmFailure, qualityReport, typePage } from '@/api/mdm/config'
import { authState } from '@/auth/session'
import { ElMessage } from 'element-plus'

const types = ref([])
const typeCode = ref('')
const report = ref(null)
const loadingTypes = ref(false)
const typesError = ref('')
const loading = ref(false)
const reportError = ref('')

async function loadTypes() {
  loadingTypes.value = true
  typesError.value = ''
  try {
    const { data } = await typePage({ pageNum: 1, pageSize: 200 })
    types.value = data?.records ?? []
    if (typeCode.value && !types.value.some((item) => item.code === typeCode.value)) {
      typeCode.value = ''
    }
  } catch (e) {
    typesError.value = describeMdmFailure(e)
  } finally {
    loadingTypes.value = false
  }
}

async function loadReport(options = {}) {
  if (!typeCode.value) {
    report.value = null
    reportError.value = ''
    return
  }
  loading.value = true
  reportError.value = ''
  try {
    const { data } = await qualityReport(typeCode.value)
    report.value = data
    if (options.notify) {
      ElMessage.success('质量报告已刷新')
    }
  } catch (e) {
    report.value = null
    reportError.value = describeMdmFailure(e)
    if (options.notify) {
      ElMessage.error(reportError.value)
    }
  } finally {
    loading.value = false
  }
}

async function init() {
  await loadTypes()
  if (!typeCode.value && types.value.length > 0) {
    typeCode.value = types.value[0].code
  }
  await loadReport()
}

function handleTypeChange() {
  return loadReport()
}

function handleRefresh() {
  return loadReport({ notify: true })
}

function formatTime(value) {
  if (!value) {
    return '-'
  }
  const time = new Date(value)
  return Number.isNaN(time.getTime()) ? value : time.toLocaleString('zh-CN', { hour12: false })
}

onMounted(init)

watch(() => authState.orgScopeEpoch, init)
</script>

<style scoped>
.mdm-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.mdm-filter {
  width: 240px;
}
</style>
