<template>
  <el-card shadow="never">
    <template #header>
      <PageHeader title="参数管理">
        <template #actions>
          <el-button
            v-hasPermi="[PARAM_PERMISSIONS.add]"
            type="primary"
            :disabled="loading"
            @click="openAdd"
          >
            新增参数
          </el-button>
          <el-button
            v-hasPermi="[PARAM_PERMISSIONS.refresh]"
            :disabled="loading"
            @click="handleRefreshAll"
          >
            刷新全部缓存
          </el-button>
        </template>
      </PageHeader>
    </template>

    <FilterBar
      :loading="loading"
      @query="handleQuery"
      @reset="handleReset"
    >
      <el-form-item label="参数键">
        <el-input
          v-model="form.paramKey"
          placeholder="模糊匹配"
          clearable
        />
      </el-form-item>
      <el-form-item label="级别">
        <el-select
          v-model="form.paramLevel"
          placeholder="全部"
          clearable
          class="param__level"
        >
          <el-option
            v-for="level in PARAM_LEVELS"
            :key="level"
            :label="level"
            :value="level"
          />
        </el-select>
      </el-form-item>
      <el-form-item label="归属 ID">
        <el-input-number
          v-model="form.ownerId"
          :min="0"
          :controls="false"
          placeholder="可选"
          class="param__owner"
        />
      </el-form-item>
      <el-form-item label="分组">
        <el-input
          v-model="form.paramGroup"
          placeholder="可选"
          clearable
        />
      </el-form-item>
      <template #actions>
        <el-button
          v-hasPermi="[PARAM_PERMISSIONS.list]"
          :disabled="loading || !form.paramGroup.trim()"
          @click="loadGroupAll"
        >
          按分组查看全部
        </el-button>
      </template>
    </FilterBar>

    <el-alert
      v-if="allMode"
      class="param__mode"
      type="info"
      :closable="false"
      title="当前为「按分组查看全部」视图（GetAll，结果不分页）"
      description="点「查询」回到分页查询（GetPage）视图。"
    />

    <PageError
      v-if="pageError"
      :message="pageError"
      @retry="reload"
    />
    <el-table
      v-else
      v-loading="loading"
      :data="rows"
      border
      row-key="paramKey"
    >
      <el-table-column
        type="expand"
        label="覆盖候选"
        width="110"
      >
        <template #default="{ row }">
          <div class="param__candidates">
            <p class="param__hint">
              生效顺序 USER &gt; ORG &gt; SYSTEM；<code>encrypted = true</code> 时后端恒下发
              <code>******</code>，前端原样展示、不解密不改写。
            </p>
            <el-table
              :data="orderCandidates(row.candidates)"
              size="small"
              border
              empty-text="无覆盖候选（值来自默认值或 YAML）"
            >
              <el-table-column
                prop="paramLevel"
                label="级别"
                width="100"
              />
              <el-table-column
                prop="ownerId"
                label="归属 ID"
                width="100"
              />
              <el-table-column
                prop="paramValue"
                label="值"
                min-width="180"
                show-overflow-tooltip
              />
              <el-table-column
                prop="valueType"
                label="值类型"
                width="100"
              />
              <el-table-column
                prop="paramGroup"
                label="分组"
                width="120"
              />
              <el-table-column
                label="加密"
                width="80"
              >
                <template #default="{ row: candidate }">{{ candidate.encrypted ? '是' : '否' }}</template>
              </el-table-column>
              <el-table-column
                label="内置"
                width="80"
              >
                <template #default="{ row: candidate }">{{ candidate.builtin ? '是' : '否' }}</template>
              </el-table-column>
              <el-table-column
                label="热更新"
                width="90"
              >
                <template #default="{ row: candidate }">{{ candidate.hotReload ? '是' : '否' }}</template>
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
                <template #default="{ row: candidate }">{{ formatInstant(candidate.updatedAt) }}</template>
              </el-table-column>
            </el-table>
          </div>
        </template>
      </el-table-column>
      <el-table-column
        prop="paramKey"
        label="参数键"
        min-width="220"
        show-overflow-tooltip
      />
      <el-table-column
        label="生效值"
        min-width="200"
      >
        <template #default="{ row }">{{ displayValue(row.effectiveValue) }}</template>
      </el-table-column>
      <el-table-column
        label="来源"
        width="110"
      >
        <template #default="{ row }">
          <el-tag :type="SOURCE_TAG_TYPE[row.source] ?? 'info'">{{ row.source ?? '-' }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column
        label="来源级别"
        width="110"
      >
        <template #default="{ row }">{{ row.sourceLevel ?? '-' }}</template>
      </el-table-column>
      <el-table-column
        label="热更新"
        width="100"
      >
        <template #default="{ row }">
          <el-tag :type="row.hotReload ? 'success' : 'info'">{{ row.hotReload ? '是' : '否' }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column
        label="操作"
        width="230"
        fixed="right"
      >
        <template #default="{ row }">
          <el-button
            v-hasPermi="[PARAM_PERMISSIONS.up]"
            link
            type="primary"
            @click="openEdit(row)"
          >
            编辑
          </el-button>
          <el-tooltip
            :disabled="!deleteBlockReason(row)"
            :content="deleteBlockReason(row)"
            placement="top"
          >
            <span>
              <el-button
                v-hasPermi="[PARAM_PERMISSIONS.del]"
                link
                type="danger"
                :disabled="!!deleteBlockReason(row)"
                @click="handleDelete(rowEditable(row))"
              >
                删除
              </el-button>
            </span>
          </el-tooltip>
          <el-button
            v-hasPermi="[PARAM_PERMISSIONS.refresh]"
            link
            :disabled="!rowEditable(row).id"
            @click="handleRefreshKey(row)"
          >
            刷新缓存
          </el-button>
        </template>
      </el-table-column>
      <template #empty>
        <PageEmpty
          :description="emptyState.description"
          :hint="emptyState.hint"
        >
          <template #action>
            <el-button
              v-if="!hasActiveFilter(form)"
              v-hasPermi="[PARAM_PERMISSIONS.add]"
              type="primary"
              @click="openAdd"
            >
              新增参数
            </el-button>
            <el-button
              v-else
              @click="handleReset"
            >
              清空筛选
            </el-button>
          </template>
        </PageEmpty>
      </template>
    </el-table>

    <el-pagination
      v-if="!allMode"
      v-model:current-page="page.pageNum"
      v-model:page-size="page.pageSize"
      class="param__pager"
      :total="page.total"
      :page-sizes="[10, 20, 50, 100]"
      layout="total, sizes, prev, pager, next"
      @change="loadPage"
    />

    <el-dialog
      v-model="editor.visible"
      :title="editor.title"
      width="560px"
      :close-on-click-modal="false"
    >
      <el-alert
        v-if="editor.encrypted"
        class="param__dialog-alert"
        type="warning"
        :closable="false"
        title="这是加密参数（value_type = SECRET）"
        description="后端只下发 ******，前端拿不到明文。留空 = 保持原值不变（P1-2 册 331 行）；要换值就填新值。"
      />
      <el-alert
        v-if="editor.hotReload === false"
        class="param__dialog-alert"
        type="info"
        :closable="false"
        title="该键不支持热更新：写入后需重启才生效"
      />

      <el-form
        ref="editorFormRef"
        :model="editor.form"
        :rules="RULES"
        label-width="96px"
        @submit.prevent
      >
        <el-form-item
          label="参数键"
          prop="paramKey"
        >
          <el-input
            v-model="editor.form.paramKey"
            :disabled="editor.mode === 'up'"
            maxlength="128"
            show-word-limit
            placeholder="如 platform.file.max-size"
          />
          <span
            v-if="editor.mode === 'up'"
            class="param__field-hint"
          >键是行身份，(键, 级别, 归属) 不可改；改名请删了重建。</span>
        </el-form-item>
        <el-form-item
          label="级别"
          prop="paramLevel"
        >
          <el-select
            v-model="editor.form.paramLevel"
            class="param__level"
          >
            <el-option
              v-for="level in PARAM_LEVELS"
              :key="level"
              :label="level"
              :value="level"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="归属 ID">
          <el-input-number
            v-model="editor.form.ownerId"
            :min="0"
            :controls="false"
            :disabled="editor.form.paramLevel === 'SYSTEM'"
            class="param__owner"
          />
          <span class="param__field-hint">
            {{
              editor.form.paramLevel === 'SYSTEM'
                ? 'SYSTEM 级固定 ownerId=0（否则后端 20006）'
                : 'ORG 级填组织 ID、USER 级填用户 ID，必须大于 0'
            }}
          </span>
        </el-form-item>
        <el-form-item
          label="值类型"
          prop="valueType"
        >
          <el-select
            v-model="editor.form.valueType"
            class="param__type"
          >
            <el-option
              v-for="type in PARAM_VALUE_TYPES"
              :key="type"
              :label="type"
              :value="type"
            />
          </el-select>
        </el-form-item>
        <el-form-item
          label="值"
          prop="paramValue"
        >
          <el-input
            v-model="editor.form.paramValue"
            type="textarea"
            :rows="3"
            :placeholder="editor.encrypted ? '留空 = 保持原值不变' : ''"
          />
        </el-form-item>
        <el-form-item label="分组">
          <el-input
            v-model="editor.form.paramGroup"
            placeholder="可选"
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
          v-hasPermi="[editor.mode === 'add' ? PARAM_PERMISSIONS.add : PARAM_PERMISSIONS.up]"
          type="primary"
          :loading="saving"
          @click="handleSave"
        >
          保存
        </el-button>
      </template>
    </el-dialog>
  </el-card>
</template>

<script setup>
import { computed, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'

import { FORBIDDEN_CODE } from '@/api/codes'
import { newIdempotencyScope } from '@/api/idempotency'
import {
  PARAM_KEY_MAX_LENGTH,
  PARAM_PERMISSIONS,
  PARAM_LEVELS,
  PARAM_VALUE_TYPES,
  add,
  del,
  describeWriteFailure,
  getAll,
  getPage,
  refresh,
  toParamRow,
  up,
} from '@/api/platform/param'
import FilterBar from '@/components/FilterBar.vue'
import PageEmpty from '@/components/PageEmpty.vue'
import PageError from '@/components/PageError.vue'
import PageHeader from '@/components/PageHeader.vue'
import { emptyStateFor, hasActiveFilter } from '@/components/pageState'

const LEVEL_RANK = { USER: 0, ORG: 1, SYSTEM: 2 }

const SOURCE_TAG_TYPE = { DEFAULT: 'info', YAML: 'warning', DB: 'success' }

const DELETE_NO_ROW_HINT = '该参数没有可删除的行（当前值来自默认值或配置文件）'
const DELETE_BUILTIN_HINT = '平台内置参数不可删除（后端返回 20005）'

const form = reactive({ paramKey: '', paramLevel: null, ownerId: null, paramGroup: '' })
const page = reactive({ pageNum: 1, pageSize: 20, total: 0 })
const rows = ref([])
const loading = ref(false)
const pageError = ref('')
const emptyState = computed(() => emptyStateFor('参数', hasActiveFilter(form)))
const allMode = ref(false)
const saving = ref(false)

const editorFormRef = ref(null)

const editor = reactive({
  visible: false,
  mode: 'add',
  title: '新增参数',
  encrypted: false,
  hotReload: true,
  row: null,
  form: emptyEditorForm(),
})

const submitKey = newIdempotencyScope()

const RULES = {
  paramKey: [
    { required: true, message: '参数键必填', trigger: 'blur' },
    { max: PARAM_KEY_MAX_LENGTH, message: `参数键不超过 ${PARAM_KEY_MAX_LENGTH} 字符`, trigger: 'blur' },
  ],
  paramLevel: [{ required: true, message: '级别必填', trigger: 'change' }],
  valueType: [{ required: true, message: '值类型必填', trigger: 'change' }],
  paramValue: [
    {
      validator: (_rule, value, callback) => {
        const text = String(value ?? '').trim()
        if (text === '' || editor.form.valueType === 'STRING' || editor.form.valueType === 'SECRET') {
          callback()
          return
        }
        const bad =
          (editor.form.valueType === 'INT' && !/^-?\d+$/.test(text)) ||
          (editor.form.valueType === 'BOOL' && !/^(true|false)$/i.test(text)) ||
          (editor.form.valueType === 'DECIMAL' && !/^-?\d+(\.\d+)?$/.test(text)) ||
          (editor.form.valueType === 'JSON' && !isJson(text))
        if (bad) {
          callback(new Error(`值不是合法的 ${editor.form.valueType}`))
        } else {
          callback()
        }
      },
      trigger: 'blur',
    },
  ],
}

function emptyEditorForm() {
  return {
    paramKey: '',
    paramLevel: 'SYSTEM',
    ownerId: 0,
    paramValue: '',
    valueType: 'STRING',
    paramGroup: '',
  }
}

function isJson(text) {
  try {
    JSON.parse(text)
    return true
  } catch {
    return false
  }
}

function rowEditable(row) {
  return toParamRow(row)
}

function deleteBlockReason(row) {
  const target = rowEditable(row)
  if (!target.id) {
    return DELETE_NO_ROW_HINT
  }
  if (target.builtin) {
    return DELETE_BUILTIN_HINT
  }
  return ''
}

function orderCandidates(candidates) {
  return [...(candidates ?? [])].sort(
    (left, right) => (LEVEL_RANK[left?.paramLevel] ?? 99) - (LEVEL_RANK[right?.paramLevel] ?? 99),
  )
}

function displayValue(value) {
  return value === null || value === undefined || value === '' ? '-' : value
}

function formatInstant(instant) {
  if (!instant) {
    return '-'
  }
  const at = new Date(instant)
  return Number.isNaN(at.getTime()) ? String(instant) : at.toLocaleString()
}

function describeFailure(error) {
  if (error?.code === FORBIDDEN_CODE) {
    return '无 platform:param:list 权限（code=10403）'
  }
  return `${error?.message ?? '查询失败'}（code=${error?.code ?? 'unknown'}，traceId=${error?.traceId ?? '-'}）`
}

async function loadPage() {
  loading.value = true
  pageError.value = ''
  allMode.value = false
  try {
    const { data } = await getPage({ ...form, pageNum: page.pageNum, pageSize: page.pageSize })
    rows.value = data?.records ?? []
    page.total = data?.total ?? 0
  } catch (error) {
    rows.value = []
    page.total = 0
    pageError.value = describeFailure(error)
  } finally {
    loading.value = false
  }
}

async function loadGroupAll() {
  loading.value = true
  pageError.value = ''
  allMode.value = true
  try {
    const { data } = await getAll({ paramGroup: form.paramGroup })
    rows.value = data ?? []
  } catch (error) {
    rows.value = []
    pageError.value = describeFailure(error)
  } finally {
    loading.value = false
  }
}

function reload() {
  return allMode.value ? loadGroupAll() : loadPage()
}

function handleQuery() {
  page.pageNum = 1
  loadPage()
}

function handleReset() {
  form.paramKey = ''
  form.paramLevel = null
  form.ownerId = null
  form.paramGroup = ''
  page.pageSize = 20
  handleQuery()
}

function openAdd() {
  editor.mode = 'add'
  editor.title = '新增参数'
  editor.row = null
  editor.encrypted = false
  editor.hotReload = true
  editor.form = emptyEditorForm()
  editor.visible = true
}

function openEdit(row) {
  const target = rowEditable(row)
  editor.mode = target.version === null ? 'add' : 'up'
  editor.title = editor.mode === 'up' ? `编辑参数：${target.paramKey}` : `新增参数：${target.paramKey}`
  editor.row = target
  editor.encrypted = target.encrypted
  editor.hotReload = row?.hotReload !== false
  editor.form = {
    paramKey: target.paramKey ?? '',
    paramLevel: target.paramLevel,
    ownerId: target.ownerId,
    paramValue: target.paramValue ?? '',
    valueType: target.valueType,
    paramGroup: target.paramGroup ?? '',
  }
  editor.visible = true
}

async function handleSave() {
  const valid = await editorFormRef.value?.validate().catch(() => false)
  if (!valid) {
    return
  }
  const payload = {
    ...editor.form,
    version: editor.mode === 'up' ? editor.row?.version : null,
  }
  const attempt = submitKey.next(payload)
  saving.value = true
  try {
    if (editor.mode === 'up') {
      await up(payload, { idempotencyKey: attempt.key })
    } else {
      await add(payload, { idempotencyKey: attempt.key })
    }
    submitKey.reset()
    editor.visible = false
    ElMessage.success(editor.hotReload ? '保存成功（已热更新）' : '保存成功（该键需重启生效）')
    await reload()
  } catch (error) {
    ElMessage.error(describeWriteFailure(error))
  } finally {
    saving.value = false
  }
}

async function handleDelete(target) {
  if (!target?.id) {
    ElMessage.warning(DELETE_NO_ROW_HINT)
    return
  }
  if (target.builtin) {
    ElMessage.warning(DELETE_BUILTIN_HINT)
    return
  }
  try {
    await ElMessageBox.confirm(
      `确认删除参数「${target.paramKey}」（${target.paramLevel} / ownerId=${target.ownerId}）？删除后该键回落到 YAML/默认值。`,
      '删除确认',
      { type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消' },
    )
  } catch {
    return
  }
  const attempt = submitKey.next({ id: target.id, version: target.version })
  try {
    await del(target.id, target.version, { idempotencyKey: attempt.key })
    submitKey.reset()
    ElMessage.success('删除成功')
    await reload()
  } catch (error) {
    ElMessage.error(describeWriteFailure(error))
  }
}

async function handleRefreshKey(row) {
  const target = rowEditable(row)
  if (!target.id) {
    ElMessage.warning('该键没有数据库行，无需刷新（值来自 YAML 或默认值）')
    return
  }
  const attempt = submitKey.next({ paramKey: target.paramKey })
  try {
    await refresh(target.paramKey, { idempotencyKey: attempt.key })
    submitKey.reset()
    ElMessage.success(`已刷新 ${target.paramKey} 的缓存`)
    await reload()
  } catch (error) {
    ElMessage.error(describeWriteFailure(error))
  }
}

async function handleRefreshAll() {
  try {
    await ElMessageBox.confirm(
      '确认清空并重载**全部**参数缓存？其他实例最长 60s（L1 TTL）后才看到新值。',
      '刷新全部缓存',
      { type: 'warning', confirmButtonText: '刷新', cancelButtonText: '取消' },
    )
  } catch {
    return
  }
  const attempt = submitKey.next({})
  try {
    await refresh(undefined, { idempotencyKey: attempt.key })
    submitKey.reset()
    ElMessage.success('已刷新全部参数缓存')
    await reload()
  } catch (error) {
    ElMessage.error(describeWriteFailure(error))
  }
}

loadPage()
</script>

<style scoped>
.param__header {
  display: flex;
  align-items: center;
  gap: 8px;
}

.param__header > span {
  flex: 1;
}

.param__level,
.param__owner {
  width: 130px;
}

.param__type {
  width: 160px;
}

.param__mode {
  margin-bottom: 12px;
}

.param__dialog-alert {
  margin-bottom: 12px;
}

.param__field-hint {
  margin-left: 8px;
  color: var(--el-text-color-secondary);
  font-size: 12px;
}

.param__candidates {
  padding: 4px 12px 8px;
}

.param__hint {
  margin: 0 0 8px;
  color: var(--el-text-color-secondary);
  font-size: 13px;
}

.param__pager {
  margin-top: 12px;
  justify-content: flex-end;
}
</style>
