<template>
  <el-card shadow="never">
    <template #header>
      <div class="mdm-header">
        <span>主数据实例</span>
        <el-button
          v-hasPermi="['mdm:instance:add']"
          type="primary"
          :disabled="loading"
          @click="openCreate"
        >
          新增草稿
        </el-button>
      </div>
    </template>

    <el-form
      inline
      :model="query"
      @submit.prevent
    >
      <el-form-item label="类型">
        <el-select
          v-model="query.typeCode"
          placeholder="全部"
          clearable
          class="mdm-filter"
          @change="handleFilterTypeChange"
        >
          <el-option
            v-for="type in types"
            :key="type.code"
            :label="`${type.name}（${type.code}）`"
            :value="type.code"
          />
        </el-select>
      </el-form-item>
      <el-form-item label="编码">
        <el-input
          v-model="query.code"
          placeholder="精确匹配"
          clearable
        />
      </el-form-item>
      <el-form-item label="关键字">
        <el-input
          v-model="query.keyword"
          placeholder="编码或名称"
          clearable
        />
      </el-form-item>
      <el-form-item label="分类">
        <el-select
          v-model="query.categoryId"
          placeholder="全部"
          clearable
          :disabled="!query.typeCode"
          class="mdm-filter"
        >
          <el-option
            v-for="node in filterCategoryNodes"
            :key="node.id"
            :label="node.name"
            :value="node.id"
          />
        </el-select>
      </el-form-item>
      <el-form-item label="状态">
        <el-select
          v-model="query.status"
          placeholder="全部"
          clearable
          class="mdm-filter"
        >
          <el-option
            v-for="status in statuses"
            :key="status"
            :label="statusLabel(status)"
            :value="status"
          />
        </el-select>
      </el-form-item>
      <el-form-item label="排序">
        <el-select
          v-model="query.sortBy"
          class="mdm-filter"
        >
          <el-option
            v-for="item in sortOptions"
            :key="item.value"
            :label="item.label"
            :value="item.value"
          />
        </el-select>
      </el-form-item>
      <el-form-item label="方向">
        <el-select
          v-model="query.sortOrder"
          class="mdm-filter-sm"
        >
          <el-option
            label="降序"
            value="DESC"
          />
          <el-option
            label="升序"
            value="ASC"
          />
        </el-select>
      </el-form-item>
      <el-form-item
        v-for="(row, index) in query.attrFilters"
        :key="row.key"
        :label="index === 0 ? '属性过滤' : ''"
      >
        <el-select
          v-model="row.code"
          placeholder="属性"
          class="mdm-filter-sm"
        >
          <el-option
            v-for="def in filterAttributeDefs"
            :key="def.attrCode"
            :label="def.name || def.attrCode"
            :value="def.attrCode"
          />
        </el-select>
        <el-input
          v-model="row.value"
          placeholder="属性值"
          class="mdm-filter-sm"
        />
        <el-button
          link
          type="danger"
          @click="removeAttrFilter(index)"
        >
          移除
        </el-button>
      </el-form-item>
      <el-form-item v-if="query.typeCode && query.attrFilters.length < 5">
        <el-button
          link
          type="primary"
          :disabled="filterAttributeDefs.length === 0"
          @click="addAttrFilter"
        >
          添加属性过滤
        </el-button>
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
      :data="records"
      border
    >
      <el-table-column
        prop="code"
        label="编码"
        min-width="150"
      />
      <el-table-column
        prop="name"
        label="名称"
        min-width="160"
      />
      <el-table-column
        prop="typeCode"
        label="类型"
        min-width="120"
      />
      <el-table-column
        label="状态"
        width="100"
      >
        <template #default="{ row }">
          <el-tag :type="statusTag(row.status)">
            {{ statusLabel(row.status) }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column
        label="可见性"
        width="90"
      >
        <template #default="{ row }">
          {{ row.visibility === 'GLOBAL' ? '全局' : '组织' }}
        </template>
      </el-table-column>
      <el-table-column
        prop="version"
        label="版本"
        width="80"
      />
      <el-table-column
        label="更新时间"
        min-width="170"
      >
        <template #default="{ row }">
          {{ formatTime(row.updatedAt) }}
        </template>
      </el-table-column>
      <el-table-column
        label="操作"
        width="340"
        fixed="right"
      >
        <template #default="{ row }">
          <el-button
            v-hasPermi="['mdm:instance:view']"
            link
            type="primary"
            @click="openDetail(row)"
          >
            查看
          </el-button>
          <el-button
            v-if="row.status === 'ACTIVE'"
            v-hasPermi="['mdm:instance:merge']"
            link
            type="primary"
            @click="openDedup(row)"
          >
            合并
          </el-button>
          <el-button
            v-hasPermi="['mdm:dedup:detect']"
            link
            type="primary"
            @click="openDedup(row)"
          >
            查重
          </el-button>
          <el-button
            v-if="row.status === 'DRAFT' || (row.status === 'ACTIVE' && approvalRequiredOf(row))"
            v-hasPermi="['mdm:instance:up']"
            link
            type="primary"
            @click="openEdit(row)"
          >
            编辑
          </el-button>
          <el-button
            v-if="row.status === 'DRAFT'"
            v-hasPermi="['mdm:instance:submit']"
            link
            type="primary"
            @click="handleSubmit(row)"
          >
            提交
          </el-button>
          <el-button
            v-if="row.status === 'DRAFT'"
            v-hasPermi="['mdm:instance:del']"
            link
            type="danger"
            @click="handleDelete(row)"
          >
            删除
          </el-button>
          <el-button
            v-if="row.status === 'PENDING'"
            v-hasPermi="['mdm:change:list']"
            link
            type="primary"
            @click="openChanges(row)"
          >
            审批进度
          </el-button>
          <el-button
            v-if="row.status === 'ACTIVE'"
            v-hasPermi="['mdm:instance:disable']"
            link
            type="warning"
            @click="handleDisable(row)"
          >
            停用
          </el-button>
          <el-button
            v-if="row.status === 'DISABLED'"
            v-hasPermi="['mdm:instance:enable']"
            link
            type="primary"
            @click="handleEnable(row)"
          >
            启用
          </el-button>
          <el-button
            v-if="row.status === 'DISABLED'"
            v-hasPermi="['mdm:instance:archive']"
            link
            type="danger"
            @click="handleArchive(row)"
          >
            归档
          </el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-pagination
      class="mdm-pagination"
      background
      layout="total, sizes, prev, pager, next, jumper"
      :total="pagination.total"
      :current-page="pagination.pageNum"
      :page-size="pagination.pageSize"
      :page-sizes="[10, 20, 50, 100]"
      @current-change="handlePageChange"
      @size-change="handleSizeChange"
    />

    <el-dialog
      v-model="formDialog.visible"
      :title="formDialog.mode === 'add' ? '新增主数据草稿' : dialogTitle"
      width="720px"
      :close-on-click-modal="false"
    >
      <el-form
        ref="formRef"
        :model="formDialog.form"
        :rules="rules"
        label-width="110px"
      >
        <el-form-item
          label="类型"
          prop="typeCode"
          :rules="[{ required: true, message: '请选择类型', trigger: 'change' }]"
        >
          <el-select
            v-model="formDialog.form.typeCode"
            placeholder="请选择类型"
            :disabled="formDialog.mode === 'edit' || loadingAttributes"
            class="mdm-full"
            @change="handleFormTypeChange"
          >
            <el-option
              v-for="type in types"
              :key="type.code"
              :label="`${type.name}（${type.code}）`"
              :value="type.code"
            />
          </el-select>
        </el-form-item>
        <el-form-item
          label="编码"
          prop="code"
        >
          <el-input
            v-model="formDialog.form.code"
            :disabled="formDialog.mode === 'edit'"
            placeholder="留空由编码规则生成"
            clearable
          />
        </el-form-item>
        <el-form-item
          label="名称"
          prop="name"
          :rules="[{ required: true, message: '请输入名称', trigger: 'blur' }]"
        >
          <el-input
            v-model="formDialog.form.name"
            maxlength="256"
            show-word-limit
            clearable
          />
        </el-form-item>
        <el-form-item label="分类">
          <el-select
            v-model="formDialog.form.categoryId"
            placeholder="不分类"
            clearable
            class="mdm-full"
          >
            <el-option
              v-for="node in categoryNodes"
              :key="node.id"
              :label="node.name"
              :value="node.id"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="可见性">
          <el-select
            v-model="formDialog.form.visibility"
            :disabled="formDialog.mode === 'edit'"
            class="mdm-full"
          >
            <el-option
              label="全局"
              value="GLOBAL"
            />
            <el-option
              label="组织"
              value="ORG"
            />
          </el-select>
        </el-form-item>
        <el-divider content-position="left">
          属性
        </el-divider>
        <el-empty
          v-if="attributeDefs.length === 0"
          description="该类型暂无启用属性"
          :image-size="60"
        />
        <el-form-item
          v-for="def in attributeDefs"
          :key="def.attrCode"
          :label="def.name || def.attrCode"
          :prop="`attributes.${def.attrCode}`"
        >
          <el-date-picker
            v-if="def.dataType === 'DATE'"
            v-model="formDialog.form.attributes[def.attrCode]"
            type="date"
            value-format="YYYY-MM-DD"
            placeholder="选择日期"
            class="mdm-full"
          />
          <el-date-picker
            v-else-if="def.dataType === 'DATETIME'"
            v-model="formDialog.form.attributes[def.attrCode]"
            type="datetime"
            value-format="YYYY-MM-DDTHH:mm:ssZ"
            placeholder="选择日期时间"
            class="mdm-full"
          />
          <el-switch
            v-else-if="def.dataType === 'BOOL'"
            v-model="formDialog.form.attributes[def.attrCode]"
          />
          <el-select
            v-else-if="def.dataType === 'ENUM'"
            v-model="formDialog.form.attributes[def.attrCode]"
            placeholder="请选择"
            clearable
            class="mdm-full"
          >
            <el-option
              v-for="option in enumValuesOf(def)"
              :key="option"
              :label="option"
              :value="option"
            />
          </el-select>
          <el-input
            v-else-if="def.dataType === 'TEXT' || def.dataType === 'JSON'"
            v-model="formDialog.form.attributes[def.attrCode]"
            type="textarea"
            :rows="def.dataType === 'JSON' ? 4 : 3"
            :placeholder="def.dataType === 'JSON' ? '{ } 或 [ ]' : ''"
          />
          <el-input
            v-else
            v-model="formDialog.form.attributes[def.attrCode]"
            :type="def.sensitive ? 'password' : 'text'"
            :placeholder="attrPlaceholder(def)"
            clearable
          />
          <div
            v-if="fieldError(def.attrCode)"
            class="mdm-field-error"
          >
            {{ fieldError(def.attrCode) }}
          </div>
        </el-form-item>
        <el-form-item label="变更原因">
          <el-input
            v-model="formDialog.form.reason"
            maxlength="512"
            placeholder="可选"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button
          :disabled="saving"
          @click="formDialog.visible = false"
        >
          取消
        </el-button>
        <el-button
          type="primary"
          :loading="saving"
          @click="submitForm"
        >
          保存
        </el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-model="detailDialog.visible"
      :title="`主数据详情 #${detailDialog.data?.id ?? ''}`"
      width="680px"
    >
      <el-descriptions
        v-if="detailDialog.data"
        :column="2"
        border
      >
        <el-descriptions-item label="编码">
          {{ detailDialog.data.code }}
        </el-descriptions-item>
        <el-descriptions-item label="名称">
          {{ detailDialog.data.name }}
        </el-descriptions-item>
        <el-descriptions-item label="类型">
          {{ detailDialog.data.typeCode }}
        </el-descriptions-item>
        <el-descriptions-item label="状态">
          {{ statusLabel(detailDialog.data.status) }}
        </el-descriptions-item>
        <el-descriptions-item label="可见性">
          {{ detailDialog.data.visibility === 'GLOBAL' ? '全局' : '组织' }}
        </el-descriptions-item>
        <el-descriptions-item label="版本">
          {{ detailDialog.data.version }}
        </el-descriptions-item>
        <el-descriptions-item
          v-for="(value, key) in detailDialog.data.attributes"
          :key="key"
          :label="key"
        >
          {{ displayValue(value) }}
        </el-descriptions-item>
      </el-descriptions>
      <template #footer>
        <el-button
          v-hasPermi="['mdm:instance:view']"
          type="primary"
          @click="openHistory(detailDialog.data)"
        >
          历史记录
        </el-button>
        <el-button @click="detailDialog.visible = false">
          关闭
        </el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-model="dedupDialog.visible"
      :title="`查重与合并 #${dedupDialog.survivor?.id ?? ''}`"
      width="760px"
      :close-on-click-modal="false"
    >
      <el-alert
        v-if="dedupDialog.survivor && dedupDialog.survivor.status !== 'ACTIVE'"
        type="info"
        :closable="false"
        show-icon
        title="仅生效状态实例可作为合并保留者，当前仅可查重"
        class="mdm-dedup-alert"
      />
      <div
        v-if="dedupDialog.error"
        class="mdm-history-error"
      >
        <span>{{ dedupDialog.error }}</span>
        <el-button
          link
          type="primary"
          @click="loadDuplicates"
        >
          重试
        </el-button>
      </div>
      <el-table
        v-else
        v-loading="dedupDialog.loading"
        :data="dedupDialog.candidates"
        border
        @selection-change="handleDedupSelection"
      >
        <el-table-column
          type="selection"
          width="45"
          :selectable="candidateSelectable"
        />
        <el-table-column
          prop="instanceId"
          label="ID"
          width="90"
        />
        <el-table-column
          prop="code"
          label="编码"
          min-width="140"
        />
        <el-table-column
          prop="name"
          label="名称"
          min-width="150"
        />
        <el-table-column
          label="状态"
          width="90"
        >
          <template #default="{ row }">
            {{ statusLabel(row.status) }}
          </template>
        </el-table-column>
        <el-table-column
          label="命中"
          width="100"
        >
          <template #default="{ row }">
            {{ matchedByLabel(row.matchedBy) }}
          </template>
        </el-table-column>
        <el-table-column
          label="相似度"
          width="90"
        >
          <template #default="{ row }">
            {{ Number(row.score ?? 0).toFixed(2) }}
          </template>
        </el-table-column>
      </el-table>
      <template #footer>
        <el-checkbox v-model="dedupDialog.copyAttributes">
          合并时用保留实例属性覆盖
        </el-checkbox>
        <el-button
          @click="dedupDialog.visible = false"
        >
          关闭
        </el-button>
        <el-button
          v-hasPermi="['mdm:instance:merge']"
          type="primary"
          :disabled="
            dedupDialog.survivor?.status !== 'ACTIVE' || dedupDialog.selected.length === 0
          "
          :loading="dedupDialog.merging"
          @click="handleMergeFromDedup"
        >
          合并选中项
        </el-button>
      </template>
    </el-dialog>

    <el-drawer
      v-model="historyDrawer.visible"
      title="实例历史（最近 200 条）"
      size="640px"
    >
      <div
        v-loading="historyDrawer.loading"
        class="mdm-history"
      >
        <div
          v-if="historyDrawer.error"
          class="mdm-history-error"
        >
          <span>{{ historyDrawer.error }}</span>
          <el-button
            link
            type="primary"
            @click="loadHistory"
          >
            重试
          </el-button>
        </div>
        <el-empty
          v-else-if="!historyDrawer.loading && historyDrawer.records.length === 0"
          description="暂无变更记录"
        />
        <el-table
          v-else
          :data="historyDrawer.records"
          border
        >
          <el-table-column
            label="时间"
            min-width="160"
          >
            <template #default="{ row }">
              {{ formatTime(row.createdAt) }}
            </template>
          </el-table-column>
          <el-table-column
            label="变更类型"
            width="90"
          >
            <template #default="{ row }">
              {{ changeTypeLabel(row.changeType) }}
            </template>
          </el-table-column>
          <el-table-column
            prop="operatorId"
            label="操作人"
            width="110"
          />
          <el-table-column
            label="变更摘要"
            min-width="220"
          >
            <template #default="{ row }">
              {{ historySummary(row) }}
            </template>
          </el-table-column>
          <el-table-column
            prop="reason"
            label="原因"
            min-width="120"
          />
        </el-table>
      </div>
    </el-drawer>
  </el-card>
</template>

<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { authState } from '@/auth/session'
import { newIdempotencyScope } from '@/api/idempotency'

import {
  MDM_INSTANCE_STATUSES,
  attributePage,
  categoryTree,
  describeMdmFailure,
  typePage,
} from '@/api/mdm/config'
import {
  addInstance,
  archiveInstance,
  deleteInstance,
  detectDuplicates,
  disableInstance,
  enableInstance,
  getInstance,
  instanceHistory,
  instancePage,
  mergeInstances,
  submitInstance,
  updateInstance,
} from '@/api/mdm/instance'

const MASK = '******'
const router = useRouter()
const submitScope = newIdempotencyScope()

const loading = ref(false)
const saving = ref(false)
const loadingAttributes = ref(false)
const records = ref([])
const types = ref([])
const filterAttributeDefs = ref([])
const filterCategoryNodes = ref([])
const statuses = [...MDM_INSTANCE_STATUSES]
const pagination = reactive({ pageNum: 1, pageSize: 10, total: 0 })
const query = reactive({
  typeCode: '',
  code: '',
  keyword: '',
  categoryId: '',
  status: '',
  sortBy: 'updated_at',
  sortOrder: 'DESC',
  attrFilters: [],
})
const sortOptions = [
  { label: '更新时间', value: 'updated_at' },
  { label: '创建时间', value: 'created_at' },
  { label: '编码', value: 'code' },
  { label: '名称', value: 'name' },
]
let attrFilterKey = 0

const formRef = ref()
const formDialog = reactive({
  visible: false,
  mode: 'add',
  instanceId: null,
  approvalUpdate: false,
  form: {
    typeCode: '',
    version: 0,
    code: '',
    name: '',
    categoryId: '',
    visibility: 'ORG',
    reason: '',
    attributes: {},
  },
})
const attributeDefs = ref([])
const categoryNodes = ref([])
const fieldErrors = ref({})
const detailDialog = reactive({ visible: false, data: null })
const historyDrawer = reactive({ visible: false, loading: false, error: '', instanceId: null, records: [] })
const dedupDialog = reactive({
  visible: false,
  survivor: null,
  loading: false,
  merging: false,
  error: '',
  candidates: [],
  selected: [],
  copyAttributes: true,
})

const statusLabels = {
  DRAFT: '草稿',
  PENDING: '审批中',
  ACTIVE: '生效',
  DISABLED: '停用',
  ARCHIVED: '归档',
  MERGED: '已合并',
}

const dialogTitle = computed(() => {
  if (formDialog.approvalUpdate) {
    return `提交变更审批 #${formDialog.instanceId}`
  }
  return `编辑草稿 #${formDialog.instanceId}`
})

function approvalRequiredOf(row) {
  const type = types.value.find((item) => item.code === row.typeCode)
  return Boolean(type?.approvalRequired)
}

function openChanges(row) {
  router.push({ path: '/mdm/change', query: { instanceId: row.id } })
}

function statusLabel(status) {
  return statusLabels[status] ?? status
}

function statusTag(status) {
  return (
    {
      DRAFT: 'info',
      PENDING: 'warning',
      ACTIVE: 'success',
      DISABLED: 'warning',
      ARCHIVED: 'info',
      MERGED: 'info',
    }[status] ?? 'info'
  )
}

function changeTypeLabel(changeType) {
  return (
    {
      CREATE: '创建',
      UPDATE: '修改',
      DISABLE: '停用',
      ENABLE: '启用',
      ARCHIVE: '归档',
      MERGE: '合并',
    }[changeType] ?? changeType
  )
}

function matchedByLabel(matchedBy) {
  return (
    {
      CODE: '编码一致',
      NAME: '名称一致',
      KEYS: '关键属性一致',
      FUZZY: '模糊相似',
    }[matchedBy] ?? matchedBy
  )
}

function candidateSelectable(row) {
  return row.status === 'ACTIVE' || row.status === 'DISABLED'
}

function historySummary(row) {
  const before = row.before ?? {}
  const after = row.after ?? {}
  const parts = []
  if (row.changeType === 'CREATE') {
    parts.push(`创建编码 ${after.code ?? '-'}`)
    if (after.name) {
      parts.push(`名称 ${after.name}`)
    }
    return parts.join('，')
  }
  if (before.name !== after.name && after.name) {
    parts.push(`名称：${before.name ?? '-'} → ${after.name}`)
  }
  if (before.status !== after.status && after.status) {
    parts.push(`状态：${before.status ?? '-'} → ${after.status}`)
  }
  if (before.categoryId !== after.categoryId) {
    parts.push(`分类：${before.categoryId ?? '-'} → ${after.categoryId ?? '-'}`)
  }
  const beforeAttrs = before.attrs ?? {}
  const afterAttrs = after.attrs ?? {}
  const keys = new Set([...Object.keys(beforeAttrs), ...Object.keys(afterAttrs)])
  const changed = [...keys].filter(
    (key) => JSON.stringify(beforeAttrs[key]) !== JSON.stringify(afterAttrs[key]),
  )
  if (changed.length > 0) {
    parts.push(`属性变更：${changed.join('、')}`)
  }
  return parts.length > 0 ? parts.join('，') : '-'
}

function formatTime(value) {
  if (!value) {
    return '-'
  }
  return String(value).replace('T', ' ').slice(0, 19)
}

function displayValue(value) {
  if (value === null || value === undefined) {
    return '-'
  }
  return typeof value === 'object' ? JSON.stringify(value) : String(value)
}

function parseValidation(def) {
  try {
    const parsed = typeof def.validation === 'string' ? JSON.parse(def.validation) : def.validation
    return parsed && typeof parsed === 'object' ? parsed : {}
  } catch {
    return {}
  }
}

function enumValuesOf(def) {
  const values = parseValidation(def).enumValues
  return Array.isArray(values) ? values : []
}

function attrPlaceholder(def) {
  if (def.sensitive && formDialog.mode === 'edit') {
    return '已脱敏，留空或保持 ****** 表示不修改'
  }
  if (def.dataType === 'NUMBER') {
    return '整数'
  }
  if (def.dataType === 'DECIMAL') {
    return '小数'
  }
  if (def.dataType === 'REF') {
    return '引用实例 ID'
  }
  return def.name || def.attrCode
}

function fieldError(attrCode) {
  return fieldErrors.value[attrCode] ?? ''
}

function isEmpty(value) {
  return value === undefined || value === null || value === '' || (Array.isArray(value) && value.length === 0)
}

function validateAttribute(def, value) {
  if (typeof value === 'string' && value.trim() === '') {
    value = ''
  }
  if (isEmpty(value) && !(def.dataType === 'BOOL' && value === false)) {
    return def.required ? '必填' : ''
  }
  const config = parseValidation(def)
  const type = def.dataType
  if (type === 'STRING' || type === 'TEXT') {
    const text = String(value)
    if (config.minLength !== undefined && text.length < Number(config.minLength)) {
      return `长度不能小于 ${config.minLength}`
    }
    if (config.maxLength !== undefined && text.length > Number(config.maxLength)) {
      return `长度不能超过 ${config.maxLength}`
    }
    if (type === 'STRING' && config.regex) {
      let regex = null
      try {
        regex = new RegExp(config.regex)
      } catch {
        return '校验规则无效'
      }
      if (!regex.test(text)) {
        return '格式不匹配'
      }
    }
    return ''
  }
  if (type === 'NUMBER') {
    const text = String(value).trim()
    if (!/^-?\d+$/.test(text)) {
      return '请输入整数'
    }
    const num = Number(text)
    if (config.min !== undefined && num < Number(config.min)) {
      return `不能小于 ${config.min}`
    }
    if (config.max !== undefined && num > Number(config.max)) {
      return `不能大于 ${config.max}`
    }
    return ''
  }
  if (type === 'DECIMAL') {
    const text = String(value).trim()
    if (!/^-?\d+(\.\d+)?$/.test(text)) {
      return '请输入数字'
    }
    const decimals = text.includes('.') ? text.split('.')[1].length : 0
    if (config.scale !== undefined && decimals > Number(config.scale)) {
      return `小数位不能超过 ${config.scale}`
    }
    const num = Number(text)
    if (config.min !== undefined && num < Number(config.min)) {
      return `不能小于 ${config.min}`
    }
    if (config.max !== undefined && num > Number(config.max)) {
      return `不能大于 ${config.max}`
    }
    return ''
  }
  if (type === 'ENUM') {
    const options = enumValuesOf(def)
    return options.length > 0 && !options.includes(String(value)) ? '不在枚举范围内' : ''
  }
  if (type === 'REF') {
    return /^\d+$/.test(String(value).trim()) ? '' : '请输入有效的引用 ID'
  }
  if (type === 'DATE') {
    return /^\d{4}-\d{2}-\d{2}$/.test(String(value)) ? '' : '日期格式应为 YYYY-MM-DD'
  }
  if (type === 'DATETIME') {
    return Number.isNaN(new Date(value).getTime()) ? '日期时间格式无效' : ''
  }
  if (type === 'JSON') {
    let parsed = value
    if (typeof value === 'string') {
      try {
        parsed = JSON.parse(value)
      } catch {
        return 'JSON 格式无效'
      }
    }
    const isArray = Array.isArray(parsed)
    if (parsed === null || typeof parsed !== 'object') {
      return 'JSON 必须为对象或数组'
    }
    if (config.object === true && isArray) {
      return 'JSON 必须为对象'
    }
    if (config.array === true && !isArray) {
      return 'JSON 必须为数组'
    }
    const size = new TextEncoder().encode(JSON.stringify(parsed)).length
    return size > 16384 ? 'JSON 不能超过 16KB' : ''
  }
  if (type === 'BOOL') {
    return typeof value === 'boolean' ? '' : '请选择布尔值'
  }
  return ''
}

const rules = computed(() => {
  const result = {}
  for (const def of attributeDefs.value) {
    result[`attributes.${def.attrCode}`] = [
      {
        validator: (_rule, value, callback) => {
          const message = validateAttribute(def, value)
          if (message) {
            fieldErrors.value = { ...fieldErrors.value, [def.attrCode]: message }
            callback(new Error(message))
          } else {
            const next = { ...fieldErrors.value }
            delete next[def.attrCode]
            fieldErrors.value = next
            callback()
          }
        },
        trigger: ['blur', 'change'],
      },
    ]
  }
  return result
})

function toPayloadValue(def, value) {
  if (def.sensitive && (value === '' || value === MASK || value === null || value === undefined)) {
    return undefined
  }
  const type = def.dataType
  if (type === 'NUMBER' || type === 'DECIMAL') {
    return String(value).trim()
  }
  if (type === 'REF') {
    return String(value).trim()
  }
  if (type === 'BOOL') {
    return Boolean(value)
  }
  if (type === 'JSON') {
    return typeof value === 'string' ? JSON.parse(value) : value
  }
  return value
}

function toFormValue(def, value) {
  if (def.dataType === 'BOOL') {
    return value === true
  }
  if (def.dataType === 'JSON') {
    if (value === null || value === undefined) {
      return ''
    }
    return typeof value === 'string' ? value : JSON.stringify(value, null, 2)
  }
  return value === null || value === undefined ? '' : String(value)
}

function defaultFormValue(def) {
  if (def.defaultValue === null || def.defaultValue === undefined || def.defaultValue === '') {
    return def.dataType === 'BOOL' ? false : ''
  }
  if (def.dataType === 'BOOL') {
    return String(def.defaultValue).toLowerCase() === 'true'
  }
  return String(def.defaultValue)
}

function messageOf(error) {
  return describeMdmFailure(error)
}

async function loadTypes() {
  try {
    const { data } = await typePage({ pageNum: 1, pageSize: 200 })
    types.value = data?.records ?? []
  } catch (e) {
    ElMessage.error(messageOf(e))
  }
}

async function loadPage() {
  loading.value = true
  try {
    const attrFilters = {}
    for (const row of query.attrFilters) {
      if (row.code && row.value !== '' && row.value !== null && row.value !== undefined) {
        attrFilters[row.code] = row.value
      }
    }
    const { data } = await instancePage({
      ...query,
      attrFilters,
      categoryId: query.categoryId || undefined,
      pageNum: pagination.pageNum,
      pageSize: pagination.pageSize,
    })
    records.value = data?.records ?? []
    pagination.total = Number(data?.total ?? 0)
  } catch (e) {
    records.value = []
    pagination.total = 0
    ElMessage.error(messageOf(e))
  } finally {
    loading.value = false
  }
}

function handleQuery() {
  pagination.pageNum = 1
  loadPage()
}

function handleReset() {
  query.typeCode = ''
  query.code = ''
  query.keyword = ''
  query.categoryId = ''
  query.status = ''
  query.sortBy = 'updated_at'
  query.sortOrder = 'DESC'
  query.attrFilters = []
  filterAttributeDefs.value = []
  filterCategoryNodes.value = []
  pagination.pageNum = 1
  loadPage()
}

async function loadFilterOptions(typeCode) {
  filterAttributeDefs.value = []
  filterCategoryNodes.value = []
  if (!typeCode) {
    return
  }
  try {
    const [{ data: page }, { data: tree }] = await Promise.all([
      attributePage({ typeCode, pageNum: 1, pageSize: 200 }),
      categoryTree(typeCode),
    ])
    filterAttributeDefs.value = (page?.records ?? []).filter((item) => item.status === 'ENABLED')
    filterCategoryNodes.value = tree?.nodes ?? []
  } catch (e) {
    ElMessage.error(messageOf(e))
  }
}

function handleFilterTypeChange(typeCode) {
  query.categoryId = ''
  query.attrFilters = []
  loadFilterOptions(typeCode)
}

function addAttrFilter() {
  if (query.attrFilters.length >= 5) {
    return
  }
  attrFilterKey += 1
  query.attrFilters.push({ key: attrFilterKey, code: '', value: '' })
}

function removeAttrFilter(index) {
  query.attrFilters.splice(index, 1)
}

function handlePageChange(page) {
  pagination.pageNum = page
  loadPage()
}

function handleSizeChange(size) {
  pagination.pageSize = size
  pagination.pageNum = 1
  loadPage()
}

async function loadDefinitions(typeCode) {
  attributeDefs.value = []
  categoryNodes.value = []
  if (!typeCode) {
    return
  }
  loadingAttributes.value = true
  try {
    const [{ data: page }, { data: tree }] = await Promise.all([
      attributePage({ typeCode, pageNum: 1, pageSize: 200 }),
      categoryTree(typeCode),
    ])
    attributeDefs.value = (page?.records ?? []).filter((item) => item.status === 'ENABLED')
    categoryNodes.value = tree?.nodes ?? []
  } catch (e) {
    ElMessage.error(messageOf(e))
  } finally {
    loadingAttributes.value = false
  }
}

function resetForm() {
  formDialog.form = {
    typeCode: '',
    version: 0,
    code: '',
    name: '',
    categoryId: '',
    visibility: 'ORG',
    reason: '',
    attributes: {},
  }
  formDialog.approvalUpdate = false
  attributeDefs.value = []
  categoryNodes.value = []
  fieldErrors.value = {}
}

function openCreate() {
  resetForm()
  formDialog.mode = 'add'
  formDialog.instanceId = null
  formDialog.visible = true
  formRef.value?.clearValidate?.()
}

async function openEdit(row) {
  resetForm()
  formDialog.mode = 'edit'
  formDialog.instanceId = row.id
  formDialog.approvalUpdate = row.status === 'ACTIVE'
  formDialog.visible = true
  try {
    const { data } = await getInstance(row.id)
    await loadDefinitions(data.typeCode)
    const attributes = {}
    for (const def of attributeDefs.value) {
      attributes[def.attrCode] = toFormValue(def, data.attributes ? data.attributes[def.attrCode] : undefined)
    }
    formDialog.form = {
      typeCode: data.typeCode,
      version: data.version,
      code: data.code,
      name: data.name,
      categoryId: data.categoryId ?? '',
      visibility: data.visibility,
      reason: '',
      attributes,
    }
    formDialog.visible = true
    formRef.value?.clearValidate?.()
  } catch (e) {
    formDialog.visible = false
    ElMessage.error(messageOf(e))
  }
}

async function handleFormTypeChange(typeCode) {
  attributeDefs.value = []
  categoryNodes.value = []
  formDialog.form.categoryId = ''
  formDialog.form.attributes = {}
  await loadDefinitions(typeCode)
  const attributes = {}
  for (const def of attributeDefs.value) {
    attributes[def.attrCode] = defaultFormValue(def)
  }
  formDialog.form.attributes = attributes
}

async function openDetail(row) {
  try {
    const { data } = await getInstance(row.id)
    detailDialog.data = data
    detailDialog.visible = true
  } catch (e) {
    ElMessage.error(messageOf(e))
  }
}

async function openHistory(instance) {
  if (!instance) {
    return
  }
  historyDrawer.instanceId = instance.id
  historyDrawer.visible = true
  await loadHistory()
}

async function promptText(title, message) {
  try {
    const { value } = await ElMessageBox.prompt(message, title, {
      confirmButtonText: '确定',
      cancelButtonText: '取消',
      inputPlaceholder: '可选',
    })
    return value ?? ''
  } catch {
    return null
  }
}

async function confirmAction(message, title) {
  try {
    await ElMessageBox.confirm(message, title, {
      confirmButtonText: '确定',
      cancelButtonText: '取消',
      type: 'warning',
    })
    return true
  } catch {
    return false
  }
}

async function runAction(payload, actionFn, successMessage) {
  const attempt = submitScope.next(payload)
  try {
    await actionFn(attempt.key)
    submitScope.reset()
    ElMessage.success(successMessage)
    await loadPage()
  } catch (e) {
    if (e?.code !== undefined && e.code !== -1) {
      submitScope.reset()
    }
    ElMessage.error(messageOf(e))
  }
}

async function handleSubmit(row) {
  const comment = await promptText('提交实例', `确认提交 ${row.code}？审批关闭的类型将直接生效。`)
  if (comment === null) {
    return
  }
  await runAction(
    { action: 'submit', instanceId: row.id, comment },
    (key) => submitInstance(row.id, comment, { idempotencyKey: key }),
    '实例已提交',
  )
}

async function handleDisable(row) {
  const reason = await promptText('停用实例', `确认停用 ${row.code}？`)
  if (reason === null) {
    return
  }
  await runAction(
    { action: 'disable', instanceId: row.id, reason },
    (key) => disableInstance(row.id, reason, { idempotencyKey: key }),
    '实例已停用',
  )
}

async function handleEnable(row) {
  if (!(await confirmAction(`确认启用 ${row.code}？`, '启用实例'))) {
    return
  }
  await runAction(
    { action: 'enable', instanceId: row.id },
    (key) => enableInstance(row.id, { idempotencyKey: key }),
    '实例已启用',
  )
}

async function handleArchive(row) {
  const reason = await promptText('归档实例', `归档后不可再修改，确认归档 ${row.code}？`)
  if (reason === null) {
    return
  }
  await runAction(
    { action: 'archive', instanceId: row.id, reason },
    (key) => archiveInstance(row.id, reason, { idempotencyKey: key }),
    '实例已归档',
  )
}

async function handleDelete(row) {
  if (!(await confirmAction(`删除后不可恢复，确认删除草稿 ${row.code}？`, '删除草稿'))) {
    return
  }
  await runAction(
    { action: 'delete', instanceId: row.id },
    (key) => deleteInstance(row.id, { idempotencyKey: key }),
    '草稿已删除',
  )
}

function handleDedupSelection(rows) {
  dedupDialog.selected = rows
}

async function loadDuplicates() {
  if (!dedupDialog.survivor) {
    return
  }
  dedupDialog.loading = true
  dedupDialog.error = ''
  try {
    const { data } = await detectDuplicates({
      typeCode: dedupDialog.survivor.typeCode,
      instanceId: dedupDialog.survivor.id,
      fuzzy: true,
    })
    dedupDialog.candidates = Array.isArray(data) ? data : []
    dedupDialog.selected = []
  } catch (e) {
    dedupDialog.candidates = []
    dedupDialog.selected = []
    dedupDialog.error = messageOf(e)
  } finally {
    dedupDialog.loading = false
  }
}

function openDedup(row) {
  dedupDialog.survivor = row
  dedupDialog.candidates = []
  dedupDialog.selected = []
  dedupDialog.copyAttributes = true
  dedupDialog.error = ''
  dedupDialog.visible = true
  loadDuplicates()
}

async function handleMergeFromDedup() {
  const survivor = dedupDialog.survivor
  if (!survivor) {
    return
  }
  const mergedIds = dedupDialog.selected.map((item) => item.instanceId)
  if (mergedIds.length === 0) {
    return
  }
  const reason = await promptText(
    '合并主数据',
    `确认将 ${mergedIds.length} 条主数据合并到 ${survivor.code}？旧 ID 将保留别名并解析到保留实例。`,
  )
  if (reason === null) {
    return
  }
  if (!reason.trim()) {
    ElMessage.error('请输入合并原因')
    return
  }
  dedupDialog.merging = true
  const mergePayload = {
    survivorId: survivor.id,
    mergedIds,
    copyAttributes: dedupDialog.copyAttributes,
    reason,
  }
  const attempt = submitScope.next({ action: 'merge', ...mergePayload })
  try {
    const { data } = await mergeInstances(mergePayload, { idempotencyKey: attempt.key })
    if (data?.changeId) {
      ElMessage.success(`已提交合并审批，变更单 #${data.changeId}`)
    } else {
      ElMessage.success(`合并已完成，失效 ${data?.mergedIds?.length ?? mergedIds.length} 条`)
    }
    submitScope.reset()
    dedupDialog.visible = false
    await loadPage()
  } catch (e) {
    if (e?.code !== undefined && e.code !== -1) {
      submitScope.reset()
    }
    ElMessage.error(messageOf(e))
  } finally {
    dedupDialog.merging = false
  }
}

async function loadHistory() {
  if (!historyDrawer.instanceId) {
    return
  }
  historyDrawer.loading = true
  historyDrawer.error = ''
  try {
    const { data } = await instanceHistory(historyDrawer.instanceId)
    historyDrawer.records = Array.isArray(data) ? data : []
  } catch (e) {
    historyDrawer.records = []
    historyDrawer.error = messageOf(e)
  } finally {
    historyDrawer.loading = false
  }
}

function buildAttributesPayload() {
  const payload = {}
  for (const def of attributeDefs.value) {
    const value = formDialog.form.attributes[def.attrCode]
    const converted = toPayloadValue(def, value)
    if (converted !== undefined) {
      payload[def.attrCode] = converted
    }
  }
  return payload
}

async function submitForm() {
  if (!formRef.value) {
    return
  }
  let valid = true
  try {
    await formRef.value.validate()
  } catch {
    valid = false
  }
  const nextErrors = {}
  for (const def of attributeDefs.value) {
    const message = validateAttribute(def, formDialog.form.attributes[def.attrCode])
    if (message) {
      nextErrors[def.attrCode] = message
    }
  }
  fieldErrors.value = nextErrors
  if (!valid || Object.keys(nextErrors).length > 0) {
    ElMessage.error('请修正属性校验错误')
    return
  }
  saving.value = true
  const base = {
    typeCode: formDialog.form.typeCode,
    name: formDialog.form.name,
    categoryId: formDialog.form.categoryId || undefined,
    attributes: buildAttributesPayload(),
    reason: formDialog.form.reason,
  }
  const payload = formDialog.mode === 'add'
    ? { ...base, code: formDialog.form.code, visibility: formDialog.form.visibility }
    : {
        ...base,
        instanceId: formDialog.instanceId,
        version: formDialog.form.version,
        visibility: formDialog.form.visibility,
      }
  const attempt = submitScope.next({ action: formDialog.mode, ...payload })
  try {
    if (formDialog.mode === 'add') {
      const { data } = await addInstance(payload, { idempotencyKey: attempt.key })
      ElMessage.success(data?.status === 'PENDING' ? '已提交变更审批' : '草稿已创建')
    } else {
      const { data } = await updateInstance(payload, { idempotencyKey: attempt.key })
      if (data && data.applied === false) {
        ElMessage.success(`已提交变更审批，变更单 #${data.changeId}`)
      } else {
        ElMessage.success('草稿已更新')
      }
    }
    submitScope.reset()
    formDialog.visible = false
    await loadPage()
  } catch (e) {
    if (e?.code !== undefined && e.code !== -1) {
      submitScope.reset()
    }
    const data = e?.data
    if (Array.isArray(data) && data.length > 0) {
      const next = {}
      for (const item of data) {
        if (item && item.attrCode) {
          next[item.attrCode] = item.message ?? '校验失败'
        }
      }
      fieldErrors.value = next
    }
    ElMessage.error(messageOf(e))
  } finally {
    saving.value = false
  }
}

onMounted(async () => {
  await loadTypes()
  await loadPage()
})

watch(() => authState.orgScopeEpoch, () => {
  pagination.pageNum = 1
  records.value = []
  pagination.total = 0
  detailDialog.visible = false
  historyDrawer.visible = false
  dedupDialog.visible = false
  formDialog.visible = false
  loadPage()
})
</script>

<style scoped>
.mdm-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.mdm-filter {
  width: 180px;
}

.mdm-filter-sm {
  width: 140px;
  margin-right: 6px;
}

.mdm-full {
  width: 100%;
}

.mdm-history {
  min-height: 180px;
}

.mdm-dedup-alert {
  margin-bottom: 12px;
}

.mdm-history-error {
  display: flex;
  align-items: center;
  gap: 8px;
  color: var(--el-color-danger);
}

.mdm-pagination {
  margin-top: 12px;
  justify-content: flex-end;
}

.mdm-field-error {
  color: var(--el-color-danger);
  font-size: 12px;
  line-height: 1.4;
  margin-top: 4px;
}
</style>
