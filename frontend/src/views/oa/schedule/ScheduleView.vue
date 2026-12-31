<template>
  <el-card shadow="never">
    <template #header>
      <div class="oa-header">
        <span class="oa-header__title">日程管理</span>
        <el-select
          v-model="scope"
          style="width: 120px"
          @change="handleScopeChange"
        >
          <el-option
            label="我的日程"
            value="MY"
          />
          <el-option
            label="团队日程"
            value="TEAM"
          />
          <el-option
            label="组织日程"
            value="ORG"
          />
        </el-select>
        <el-radio-group
          v-model="viewMode"
          @change="handleViewChange"
        >
          <el-radio-button value="list">
            列表
          </el-radio-button>
          <el-radio-button value="calendar">
            日历
          </el-radio-button>
        </el-radio-group>
        <el-button
          v-hasPermi="[SCHEDULE_PERMISSIONS.create]"
          type="primary"
          @click="openCreate"
        >
          新建日程
        </el-button>
      </div>
    </template>

    <template v-if="viewMode === 'list'">
      <el-form
        inline
        @submit.prevent
      >
        <el-form-item label="状态">
          <el-select
            v-model="query.status"
            clearable
            placeholder="全部状态"
            style="width: 130px"
          >
            <el-option
              v-for="status in SCHEDULE_STATUSES"
              :key="status"
              :label="statusLabel(status)"
              :value="status"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="关键字">
          <el-input
            v-model="query.keyword"
            clearable
            placeholder="标题/地点"
            style="width: 200px"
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
        empty-text="暂无日程"
      >
        <el-table-column
          prop="title"
          label="主题"
          min-width="180"
          show-overflow-tooltip
        />
        <el-table-column
          label="开始时间"
          width="170"
        >
          <template #default="{ row }">{{ formatDateTime(row.startTime) }}</template>
        </el-table-column>
        <el-table-column
          label="结束时间"
          width="170"
        >
          <template #default="{ row }">{{ formatDateTime(row.endTime) }}</template>
        </el-table-column>
        <el-table-column
          prop="location"
          label="地点"
          min-width="120"
          show-overflow-tooltip
        />
        <el-table-column
          prop="ownerName"
          label="组织者"
          width="110"
        />
        <el-table-column
          label="参与者"
          min-width="160"
        >
          <template #default="{ row }">
            <span>{{ participantText(row.participants) }}</span>
          </template>
        </el-table-column>
        <el-table-column
          label="状态"
          width="90"
        >
          <template #default="{ row }">
            <el-tag
              size="small"
              :type="statusType(row.status)"
            >
              {{ statusLabel(row.status) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column
          label="操作"
          width="150"
          fixed="right"
        >
          <template #default="{ row }">
            <el-button
              v-hasPermi="[SCHEDULE_PERMISSIONS.edit]"
              link
              type="primary"
              @click="openEdit(row)"
            >
              编辑
            </el-button>
            <el-button
              v-hasPermi="[SCHEDULE_PERMISSIONS.delete]"
              link
              type="danger"
              @click="handleDelete(row)"
            >
              删除
            </el-button>
          </template>
        </el-table-column>
      </el-table>

      <el-pagination
        v-model:current-page="page.pageNum"
        v-model:page-size="page.pageSize"
        class="oa-pager"
        :total="page.total"
        :page-sizes="[10, 20, 50]"
        layout="total, sizes, prev, pager, next"
        @change="loadList"
      />
    </template>

    <template v-else>
      <div class="calendar-toolbar">
        <el-button-group>
          <el-button @click="shiftRange(-1)">
            上一{{ granularity === 'week' ? '周' : '日' }}
          </el-button>
          <el-button @click="goToday">
            今天
          </el-button>
          <el-button @click="shiftRange(1)">
            下一{{ granularity === 'week' ? '周' : '日' }}
          </el-button>
        </el-button-group>
        <span class="calendar-range">{{ rangeLabel }}</span>
        <el-radio-group
          v-model="granularity"
          @change="loadCalendar"
        >
          <el-radio-button value="day">
            日
          </el-radio-button>
          <el-radio-button value="week">
            周
          </el-radio-button>
        </el-radio-group>
      </div>

      <div
        v-loading="calendarLoading"
        class="calendar-grid"
        :class="`calendar-grid--${granularity}`"
      >
        <div
          v-for="column in dayColumns"
          :key="column.key"
          class="calendar-column"
        >
          <div class="calendar-column__header">
            <span>{{ column.label }}</span>
            <span class="calendar-column__date">{{ column.dateLabel }}</span>
          </div>
          <div class="calendar-column__body">
            <div
              v-for="event in column.events"
              :key="event.id"
              class="calendar-event"
              @click="openEdit(event)"
            >
              <div class="calendar-event__time">{{ eventTimeText(event) }}</div>
              <div class="calendar-event__title">{{ event.title }}</div>
              <div
                v-if="event.location"
                class="calendar-event__loc"
              >
                {{ event.location }}
              </div>
            </div>
            <el-empty
              v-if="column.events.length === 0"
              :image-size="48"
              description="无日程"
            />
          </div>
        </div>
      </div>
    </template>

    <el-dialog
      v-model="dialogVisible"
      :title="form.id ? '编辑日程' : '新建日程'"
      width="640px"
      @closed="handleDialogClosed"
    >
      <el-alert
        v-if="isMeetingSource"
        type="info"
        :closable="false"
        show-icon
        title="该日程由会议同步生成，仅允许修改地点与描述"
        class="schedule-tip"
      />
      <el-alert
        v-if="conflicts.length > 0"
        type="warning"
        :closable="false"
        show-icon
        class="schedule-tip"
        title="检测到时间冲突，仍可保存："
      >
        <div
          v-for="conflict in conflicts"
          :key="conflict.scheduleId"
        >
          与「{{ conflict.title }}」（{{ formatDateTime(conflict.startTime) }} - {{ formatDateTime(conflict.endTime) }}）冲突
        </div>
      </el-alert>

      <el-form
        :model="form"
        label-width="92px"
      >
        <el-form-item
          label="主题"
          required
        >
          <el-input
            v-model="form.title"
            :disabled="isMeetingSource"
          />
        </el-form-item>
        <el-row :gutter="12">
          <el-col :span="12">
            <el-form-item
              label="开始时间"
              required
            >
              <el-date-picker
                v-model="form.startTime"
                type="datetime"
                value-format="YYYY-MM-DDTHH:mm:ss.SSSZ"
                :disabled="isMeetingSource"
                style="width: 100%"
              />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item
              label="结束时间"
              required
            >
              <el-date-picker
                v-model="form.endTime"
                type="datetime"
                value-format="YYYY-MM-DDTHH:mm:ss.SSSZ"
                :disabled="isMeetingSource"
                style="width: 100%"
              />
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="全天">
          <el-switch
            v-model="form.allDay"
            :disabled="isMeetingSource"
          />
        </el-form-item>
        <el-row :gutter="12">
          <el-col :span="12">
            <el-form-item label="地点">
              <el-input v-model="form.location" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="可见性">
              <el-select
                v-model="form.visibility"
                :disabled="isMeetingSource"
                style="width: 100%"
              >
                <el-option
                  v-for="item in SCHEDULE_VISIBILITIES"
                  :key="item"
                  :label="visibilityLabel(item)"
                  :value="item"
                />
              </el-select>
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="提醒（分钟）">
          <el-select
            v-model="form.reminderMinutes"
            clearable
            :disabled="isMeetingSource"
            style="width: 200px"
          >
            <el-option
              v-for="minute in [0, 5, 15, 30, 60, 1440]"
              :key="minute"
              :label="minute === 0 ? '准时' : `${minute} 分钟前`"
              :value="minute"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="参与者">
          <el-select
            v-model="form.participantIds"
            multiple
            filterable
            collapse-tags
            :disabled="isMeetingSource"
            placeholder="选择参与人"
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
        <el-form-item label="描述">
          <el-input
            v-model="form.description"
            type="textarea"
            :rows="3"
          />
        </el-form-item>

        <el-form-item
          v-if="form.id && myParticipant"
          label="我的响应"
        >
          <el-button
            v-hasPermi="[SCHEDULE_PERMISSIONS.respond]"
            :type="myParticipant.response === 'ACCEPTED' ? 'success' : 'default'"
            @click="handleRespond('ACCEPTED')"
          >
            接受
          </el-button>
          <el-button
            v-hasPermi="[SCHEDULE_PERMISSIONS.respond]"
            :type="myParticipant.response === 'TENTATIVE' ? 'warning' : 'default'"
            @click="handleRespond('TENTATIVE')"
          >
            暂定
          </el-button>
          <el-button
            v-hasPermi="[SCHEDULE_PERMISSIONS.respond]"
            :type="myParticipant.response === 'DECLINED' ? 'danger' : 'default'"
            @click="handleRespond('DECLINED')"
          >
            拒绝
          </el-button>
          <span class="schedule-response-current">当前：{{ responseLabel(myParticipant.response) }}</span>
        </el-form-item>
      </el-form>

      <template #footer>
        <el-button @click="dialogVisible = false">
          关闭
        </el-button>
        <el-button
          v-hasPermi="[form.id ? SCHEDULE_PERMISSIONS.edit : SCHEDULE_PERMISSIONS.create]"
          type="primary"
          :loading="saving"
          @click="submitForm"
        >
          保存
        </el-button>
      </template>
    </el-dialog>
  </el-card>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'

import { authState } from '@/auth/session'
import {
  SCHEDULE_PERMISSIONS,
  SCHEDULE_STATUSES,
  SCHEDULE_VISIBILITIES,
  deleteSchedule,
  getCalendar,
  getSchedule,
  getSchedulePage,
  respondSchedule,
  saveSchedule,
} from '@/api/oa/schedule'
import { currentUserId, formatDateTime, loadUserOptions } from '../oa-utils'

const loading = ref(false)
const calendarLoading = ref(false)
const saving = ref(false)
const viewMode = ref('list')
const granularity = ref('week')
const scope = ref('MY')
const anchor = ref(new Date())
const rows = ref([])
const calendarEvents = ref([])
const userOptions = ref([])
const page = reactive({ pageNum: 1, pageSize: 10, total: 0 })
const query = reactive({ status: '', keyword: '' })

const dialogVisible = ref(false)
const conflicts = ref([])
const detailParticipants = ref([])
const form = reactive({
  id: undefined,
  title: '',
  description: '',
  startTime: '',
  endTime: '',
  allDay: false,
  location: '',
  visibility: 'TEAM',
  reminderMinutes: 15,
  participantIds: [],
  sourceType: '',
})

const currentUser = computed(() => currentUserId(authState.profile))
const isMeetingSource = computed(() => form.sourceType === 'MEETING')
const myParticipant = computed(() =>
  detailParticipants.value.find((item) => Number(item.userId) === currentUser.value),
)

const WEEKDAY_LABELS = ['一', '二', '三', '四', '五', '六', '日']

function statusLabel(status) {
  return { DRAFT: '草稿', CONFIRMED: '已确认', CANCELLED: '已取消' }[status] ?? status ?? '-'
}

function statusType(status) {
  return { DRAFT: 'info', CONFIRMED: 'success', CANCELLED: 'danger' }[status] ?? 'info'
}

function visibilityLabel(value) {
  return { PRIVATE: '私密', TEAM: '团队', ORG: '组织' }[value] ?? value
}

function responseLabel(value) {
  return { ACCEPTED: '已接受', DECLINED: '已拒绝', TENTATIVE: '暂定' }[value] ?? value ?? '未响应'
}

function participantText(participants) {
  if (!Array.isArray(participants) || participants.length === 0) {
    return '-'
  }
  return participants.map((item) => `${item.userName ?? item.userId}（${responseLabel(item.response)}）`).join('、')
}

function startOfDay(date) {
  const value = new Date(date)
  value.setHours(0, 0, 0, 0)
  return value
}

function addDays(date, days) {
  const value = new Date(date)
  value.setDate(value.getDate() + days)
  return value
}

function mondayOf(date) {
  const value = startOfDay(date)
  const offset = (value.getDay() + 6) % 7
  return addDays(value, -offset)
}

function dayKey(date) {
  return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`
}

function rangeBounds() {
  if (granularity.value === 'day') {
    const start = startOfDay(anchor.value)
    return { start, end: addDays(start, 1) }
  }
  const start = mondayOf(anchor.value)
  return { start, end: addDays(start, 7) }
}

const rangeLabel = computed(() => {
  const { start, end } = rangeBounds()
  const endExclusive = addDays(end, -1)
  return `${dayKey(start)} ~ ${dayKey(endExclusive)}`
})

const dayColumns = computed(() => {
  const { start, end } = rangeBounds()
  const days = []
  const cursor = new Date(start)
  while (cursor < end) {
    const key = dayKey(cursor)
    days.push({
      key,
      label: `周${WEEKDAY_LABELS[(cursor.getDay() + 6) % 7]}`,
      dateLabel: `${cursor.getMonth() + 1}/${cursor.getDate()}`,
      events: calendarEvents.value
        .filter((event) => dayKey(new Date(event.startTime)) === key)
        .sort((a, b) => new Date(a.startTime) - new Date(b.startTime)),
    })
    cursor.setDate(cursor.getDate() + 1)
  }
  return days
})

function eventTimeText(event) {
  const start = new Date(event.startTime)
  const end = new Date(event.endTime)
  const pad = (value) => String(value.getHours()).padStart(2, '0')
  return `${pad(start)}:${String(start.getMinutes()).padStart(2, '0')} - ${pad(end)}:${String(end.getMinutes()).padStart(2, '0')}`
}

async function loadList() {
  loading.value = true
  try {
    const { data } = await getSchedulePage({
      scope: scope.value,
      status: query.status || undefined,
      keyword: query.keyword || undefined,
      pageNum: page.pageNum,
      pageSize: page.pageSize,
    })
    rows.value = data?.records ?? []
    page.total = data?.total ?? 0
  } catch (error) {
    rows.value = []
    page.total = 0
    ElMessage.error(error?.message ?? '日程加载失败')
  } finally {
    loading.value = false
  }
}

async function loadCalendar() {
  calendarLoading.value = true
  try {
    const { start, end } = rangeBounds()
    const { data } = await getCalendar({
      start: start.toISOString(),
      end: end.toISOString(),
      scope: scope.value,
    })
    calendarEvents.value = Array.isArray(data) ? data : []
  } catch (error) {
    calendarEvents.value = []
    ElMessage.error(error?.message ?? '日历加载失败')
  } finally {
    calendarLoading.value = false
  }
}

function handleQuery() {
  page.pageNum = 1
  loadList()
}

function handleReset() {
  query.status = ''
  query.keyword = ''
  page.pageNum = 1
  loadList()
}

function handleScopeChange() {
  if (viewMode.value === 'list') {
    handleQuery()
  } else {
    loadCalendar()
  }
}

function handleViewChange(mode) {
  if (mode === 'calendar' && calendarEvents.value.length === 0) {
    loadCalendar()
  }
}

function shiftRange(delta) {
  anchor.value = addDays(anchor.value, delta * (granularity.value === 'week' ? 7 : 1))
  loadCalendar()
}

function goToday() {
  anchor.value = new Date()
  loadCalendar()
}

function resetForm() {
  Object.assign(form, {
    id: undefined,
    title: '',
    description: '',
    startTime: '',
    endTime: '',
    allDay: false,
    location: '',
    visibility: 'TEAM',
    reminderMinutes: 15,
    participantIds: [],
    sourceType: '',
  })
  conflicts.value = []
  detailParticipants.value = []
}

function openCreate() {
  resetForm()
  const start = new Date()
  start.setMinutes(0, 0, 0)
  start.setHours(start.getHours() + 1)
  const end = new Date(start.getTime() + 60 * 60 * 1000)
  form.startTime = start.toISOString()
  form.endTime = end.toISOString()
  dialogVisible.value = true
}

async function openEdit(row) {
  resetForm()
  try {
    const { data } = await getSchedule(row.id)
    Object.assign(form, {
      id: data.id,
      title: data.title ?? '',
      description: data.description ?? '',
      startTime: data.startTime ?? '',
      endTime: data.endTime ?? '',
      allDay: Boolean(data.allDay),
      location: data.location ?? '',
      visibility: data.visibility ?? 'TEAM',
      reminderMinutes: data.reminderMinutes ?? undefined,
      participantIds: (data.participants ?? []).map((item) => item.userId),
      sourceType: data.sourceType ?? '',
    })
    detailParticipants.value = data.participants ?? []
    conflicts.value = data.conflicts ?? []
    dialogVisible.value = true
  } catch (error) {
    ElMessage.error(error?.message ?? '日程详情加载失败')
  }
}

async function submitForm() {
  if (!form.title || !form.startTime || !form.endTime) {
    ElMessage.warning('请填写主题与起止时间')
    return
  }
  saving.value = true
  try {
    const payload = {
      id: form.id,
      title: form.title,
      description: form.description || undefined,
      startTime: form.startTime,
      endTime: form.endTime,
      allDay: form.allDay,
      location: form.location || undefined,
      visibility: form.visibility,
      reminderMinutes: form.reminderMinutes ?? undefined,
      participantIds: form.participantIds,
    }
    if (isMeetingSource.value) {
      payload.title = undefined
      payload.startTime = undefined
      payload.endTime = undefined
      payload.allDay = undefined
      payload.visibility = undefined
      payload.reminderMinutes = undefined
      payload.participantIds = undefined
    }
    const { data } = await saveSchedule(payload)
    conflicts.value = data?.conflicts ?? []
    if (conflicts.value.length > 0) {
      ElMessageBox.alert(
        conflicts.value.map((item) => `与「${item.title}」时间冲突`).join('<br/>'),
        '日程已保存，但存在时间冲突',
        { dangerouslyUseHTMLString: true, type: 'warning' },
      )
    } else {
      ElMessage.success('日程已保存')
    }
    dialogVisible.value = false
    refreshCurrent()
  } catch (error) {
    ElMessage.error(error?.message ?? '保存失败')
  } finally {
    saving.value = false
  }
}

async function handleDelete(row) {
  try {
    await ElMessageBox.confirm(`确认删除日程「${row.title}」？`, '删除日程', { type: 'warning' })
  } catch {
    return
  }
  try {
    await deleteSchedule(row.id)
    ElMessage.success('日程已删除')
    refreshCurrent()
  } catch (error) {
    ElMessage.error(error?.message ?? '删除失败')
  }
}

async function handleRespond(response) {
  if (!form.id) {
    return
  }
  try {
    await respondSchedule({ scheduleId: form.id, response })
    ElMessage.success('响应已提交')
    const { data } = await getSchedule(form.id)
    detailParticipants.value = data.participants ?? []
    refreshCurrent()
  } catch (error) {
    ElMessage.error(error?.message ?? '响应失败')
  }
}

function refreshCurrent() {
  if (viewMode.value === 'list') {
    loadList()
  } else {
    loadCalendar()
  }
}

function handleDialogClosed() {
  resetForm()
}

onMounted(() => {
  loadUserOptions().then((options) => {
    userOptions.value = options
  })
  loadList()
})
</script>

<style scoped>
.oa-header {
  display: flex;
  align-items: center;
  gap: 12px;
}

.oa-header__title {
  flex: 1;
  font-weight: 600;
}

.oa-pager {
  margin-top: 12px;
  justify-content: flex-end;
}

.calendar-toolbar {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 12px;
}

.calendar-range {
  flex: 1;
  font-weight: 600;
}

.calendar-grid {
  display: grid;
  gap: 8px;
  min-height: 420px;
}

.calendar-grid--day {
  grid-template-columns: 1fr;
}

.calendar-grid--week {
  grid-template-columns: repeat(7, 1fr);
}

.calendar-column {
  border: 1px solid var(--el-border-color-light);
  border-radius: 4px;
  display: flex;
  flex-direction: column;
  min-height: 360px;
}

.calendar-column__header {
  padding: 8px;
  border-bottom: 1px solid var(--el-border-color-lighter);
  display: flex;
  justify-content: space-between;
  font-size: 13px;
  color: var(--el-text-color-secondary);
}

.calendar-column__body {
  padding: 6px;
  flex: 1;
}

.calendar-event {
  padding: 6px 8px;
  margin-bottom: 6px;
  border-left: 3px solid var(--el-color-primary);
  background: var(--el-color-primary-light-9);
  border-radius: 3px;
  cursor: pointer;
  font-size: 12px;
}

.calendar-event__time {
  color: var(--el-text-color-secondary);
}

.calendar-event__title {
  font-weight: 600;
  margin: 2px 0;
}

.calendar-event__loc {
  color: var(--el-text-color-secondary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.schedule-tip {
  margin-bottom: 12px;
}

.schedule-response-current {
  margin-left: 8px;
  color: var(--el-text-color-secondary);
  font-size: 13px;
}
</style>
