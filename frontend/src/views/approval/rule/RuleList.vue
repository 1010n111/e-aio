<template>
  <div class="app-container">
    <el-card shadow="never">
      <template #header>
        <div class="card-header">
          <div>
            <span>审批规则</span>
            <span class="subtitle">按组织具体度、优先级和生效时间匹配，命中规则决定发起的目标流程定义</span>
          </div>
          <el-button
            v-hasPermi="[RULE_PERMISSIONS.save]"
            type="primary"
            @click="openCreate"
          >
            新增规则
          </el-button>
        </div>
      </template>

      <el-form
        :model="query"
        inline
        class="filter-form"
        @submit.prevent="handleQuery"
      >
        <el-form-item label="业务类型">
          <el-input
            v-model="query.bizType"
            placeholder="如 expense"
            clearable
            style="width: 180px"
          />
        </el-form-item>
        <el-form-item label="关键字">
          <el-input
            v-model="query.keyword"
            placeholder="规则编码/名称"
            clearable
            style="width: 200px"
          />
        </el-form-item>
        <el-form-item label="状态">
          <el-select
            v-model="query.enabled"
            placeholder="全部状态"
            clearable
            style="width: 130px"
          >
            <el-option
              label="启用"
              :value="true"
            />
            <el-option
              label="停用"
              :value="false"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="组织">
          <el-input
            v-model="query.orgIdText"
            placeholder="组织 ID，空为全部"
            clearable
            style="width: 160px"
          />
        </el-form-item>
        <el-form-item>
          <el-button
            v-hasPermi="[RULE_PERMISSIONS.list]"
            type="primary"
            @click="handleQuery"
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
      />

      <el-table
        v-loading="loading"
        :data="rows"
        border
        empty-text="暂无审批规则"
      >
        <el-table-column
          prop="ruleCode"
          label="规则编码"
          min-width="140"
        />
        <el-table-column
          prop="name"
          label="规则名称"
          min-width="150"
        />
        <el-table-column
          prop="bizType"
          label="业务类型"
          width="120"
        />
        <el-table-column
          label="组织"
          width="130"
        >
          <template #default="{ row }">{{ row.orgId === 0 ? '全局' : `组织 ${row.orgId}` }}</template>
        </el-table-column>
        <el-table-column
          prop="priority"
          label="优先级"
          width="90"
          align="center"
        />
        <el-table-column
          prop="targetDefKey"
          label="目标流程"
          min-width="150"
        />
        <el-table-column
          label="生效时间"
          min-width="210"
        >
          <template #default="{ row }">{{ effectiveText(row) }}</template>
        </el-table-column>
        <el-table-column
          label="状态"
          width="90"
        >
          <template #default="{ row }">
            <el-tag :type="row.enabled ? 'success' : 'info'">{{ row.enabled ? '启用' : '停用' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column
          prop="description"
          label="描述"
          min-width="160"
          show-overflow-tooltip
        />
        <el-table-column
          label="操作"
          width="200"
          fixed="right"
        >
          <template #default="{ row }">
            <el-button
              v-hasPermi="[RULE_PERMISSIONS.save]"
              link
              type="primary"
              @click="openEdit(row)"
            >
              编辑
            </el-button>
            <el-button
              v-hasPermi="[RULE_PERMISSIONS.del]"
              link
              type="danger"
              @click="handleDelete(row)"
            >
              删除
            </el-button>
          </template>
        </el-table-column>
      </el-table>

      <div class="pagination-row">
        <el-pagination
          v-model:current-page="page.pageNum"
          v-model:page-size="page.pageSize"
          :total="page.total"
          :page-sizes="[10, 20, 50, 100]"
          layout="total, sizes, prev, pager, next, jumper"
          @current-change="handlePageChange"
          @size-change="handleSizeChange"
        />
      </div>
    </el-card>

    <el-dialog
      v-model="editor.visible"
      :title="editor.id ? '编辑审批规则' : '新增审批规则'"
      width="720px"
      destroy-on-close
    >
      <el-form
        ref="editorFormRef"
        :model="editor.form"
        :rules="formRules"
        label-width="110px"
      >
        <el-form-item
          label="规则编码"
          prop="ruleCode"
        >
          <el-input
            v-model="editor.form.ruleCode"
            placeholder="如 amount_rule"
            maxlength="64"
          />
        </el-form-item>
        <el-form-item
          label="规则名称"
          prop="name"
        >
          <el-input
            v-model="editor.form.name"
            maxlength="128"
          />
        </el-form-item>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item
              label="业务类型"
              prop="bizType"
            >
              <el-input
                v-model="editor.form.bizType"
                placeholder="如 expense"
              />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item
              label="组织 ID"
              prop="orgId"
            >
              <el-input-number
                v-model="editor.form.orgId"
                :min="0"
                :controls="false"
                controls-position="right"
                style="width: 100%"
              />
            </el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item
              label="优先级"
              prop="priority"
            >
              <el-input-number
                v-model="editor.form.priority"
                :min="0"
                :max="9999"
                controls-position="right"
                style="width: 100%"
              />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item
              label="启用"
              prop="enabled"
            >
              <el-switch v-model="editor.form.enabled" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item
          label="目标流程"
          prop="targetDefKey"
        >
          <el-input
            v-model="editor.form.targetDefKey"
            placeholder="已发布的 APPROVAL 流程 defKey"
          />
        </el-form-item>
        <el-form-item label="生效时间">
          <el-date-picker
            v-model="editor.form.effectiveRange"
            type="datetimerange"
            range-separator="至"
            start-placeholder="生效开始（可空）"
            end-placeholder="生效结束（可空）"
            value-format="YYYY-MM-DDTHH:mm:ss"
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item
          label="匹配条件"
          prop="conditionText"
        >
          <el-input
            v-model="editor.form.conditionText"
            type="textarea"
            :rows="8"
            placeholder="{&quot;all&quot;:[{&quot;field&quot;:&quot;amount&quot;,&quot;op&quot;:&quot;GE&quot;,&quot;value&quot;:1000}]}"
          />
          <div class="condition-hint">
            支持字段 amount / applicantLevel / orgId；空对象或留空表示恒匹配。
            <el-button
              link
              type="primary"
              @click="formatCondition"
            >
              校验并格式化
            </el-button>
          </div>
        </el-form-item>
        <el-form-item
          label="描述"
          prop="description"
        >
          <el-input
            v-model="editor.form.description"
            type="textarea"
            :rows="2"
            maxlength="512"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="editor.visible = false">取消</el-button>
        <el-button
          v-hasPermi="[RULE_PERMISSIONS.save]"
          type="primary"
          :loading="saving"
          @click="handleSave"
        >
          保存
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'

import { newIdempotencyScope } from '@/api/idempotency'
import {
  RULE_PERMISSIONS,
  del,
  describeFailure,
  getPage,
  save,
} from '@/api/approval/rule'

const query = reactive({
  bizType: '',
  keyword: '',
  enabled: null,
  orgIdText: '',
})

const page = reactive({
  pageNum: 1,
  pageSize: 10,
  total: 0,
})

const rows = ref([])
const loading = ref(false)
const saving = ref(false)
const error = ref('')
const editorFormRef = ref(null)
const submitScope = newIdempotencyScope()

const editor = reactive({
  visible: false,
  id: null,
  form: emptyEditor(),
})

const formRules = {
  ruleCode: [{ required: true, message: '请输入规则编码', trigger: 'blur' }],
  name: [{ required: true, message: '请输入规则名称', trigger: 'blur' }],
  bizType: [{ required: true, message: '请输入业务类型', trigger: 'blur' }],
  orgId: [{ required: true, message: '请输入组织 ID（0 表示全局）', trigger: 'blur' }],
  targetDefKey: [{ required: true, message: '请输入目标流程定义编码', trigger: 'blur' }],
  conditionText: [{ validator: validateConditionText, trigger: 'blur' }],
}

function emptyEditor() {
  return {
    ruleCode: '',
    name: '',
    bizType: '',
    orgId: 0,
    priority: 100,
    targetDefKey: '',
    enabled: true,
    description: '',
    conditionText: '{}',
    effectiveRange: null,
  }
}

function parseOrgId() {
  const text = String(query.orgIdText ?? '').trim()
  if (text === '') {
    return undefined
  }
  const value = Number(text)
  return Number.isInteger(value) && value >= 0 ? value : undefined
}

function parseCondition(text) {
  const raw = String(text ?? '').trim()
  if (raw === '') {
    return {}
  }
  const parsed = JSON.parse(raw)
  if (!parsed || typeof parsed !== 'object' || Array.isArray(parsed)) {
    throw new Error('匹配条件必须是 JSON 对象')
  }
  return parsed
}

function validateConditionText(_rule, value, callback) {
  try {
    parseCondition(value)
    callback()
  } catch (err) {
    callback(new Error(err instanceof SyntaxError ? '匹配条件不是合法 JSON' : err.message))
  }
}

function formatCondition() {
  try {
    editor.form.conditionText = JSON.stringify(parseCondition(editor.form.conditionText), null, 2)
  } catch (err) {
    ElMessage.error(err instanceof SyntaxError ? '匹配条件不是合法 JSON' : err.message)
  }
}

function formatTime(value) {
  if (!value) {
    return '-'
  }
  const at = new Date(value)
  return Number.isNaN(at.getTime()) ? String(value) : at.toLocaleString()
}

function effectiveText(row) {
  if (!row.effectiveFrom && !row.effectiveTo) {
    return '长期有效'
  }
  return `${formatTime(row.effectiveFrom)} ~ ${formatTime(row.effectiveTo)}`
}

function toInputTime(value) {
  if (!value) {
    return null
  }
  const at = new Date(value)
  if (Number.isNaN(at.getTime())) {
    return null
  }
  const pad = (n) => String(n).padStart(2, '0')
  return `${at.getFullYear()}-${pad(at.getMonth() + 1)}-${pad(at.getDate())}T${pad(at.getHours())}:${pad(at.getMinutes())}:${pad(at.getSeconds())}`
}

function toInstant(value) {
  if (!value) {
    return undefined
  }
  const at = new Date(value)
  return Number.isNaN(at.getTime()) ? undefined : at.toISOString()
}

async function loadPage() {
  loading.value = true
  error.value = ''
  try {
    const { data } = await getPage({
      bizType: query.bizType,
      keyword: query.keyword,
      enabled: query.enabled,
      orgId: parseOrgId(),
      pageNum: page.pageNum,
      pageSize: page.pageSize,
    })
    rows.value = data?.records ?? []
    page.total = data?.total ?? 0
  } catch (err) {
    rows.value = []
    page.total = 0
    error.value = describeFailure(err)
  } finally {
    loading.value = false
  }
}

function handleQuery() {
  page.pageNum = 1
  loadPage()
}

function handleReset() {
  query.bizType = ''
  query.keyword = ''
  query.enabled = null
  query.orgIdText = ''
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

function openCreate() {
  editor.id = null
  editor.form = emptyEditor()
  editor.visible = true
  submitScope.reset()
}

function openEdit(row) {
  editor.id = row.id
  editor.form = {
    ruleCode: row.ruleCode ?? '',
    name: row.name ?? '',
    bizType: row.bizType ?? '',
    orgId: row.orgId ?? 0,
    priority: row.priority ?? 100,
    targetDefKey: row.targetDefKey ?? '',
    enabled: row.enabled !== false,
    description: row.description ?? '',
    conditionText: JSON.stringify(row.conditionJson ?? {}, null, 2),
    effectiveRange:
      row.effectiveFrom || row.effectiveTo
        ? [toInputTime(row.effectiveFrom), toInputTime(row.effectiveTo)]
        : null,
  }
  editor.visible = true
  submitScope.reset()
}

async function handleSave() {
  if (!editorFormRef.value) {
    return
  }
  try {
    await editorFormRef.value.validate()
  } catch {
    return
  }
  let conditionJson
  try {
    conditionJson = parseCondition(editor.form.conditionText)
  } catch (err) {
    ElMessage.error(err instanceof SyntaxError ? '匹配条件不是合法 JSON' : err.message)
    return
  }
  const range = editor.form.effectiveRange
  const payload = {
    id: editor.id ?? undefined,
    ruleCode: editor.form.ruleCode,
    name: editor.form.name,
    bizType: editor.form.bizType,
    orgId: editor.form.orgId,
    priority: editor.form.priority,
    conditionJson,
    targetDefKey: editor.form.targetDefKey,
    enabled: editor.form.enabled,
    description: editor.form.description,
    effectiveFrom: toInstant(range?.[0]),
    effectiveTo: toInstant(range?.[1]),
  }
  saving.value = true
  try {
    const attempt = submitScope.next(payload)
    await save(payload, { idempotencyKey: attempt.key })
    submitScope.reset()
    ElMessage.success('保存成功')
    editor.visible = false
    await loadPage()
  } catch (err) {
    ElMessage.error(describeFailure(err))
  } finally {
    saving.value = false
  }
}

async function handleDelete(row) {
  try {
    await ElMessageBox.confirm(`确认删除审批规则「${row.name || row.ruleCode}」？删除后不再参与匹配。`, '删除确认', {
      type: 'warning',
      confirmButtonText: '删除',
      cancelButtonText: '取消',
    })
  } catch {
    return
  }
  try {
    const attempt = submitScope.next({ action: 'delete', ruleId: row.id })
    await del(row.id, { idempotencyKey: attempt.key })
    submitScope.reset()
    ElMessage.success('删除成功')
    await loadPage()
  } catch (err) {
    ElMessage.error(describeFailure(err))
  }
}

onMounted(loadPage)
</script>

<style scoped>
.card-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.subtitle {
  margin-left: 12px;
  color: var(--el-text-color-secondary);
  font-size: 12px;
}

.filter-form {
  margin-bottom: 8px;
}

.page-alert {
  margin-bottom: 12px;
}

.pagination-row {
  display: flex;
  justify-content: flex-end;
  margin-top: 16px;
}

.condition-hint {
  margin-top: 4px;
  color: var(--el-text-color-secondary);
  font-size: 12px;
  line-height: 1.6;
}

@media (max-width: 768px) {
  .card-header {
    align-items: flex-start;
    flex-direction: column;
    gap: 8px;
  }

  .subtitle {
    display: block;
    margin-left: 0;
    margin-top: 4px;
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

  .pagination-row {
    justify-content: flex-start;
    overflow-x: auto;
  }
}
</style>
