<template>
  <div class="app-container">
    <el-card shadow="never">
      <template #header>
        <div class="card-header">
          <span>表单模板</span>
          <el-button
            v-hasPermi="[FORM_PERMISSIONS.save]"
            type="primary"
            @click="openCreate"
          >
            新增表单模板
          </el-button>
        </div>
      </template>

      <el-form
        :model="query"
        inline
        class="filter-form"
        @submit.prevent="handleSearch"
      >
        <el-form-item label="模板编码">
          <el-input
            v-model="query.formKey"
            placeholder="如 expense"
            clearable
            style="width: 180px"
          />
        </el-form-item>
        <el-form-item label="状态">
          <el-select
            v-model="query.status"
            placeholder="全部状态"
            clearable
            style="width: 150px"
          >
            <el-option
              v-for="status in FORM_STATUSES"
              :key="status"
              :label="statusLabel(status)"
              :value="status"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="名称">
          <el-input
            v-model="query.keyword"
            placeholder="模板名称"
            clearable
            style="width: 180px"
          />
        </el-form-item>
        <el-form-item>
          <el-button
            v-hasPermi="[FORM_PERMISSIONS.list]"
            type="primary"
            @click="handleSearch"
          >
            查询
          </el-button>
          <el-button @click="handleReset">重置</el-button>
        </el-form-item>
      </el-form>

      <el-alert
        v-if="error"
        type="error"
        :closable="false"
        show-icon
        class="page-alert"
        :title="error"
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

      <el-table
        v-loading="loading"
        :data="rows"
        border
        empty-text="暂无表单模板"
      >
        <el-table-column
          prop="formKey"
          label="模板编码"
          min-width="140"
        />
        <el-table-column
          prop="name"
          label="模板名称"
          min-width="160"
        />
        <el-table-column
          prop="formVersion"
          label="版本"
          width="80"
        />
        <el-table-column
          label="状态"
          width="110"
        >
          <template #default="{ row }">
            <el-tag :type="statusTag(row.status)">{{ statusLabel(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column
          label="绑定"
          min-width="180"
        >
          <template #default="{ row }">
            <span v-if="row.bindings && row.bindings.length">{{ row.bindings.join('、') }}</span>
            <span
              v-else
              class="muted"
            >未绑定</span>
          </template>
        </el-table-column>
        <el-table-column
          prop="description"
          label="描述"
          min-width="180"
          show-overflow-tooltip
        />
        <el-table-column
          label="发布时间"
          width="180"
        >
          <template #default="{ row }">{{ formatTime(row.publishedAt) }}</template>
        </el-table-column>
        <el-table-column
          label="操作"
          width="330"
          fixed="right"
        >
          <template #default="{ row }">
            <el-button
              v-hasPermi="[FORM_PERMISSIONS.query]"
              link
              type="primary"
              @click="openPreview(row)"
            >
              预览
            </el-button>
            <el-button
              v-hasPermi="[FORM_PERMISSIONS.query]"
              link
              type="primary"
              @click="openValidate(row)"
            >
              校验数据
            </el-button>
            <el-button
              v-if="row.status === 'DRAFT'"
              v-hasPermi="[FORM_PERMISSIONS.save]"
              link
              type="primary"
              @click="openEdit(row)"
            >
              编辑
            </el-button>
            <el-button
              v-hasPermi="[FORM_PERMISSIONS.save]"
              link
              type="primary"
              @click="openCopy(row)"
            >
              复制新版本
            </el-button>
            <el-button
              v-if="row.status === 'DRAFT'"
              v-hasPermi="[FORM_PERMISSIONS.publish]"
              link
              type="success"
              @click="handlePublish(row)"
            >
              发布
            </el-button>
            <el-button
              v-if="row.status === 'PUBLISHED'"
              v-hasPermi="[FORM_PERMISSIONS.archive]"
              link
              type="warning"
              @click="handleArchive(row)"
            >
              归档
            </el-button>
          </template>
        </el-table-column>
      </el-table>

      <el-pagination
        v-if="total > 0"
        class="pager"
        background
        layout="total, sizes, prev, pager, next"
        :total="total"
        :current-page="query.pageNum"
        :page-size="query.pageSize"
        :page-sizes="[10, 20, 50]"
        @current-change="handlePageChange"
        @size-change="handleSizeChange"
      />
    </el-card>

    <el-dialog
      v-model="editor.visible"
      :title="editor.form.id ? '编辑表单模板' : '新增表单模板'"
      width="760px"
    >
      <el-form
        :model="editor.form"
        label-width="110px"
      >
        <el-form-item
          label="模板编码"
          required
        >
          <el-input
            v-model="editor.form.formKey"
            :disabled="Boolean(editor.form.id)"
            placeholder="如 expense"
          />
        </el-form-item>
        <el-form-item
          label="模板名称"
          required
        >
          <el-input
            v-model="editor.form.name"
            placeholder="如 费用报销单"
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
          label="Schema JSON"
          required
        >
          <el-input
            v-model="editor.form.schemaText"
            type="textarea"
            :rows="10"
            class="mono-input"
          />
        </el-form-item>
        <el-form-item label="UI Schema JSON">
          <el-input
            v-model="editor.form.uiText"
            type="textarea"
            :rows="6"
            class="mono-input"
          />
        </el-form-item>
        <el-form-item
          v-if="editor.errors.length"
          label="校验结果"
        >
          <el-alert
            type="error"
            :closable="false"
            show-icon
            title="表单模板校验未通过"
          >
            <ul class="error-list">
              <li
                v-for="(item, index) in editor.errors"
                :key="index"
              >
                {{ item }}
              </li>
            </ul>
          </el-alert>
        </el-form-item>
        <el-form-item label="实时预览">
          <div class="preview-fields">
            <div
              v-for="field in editorPreviewFields"
              :key="field.name"
              class="preview-field"
            >
              <span class="preview-label">{{ field.label }}</span>
              <span class="preview-type">{{ field.type }}</span>
              <span class="preview-meta">{{ field.required ? '必填' : '选填' }}{{ field.enumText }}</span>
            </div>
            <span
              v-if="!editorPreviewFields.length"
              class="muted"
            >Schema 解析后展示字段预览</span>
          </div>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="editor.visible = false">取消</el-button>
        <el-button @click="checkEditor">校验</el-button>
        <el-button
          type="primary"
          :loading="editor.saving"
          @click="submitEditor"
        >
          保存草稿
        </el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-model="preview.visible"
      title="表单模板预览"
      width="680px"
    >
      <div v-if="preview.schema">
        <p class="preview-summary">
          {{ preview.row.formKey }} · v{{ preview.row.formVersion }} · {{ statusLabel(preview.row.status) }}
        </p>
        <div
          v-for="(section, index) in preview.sections"
          :key="index"
          class="preview-section"
        >
          <h4>{{ section.title || '基本信息' }}</h4>
          <div
            v-for="field in section.fields"
            :key="field.name"
            class="preview-field"
          >
            <span class="preview-label">{{ field.label }}</span>
            <span class="preview-type">{{ field.type }}</span>
            <span class="preview-meta">
              {{ field.required ? '必填' : '选填' }}{{ field.enumText }}{{ field.ruleText }}
            </span>
            <el-tag
              v-if="field.readOnly"
              size="small"
              type="info"
            >
              只读
            </el-tag>
          </div>
        </div>
      </div>
      <span
        v-else
        class="muted"
      >Schema 解析失败：{{ preview.error }}</span>
      <template #footer>
        <el-button @click="preview.visible = false">关闭</el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-model="validator.visible"
      title="数据校验"
      width="640px"
    >
      <el-form label-width="100px">
        <el-form-item label="模板">
          <span>{{ validator.row?.formKey }} · v{{ validator.row?.formVersion }}</span>
        </el-form-item>
        <el-form-item label="表单数据">
          <el-input
            v-model="validator.dataText"
            type="textarea"
            :rows="8"
            class="mono-input"
          />
        </el-form-item>
        <el-form-item
          v-if="validator.result"
          label="校验结果"
        >
          <el-alert
            :type="validator.result.valid ? 'success' : 'error'"
            :closable="false"
            show-icon
            :title="validator.result.valid ? '数据校验通过' : '数据校验失败'"
          >
            <ul
              v-if="!validator.result.valid"
              class="error-list"
            >
              <li
                v-for="(item, index) in validator.result.errors"
                :key="index"
              >
                {{ item.field || item.path || '-' }}：{{ item.message }}
              </li>
            </ul>
          </el-alert>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="validator.visible = false">关闭</el-button>
        <el-button
          v-hasPermi="[FORM_PERMISSIONS.query]"
          type="primary"
          :loading="validator.running"
          @click="runValidate"
        >
          校验
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'

import {
  FORM_PERMISSIONS,
  FORM_STATUSES,
  archive,
  describeFailure,
  get,
  getPage,
  parseJsonObject,
  publish,
  save,
  validate,
  validateSchema,
  validateUiSchema,
} from '@/api/workflow/form'

const query = reactive({
  formKey: '',
  status: '',
  keyword: '',
  pageNum: 1,
  pageSize: 10,
})

const rows = ref([])
const total = ref(0)
const loading = ref(false)
const error = ref('')

const editor = reactive({
  visible: false,
  saving: false,
  errors: [],
  form: {
    id: null,
    formKey: '',
    name: '',
    description: '',
    schemaText: '',
    uiText: '',
  },
})

const preview = reactive({
  visible: false,
  row: null,
  schema: null,
  error: '',
  sections: [],
})

const validator = reactive({
  visible: false,
  running: false,
  row: null,
  dataText: '{}',
  result: null,
})

const defaultSchemaText = JSON.stringify(
  {
    type: 'object',
    properties: {
      title: { type: 'string', maxLength: 100 },
    },
    required: ['title'],
  },
  null,
  2,
)

const defaultUiText = JSON.stringify(
  {
    sections: [{ title: '基本信息', fields: [{ field: 'title', widget: 'text', span: 24 }] }],
  },
  null,
  2,
)

function statusLabel(status) {
  return { DRAFT: '草稿', PUBLISHED: '已发布', ARCHIVED: '已归档' }[status] || status
}

function statusTag(status) {
  return { DRAFT: 'info', PUBLISHED: 'success', ARCHIVED: 'warning' }[status] || 'info'
}

function formatTime(value) {
  if (!value) {
    return '-'
  }
  return String(value).replace('T', ' ').slice(0, 19)
}

function fieldMeta(schema, name, required) {
  const node = schema?.properties?.[name] || {}
  const enumText = Array.isArray(node.enum) ? ` | 枚举: ${node.enum.join('/')}` : ''
  const rules = []
  if (node.minLength !== undefined || node.maxLength !== undefined) {
    rules.push(`长度 ${node.minLength ?? 0}-${node.maxLength ?? '∞'}`)
  }
  if (node.minimum !== undefined || node.maximum !== undefined) {
    rules.push(`范围 ${node.minimum ?? '-∞'}-${node.maximum ?? '∞'}`)
  }
  if (node.format) {
    rules.push(node.format)
  }
  return {
    name,
    label: node.title || name,
    type: node.type || '-',
    required,
    enumText,
    ruleText: rules.length ? ` | ${rules.join(' | ')}` : '',
    readOnly: Boolean(node.readOnly),
  }
}

function previewFields(schema, uiSchema) {
  const requiredList = Array.isArray(schema.required) ? schema.required : []
  const fieldNames = Object.keys(schema.properties || {})
  const sections =
    uiSchema && Array.isArray(uiSchema.sections) && uiSchema.sections.length
      ? uiSchema.sections
      : [{ title: '基本信息', fields: fieldNames.map((field) => ({ field })) }]
  return sections.map((section) => ({
    title: section.title,
    fields: (section.fields || [])
      .filter((item) => item && typeof item.field === 'string' && item.field in (schema.properties || {}))
      .map((item) => {
        const meta = fieldMeta(schema, item.field, requiredList.includes(item.field))
        return { ...meta, widget: item.widget || '', span: item.span || 24 }
      }),
  }))
}

const editorPreviewFields = ref([])

watch(
  () => editor.form.schemaText,
  () => {
    try {
      const parsed = JSON.parse(editor.form.schemaText)
      editorPreviewFields.value = previewFields(parsed, null).flatMap((section) => section.fields)
    } catch {
      editorPreviewFields.value = []
    }
  },
)

async function load() {
  loading.value = true
  error.value = ''
  try {
    const { data } = await getPage(query)
    rows.value = data?.records || []
    total.value = data?.total || 0
  } catch (e) {
    rows.value = []
    total.value = 0
    error.value = describeFailure(e)
  } finally {
    loading.value = false
  }
}

function handleSearch() {
  query.pageNum = 1
  load()
}

function handleReset() {
  query.formKey = ''
  query.status = ''
  query.keyword = ''
  query.pageNum = 1
  load()
}

function handlePageChange(page) {
  query.pageNum = page
  load()
}

function handleSizeChange(size) {
  query.pageSize = size
  query.pageNum = 1
  load()
}

function openEditor(form) {
  editor.form = {
    id: form.id ?? null,
    formKey: form.formKey || '',
    name: form.name || '',
    description: form.description || '',
    schemaText: form.schemaText ?? defaultSchemaText,
    uiText: form.uiText ?? defaultUiText,
  }
  editor.errors = []
  editor.visible = true
}

function openCreate() {
  openEditor({})
}

async function openEdit(row) {
  try {
    const { data: detail } = await get(row.id)
    openEditor({
      id: detail.id,
      formKey: detail.formKey,
      name: detail.name,
      description: detail.description,
      schemaText: JSON.stringify(detail.schemaJson ?? {}, null, 2),
      uiText: detail.uiSchemaJson ? JSON.stringify(detail.uiSchemaJson, null, 2) : '',
    })
  } catch (e) {
    ElMessage.error(describeFailure(e))
  }
}

async function openCopy(row) {
  try {
    const detail = await get(row.id)
    openEditor({
      formKey: detail.formKey,
      name: detail.name,
      description: detail.description,
      schemaText: JSON.stringify(detail.schemaJson ?? {}, null, 2),
      uiText: detail.uiSchemaJson ? JSON.stringify(detail.uiSchemaJson, null, 2) : '',
    })
  } catch (e) {
    ElMessage.error(describeFailure(e))
  }
}

function collectEditor() {
  const errors = []
  if (!editor.form.formKey.trim()) {
    errors.push('模板编码不能为空')
  }
  if (!editor.form.name.trim()) {
    errors.push('模板名称不能为空')
  }
  const schemaParsed = parseJsonObject(editor.form.schemaText)
  if (!schemaParsed.ok) {
    errors.push(`Schema：${schemaParsed.error}`)
  } else {
    errors.push(...validateSchema(schemaParsed.value).map((item) => `Schema：${item}`))
  }
  let uiValue
  if (editor.form.uiText.trim()) {
    const uiParsed = parseJsonObject(editor.form.uiText)
    if (!uiParsed.ok) {
      errors.push(`UI Schema：${uiParsed.error}`)
    } else {
      uiValue = uiParsed.value
      errors.push(...validateUiSchema(uiValue).map((item) => `UI Schema：${item}`))
    }
  }
  return { errors, schema: schemaParsed.value, uiSchema: uiValue }
}

function checkEditor() {
  const { errors, schema } = collectEditor()
  editor.errors = errors
  if (errors.length) {
    ElMessage.error(`校验未通过：共 ${errors.length} 项问题`)
    return false
  }
  editorPreviewFields.value = previewFields(schema, null).flatMap((section) => section.fields)
  ElMessage.success('表单模板校验通过')
  return true
}

async function submitEditor() {
  const { errors, schema, uiSchema } = collectEditor()
  editor.errors = errors
  if (errors.length) {
    ElMessage.error(`校验未通过：共 ${errors.length} 项问题`)
    return
  }
  editor.saving = true
  try {
    await save({
      id: editor.form.id,
      formKey: editor.form.formKey,
      name: editor.form.name,
      description: editor.form.description,
      schemaJson: schema,
      uiSchemaJson: uiSchema,
    })
    ElMessage.success(editor.form.id ? '表单模板已保存' : '表单模板创建成功')
    editor.visible = false
    await load()
  } catch (e) {
    ElMessage.error(describeFailure(e))
  } finally {
    editor.saving = false
  }
}

async function handlePublish(row) {
  try {
    await ElMessageBox.confirm(`发布 ${row.formKey} v${row.formVersion} 后版本不可修改，确认发布？`, '发布表单模板', {
      type: 'warning',
    })
  } catch {
    return
  }
  try {
    await publish(row.id)
    ElMessage.success('表单模板已发布')
    await load()
  } catch (e) {
    ElMessage.error(describeFailure(e))
  }
}

async function handleArchive(row) {
  try {
    await ElMessageBox.confirm(`归档后不可再发起使用 ${row.formKey} 的新流程实例，确认归档？`, '归档表单模板', {
      type: 'warning',
    })
  } catch {
    return
  }
  try {
    await archive(row.id)
    ElMessage.success('表单模板已归档')
    await load()
  } catch (e) {
    ElMessage.error(describeFailure(e))
  }
}

function openPreview(row) {
  preview.row = row
  preview.visible = true
  preview.error = ''
  preview.schema = null
  preview.sections = []
  try {
    const schema = row.schemaJson
    if (!schema || typeof schema !== 'object') {
      preview.error = '未返回 Schema'
      return
    }
    preview.schema = schema
    preview.sections = previewFields(schema, row.uiSchemaJson)
  } catch (e) {
    preview.error = e.message
  }
}

function openValidate(row) {
  validator.row = row
  validator.dataText = '{}'
  validator.result = null
  validator.visible = true
}

async function runValidate() {
  const parsed = parseJsonObject(validator.dataText)
  if (!parsed.ok) {
    ElMessage.error(`数据：${parsed.error}`)
    return
  }
  validator.running = true
  try {
    const { data: result } = await validate(validator.row.id, parsed.value)
    validator.result = {
      valid: Boolean(result?.valid),
      errors: result?.errors || [],
    }
    ElMessage.success(validator.result.valid ? '数据校验通过' : '数据校验未通过')
  } catch (e) {
    ElMessage.error(describeFailure(e))
  } finally {
    validator.running = false
  }
}

load()
</script>

<style scoped>
.card-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.filter-form {
  margin-bottom: 12px;
}

.page-alert {
  margin-bottom: 12px;
}

.pager {
  margin-top: 12px;
  justify-content: flex-end;
  display: flex;
}

.muted {
  color: #909399;
}

.mono-input :deep(textarea) {
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
}

.error-list {
  margin: 4px 0 0;
  padding-left: 18px;
}

.preview-fields {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  width: 100%;
}

.preview-section h4 {
  margin: 12px 0 8px;
}

.preview-field {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 4px 8px;
  border: 1px solid #ebeef5;
  border-radius: 4px;
}

.preview-label {
  font-weight: 600;
}

.preview-type {
  color: #409eff;
}

.preview-meta {
  color: #909399;
  font-size: 12px;
}

.preview-summary {
  color: #606266;
  margin-bottom: 8px;
}

@media (max-width: 768px) {
  .card-header {
    align-items: flex-start;
    flex-direction: column;
    gap: 8px;
  }

  .filter-form :deep(.el-form-item) {
    display: flex;
    width: 100%;
    margin-right: 0;
  }

  .filter-form :deep(.el-form-item__content) {
    flex: 1;
  }

  .filter-form :deep(.el-input),
  .filter-form :deep(.el-select) {
    width: 100% !important;
  }

  .pager {
    justify-content: flex-start;
    overflow-x: auto;
  }

  .preview-field {
    width: 100%;
  }
}
</style>
