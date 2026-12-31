<template>
  <el-card shadow="never">
    <template #header>
      <div class="oa-header">
        <span class="oa-header__title">会议管理</span>
        <el-button
          v-hasPermi="[MEETING_PERMISSIONS.book]"
          type="primary"
          @click="openBook"
        >
          预定会议
        </el-button>
      </div>
    </template>

    <el-tabs v-model="activeTab">
      <el-tab-pane
        label="会议预定"
        name="booking"
      >
        <el-form
          inline
          @submit.prevent
        >
          <el-form-item label="范围">
            <el-select
              v-model="bookingQuery.scope"
              style="width: 140px"
            >
              <el-option
                label="我组织的"
                value="ORGANIZED"
              />
              <el-option
                label="我参与的"
                value="PARTICIPATED"
              />
              <el-option
                label="全部"
                value="ALL"
              />
            </el-select>
          </el-form-item>
          <el-form-item label="状态">
            <el-select
              v-model="bookingQuery.status"
              clearable
              placeholder="全部"
              style="width: 130px"
            >
              <el-option
                v-for="status in BOOKING_STATUSES"
                :key="status"
                :label="bookingStatusLabel(status)"
                :value="status"
              />
            </el-select>
          </el-form-item>
          <el-form-item label="关键字">
            <el-input
              v-model="bookingQuery.keyword"
              clearable
              placeholder="主题/会议室"
              style="width: 200px"
              @keyup.enter="handleBookingQuery"
            />
          </el-form-item>
          <el-form-item>
            <el-button
              type="primary"
              :loading="bookingLoading"
              @click="handleBookingQuery"
            >
              查询
            </el-button>
            <el-button
              :disabled="bookingLoading"
              @click="resetBookingQuery"
            >
              重置
            </el-button>
          </el-form-item>
        </el-form>

        <el-table
          v-loading="bookingLoading"
          :data="bookingRows"
          border
          empty-text="暂无会议预定"
        >
          <el-table-column
            prop="title"
            label="会议主题"
            min-width="180"
            show-overflow-tooltip
          />
          <el-table-column
            prop="roomName"
            label="会议室"
            width="130"
          />
          <el-table-column
            prop="organizerName"
            label="组织者"
            width="110"
          />
          <el-table-column
            label="开始"
            width="170"
          >
            <template #default="{ row }">{{ formatDateTime(row.startTime) }}</template>
          </el-table-column>
          <el-table-column
            label="结束"
            width="170"
          >
            <template #default="{ row }">{{ formatDateTime(row.endTime) }}</template>
          </el-table-column>
          <el-table-column
            label="参会人"
            min-width="150"
          >
            <template #default="{ row }">{{ attendeeText(row) }}</template>
          </el-table-column>
          <el-table-column
            label="状态"
            width="90"
          >
            <template #default="{ row }">
              <el-tag
                size="small"
                :type="bookingStatusType(row.status)"
              >
                {{ bookingStatusLabel(row.status) }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column
            label="纪要"
            width="80"
          >
            <template #default="{ row }">
              <el-tag
                v-if="row.hasMinutes"
                size="small"
                type="success"
              >
                有
              </el-tag>
              <span v-else>-</span>
            </template>
          </el-table-column>
          <el-table-column
            label="操作"
            width="170"
            fixed="right"
          >
            <template #default="{ row }">
              <el-button
                link
                type="primary"
                @click="openDetail(row)"
              >
                详情/纪要
              </el-button>
              <el-button
                v-hasPermi="[MEETING_PERMISSIONS.cancel]"
                link
                type="danger"
                :disabled="row.status === 'CANCELLED'"
                @click="handleCancelBooking(row)"
              >
                取消
              </el-button>
            </template>
          </el-table-column>
        </el-table>

        <el-pagination
          v-model:current-page="bookingPage.pageNum"
          v-model:page-size="bookingPage.pageSize"
          class="oa-pager"
          :total="bookingPage.total"
          :page-sizes="[10, 20, 50]"
          layout="total, sizes, prev, pager, next"
          @change="loadBookings"
        />
      </el-tab-pane>

      <el-tab-pane
        label="会议室管理"
        name="room"
      >
        <div class="room-toolbar">
          <el-input
            v-model="roomQuery.keyword"
            clearable
            placeholder="编码/名称/位置"
            style="width: 220px"
            @keyup.enter="handleRoomQuery"
          />
          <el-button
            type="primary"
            :loading="roomLoading"
            @click="handleRoomQuery"
          >
            查询
          </el-button>
          <el-button
            v-hasPermi="[MEETING_PERMISSIONS.roomCreate]"
            type="success"
            @click="openRoomCreate"
          >
            新增会议室
          </el-button>
        </div>

        <el-table
          v-loading="roomLoading"
          :data="roomRows"
          border
          empty-text="暂无会议室"
        >
          <el-table-column
            prop="code"
            label="编码"
            width="120"
          />
          <el-table-column
            prop="name"
            label="名称"
            min-width="150"
          />
          <el-table-column
            prop="capacity"
            label="容量"
            width="90"
          />
          <el-table-column
            prop="location"
            label="位置"
            min-width="140"
            show-overflow-tooltip
          />
          <el-table-column
            prop="equipment"
            label="设备"
            min-width="140"
            show-overflow-tooltip
          />
          <el-table-column
            label="状态"
            width="90"
          >
            <template #default="{ row }">
              <el-tag
                size="small"
                :type="row.status === 'ENABLED' ? 'success' : 'info'"
              >
                {{ row.status === 'ENABLED' ? '启用' : '停用' }}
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
                v-hasPermi="[MEETING_PERMISSIONS.roomEdit]"
                link
                type="primary"
                @click="openRoomEdit(row)"
              >
                编辑
              </el-button>
              <el-button
                v-hasPermi="[MEETING_PERMISSIONS.roomDelete]"
                link
                type="danger"
                @click="handleDeleteRoom(row)"
              >
                删除
              </el-button>
            </template>
          </el-table-column>
        </el-table>

        <el-pagination
          v-model:current-page="roomPage.pageNum"
          v-model:page-size="roomPage.pageSize"
          class="oa-pager"
          :total="roomPage.total"
          :page-sizes="[10, 20, 50]"
          layout="total, sizes, prev, pager, next"
          @change="loadRooms"
        />
      </el-tab-pane>
    </el-tabs>

    <el-dialog
      v-model="bookVisible"
      title="预定会议"
      width="680px"
    >
      <el-form
        :model="bookForm"
        label-width="92px"
      >
        <el-form-item
          label="会议室"
          required
        >
          <el-select
            v-model="bookForm.roomId"
            filterable
            placeholder="选择会议室"
            style="width: 100%"
          >
            <el-option
              v-for="room in roomOptions"
              :key="room.id"
              :label="`${room.name}（${room.code}）`"
              :value="room.id"
            />
          </el-select>
        </el-form-item>
        <el-form-item
          label="会议主题"
          required
        >
          <el-input v-model="bookForm.title" />
        </el-form-item>
        <el-row :gutter="12">
          <el-col :span="12">
            <el-form-item
              label="开始时间"
              required
            >
              <el-date-picker
                v-model="bookForm.startTime"
                type="datetime"
                value-format="YYYY-MM-DDTHH:mm:ss.SSSZ"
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
                v-model="bookForm.endTime"
                type="datetime"
                value-format="YYYY-MM-DDTHH:mm:ss.SSSZ"
                style="width: 100%"
              />
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="参会人">
          <el-select
            v-model="bookForm.attendeeIds"
            multiple
            filterable
            collapse-tags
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
        <el-form-item label="备注">
          <el-input
            v-model="bookForm.remark"
            type="textarea"
            :rows="2"
          />
        </el-form-item>

        <el-form-item label="当日时间线">
          <div class="timeline">
            <el-date-picker
              v-model="timelineDate"
              type="date"
              value-format="YYYY-MM-DD"
              placeholder="选择日期"
              @change="loadTimeline"
            />
            <el-button
              :loading="timelineLoading"
              @click="loadTimeline"
            >
              刷新
            </el-button>
            <div
              v-loading="timelineLoading"
              class="timeline__slots"
            >
              <div
                v-for="slot in timelineSlots"
                :key="`${slot.startTime}-${slot.endTime}`"
                :class="['timeline-slot', { 'is-booked': slot.booked }]"
                @click="pickSlot(slot)"
              >
                <span>{{ slotTimeText(slot.startTime) }} - {{ slotTimeText(slot.endTime) }}</span>
                <span>{{ slot.booked ? slot.title ?? '已预定' : '可预定' }}</span>
              </div>
              <el-empty
                v-if="timelineSlots.length === 0"
                :image-size="40"
                description="暂无时间线"
              />
            </div>
          </div>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="bookVisible = false">
          取消
        </el-button>
        <el-button
          v-hasPermi="[MEETING_PERMISSIONS.book]"
          type="primary"
          :loading="booking"
          @click="submitBook"
        >
          确认预定
        </el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-model="detailVisible"
      title="会议详情与纪要"
      width="720px"
    >
      <el-descriptions
        v-if="detail"
        :column="2"
        border
      >
        <el-descriptions-item label="主题">{{ detail.title }}</el-descriptions-item>
        <el-descriptions-item label="会议室">{{ detail.roomName }}</el-descriptions-item>
        <el-descriptions-item label="组织者">{{ detail.organizerName }}</el-descriptions-item>
        <el-descriptions-item label="状态">{{ bookingStatusLabel(detail.status) }}</el-descriptions-item>
        <el-descriptions-item label="开始">{{ formatDateTime(detail.startTime) }}</el-descriptions-item>
        <el-descriptions-item label="结束">{{ formatDateTime(detail.endTime) }}</el-descriptions-item>
        <el-descriptions-item
          label="参会人"
          :span="2"
        >
          {{ attendeeText(detail) }}
        </el-descriptions-item>
        <el-descriptions-item
          label="备注"
          :span="2"
        >
          {{ detail.remark || '-' }}
        </el-descriptions-item>
      </el-descriptions>

      <div class="minutes">
        <div class="minutes__header">
          <span class="minutes__title">会议纪要</span>
          <template v-if="minutes && minutes.status === 'PUBLISHED'">
            <el-tag type="success">已发布{{ minutes.publishedAt ? ` · ${formatDateTime(minutes.publishedAt)}` : '' }}</el-tag>
          </template>
          <el-button
            v-else
            v-hasPermi="[MEETING_PERMISSIONS.minutes]"
            size="small"
            @click="startEditMinutes"
          >
            {{ minutesEditing ? '编辑中' : '编辑纪要' }}
          </el-button>
        </div>

        <el-input
          v-model="minutesForm.content"
          type="textarea"
          :rows="5"
          :disabled="!minutesEditing"
          placeholder="会议纪要正文"
        />

        <div class="minutes__actions">
          <div
            v-for="(item, index) in minutesForm.actionItems"
            :key="index"
            class="action-item"
          >
            <el-input
              v-model="item.content"
              :disabled="!minutesEditing"
              placeholder="待办内容"
            />
            <el-input-number
              v-model="item.assigneeId"
              :min="1"
              :controls="false"
              :disabled="!minutesEditing"
              placeholder="负责人 ID"
            />
            <el-date-picker
              v-model="item.dueDate"
              type="date"
              value-format="YYYY-MM-DD"
              :disabled="!minutesEditing"
              placeholder="截止日期"
            />
            <el-button
              v-if="minutesEditing"
              link
              type="danger"
              @click="removeActionItem(index)"
            >
              删除
            </el-button>
          </div>
          <el-button
            v-if="minutesEditing"
            size="small"
            @click="addActionItem"
          >
            添加待办
          </el-button>
        </div>

        <div
          v-if="minutesEditing && minutes && minutes.status !== 'PUBLISHED'"
          class="minutes__footer"
        >
          <el-button
            v-hasPermi="[MEETING_PERMISSIONS.minutes]"
            :loading="minutesSaving"
            @click="submitMinutes(false)"
          >
            保存草稿
          </el-button>
          <el-button
            v-hasPermi="[MEETING_PERMISSIONS.minutes]"
            type="primary"
            :loading="minutesPublishing"
            @click="submitMinutes(true)"
          >
            保存并发布
          </el-button>
        </div>
      </div>
    </el-dialog>

    <el-dialog
      v-model="roomVisible"
      :title="roomForm.id ? '编辑会议室' : '新增会议室'"
      width="560px"
    >
      <el-form
        :model="roomForm"
        label-width="92px"
      >
        <el-row :gutter="12">
          <el-col :span="12">
            <el-form-item
              label="编码"
              required
            >
              <el-input v-model="roomForm.code" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item
              label="名称"
              required
            >
              <el-input v-model="roomForm.name" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="12">
          <el-col :span="12">
            <el-form-item label="组织 ID">
              <el-input-number
                v-model="roomForm.orgId"
                :min="1"
                :controls="false"
                style="width: 100%"
              />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="容量">
              <el-input-number
                v-model="roomForm.capacity"
                :min="1"
                :controls="false"
                style="width: 100%"
              />
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="位置">
          <el-input v-model="roomForm.location" />
        </el-form-item>
        <el-form-item label="设备">
          <el-input
            v-model="roomForm.equipment"
            placeholder="投影/视频会议/白板"
          />
        </el-form-item>
        <el-form-item label="状态">
          <el-select
            v-model="roomForm.status"
            style="width: 100%"
          >
            <el-option
              label="启用"
              value="ENABLED"
            />
            <el-option
              label="停用"
              value="DISABLED"
            />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="roomVisible = false">
          取消
        </el-button>
        <el-button
          v-hasPermi="[roomForm.id ? MEETING_PERMISSIONS.roomEdit : MEETING_PERMISSIONS.roomCreate]"
          type="primary"
          :loading="roomSaving"
          @click="submitRoom"
        >
          保存
        </el-button>
      </template>
    </el-dialog>
  </el-card>
</template>

<script setup>
import { onMounted, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'

import {
  BOOKING_STATUSES,
  MEETING_PERMISSIONS,
  bookMeeting,
  cancelMeeting,
  deleteRoom,
  getMeeting,
  getMeetingPage,
  getMeetingTimeline,
  getMinutes,
  getRoomPage,
  publishMinutes,
  saveMinutes,
  saveRoom,
} from '@/api/oa/meeting'
import { formatDateTime, loadUserOptions } from '../oa-utils'

const activeTab = ref('booking')
const userOptions = ref([])

const bookingLoading = ref(false)
const bookingRows = ref([])
const bookingPage = reactive({ pageNum: 1, pageSize: 10, total: 0 })
const bookingQuery = reactive({ scope: 'ALL', status: '', keyword: '' })

const roomLoading = ref(false)
const roomRows = ref([])
const roomOptions = ref([])
const roomPage = reactive({ pageNum: 1, pageSize: 10, total: 0 })
const roomQuery = reactive({ keyword: '' })

const bookVisible = ref(false)
const booking = ref(false)
const bookForm = reactive({
  roomId: undefined,
  title: '',
  startTime: '',
  endTime: '',
  attendeeIds: [],
  remark: '',
})
const timelineDate = ref('')
const timelineLoading = ref(false)
const timelineSlots = ref([])

const detailVisible = ref(false)
const detail = ref(null)
const minutes = ref(null)
const minutesEditing = ref(false)
const minutesSaving = ref(false)
const minutesPublishing = ref(false)
const minutesForm = reactive({ content: '', actionItems: [] })

const roomVisible = ref(false)
const roomSaving = ref(false)
const roomForm = reactive({
  id: undefined,
  code: '',
  name: '',
  orgId: undefined,
  capacity: undefined,
  location: '',
  equipment: '',
  status: 'ENABLED',
})

function bookingStatusLabel(status) {
  return { BOOKED: '已预定', CANCELLED: '已取消', FINISHED: '已结束' }[status] ?? status ?? '-'
}

function bookingStatusType(status) {
  return { BOOKED: 'primary', CANCELLED: 'info', FINISHED: 'success' }[status] ?? 'info'
}

function attendeeText(row) {
  const attendees = row?.attendees
  if (Array.isArray(attendees) && attendees.length > 0) {
    return attendees.map((item) => item.name ?? item.id).join('、')
  }
  const ids = row?.attendeeIds
  return Array.isArray(ids) && ids.length > 0 ? ids.join('、') : '-'
}

function slotTimeText(value) {
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) {
    return ''
  }
  return `${String(date.getHours()).padStart(2, '0')}:${String(date.getMinutes()).padStart(2, '0')}`
}

async function loadBookings() {
  bookingLoading.value = true
  try {
    const { data } = await getMeetingPage({
      scope: bookingQuery.scope || undefined,
      status: bookingQuery.status || undefined,
      keyword: bookingQuery.keyword || undefined,
      pageNum: bookingPage.pageNum,
      pageSize: bookingPage.pageSize,
    })
    bookingRows.value = data?.records ?? []
    bookingPage.total = data?.total ?? 0
  } catch (error) {
    bookingRows.value = []
    bookingPage.total = 0
    ElMessage.error(error?.message ?? '会议列表加载失败')
  } finally {
    bookingLoading.value = false
  }
}

function handleBookingQuery() {
  bookingPage.pageNum = 1
  loadBookings()
}

function resetBookingQuery() {
  bookingQuery.scope = 'ALL'
  bookingQuery.status = ''
  bookingQuery.keyword = ''
  bookingPage.pageNum = 1
  loadBookings()
}

async function loadRooms() {
  roomLoading.value = true
  try {
    const { data } = await getRoomPage({
      keyword: roomQuery.keyword || undefined,
      pageNum: roomPage.pageNum,
      pageSize: roomPage.pageSize,
    })
    roomRows.value = data?.records ?? []
    roomPage.total = data?.total ?? 0
  } catch (error) {
    roomRows.value = []
    ElMessage.error(error?.message ?? '会议室加载失败')
  } finally {
    roomLoading.value = false
  }
}

async function loadRoomOptions() {
  try {
    const { data } = await getRoomPage({ pageNum: 1, pageSize: 200, status: 'ENABLED' })
    roomOptions.value = data?.records ?? []
  } catch {
    roomOptions.value = []
  }
}

function handleRoomQuery() {
  roomPage.pageNum = 1
  loadRooms()
}

function todayText() {
  const now = new Date()
  return `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}-${String(now.getDate()).padStart(2, '0')}`
}

function openBook() {
  Object.assign(bookForm, {
    roomId: undefined,
    title: '',
    startTime: '',
    endTime: '',
    attendeeIds: [],
    remark: '',
  })
  const start = new Date()
  start.setMinutes(0, 0, 0)
  start.setHours(start.getHours() + 1)
  const end = new Date(start.getTime() + 60 * 60 * 1000)
  bookForm.startTime = start.toISOString()
  bookForm.endTime = end.toISOString()
  timelineDate.value = todayText()
  timelineSlots.value = []
  bookVisible.value = true
  loadRoomOptions()
}

async function loadTimeline() {
  if (!bookForm.roomId || !timelineDate.value) {
    timelineSlots.value = []
    return
  }
  timelineLoading.value = true
  try {
    const { data } = await getMeetingTimeline({ roomId: bookForm.roomId, date: timelineDate.value })
    timelineSlots.value = data?.slots ?? []
  } catch (error) {
    timelineSlots.value = []
    ElMessage.error(error?.message ?? '时间线加载失败')
  } finally {
    timelineLoading.value = false
  }
}

watch([() => bookForm.roomId, timelineDate], () => {
  if (bookVisible.value) {
    loadTimeline()
  }
})

function pickSlot(slot) {
  if (slot.booked) {
    ElMessage.warning('该时段已被预定')
    return
  }
  bookForm.startTime = slot.startTime
  bookForm.endTime = slot.endTime
}

async function submitBook() {
  if (!bookForm.roomId || !bookForm.title || !bookForm.startTime || !bookForm.endTime) {
    ElMessage.warning('请填写会议室、主题与起止时间')
    return
  }
  booking.value = true
  try {
    await bookMeeting({ ...bookForm })
    ElMessage.success('会议已预定')
    bookVisible.value = false
    loadBookings()
  } catch (error) {
    ElMessage.error(error?.message ?? '预定失败')
  } finally {
    booking.value = false
  }
}

async function handleCancelBooking(row) {
  try {
    await ElMessageBox.confirm(`确认取消会议「${row.title}」？`, '取消会议', { type: 'warning' })
  } catch {
    return
  }
  try {
    await cancelMeeting(row.id)
    ElMessage.success('会议已取消')
    loadBookings()
  } catch (error) {
    ElMessage.error(error?.message ?? '取消失败')
  }
}

async function openDetail(row) {
  detail.value = null
  minutes.value = null
  minutesEditing.value = false
  minutesForm.content = ''
  minutesForm.actionItems = []
  detailVisible.value = true
  try {
    const { data } = await getMeeting(row.id)
    detail.value = data
    await loadMinutes(row.id)
  } catch (error) {
    ElMessage.error(error?.message ?? '会议详情加载失败')
  }
}

async function loadMinutes(bookingId) {
  try {
    const { data } = await getMinutes(bookingId)
    minutes.value = data
    minutesForm.content = data?.content ?? ''
    minutesForm.actionItems = (data?.actionItems ?? []).map((item) => ({ ...item }))
  } catch {
    minutes.value = null
  }
}

function startEditMinutes() {
  minutesEditing.value = true
}

function addActionItem() {
  minutesForm.actionItems.push({ content: '', assigneeId: undefined, dueDate: '' })
}

function removeActionItem(index) {
  minutesForm.actionItems.splice(index, 1)
}

async function submitMinutes(publish) {
  if (!detail.value) {
    return
  }
  const payload = {
    bookingId: detail.value.id,
    content: minutesForm.content,
    actionItems: minutesForm.actionItems
      .filter((item) => item.content && item.content.trim())
      .map((item) => ({
        content: item.content.trim(),
        assigneeId: item.assigneeId || undefined,
        dueDate: item.dueDate || undefined,
      })),
  }
  if (publish) {
    minutesPublishing.value = true
  } else {
    minutesSaving.value = true
  }
  try {
    const { data } = publish ? await publishMinutes(detail.value.id) : await saveMinutes(payload)
    if (publish && data) {
      minutes.value = data
      minutesEditing.value = false
    } else {
      ElMessage.success('纪要已保存')
      await loadMinutes(detail.value.id)
      minutesEditing.value = false
    }
    loadBookings()
  } catch (error) {
    ElMessage.error(error?.message ?? '纪要保存失败')
  } finally {
    minutesSaving.value = false
    minutesPublishing.value = false
  }
}

function openRoomCreate() {
  Object.assign(roomForm, {
    id: undefined,
    code: '',
    name: '',
    orgId: undefined,
    capacity: undefined,
    location: '',
    equipment: '',
    status: 'ENABLED',
  })
  roomVisible.value = true
}

function openRoomEdit(row) {
  Object.assign(roomForm, {
    id: row.id,
    code: row.code ?? '',
    name: row.name ?? '',
    orgId: row.orgId,
    capacity: row.capacity,
    location: row.location ?? '',
    equipment: row.equipment ?? '',
    status: row.status ?? 'ENABLED',
  })
  roomVisible.value = true
}

async function submitRoom() {
  if (!roomForm.code || !roomForm.name) {
    ElMessage.warning('请填写会议室编码与名称')
    return
  }
  roomSaving.value = true
  try {
    await saveRoom({ ...roomForm })
    ElMessage.success('会议室已保存')
    roomVisible.value = false
    loadRooms()
    loadRoomOptions()
  } catch (error) {
    ElMessage.error(error?.message ?? '保存失败')
  } finally {
    roomSaving.value = false
  }
}

async function handleDeleteRoom(row) {
  try {
    await ElMessageBox.confirm(`确认删除会议室「${row.name}」？`, '删除会议室', { type: 'warning' })
  } catch {
    return
  }
  try {
    await deleteRoom(row.id)
    ElMessage.success('会议室已删除')
    loadRooms()
    loadRoomOptions()
  } catch (error) {
    ElMessage.error(error?.message ?? '删除失败')
  }
}

onMounted(() => {
  loadUserOptions().then((options) => {
    userOptions.value = options
  })
  loadBookings()
  loadRooms()
})
</script>

<style scoped>
.oa-header {
  display: flex;
  align-items: center;
  gap: 8px;
}

.oa-header__title {
  flex: 1;
  font-weight: 600;
}

.oa-pager {
  margin-top: 12px;
  justify-content: flex-end;
}

.room-toolbar {
  display: flex;
  gap: 8px;
  margin-bottom: 12px;
}

.timeline {
  width: 100%;
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  align-items: center;
}

.timeline__slots {
  width: 100%;
  max-height: 200px;
  overflow-y: auto;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 4px;
  padding: 6px;
}

.timeline-slot {
  display: flex;
  justify-content: space-between;
  padding: 6px 10px;
  margin-bottom: 4px;
  border-radius: 3px;
  background: var(--el-color-success-light-9);
  cursor: pointer;
  font-size: 13px;
}

.timeline-slot.is-booked {
  background: var(--el-fill-color-light);
  color: var(--el-text-color-secondary);
  cursor: not-allowed;
}

.minutes {
  margin-top: 16px;
}

.minutes__header {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 8px;
}

.minutes__title {
  font-weight: 600;
  flex: 1;
}

.minutes__actions {
  margin-top: 8px;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.action-item {
  display: grid;
  grid-template-columns: 1fr 130px 150px 50px;
  gap: 8px;
  align-items: center;
}

.minutes__footer {
  margin-top: 12px;
  text-align: right;
}
</style>
