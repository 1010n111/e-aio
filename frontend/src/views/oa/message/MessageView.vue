<template>
  <el-row
    :gutter="12"
    class="message-layout"
  >
    <el-col :span="8">
      <el-card
        shadow="never"
        class="conversation-card"
      >
        <template #header>
          <div class="conversation-header">
            <span class="conversation-header__title">消息会话</span>
            <el-button
              size="small"
              @click="openSingleDialog"
            >
              新单聊
            </el-button>
            <el-button
              v-hasPermi="[MESSAGE_PERMISSIONS.group]"
              size="small"
              type="primary"
              @click="openGroupDialog"
            >
              建群
            </el-button>
          </div>
        </template>

        <div
          v-loading="conversationLoading"
          class="conversation-list"
        >
          <div
            v-for="conversation in conversations"
            :key="conversation.id"
            :class="['conversation-item', { 'is-active': activeId === conversation.id }]"
            @click="openConversation(conversation)"
          >
            <div class="conversation-item__main">
              <div class="conversation-item__name">
                <el-tag
                  size="small"
                  :type="conversation.type === 'GROUP' ? 'warning' : 'info'"
                >
                  {{ conversation.type === 'GROUP' ? '群' : '单' }}
                </el-tag>
                <span class="conversation-item__title">{{ conversation.displayName || conversation.name || `会话${conversation.id}` }}</span>
              </div>
              <div class="conversation-item__last">{{ conversation.lastMessage || '暂无消息' }}</div>
            </div>
            <div class="conversation-item__side">
              <span class="conversation-item__time">{{ formatDateTime(conversation.lastMessageAt) }}</span>
              <el-badge
                v-if="conversation.unreadCount > 0"
                :value="conversation.unreadCount"
                class="conversation-item__badge"
              />
            </div>
          </div>
          <el-empty
            v-if="conversations.length === 0 && !conversationLoading"
            description="暂无会话，点击右上角发起"
          />
        </div>
      </el-card>
    </el-col>

    <el-col :span="16">
      <el-card
        shadow="never"
        class="chat-card"
      >
        <template #header>
          <div
            v-if="activeConversation"
            class="chat-header"
          >
            <span class="chat-header__title">
              {{ activeConversation.displayName || activeConversation.name || `会话${activeConversation.id}` }}
            </span>
            <el-tag
              size="small"
              :type="activeConversation.type === 'GROUP' ? 'warning' : 'info'"
            >
              {{ activeConversation.type === 'GROUP' ? '群聊' : '单聊' }}
            </el-tag>
          </div>
        </template>

        <template v-if="activeConversation">
          <div
            ref="messageBoxRef"
            v-loading="messageLoading"
            class="message-list"
          >
            <div
              v-for="message in messages"
              :key="message.id ?? message.clientMsgId"
              :class="['message-row', { 'is-self': isSelf(message) }]"
            >
              <div class="message-bubble">
                <div
                  v-if="activeConversation.type === 'GROUP' && !isSelf(message)"
                  class="message-bubble__sender"
                >
                  {{ message.senderName || `用户${message.senderId}` }}
                </div>
                <div class="message-bubble__content">{{ message.content }}</div>
                <div class="message-bubble__time">{{ formatDateTime(message.createdAt) }}</div>
              </div>
            </div>
            <el-empty
              v-if="messages.length === 0 && !messageLoading"
              description="暂无消息，发送第一条吧"
            />
          </div>

          <div class="message-composer">
            <el-input
              v-model="draft"
              type="textarea"
              :rows="3"
              resize="none"
              placeholder="输入消息，Enter 发送，Shift+Enter 换行"
              @keydown.enter.exact.prevent="sendMessage"
            />
            <div class="message-composer__actions">
              <el-button
                v-hasPermi="[MESSAGE_PERMISSIONS.send]"
                type="primary"
                :loading="sending"
                :disabled="!draft.trim()"
                @click="sendMessage"
              >
                发送
              </el-button>
            </div>
          </div>
        </template>
        <el-empty
          v-else
          description="请选择左侧会话，或发起新单聊/建群"
          class="chat-empty"
        />
      </el-card>
    </el-col>

    <el-dialog
      v-model="singleVisible"
      title="发起单聊"
      width="480px"
    >
      <el-select
        v-model="singleUserId"
        filterable
        placeholder="选择用户"
        style="width: 100%"
      >
        <el-option
          v-for="user in userOptions"
          :key="user.id"
          :label="user.label"
          :value="user.id"
        />
      </el-select>
      <template #footer>
        <el-button @click="singleVisible = false">
          取消
        </el-button>
        <el-button
          type="primary"
          :loading="creatingConversation"
          @click="confirmSingle"
        >
          发起
        </el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-model="groupVisible"
      title="创建群聊"
      width="520px"
    >
      <el-form label-width="72px">
        <el-form-item
          label="群名称"
          required
        >
          <el-input v-model="groupForm.name" />
        </el-form-item>
        <el-form-item
          label="成员"
          required
        >
          <el-select
            v-model="groupForm.memberIds"
            multiple
            filterable
            collapse-tags
            placeholder="选择群成员"
            style="width: 100%"
          >
            <el-option
              v-for="user in userOptions"
              :key="user.id"
              :label="user.label"
              :value="user.id"
            />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="groupVisible = false">
          取消
        </el-button>
        <el-button
          v-hasPermi="[MESSAGE_PERMISSIONS.group]"
          type="primary"
          :loading="creatingConversation"
          @click="confirmGroup"
        >
          创建
        </el-button>
      </template>
    </el-dialog>
  </el-row>
