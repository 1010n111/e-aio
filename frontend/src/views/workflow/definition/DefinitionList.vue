<template>
  <el-card shadow="never">
    <template #header>
      <div class="wf-header">
        <span class="wf-header__title">流程定义</span>
        <el-button
          v-hasPermi="[PERMISSIONS.save]"
          type="primary"
          :disabled="loading"
          @click="openAdd"
        >
          新增流程定义
        </el-button>
      </div>
    </template>

    <el-form
      inline
      :model="query"
      @submit.prevent
    >
      <el-form-item label="流程键">
        <el-input
          v-model="query.defKey"
          placeholder="流程键（模糊）"
          clearable
        />
      </el-form-item>
      <el-form-item label="分类">
        <el-select
          v-model="query.category"
          placeholder="全部"
          clearable
          class="wf-filter"
        >
          <el-option
            v-for="item in CATEGORIES"
            :key="item"
            :label="categoryLabel(item)"
            :value="item"
          />
        </el-select>
      </el-form-item>
      <el-form-item label="状态">
        <el-select
          v-model="query.status"
          placeholder="全部"
          clearable
          class="wf-filter"
        >
          <el-option
            v-for="item in STATUSES"
            :key="item"
            :label="statusLabel(item)"
            :value="item"
          />
        </el-select>
      </el-form-item>
      <el-form-item label="关键字">
        <el-input
          v-model="query.keyword"
          placeholder="名称 / 流程键"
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
      row-key="id"
      empty-text="暂无流程定义"
    >
      <el-table-column
        prop="defKey"
        label="流程键"
        min-width="150"
      />
      <el-table-column
        prop="name"
        label="名称"
        min-width="160"
      />
      <el-table-column
        prop="category"
        label="分类"
        width="100"
      >
        <template #default="{ row }">
          {{ categoryLabel(row.category) }}
        </template>
      </el-table-column>
      <el-table-column
        prop="defVersion"
        label="版本"
        width="80"
      />
      <el-table-column
        prop="status"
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
        prop="updatedAt"
        label="更新时间"
        min-width="170"
      >
        <template #default="{ row }">
          {{ formatTime(row.updatedAt) }}
        </template>
      </el-table-column>
      <el-table-column
        label="操作"
        width="440"
        fixed="right"
      >
        <template #default="{ row }">
          <el-button
            v-if="row.status === 'DRAFT'"
            v-hasPermi="[PERMISSIONS.save]"
            link
            type="primary"
            @click="openEdit(row)"
          >
            编辑
          </el-button>
          <el-button
            v-if="row.status === 'DRAFT'"
            v-hasPermi="[PERMISSIONS.publish]"
            link
            type="primary"
            @click="handlePublish(row)"
          >
            发布
          </el-button>
          <el-button
            v-hasPermi="[PERMISSIONS.save]"
            link
            type="primary"
            @click="handleCopy(row)"
          >
            复制
          </el-button>
          <el-button
            v-if="row.status === 'PUBLISHED'"
            v-hasPermi="[PERMISSIONS.state]"
            link
            type="warning"
            @click="handleState(row, 'SUSPEND')"
          >
            停用
          </el-button>
          <el-button
            v-if="row.status === 'SUSPENDED'"
            v-hasPermi="[PERMISSIONS.state]"
            link
            type="success"
            @click="handleState(row, 'RESUME')"
          >
            启用
          </el-button>
          <el-button
            v-if="row.status === 'PUBLISHED' || row.status === 'SUSPENDED'"
            v-hasPermi="[PERMISSIONS.state]"
            link
            type="warning"
            @click="handleState(row, 'ARCHIVE')"
          >
            归档
          </el-button>
          <el-button
            v-hasPermi="[PERMISSIONS.list]"
            link
            type="primary"
            @click="openVersions(row)"
          >
            版本
          </el-button>
          <el-button
            v-hasPermi="[PERMISSIONS.query]"
            link
            type="primary"
            @click="openDiff(row)"
          >
            对比
          </el-button>
          <el-button
            v-if="row.status === 'DRAFT'"
            v-hasPermi="[PERMISSIONS.del]"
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
      class="wf-pager"
      layout="total, sizes, prev, pager, next"
      :total="page.total"
      :current-page="page.pageNum"
      :page-size="page.pageSize"
      :page-sizes="[10, 20, 50, 100]"
      @current-change="handlePageChange"
      @size-change="handleSizeChange"
    />

    <el-dialog
      v-model="editor.visible"
      :title="editor.id ? '编辑流程定义（草稿）' : '新增流程定义'"
      width="760px"
      :close-on-click-modal="false"
    >
      <el-form
        ref="editorFormRef"
        :model="editor.form"
        :rules="RULES"
        label-width="120px"
      >
        <el-form-item
          label="流程键"
          prop="defKey"
        >
          <el-input
            v-model="editor.form.defKey"
            :disabled="Boolean(editor.id)"
            placeholder="如 expense_apply"
          />
        </el-form-item>
        <el-form-item
          label="名称"
          prop="name"
        >
          <el-input v-model="editor.form.name" />
        </el-form-item>
        <el-form-item
          label="分类"
          prop="category"
        >
          <el-select v-model="editor.form.category">
            <el-option
              v-for="item in CATEGORIES"
              :key="item"
              :label="categoryLabel(item)"
              :value="item"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="业务资源编码">
          <el-input
            v-model="editor.form.bizResourceCode"
            placeholder="可选，如 approval"
          />
        </el-form-item>
        <el-form-item label="描述">
          <el-input
            v-model="editor.form.description"
            type="textarea"
            :rows="2"
          />
        </el-form-item>
        <el-form-item
          label="变量 Schema"
          prop="variableSchemaText"
        >
          <el-input
            v-model="editor.form.variableSchemaText"
            type="textarea"
            :rows="4"
            :placeholder="variableSchemaPlaceholder"
          />
        </el-form-item>
        <el-form-item
          label="BPMN XML"
          prop="bpmnXml"
        >
          <el-input
            v-model="editor.form.bpmnXml"
            type="textarea"
            :rows="14"
            placeholder="粘贴 BPMN 2.0 XML"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button
          :disabled="saving"
          @click="editor.visible = false"
        >
          取消
        </el-button>
        <el-button
          type="primary"
          :loading="saving"
          @click="handleSave"
        >
          保存草稿
        </el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-model="versions.visible"
      :title="`版本列表：${versions.defKey ?? ''}`"
      width="860px"
    >
      <el-table
        v-loading="versions.loading"
        :data="versions.rows"
        border
        empty-text="暂无版本"
      >
        <el-table-column
          prop="defVersion"
          label="版本"
          width="80"
        />
        <el-table-column
          prop="status"
          label="状态"
          width="110"
        >
          <template #default="{ row }">
            <el-tag :type="statusTag(row.status)">
              {{ statusLabel(row.status) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column
          prop="publishedAt"
          label="发布时间"
          min-width="170"
        >
          <template #default="{ row }">
            {{ formatTime(row.publishedAt) }}
          </template>
        </el-table-column>
        <el-table-column
          label="操作"
          width="160"
        >
          <template #default="{ row }">
            <el-button
              v-hasPermi="[PERMISSIONS.save]"
              link
              type="primary"
              @click="handleCopy(row)"
            >
              复制为新草稿
            </el-button>
            <el-button
              v-hasPermi="[PERMISSIONS.query]"
              link
              type="primary"
              @click="openDiff(row)"
            >
              对比
            </el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-dialog>

    <el-dialog
      v-model="diffState.visible"
      title="流程定义版本对比"
      width="860px"
    >
      <el-form
        inline
        @submit.prevent
      >
        <el-form-item label="基准版本">
          <el-select
            v-model="diffState.fromId"
            placeholder="选择版本"
            class="wf-diff-select"
          >
            <el-option
              v-for="item in diffState.options"
              :key="item.id"
              :label="`v${item.defVersion}（${statusLabel(item.status)}）`"
              :value="item.id"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="目标版本">
          <el-select
            v-model="diffState.toId"
            placeholder="选择版本"
            class="wf-diff-select"
          >
            <el-option
              v-for="item in diffState.options"
              :key="item.id"
              :label="`v${item.defVersion}（${statusLabel(item.status)}）`"
              :value="item.id"
            />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button
            type="primary"
            :loading="diffState.loading"
            :disabled="!diffState.fromId || !diffState.toId"
            @click="runDiff"
          >
            对比
          </el-button>
        </el-form-item>
      </el-form>
      <el-alert
        v-if="diffState.error"
        type="error"
        :closable="false"
        :title="diffState.error"
      />
      <div
        v-if="diffState.result"
        class="wf-diff"
      >
        <p>新增节点：{{ listText(diffState.result.addedNodes) }}</p>
        <p>删除节点：{{ listText(diffState.result.removedNodes) }}</p>
        <p>变更节点：{{ listText(diffState.result.changedNodes) }}</p>
        <p>表单绑定变更：{{ listText(diffState.result.changedBindings) }}</p>
      </div>
    </el-dialog>
  </el-card>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'

import { newIdempotencyScope } from '@/api/idempotency'
import {
  DEFINITION_CATEGORIES as CATEGORIES,
  DEFINITION_PERMISSIONS as PERMISSIONS,
  DEFINITION_STATUSES as STATUSES,
  changeState,
  copy,
  del,
  describeFailure,
  diff,
  get,
  getPage,
  getVersions,
  publish,
  save,
} from '@/api/workflow/definition'

const CATEGORY_LABELS = { GENERIC: '通用', APPROVAL: '审批' }
const STATUS_LABELS = { DRAFT: '草稿', PUBLISHED: '已发布', SUSPENDED: '已停用', ARCHIVED: '已归档' }
const STATUS_TAGS = { DRAFT: 'info', PUBLISHED: 'success', SUSPENDED: 'warning', ARCHIVED: 'danger' }

const query = reactive({ defKey: '', category: null, status: null, keyword: '' })
const page = reactive({ pageNum: 1, pageSize: 10, total: 0 })
const rows = ref([])
const loading = ref(false)
const saving = ref(false)
const editorFormRef = ref(null)
const submitScope = newIdempotencyScope()

const editor = reactive({
  visible: false,
  id: null,
  form: emptyEditor(),
})

const versions = reactive({
  visible: false,
  defKey: null,
  loading: false,
  rows: [],
})

const diffState = reactive({
  visible: false,
  loading: false,
  fromId: null,
  toId: null,
  options: [],
  result: null,
  error: '',
})

const variableSchemaPlaceholder =
  'JSON 对象，如 {"type":"object","properties":{"amount":{"type":"number"}}}'

const RULES = {
  defKey: [
    { required: true, message: '流程键必填', trigger: 'blur' },
    { pattern: /^[A-Za-z0-9_]+$/, message: '仅允许字母、数字、下划线', trigger: 'blur' },
  ],
  name: [{ required: true, message: '名称必填', trigger: 'blur' }],
  category: [{ required: true, message: '分类必填', trigger: 'change' }],
  bpmnXml: [{ required: true, message: 'BPMN XML 必填', trigger: 'blur' }],
  variableSchemaText: [
    {
      validator: (_rule, value, callback) => {
        try {
          const parsed = JSON.parse(value || '{}')
          if (!parsed || typeof parsed !== 'object' || Array.isArray(parsed)) {
            callback(new Error('变量 Schema 必须是 JSON 对象'))
            return
          }
          callback()
        } catch {
          callback(new Error('变量 Schema 不是合法 JSON'))
        }
      },
      trigger: 'blur',
    },
  ],
}

function emptyEditor() {
  return {
    defKey: '',
    name: '',
    category: 'GENERIC',
    bizResourceCode: '',
    description: '',
    variableSchemaText: '{}',
    bpmnXml: '',
  }
}

function categoryLabel(value) {
  return CATEGORY_LABELS[value] ?? value ?? '-'
}

function statusLabel(value) {
  return STATUS_LABELS[value] ?? value ?? '-'
}

function statusTag(value) {
  return STATUS_TAGS[value] ?? 'info'
}

function formatTime(value) {
  if (!value) {
    return '-'
  }
  const at = new Date(value)
  return Number.isNaN(at.getTime()) ? String(value) : at.toLocaleString()
}

function listText(items) {
  return items?.length ? items.join('、') : '无'
}

async function loadPage() {
  loading.value = true
  try {
    const { data } = await getPage({ ...query, pageNum: page.pageNum, pageSize: page.pageSize })
    rows.value = data?.records ?? []
    page.total = data?.total ?? 0
  } catch (error) {
    rows.value = []
    page.total = 0
    ElMessage.error(describeFailure(error))
  } finally {
    loading.value = false
  }
}

function handleQuery() {
  page.pageNum = 1
  loadPage()
}

function handleReset() {
  query.defKey = ''
  query.category = null
  query.status = null
  query.keyword = ''
  page.pageSize = 10
  handleQuery()
}

function handlePageChange(value) {
  page.pageNum = value
  loadPage()
}

function handleSizeChange(value) {
  page.pageSize = value
  page.pageNum = 1
  loadPage()
}

function openAdd() {
  editor.id = null
  editor.form = emptyEditor()
  editor.visible = true
}

async function openEdit(row) {
  try {
    const { data } = await get(row.id)
    editor.id = row.id
    editor.form = {
      defKey: data?.defKey ?? '',
      name: data?.name ?? '',
      category: data?.category ?? 'GENERIC',
      bizResourceCode: data?.bizResourceCode ?? '',
      description: data?.description ?? '',
      variableSchemaText: JSON.stringify(data?.variableSchema ?? {}, null, 2),
      bpmnXml: data?.bpmnXml ?? '',
    }
    editor.visible = true
  } catch (error) {
    ElMessage.error(describeFailure(error))
  }
}

async function handleSave() {
  try {
    await editorFormRef.value?.validate()
  } catch {
    return
  }
  saving.value = true
  try {
    const payload = {
      id: editor.id ?? undefined,
      defKey: editor.form.defKey,
      name: editor.form.name,
      category: editor.form.category,
      bizResourceCode: editor.form.bizResourceCode,
      description: editor.form.description,
      variableSchema: JSON.parse(editor.form.variableSchemaText || '{}'),
      bpmnXml: editor.form.bpmnXml,
    }
    const attempt = submitScope.next(payload)
    await save(payload, { idempotencyKey: attempt.key })
    submitScope.reset()
    ElMessage.success('保存成功')
    editor.visible = false
    await loadPage()
  } catch (error) {
    ElMessage.error(describeFailure(error))
  } finally {
    saving.value = false
  }
}

async function handlePublish(row) {
  try {
    await ElMessageBox.confirm(`发布后将冻结为 v${row.defVersion}，不可再修改，确认发布？`, '发布流程定义', {
      type: 'warning',
    })
  } catch {
    return
  }
  await runWrite(() => publish(row.id), '发布成功')
}

async function handleCopy(row) {
  await runWrite(() => copy(row.id), '已复制为新草稿')
}

async function handleState(row, action) {
  const label = { SUSPEND: '停用', RESUME: '启用', ARCHIVE: '归档' }[action] ?? action
  try {
    await ElMessageBox.confirm(`确认${label}流程定义 ${row.defKey} v${row.defVersion}？`, `${label}流程定义`, {
      type: 'warning',
    })
  } catch {
    return
  }
  await runWrite(() => changeState(row.id, action), `${label}成功`)
}

async function handleDelete(row) {
  try {
    await ElMessageBox.confirm(`确认删除草稿 ${row.defKey} v${row.defVersion}？`, '删除流程定义', {
      type: 'warning',
    })
  } catch {
    return
  }
  await runWrite(() => del(row.id), '删除成功')
}

async function runWrite(execute, successMessage) {
  try {
    const attempt = submitScope.next({ action: successMessage })
    await execute(attempt.key)
    submitScope.reset()
    ElMessage.success(successMessage)
    await loadPage()
  } catch (error) {
    ElMessage.error(describeFailure(error))
  }
}

async function openVersions(row) {
  versions.defKey = row.defKey
  versions.visible = true
  versions.loading = true
  try {
    const { data } = await getVersions(row.defKey)
    versions.rows = data ?? []
  } catch (error) {
    versions.rows = []
    ElMessage.error(describeFailure(error))
  } finally {
    versions.loading = false
  }
}

async function openDiff(row) {
  try {
    const { data } = await getVersions(row.defKey)
    const options = data ?? []
    diffState.options = options
    diffState.result = null
    diffState.error = ''
    const other = options.find((item) => item.id !== row.id)
    diffState.fromId = other?.id ?? row.id
    diffState.toId = row.id
    diffState.visible = true
    if (diffState.fromId && diffState.toId) {
      await runDiff()
    }
  } catch (error) {
    ElMessage.error(describeFailure(error))
  }
}

async function runDiff() {
  diffState.loading = true
  diffState.result = null
  diffState.error = ''
  try {
    const { data } = await diff(diffState.fromId, diffState.toId)
    diffState.result = data
  } catch (error) {
    diffState.error = describeFailure(error)
  } finally {
    diffState.loading = false
  }
}

onMounted(loadPage)
</script>

<style scoped>
.wf-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.wf-header__title {
  font-weight: 600;
}

.wf-filter {
  width: 140px;
}

.wf-pager {
  margin-top: 16px;
  justify-content: flex-end;
}

.wf-diff-select {
  width: 200px;
}

.wf-diff {
  margin-top: 16px;
  line-height: 1.8;
}
</style>
