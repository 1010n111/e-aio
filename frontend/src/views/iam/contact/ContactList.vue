<template>
  <el-card shadow="never">
    <template #header>
      <div class="iam-header">
        <span class="iam-header__title">企业通讯录</span>
        <el-button
          v-hasPermi="['iam:contact:export']"
          :loading="exporting"
          @click="handleExport"
        >
          导出通讯录
        </el-button>
      </div>
    </template>

    <el-form
      inline
      @submit.prevent
    >
      <el-form-item label="关键词">
        <el-input
          v-model="query.keyword"
          placeholder="姓名/手机/邮箱"
          clearable
        />
      </el-form-item>
      <el-form-item label="组织 ID">
        <el-input-number
          v-model="query.orgId"
          :min="1"
          :controls="false"
          placeholder="组织 ID"
        />
      </el-form-item>
      <el-form-item label="含下级组织">
        <el-switch v-model="query.includeSubOrg" />
      </el-form-item>
      <el-form-item label="岗位编码">
        <el-input
          v-model="query.positionCode"
          placeholder="可选"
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
      empty-text="暂无联系人"
    >
      <el-table-column
        prop="username"
        label="用户名"
        width="130"
      />
      <el-table-column
        prop="realName"
        label="姓名"
        width="130"
      />
      <el-table-column
        prop="nickname"
        label="昵称"
        width="130"
      />
      <el-table-column
        prop="orgName"
        label="组织"
        min-width="160"
      />
      <el-table-column
        prop="positionName"
        label="岗位"
        min-width="130"
      />
      <el-table-column
        prop="mobile"
        label="手机"
        min-width="130"
      />
      <el-table-column
        prop="workPhone"
        label="办公电话"
        min-width="130"
      />
      <el-table-column
        prop="email"
        label="邮箱"
        min-width="180"
        show-overflow-tooltip
      />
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

import { exportContacts, getPage } from '@/api/iam/contact'
import { describeIamFailure } from '@/api/iam/shared'

const query = reactive({ keyword: '', orgId: undefined, includeSubOrg: false, positionCode: '' })
const page = reactive({ pageNum: 1, pageSize: 20, total: 0 })
const rows = ref([])
const loading = ref(false)
const exporting = ref(false)

async function loadPage() {
  loading.value = true
  try {
    const { data } = await getPage({
      ...query,
      orgId: query.orgId || undefined,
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
  query.keyword = ''
  query.orgId = undefined
  query.includeSubOrg = false
  query.positionCode = ''
  page.pageSize = 20
  handleQuery()
}

async function handleExport() {
  exporting.value = true
  try {
    const { data } = await exportContacts({
      keyword: query.keyword || undefined,
      orgId: query.orgId || undefined,
      includeSubOrg: query.includeSubOrg,
      positionCode: query.positionCode || undefined,
    })
    ElMessage.success(data?.taskId ? `导出任务已创建：${data.taskId}` : '导出任务已创建')
  } catch (error) {
    ElMessage.error(describeIamFailure(error))
  } finally {
    exporting.value = false
  }
}

loadPage()
</script>

<style scoped>
.iam-header {
  display: flex;
  align-items: center;
  gap: 8px;
}

.iam-header__title {
  flex: 1;
  font-weight: 600;
}

.iam-pager {
  margin-top: 12px;
  justify-content: flex-end;
}
</style>
