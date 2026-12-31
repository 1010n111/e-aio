<template>
  <el-card shadow="never">
    <template #header>
      <div class="portal-message-header">
        <div class="portal-message-header__title">
          <span>消息中心</span>
          <el-tag
            v-if="unread.total > 0"
            type="danger"
            effect="dark"
            round
            size="small"
          >
            未读 {{ unread.total }}
          </el-tag>
        </div>
        <el-button
          type="primary"
          :loading="readAllLoading"
          :disabled="unread.total === 0"
          @click="handleReadAll"
        >
          全部已读
        </el-button>
      </div>
    </template>

    <el-tabs
      v-model="query.category"
      class="portal-message-tabs"
      @tab-change="handleCategoryChange"
    >
      <el-tab-pane
        label="全部"
        name=""
      />
      <el-tab-pane
        v-for="category in PORTAL_MESSAGE_CATEGORIES"
        :key="category"
        :label="categoryLabel(category)"
        :name="category"
      />
    </el-tabs>

    <el-form
      inline
      class="portal-message-filter"
      @submit.prevent="handleQuery"
    >
      <el-form-item label="状态">
        <el-select
          v-model="query.read"
          clearable
          placeholder="全部状态"
          style="width: 140px"
        >
          <el-option
            label="未读"
            value="UNREAD"
          />
          <el-option
            label="已读"
            value="READ"
          />
        </el-select>
      </el-form-item>
      <el-form-item label="关键字">
        <el-input
          v-model="query.keyword"
          clearable
          placeholder="标题关键字"
          style="width: 220px"
          @keyup.enter="handleQuery"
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
        <el-button @click="handleReset">
          重置
        </el-button>
      </el-form-item>
    </el-form>

    <el-table
      v-loading="loading"
      :data="rows"
      border
      empty-text="暂无消息"
    >
      <el-table-column
        label="标题"
        min-width="280"
      >
        <template #default="{ row }">
          <el-link
            type="primary"
            :underline="false"
            :class="{ 'is-unread': !row.read }"
            @click="openDetail(row)"
          >
            {{ row.title }}
          </el-link>
          <el-tag
            v-if="row.mentioned"
            size="small"
            type="warning"
            class="portal-message-badge"
          >
            @ 我
          </el-tag>
          <el-tag
            v-if="!row.read"
            size="small"
            type="danger"
            effect="plain"
            class="portal-message-badge"
          >
            未读
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column
        label="分类"
        width="110"
      >
        <template #default="{ row }">
          <el-tag size="small">{{ categoryLabel(row.category) }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column
        label="优先级"
        width="90"
      >
        <template #default="{ row }">
          <el-tag
            size="small"
            :type="priorityType(row.priority)"
          >
            {{ priorityLabel(row.priority) }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column
        prop="senderName"
        label="发送人"
        width="120"
      />
      <el-table-column
        label="发布时间"
        width="170"
      >
        <template #default="{ row }">
          {{ formatTime(row.publishedAt) }}
        </template>
      </el-table-column>
      <el-table-column
        label="操作"
        width="230"
        fixed="right"
      >
        <template #default="{ row }">
          <el-button
            link
            type="primary"
            @click="openDetail(row)"
          >
            详情
          </el-button>
          <el-button
            v-if="!row.read"
            link
            type="primary"
            @click="handleRead(row)"
          >
            标为已读
          </el-button>
          <el-button
            v-if="canViewReceipts(row)"
            link
            type="primary"
            @click="openReceipts(row)"
          >
            已读回执
          </el-button>
          <el-button
            link
            type="danger"
            @click="handleDelete(row)"
          >
            删除
          </el-button>
        </template>
      </el-table-column>
    </el-table>

    <div class="portal-message-pagination">
      <el-pagination
        v-model:current-page="query.pageNum"
        v-model:page-size="query.pageSize"
        :page-sizes="[10, 20, 50, 100]"
        :total="total"
        layout="total, sizes, prev, pager, next, jumper"
        @size-change="handleSizeChange"
        @current-change="loadPage"
      />
    </div>

    <el-drawer
      v-model="detailOpen"
      :title="current?.title ?? '消息详情'"
      size="520px"
    >
      <div
        v-if="current"
        class="portal-message-detail"
      >
        <div class="portal-message-detail__meta">
          <el-tag size="small">{{ categoryLabel(current.category) }}</el-tag>
          <span>发送人：{{ current.senderName || '系统' }}</span>
          <span>发布时间：{{ formatTime(current.publishedAt) }}</span>
          <el-tag
            v-if="current.mentioned"
            size="small"
            type="warning"
          >
            @ 我
          </el-tag>
        </div>
        <div class="portal-message-detail__content">{{ current.content }}</div>
        <div
          v-if="current.link"
          class="portal-message-detail__link"
        >
          <el-link
            type="primary"
            :href="current.link"
          >
            前往关联业务
          </el-link>
        </div>
      </div>
    </el-drawer>

    <el-dialog
      v-model="receiptsOpen"
      :title="`已读回执：${receiptMessage?.title ?? ''}`"
      width="640px"
    >
      <el-table
        v-loading="receiptsLoading"
        :data="receiptRows"
        border
        empty-text="暂无回执"
      >
        <el-table-column
          prop="userName"
          label="接收人"
          min-width="140"
        />
        <el-table-column
          label="状态"
          width="100"
        >
          <template #default="{ row }">
            <el-tag
              size="small"
              :type="row.read ? 'success' : 'info'"
            >
              {{ row.read ? '已读' : '未读' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column
          label="已读时间"
          min-width="160"
        >
          <template #default="{ row }">
            {{ formatTime(row.readAt) }}
          </template>
        </el-table-column>
        <el-table-column
          label="提及"
          width="90"
        >
          <template #default="{ row }">
            <el-tag
              v-if="row.mentioned"
              size="small"
              type="warning"
            >
              @
            </el-tag>
            <span v-else>-</span>
          </template>
        </el-table-column>
      </el-table>
      <div class="portal-message-pagination">
        <el-pagination
          v-model:current-page="receiptsQuery.pageNum"
          v-model:page-size="receiptsQuery.pageSize"
          :total="receiptsTotal"
          layout="total, prev, pager, next"
          @current-change="loadReceipts"
        />
      </div>
    </el-dialog>
  </el-card>
</template>

<script setup>
import { onMounted, onUnmounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'

import { authState, hasPermission } from '@/auth/session'
import {
  PORTAL_MESSAGE_CATEGORIES,
  PORTAL_MESSAGE_LABELS,
  PORTAL_MESSAGE_PERMISSIONS,
  PORTAL_MESSAGE_POLL_INTERVAL_MS,
  deletePortalMessage,
  getPortalMessage,
  getPortalMessagePage,
  getPortalMessageReceipts,
  getPortalMessageUnreadCount,
  normalizeMessage,
  normalizeMessagePageResult,
  normalizeMessageReceipt,
  normalizeUnreadCount,
  readAllPortalMessages,
  readPortalMessage,
} from '@/api/portal/message'

const PRIORITY_LABELS = Object.freeze({ LOW: '低', NORMAL: '普通', HIGH: '高', URGENT: '紧急' })
const PRIORITY_TYPES = Object.freeze({ LOW: 'info', NORMAL: '', HIGH: 'warning', URGENT: 'danger' })

const query = reactive({ category: '', read: '', keyword: '', pageNum: 1, pageSize: 20 })
const rows = ref([])
const total = ref(0)
const loading = ref(false)
const readAllLoading = ref(false)
const unread = ref({ total: 0, byCategory: {} })

const detailOpen = ref(false)
const current = ref(null)
const receiptsOpen = ref(false)
const receiptsLoading = ref(false)
const receiptMessage = ref(null)
const receiptRows = ref([])
const receiptsTotal = ref(0)
const receiptsQuery = reactive({ messageId: null, pageNum: 1, pageSize: 20 })

let pollTimer = null

function categoryLabel(category) {
  return PORTAL_MESSAGE_LABELS[category] ?? category
}

function priorityLabel(priority) {
  return PRIORITY_LABELS[priority] ?? priority
}

function priorityType(priority) {
  return PRIORITY_TYPES[priority] ?? ''
}

function formatTime(value) {
  if (!value) return '-'
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return String(value)
  return date.toLocaleString('zh-CN', { hour12: false })
}

function canViewReceipts(row) {
  if (hasPermission(PORTAL_MESSAGE_PERMISSIONS.receipt)) {
    return true
  }
  const userId = authState.profile?.id ?? authState.profile?.userId
  return userId != null && row.senderId != null && Number(userId) === Number(row.senderId)
}

async function loadPage() {
  loading.value = true
  try {
    const result = normalizeMessagePageResult(await getPortalMessagePage({ ...query }))
    rows.value = result.records
    total.value = result.total
    query.pageNum = result.pageNum
    query.pageSize = result.pageSize
  } catch (error) {
    ElMessage.error(error?.message ?? '消息加载失败')
  } finally {
    loading.value = false
  }
}

async function loadUnread() {
  try {
    unread.value = normalizeUnreadCount(await getPortalMessageUnreadCount())
  } catch (error) {
    ElMessage.error(error?.message ?? '未读数加载失败')
  }
}

function handleQuery() {
  query.pageNum = 1
  loadPage()
}

function handleCategoryChange() {
  handleQuery()
}

function handleReset() {
  query.read = ''
  query.keyword = ''
  handleQuery()
}

function handleSizeChange() {
  query.pageNum = 1
  loadPage()
}

async function openDetail(row) {
  try {
    const fresh = normalizeMessage(await getPortalMessage(row.id))
    current.value = fresh
    detailOpen.value = true
    if (!fresh.read) {
      await readPortalMessage(fresh.id)
      row.read = true
      current.value = { ...fresh, read: true }
      loadUnread()
    }
  } catch (error) {
    ElMessage.error(error?.message ?? '消息详情加载失败')
  }
}

async function handleRead(row) {
  try {
    await readPortalMessage(row.id)
    row.read = true
    loadUnread()
  } catch (error) {
    ElMessage.error(error?.message ?? '标为已读失败')
  }
}

async function handleReadAll() {
  readAllLoading.value = true
  try {
    await readAllPortalMessages(query.category || null)
    ElMessage.success('已全部标记为已读')
    loadPage()
    loadUnread()
  } catch (error) {
    ElMessage.error(error?.message ?? '全部已读失败')
  } finally {
    readAllLoading.value = false
  }
}

async function handleDelete(row) {
  try {
    await ElMessageBox.confirm(`确认删除消息「${row.title}」？`, '删除消息', { type: 'warning' })
    await deletePortalMessage(row.id)
    ElMessage.success('消息已删除')
    loadPage()
    loadUnread()
  } catch (error) {
    if (error !== 'cancel' && error !== 'close') {
      ElMessage.error(error?.message ?? '删除失败')
    }
  }
}

async function loadReceipts() {
  receiptsLoading.value = true
  try {
    const result = await getPortalMessageReceipts({ ...receiptsQuery })
    receiptRows.value = (Array.isArray(result?.records) ? result.records : []).map(normalizeMessageReceipt)
    receiptsTotal.value = Number(result?.total) || 0
  } catch (error) {
    ElMessage.error(error?.message ?? '已读回执加载失败')
  } finally {
    receiptsLoading.value = false
  }
}

function openReceipts(row) {
  receiptMessage.value = row
  receiptsQuery.messageId = row.id
  receiptsQuery.pageNum = 1
  receiptsOpen.value = true
  loadReceipts()
}

function pollIfVisible() {
  if (typeof document !== 'undefined' && document.visibilityState !== 'visible') {
    return
  }
  loadUnread()
}

onMounted(() => {
  loadPage()
  loadUnread()
  pollTimer = setInterval(pollIfVisible, PORTAL_MESSAGE_POLL_INTERVAL_MS)
})

onUnmounted(() => {
  if (pollTimer !== null) {
    clearInterval(pollTimer)
    pollTimer = null
  }
})
</script>

<style scoped>
.portal-message-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.portal-message-header__title {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 16px;
  font-weight: 600;
}

.portal-message-tabs {
  margin-bottom: 8px;
}

.portal-message-filter {
  margin-bottom: 12px;
}

.portal-message-badge {
  margin-left: 6px;
}

.is-unread {
  font-weight: 600;
}

.portal-message-pagination {
  display: flex;
  justify-content: flex-end;
  margin-top: 12px;
}

.portal-message-detail__meta {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 12px;
  color: var(--el-text-color-secondary);
  font-size: 13px;
  margin-bottom: 16px;
}

.portal-message-detail__content {
  white-space: pre-wrap;
  line-height: 1.7;
}

.portal-message-detail__link {
  margin-top: 20px;
}
</style>
