<template>
  <div
    v-loading="loading"
    class="workbench"
  >
    <el-alert
      v-for="item in degraded"
      :key="item.section"
      class="workbench__degraded"
      type="warning"
      :closable="false"
      show-icon
      :title="`${sectionLabel(item.section)}暂不可用（${item.errorCode}）`"
      :description="item.message"
    >
      <template #default>
        <el-button
          size="small"
          @click="load"
        >
          重试
        </el-button>
      </template>
    </el-alert>

    <el-row :gutter="16">
      <el-col
        :xs="24"
        :md="8"
      >
        <el-card shadow="never">
          <template #header>
            <span>个人信息</span>
          </template>
          <el-descriptions
            v-if="profile"
            :column="1"
            size="small"
          >
            <el-descriptions-item label="账号">{{ profile.username }}</el-descriptions-item>
            <el-descriptions-item label="姓名">{{ profile.nickname || '-' }}</el-descriptions-item>
            <el-descriptions-item label="主组织">{{ profile.orgName || '-' }}</el-descriptions-item>
            <el-descriptions-item label="邮箱">{{ profile.email || '-' }}</el-descriptions-item>
            <el-descriptions-item label="手机">{{ profile.mobile || '-' }}</el-descriptions-item>
            <el-descriptions-item label="最近登录">{{ formatInstant(profile.lastLoginAt) || '-' }}</el-descriptions-item>
          </el-descriptions>
          <el-empty
            v-else
            description="个人信息暂不可用"
            :image-size="60"
          />
        </el-card>
      </el-col>

      <el-col
        :xs="24"
        :md="16"
      >
        <el-card shadow="never">
          <template #header>
            <div class="workbench__header">
              <span>快捷入口</span>
              <el-button
                v-hasPermi="[QUICK_ENTRY_PERMISSION]"
                type="primary"
                link
                @click="openEditor"
              >
                管理快捷入口
              </el-button>
            </div>
          </template>
          <div class="workbench__entries">
            <el-button
              v-for="entry in quickEntries"
              :key="entry.id"
              class="workbench__entry"
              @click="openRoute(entry.route)"
            >
              {{ entry.name }}
            </el-button>
            <el-empty
              v-if="quickEntries.length === 0"
              description="暂无快捷入口"
              :image-size="60"
            />
          </div>
        </el-card>
      </el-col>
    </el-row>

    <el-row
      :gutter="16"
      class="workbench__row"
    >
      <el-col
        :xs="24"
        :md="8"
      >
        <el-card shadow="never">
          <template #header>
            <div class="workbench__header">
              <span>待办</span>
              <el-button
                v-hasPermi="['oa:todo:list']"
                type="primary"
                link
                @click="openRoute('/oa/todo')"
              >
                更多
              </el-button>
            </div>
          </template>
          <div class="workbench__counts">
            <el-tag
              v-for="count in todoCounts"
              :key="count.sourceType"
              type="info"
            >
              {{ sourceLabel(count.sourceType) }} {{ count.count }}
            </el-tag>
          </div>
          <div
            v-for="todo in todoPreview"
            :key="todo.id"
            class="workbench__item"
          >
            <el-button
              link
              @click="openRoute('/oa/todo')"
            >
              {{ todo.title }}
            </el-button>
          </div>
          <el-empty
            v-if="todoPreview.length === 0"
            description="暂无待办"
            :image-size="60"
          />
        </el-card>
      </el-col>

      <el-col
        :xs="24"
        :md="8"
      >
        <el-card shadow="never">
          <template #header>
            <div class="workbench__header">
              <span>公告（未读 {{ unreadNoticeCount }}）</span>
              <el-button
                v-hasPermi="['platform:notice:list']"
                type="primary"
                link
                @click="openRoute('/platform/notice')"
              >
                更多
              </el-button>
            </div>
          </template>
          <div
            v-for="notice in recentNotices"
            :key="notice.id"
            class="workbench__item"
          >
            <el-button
              link
              @click="openRoute('/platform/notice')"
            >
              {{ notice.title }}
            </el-button>
          </div>
          <el-empty
            v-if="recentNotices.length === 0"
            description="暂无未读公告"
            :image-size="60"
          />
        </el-card>
      </el-col>

      <el-col
        :xs="24"
        :md="8"
      >
        <el-card shadow="never">
          <template #header>
            <div class="workbench__header">
              <span>消息（未读 {{ unreadMessageCount }}）</span>
              <el-button
                v-hasPermi="['portal:message:list']"
                type="primary"
                link
                @click="openRoute('/oa/message')"
              >
                更多
              </el-button>
            </div>
          </template>
          <div
            v-for="message in recentMessages"
            :key="message.id"
            class="workbench__item"
          >
            <el-button
              link
              @click="openRoute('/oa/message')"
            >
              {{ message.title }}
            </el-button>
          </div>
          <el-empty
            v-if="recentMessages.length === 0"
            description="暂无未读消息"
            :image-size="60"
          />
        </el-card>
      </el-col>
    </el-row>

    <el-dialog
      v-model="editorVisible"
      title="管理快捷入口"
      width="860px"
    >
      <el-table :data="drafts">
        <el-table-column
          label="名称"
          width="160"
        >
          <template #default="{ row }">
            <el-input v-model="row.name" />
          </template>
        </el-table-column>
        <el-table-column
          label="图标"
          width="120"
        >
          <template #default="{ row }">
            <el-input v-model="row.icon" />
          </template>
        </el-table-column>
        <el-table-column label="站内路径">
          <template #default="{ row }">
            <el-input v-model="row.route" />
          </template>
        </el-table-column>
        <el-table-column
          label="权限码"
          width="180"
        >
          <template #default="{ row }">
            <el-input v-model="row.permission" />
          </template>
        </el-table-column>
        <el-table-column
          label="操作"
          width="150"
        >
          <template #default="{ $index }">
            <el-button
              link
              :disabled="$index === 0"
              @click="moveDraft($index, -1)"
            >
              上移
            </el-button>
            <el-button
              link
              :disabled="$index === drafts.length - 1"
              @click="moveDraft($index, 1)"
            >
              下移
            </el-button>
            <el-button
              link
              type="danger"
              @click="drafts.splice($index, 1)"
            >
              删除
            </el-button>
          </template>
        </el-table-column>
      </el-table>
      <template #footer>
        <el-button
          :disabled="drafts.length >= QUICK_ENTRY_MAX_COUNT"
          @click="addDraft"
        >
          新增入口
        </el-button>
        <el-button @click="editorVisible = false">
          取消
        </el-button>
        <el-button
          type="primary"
          :loading="saving"
          @click="saveDrafts"
        >
          保存
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'