</template>

<script setup>
import { computed, nextTick, onMounted, onUnmounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'

import { authState } from '@/auth/session'
import {
  MESSAGE_PERMISSIONS,
  createGroup,
  getConversations,
  getMessages,
  getOrCreateSingle,
  markRead,
  sendMessage as sendMessageApi,
} from '@/api/oa/message'
import { currentUserId, formatDateTime, loadUserOptions } from '../oa-utils'

const conversationLoading = ref(false)
const messageLoading = ref(false)
const sending = ref(false)
const creatingConversation = ref(false)
const conversations = ref([])
const activeId = ref(null)
const messages = ref([])
const draft = ref('')
const userOptions = ref([])
const messageBoxRef = ref(null)

const singleVisible = ref(false)
const singleUserId = ref(undefined)
const groupVisible = ref(false)
const groupForm = reactive({ name: '', memberIds: [] })

const activeConversation = computed(
  () => conversations.value.find((item) => item.id === activeId.value) ?? null,
)
const currentUser = computed(() => currentUserId(authState.profile))

let messageTimer = null
let conversationTimer = null

function isSelf(message) {
  return currentUser.value !== null && Number(message.senderId) === currentUser.value
}

function scrollToBottom() {
  nextTick(() => {
    const box = messageBoxRef.value
    if (box) {
      box.scrollTop = box.scrollHeight
    }
  })
}

async function loadConversations(silent = false) {
  if (!silent) {
    conversationLoading.value = true
  }
  try {
    const { data } = await getConversations()
    conversations.value = Array.isArray(data) ? data : []
  } catch (error) {
    if (!silent) {
      ElMessage.error(error?.message ?? '会话列表加载失败')
    }
  } finally {
    conversationLoading.value = false
  }
}

async function loadMessages(silent = false) {
  if (!activeId.value) {
    return
  }
  if (!silent) {
    messageLoading.value = true
  }
  try {
    const { data } = await getMessages({ conversationId: activeId.value, limit: 50 })
    messages.value = Array.isArray(data) ? data : []
    scrollToBottom()
  } catch (error) {
    if (!silent) {
      ElMessage.error(error?.message ?? '消息加载失败')
    }
  } finally {
    messageLoading.value = false
  }
}

async function openConversation(conversation) {
  activeId.value = conversation.id
  messages.value = []
  await loadMessages()
  try {
    await markRead(conversation.id)
    conversation.unreadCount = 0
    loadConversations(true)
  } catch {
  }
}

async function sendMessage() {
  const content = draft.value.trim()
  if (!content || !activeId.value) {
    return
  }
  sending.value = true
  try {
    const { data } = await sendMessageApi({ conversationId: activeId.value, content })
    if (data) {
      messages.value.push(data)
    } else {
      await loadMessages(true)
    }
    draft.value = ''
    scrollToBottom()
    loadConversations(true)
  } catch (error) {
    ElMessage.error(error?.message ?? '发送失败')
  } finally {
    sending.value = false
  }
}

function openSingleDialog() {
  singleUserId.value = undefined
  singleVisible.value = true
}

async function confirmSingle() {
  if (!singleUserId.value) {
    ElMessage.warning('请选择用户')
    return
  }
  creatingConversation.value = true
  try {
    const { data } = await getOrCreateSingle(singleUserId.value)
    singleVisible.value = false
    await loadConversations(true)
    if (data) {
      await openConversation(data)
    }
  } catch (error) {
    ElMessage.error(error?.message ?? '创建单聊失败')
  } finally {
    creatingConversation.value = false
  }
}

function openGroupDialog() {
  groupForm.name = ''
  groupForm.memberIds = []
  groupVisible.value = true
}

async function confirmGroup() {
  if (!groupForm.name.trim() || groupForm.memberIds.length === 0) {
    ElMessage.warning('请填写群名称并选择成员')
    return
  }
  creatingConversation.value = true
  try {
    const { data } = await createGroup({ name: groupForm.name.trim(), memberIds: groupForm.memberIds })
    groupVisible.value = false
    await loadConversations(true)
    if (data) {
      await openConversation(data)
    }
  } catch (error) {
    ElMessage.error(error?.message ?? '创建群聊失败')
  } finally {
    creatingConversation.value = false
  }
}

function startPolling() {
  stopPolling()
  messageTimer = setInterval(() => {
    if (!document.hidden && activeId.value) {
      loadMessages(true)
    }
  }, 5000)
  conversationTimer = setInterval(() => {
    if (!document.hidden) {
      loadConversations(true)
    }
  }, 15000)
}

function stopPolling() {
  if (messageTimer) {
    clearInterval(messageTimer)
    messageTimer = null
  }
  if (conversationTimer) {
    clearInterval(conversationTimer)
    conversationTimer = null
  }
}

function handleVisibilityChange() {
  if (document.hidden) {
    stopPolling()
  } else {
    loadConversations(true)
    if (activeId.value) {
      loadMessages(true)
    }
    startPolling()
  }
}

onMounted(() => {
  loadUserOptions().then((options) => {
    userOptions.value = options
  })
  loadConversations()
  startPolling()
  document.addEventListener('visibilitychange', handleVisibilityChange)
})

onUnmounted(() => {
  stopPolling()
  document.removeEventListener('visibilitychange', handleVisibilityChange)
})
</script>

<style scoped>
.message-layout {
  min-height: 640px;
}

.conversation-card,
.chat-card {
  height: 680px;
}

.conversation-card :deep(.el-card__body) {
  height: calc(100% - 57px);
  overflow-y: auto;
}

.conversation-header {
  display: flex;
  align-items: center;
  gap: 8px;
}

.conversation-header__title {
  flex: 1;
  font-weight: 600;
}

.conversation-list {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.conversation-item {
  display: flex;
  justify-content: space-between;
  gap: 8px;
  padding: 10px;
  border-radius: 6px;
  cursor: pointer;
}

.conversation-item:hover {
  background: var(--el-fill-color-light);
}

.conversation-item.is-active {
  background: var(--el-color-primary-light-9);
}

.conversation-item__main {
  flex: 1;
  min-width: 0;
}

.conversation-item__name {
  display: flex;
  align-items: center;
  gap: 6px;
}

.conversation-item__title {
  font-weight: 600;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.conversation-item__last {
  margin-top: 4px;
  font-size: 13px;
  color: var(--el-text-color-secondary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.conversation-item__side {
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  gap: 6px;
}

.conversation-item__time {
  font-size: 12px;
  color: var(--el-text-color-placeholder);
  white-space: nowrap;
}

.chat-card :deep(.el-card__body) {
  height: calc(100% - 57px);
  display: flex;
  flex-direction: column;
}

.chat-header {
  display: flex;
  align-items: center;
  gap: 8px;
}

.chat-header__title {
  font-weight: 600;
}

.message-list {
  flex: 1;
  overflow-y: auto;
  padding: 12px;
  background: var(--el-fill-color-lighter);
  border-radius: 4px;
}

.message-row {
  display: flex;
  margin-bottom: 12px;
}

.message-row.is-self {
  justify-content: flex-end;
}

.message-bubble {
  max-width: 70%;
  padding: 8px 12px;
  border-radius: 8px;
  background: var(--el-bg-color);
  border: 1px solid var(--el-border-color-lighter);
}

.message-row.is-self .message-bubble {
  background: var(--el-color-primary);
  color: var(--eaio-bg-card);
  border-color: var(--el-color-primary);
}

.message-bubble__sender {
  font-size: 12px;
  color: var(--el-text-color-secondary);
  margin-bottom: 2px;
}

.message-row.is-self .message-bubble__sender {
  color: rgba(255, 255, 255, 0.8);
}

.message-bubble__content {
  white-space: pre-wrap;
  word-break: break-word;
  line-height: 1.6;
}

.message-bubble__time {
  margin-top: 4px;
  font-size: 11px;
  opacity: 0.6;
  text-align: right;
}

.message-composer {
  margin-top: 12px;
}

.message-composer__actions {
  margin-top: 8px;
  text-align: right;
}

.chat-empty {
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
}
</style>
