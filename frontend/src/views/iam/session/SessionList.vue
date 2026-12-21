<template>
  <el-card shadow="never">
    <template #header>
      <span class="iam-header__title">会话管理</span>
    </template>

    <el-form
      inline
      @submit.prevent
    >
      <el-form-item label="用户 ID">
        <el-input-number
          v-model="query.userId"
          :min="1"
          :controls="false"
          placeholder="用户 ID"
        />
      </el-form-item>
      <el-form-item label="状态">
        <el-input
          v-model="query.status"
          placeholder="如 ACTIVE"
          clearable
        />
      </el-form-item>
      <el-form-item label="关键词">
        <el-input
          v-model="query.keyword"
          placeholder="用户名/IP"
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
      empty-text="暂无会话"
    >
      <el-table-column
        prop="id"
        label="会话 ID"
        min-width="140"
      />
      <el-table-column
        prop="username"
        label="用户名"
        width="130"
      />
      <el-table-column
        prop="userId"
        label="用户 ID"
        width="90"
      />
      <el-table-column
        prop="orgId"
        label="组织 ID"
        width="90"
      />
      <el-table-column
        prop="ip"
        label="IP"
        min-width="130"
      />
      <el-table-column
        prop="device"
        label="设备"
        min-width="140"
        show-overflow-tooltip
      />
      <el-table-column
        prop="status"
        label="状态"
        width="100"
      />
      <el-table-column
        prop="createdAt"
        label="创建时间"
        min-width="170"
      />
      <el-table-column
        prop="lastActiveAt"
        label="最后活跃"
        min-width="170"
      />
      <el-table-column
        prop="expiresAt"
        label="过期时间"
        min-width="170"
      />
      <el-table-column
        label="操作"
        width="120"
        fixed="right"
      >
        <template #default="{ row }">
          <el-button
            v-hasPermi="['iam:session:revoke']"
            link
            type="danger"
            :disabled="row.status === 'REVOKED'"
            @click="openRevoke(row)"
          >
            强制下线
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

    <el-dialog
      v-model="revokeDialog.visible"
      title="强制下线"
      width="460px"
      :close-on-click-modal="false"
    >
      <el-form
        label-width="80px"
        @submit.prevent
      >
        <el-form-item label="会话">
          <span>{{ revokeDialog.session?.username }} / {{ revokeDialog.session?.ip }}</span>
        </el-form-item>
        <el-form-item label="下线原因">
          <el-input
            v-model="revokeDialog.reason"
            type="textarea"
            :rows="2"
            placeholder="必填"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="revokeDialog.visible = false">
          取消
        </el-button>
        <el-button
          type="danger"
          :loading="saving"
          @click="handleRevoke"
        >
          下线
        </el-button>
      </template>
    </el-dialog>
  </el-card>
</template>

<script setup>
import { reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'

import { getPage, revoke } from '@/api/iam/session'
import { describeIamFailure } from '@/api/iam/shared'

const query = reactive({ userId: undefined, status: '', keyword: '' })
const page = reactive({ pageNum: 1, pageSize: 20, total: 0 })
const rows = ref([])
const loading = ref(false)
const saving = ref(false)

const revokeDialog = reactive({ visible: false, session: null, reason: '' })

async function loadPage() {
  loading.value = true
  try {
    const { data } = await getPage({
      ...query,
      userId: query.userId || undefined,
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
  query.userId = undefined
  query.status = ''
  query.keyword = ''
  page.pageSize = 20
  handleQuery()
}

function openRevoke(row) {
  revokeDialog.session = row
  revokeDialog.reason = ''
  revokeDialog.visible = true
}

async function handleRevoke() {
  if (!revokeDialog.reason.trim()) {
    ElMessage.warning('请填写下线原因')
    return
  }
  saving.value = true
  try {
    await revoke({ sessionId: revokeDialog.session.id, reason: revokeDialog.reason.trim() })
    revokeDialog.visible = false
    ElMessage.success('已强制下线')
    await loadPage()
  } catch (error) {
    ElMessage.error(describeIamFailure(error))
  } finally {
    saving.value = false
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