import {
  QUICK_ENTRY_PERMISSION,
  getWorkbench,
  saveQuickEntries,
} from '@/api/portal/workbench'
import { hasPermission } from '@/auth/session'
import {
  QUICK_ENTRY_MAX_COUNT,
  formatInstant,
  normalizeQuickEntryDraft,
  sectionLabel,
  visibleQuickEntries,
} from './workbench-utils'

const router = useRouter()
const loading = ref(false)
const saving = ref(false)
const editorVisible = ref(false)
const data = ref({})
const drafts = ref([])

const profile = computed(() => data.value.profile ?? null)
const degraded = computed(() => data.value.degradedSections ?? [])
const todoCounts = computed(() => data.value.todoCounts ?? [])
const todoPreview = computed(() => data.value.todoPreview ?? [])
const unreadNoticeCount = computed(() => data.value.unreadNoticeCount ?? 0)
const recentNotices = computed(() => data.value.recentNotices ?? [])
const unreadMessageCount = computed(() => data.value.unreadMessageCount ?? 0)
const recentMessages = computed(() => data.value.recentMessages ?? [])
const quickEntries = computed(() =>
  visibleQuickEntries(data.value.quickEntries, (code) => hasPermission(code)))

const SOURCE_LABELS = Object.freeze({
  SCHEDULE: '日程',
  MEETING: '会议',
  DOC: '文档',
  KNOWLEDGE: '知识库',
  PORTAL_HANDOVER: '交接待办',
  EXTERNAL: '外部',
  APPROVAL: '审批',
})

function sourceLabel(sourceType) {
  return SOURCE_LABELS[sourceType] ?? sourceType
}

function openRoute(route) {
  if (route) {
    router.push(route)
  }
}

async function load() {
  loading.value = true
  try {
    data.value = await getWorkbench()
  } catch (error) {
    ElMessage.error(error?.message ?? '工作台加载失败')
  } finally {
    loading.value = false
  }
}

function openEditor() {
  drafts.value = (data.value.quickEntries ?? []).map((entry) => ({ ...entry }))
  editorVisible.value = true
}

function addDraft() {
  drafts.value.push({ name: '', icon: '', route: '', permission: '' })
}

function moveDraft(index, offset) {
  const target = index + offset
  const copy = [...drafts.value]
  const [item] = copy.splice(index, 1)
  copy.splice(target, 0, item)
  drafts.value = copy
}

async function saveDrafts() {
  saving.value = true
  try {
    await saveQuickEntries(normalizeQuickEntryDraft(drafts.value))
    ElMessage.success('快捷入口已保存')
    editorVisible.value = false
    await load()
  } catch (error) {
    ElMessage.error(error?.message ?? '快捷入口保存失败')
  } finally {
    saving.value = false
  }
}

onMounted(load)
</script>

<style scoped>
.workbench__degraded {
  margin-bottom: 16px;
}

.workbench__row {
  margin-top: 16px;
}

.workbench__header {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.workbench__entries {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
}

.workbench__entry {
  min-width: 112px;
}

.workbench__counts {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: 12px;
}

.workbench__item {
  padding: 4px 0;
}
</style>
