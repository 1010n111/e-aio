<template>
  <el-card shadow="never">
    <template #header>
      <div class="portal-notify-header">
        <span>通知任务</span>
        <el-button
          v-hasPermi="[PORTAL_NOTIFY_PERMISSIONS.send]"
          type="primary"
          @click="openSendDialog"
        >
          测试发送
        </el-button>
      </div>
    </template>

    <el-form
      inline
      class="portal-notify-filter"
      @submit.prevent="handleQuery"
    >
      <el-form-item label="渠道">
        <el-select
          v-model="query.channel"
          clearable
          placeholder="全部渠道"
          style="width: 140px"
        >
          <el-option
            v-for="channel in PORTAL_NOTIFY_CHANNELS"
            :key="channel"
            :label="label(channel)"
            :value="channel"
          />
        </el-select>
      </el-form-item>
      <el-form-item label="状态">
        <el-select
          v-model="query.status"
          clearable
          placeholder="全部状态"
          style="width: 140px"
        >
          <el-option
            v-for="status in PORTAL_NOTIFY_STATUSES"
            :key="status"
            :label="label(status)"
            :value="status"
          />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-button
          type="primary"
          class="search-btn"
          :loading="loading"
          @click="handleQuery"
        >
          查询
        </el-button>
        <el-button @click="handleReset">
          重置
        </el-button>
      </el-form-item>
    </el-form>

    <el-alert
      v-if="errorMessage"
      type="error"
      :closable="false"
      show-icon
      class="portal-notify-error"
    >
      {{ errorMessage }}
    </el-alert>

    <el-table
      v-loading="loading"
      :data="rows"
      border
      empty-text="暂无通知任务"
    >
      <el-table-column
        prop="id"
        label="任务编号"
        width="160"
      />
      <el-table-column
        label="渠道"
        width="110"
      >
        <template #default="{ row }">
          {{ label(row.channel) }}
        </template>
      </el-table-column>
      <el-table-column
        prop="title"
        label="标题"
        min-width="200"
        show-overflow-tooltip
      />
      <el-table-column
        prop="receiverAddressMasked"
        label="收件地址（脱敏）"
        min-width="180"
      />
      <el-table-column
        label="状态"
        width="100"
      >
        <template #default="{ row }">
          <el-tag
            :type="statusTagType(row.status)"
            size="small"
          >
            {{ label(row.status) }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column
        label="尝试次数"
        width="100"
      >
        <template #default="{ row }">
          {{ row.attempts }} / {{ row.maxAttempts }}
        </template>
      </el-table-column>
      <el-table-column
        prop="nextRetryAt"
        label="下次重试"
        width="170"
      >
        <template #default="{ row }">
          {{ formatInstant(row.nextRetryAt) }}
        </template>
      </el-table-column>
      <el-table-column
        prop="sentAt"
        label="发送时间"
        width="170"
      >
        <template #default="{ row }">
          {{ formatInstant(row.sentAt) }}
        </template>
      </el-table-column>
      <el-table-column
        prop="lastError"
        label="失败原因"
        min-width="160"
        show-overflow-tooltip
      />
      <el-table-column
        label="操作"
        width="90"
        fixed="right"
      >
        <template #default="{ row }">
          <el-button
            v-if="row.status === 'FAILED'"
            v-hasPermi="[PORTAL_NOTIFY_PERMISSIONS.retry]"
            link
            type="primary"
            :loading="retryingId === row.id"
            @click="handleRetry(row)"
          >
            重试
          </el-button>
        </template>
      </el-table-column>
    </el-table>

    <div class="portal-notify-pagination">
      <el-pagination
        v-model:current-page="query.pageNum"
        v-model:page-size="query.pageSize"
        :total="total"
        :page-sizes="[10, 20, 50, 100]"
        layout="total, sizes, prev, pager, next, jumper"
        @size-change="handleSizeChange"
        @current-change="loadPage"
      />
    </div>

    <el-dialog
      v-model="sendDialogVisible"
      title="测试发送通知"
      width="520px"
    >
      <el-form
        ref="sendFormRef"
        :model="sendForm"
        :rules="sendRules"
        label-width="100px"
      >
        <el-form-item
          label="渠道"
          prop="channel"
        >
          <el-select v-model="sendForm.channel">
            <el-option
              v-for="channel in PORTAL_NOTIFY_CHANNELS"
              :key="channel"
              :label="label(channel)"
              :value="channel"
            />
          </el-select>
        </el-form-item>
        <el-form-item
          label="标题"
          prop="title"
        >
          <el-input v-model="sendForm.title" />
        </el-form-item>
        <el-form-item
          label="内容"
          prop="content"
        >
          <el-input
            v-model="sendForm.content"
            type="textarea"
            :rows="3"
          />
        </el-form-item>
        <el-form-item label="用户编号">
          <el-input
            v-model="sendForm.userIds"
            placeholder="多个用逗号分隔，留空则使用显式地址"
          />
        </el-form-item>
        <el-form-item label="收件地址">
          <el-input
            v-model="sendForm.receiverAddress"
            placeholder="邮箱或手机号；显式填写时优先"
          />
        </el-form-item>
        <el-form-item label="幂等键">
          <el-input
            v-model="sendForm.idempotencyKey"
            placeholder="异步渠道留空自动生成"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="sendDialogVisible = false">
          取消
        </el-button>
        <el-button
          type="primary"
          :loading="sending"
          @click="handleSend"
        >
          发送
        </el-button>
      </template>
    </el-dialog>
  </el-card>
</template>

<script setup>
import { reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import {
  PORTAL_NOTIFY_CHANNELS,
  PORTAL_NOTIFY_LABELS,
  PORTAL_NOTIFY_PERMISSIONS,
  PORTAL_NOTIFY_STATUSES,
  describeFailure,
  getNotifyTaskPage,
  retryNotifyTask,
  sendPortalNotify,
} from '@/api/portal/notify'

const query = reactive({ channel: '', status: '', pageNum: 1, pageSize: 20 })
const rows = ref([])
const total = ref(0)
const loading = ref(false)
const errorMessage = ref('')
const retryingId = ref(null)
const sending = ref(false)
const sendDialogVisible = ref(false)
const sendFormRef = ref(null)
const sendForm = reactive({
  channel: 'EMAIL',
  title: '',
  content: '',
  userIds: '',
  receiverAddress: '',
  idempotencyKey: '',
})
const sendRules = {
  title: [{ required: true, message: '请输入标题', trigger: 'blur' }],
  content: [{ required: true, message: '请输入内容', trigger: 'blur' }],
}

function label(value) {
  return PORTAL_NOTIFY_LABELS[value] ?? value ?? ''
}

function statusTagType(status) {
  if (status === 'SENT') return 'success'
  if (status === 'FAILED') return 'danger'
  if (status === 'SKIPPED') return 'info'
  if (status === 'SENDING') return 'warning'
  return ''
}

function formatInstant(value) {
  if (!value) return ''
  const date = new Date(value)
  return Number.isNaN(date.getTime()) ? String(value) : date.toLocaleString()
}

async function loadPage() {
  loading.value = true
  errorMessage.value = ''
  try {
    const result = await getNotifyTaskPage(query)
    rows.value = result.records
    total.value = result.total
  } catch (error) {
    errorMessage.value = describeFailure(error)
    ElMessage.error(errorMessage.value)
  } finally {
    loading.value = false
  }
}

function handleQuery() {
  query.pageNum = 1
  loadPage()
}

function handleReset() {
  query.channel = ''
  query.status = ''
  query.pageNum = 1
  handleQuery()
}

function handleSizeChange(size) {
  query.pageSize = size
  query.pageNum = 1
  loadPage()
}

async function handleRetry(row) {
  retryingId.value = row.id
  try {
    await retryNotifyTask(row.id)
    ElMessage.success('重试已排队')
    loadPage()
  } catch (error) {
    const message = describeFailure(error)
    errorMessage.value = message
    ElMessage.error(message)
  } finally {
    retryingId.value = null
  }
}

function openSendDialog() {
  sendForm.title = '通知测试'
  sendForm.content = '这是一条通知测试消息'
  sendForm.userIds = ''
  sendForm.receiverAddress = ''
  sendForm.idempotencyKey = ''
  sendDialogVisible.value = true
}

async function handleSend() {
  const valid = await sendFormRef.value?.validate().catch(() => false)
  if (!valid) return
  sending.value = true
  try {
    const body = {
      channel: sendForm.channel,
      title: sendForm.title,
      content: sendForm.content,
      idempotencyKey: sendForm.idempotencyKey,
    }
    if (sendForm.receiverAddress) {
      body.receiverAddress = sendForm.receiverAddress
    }
    const ids = sendForm.userIds
      .split(/[,，\s]+/)
      .map((item) => Number(item.trim()))
      .filter((item) => Number.isInteger(item) && item > 0)
    if (ids.length > 0) {
      body.userIds = ids
    }
    await sendPortalNotify(body)
    ElMessage.success('通知已提交')
    sendDialogVisible.value = false
    loadPage()
  } catch (error) {
    const message = describeFailure(error)
    errorMessage.value = message
    ElMessage.error(message)
  } finally {
    sending.value = false
  }
}

loadPage()
</script>

<style scoped>
.portal-notify-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.portal-notify-filter {
  margin-bottom: 12px;
}

.portal-notify-error {
  margin-bottom: 12px;
}

.portal-notify-pagination {
  display: flex;
  justify-content: flex-end;
  margin-top: 12px;
}
</style>
