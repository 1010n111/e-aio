<template>
  <el-card shadow="never">
    <template #header>
      <div class="mdm-header">
        <span>主数据配置</span>
        <el-tag
          v-if="selectedTypeCode"
          type="info"
        >
          当前类型：{{ selectedTypeName || selectedTypeCode }}
        </el-tag>
      </div>
    </template>

    <el-tabs
      v-model="activeTab"
      @tab-change="handleTabChange"
    >
      <el-tab-pane
        label="类型定义"
        name="types"
      >
        <el-form
          inline
          :model="typeQuery"
          @submit.prevent
        >
          <el-form-item label="关键字">
            <el-input
              v-model="typeQuery.keyword"
              placeholder="编码或名称"
              clearable
            />
          </el-form-item>
          <el-form-item label="状态">
            <el-select
              v-model="typeQuery.status"
              placeholder="全部"
              clearable
            >
              <el-option
                v-for="status in statuses"
                :key="status"
                :label="statusLabel(status)"
                :value="status"
              />
            </el-select>
          </el-form-item>
          <el-form-item>
            <el-button
              type="primary"
              :loading="typeLoading"
              @click="handleTypeQuery"
            >
              查询
            </el-button>
            <el-button
              :disabled="typeLoading"
              @click="handleTypeReset"
            >
              重置
            </el-button>
            <el-button
              v-hasPermi="['mdm:type:add']"
              type="primary"
              :disabled="typeLoading"
              @click="openTypeDialog()"
            >
              新增类型
            </el-button>
          </el-form-item>
        </el-form>

        <el-table
          v-loading="typeLoading"
          :data="types"
          border
        >
          <el-table-column
            prop="code"
            label="类型编码"
            min-width="140"
          />
          <el-table-column
            prop="name"
            label="名称"
            min-width="140"
          />
          <el-table-column
            label="维护范围"
            min-width="120"
          >
            <template #default="{ row }">
              {{ scopeLabel(row.maintainScope) }}
            </template>
          </el-table-column>
          <el-table-column
            label="审批"
            width="80"
          >
            <template #default="{ row }">
              {{ row.approvalRequired ? '是' : '否' }}
            </template>
          </el-table-column>
          <el-table-column
            label="查重"
            width="80"
          >
            <template #default="{ row }">
              {{ row.dedupEnabled ? '是' : '否' }}
            </template>
          </el-table-column>
          <el-table-column
            label="编码规则"
            width="100"
          >
            <template #default="{ row }">
              {{ row.codeRuleEnabled ? '已启用' : '手工' }}
            </template>
          </el-table-column>
          <el-table-column
            label="状态"
            width="90"
          >
            <template #default="{ row }">
              <el-tag :type="row.status === 'ENABLED' ? 'success' : 'info'">
                {{ statusLabel(row.status) }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column
            label="操作"
            min-width="320"
            fixed="right"
          >
            <template #default="{ row }">
              <el-button
                link
                type="primary"
                @click="selectType(row)"
              >
                属性/分类
              </el-button>
              <el-button
                v-hasPermi="['mdm:code:view']"
                link
                type="primary"
                @click="viewCodeRule(row)"
              >
                编码规则
              </el-button>
              <el-button
                v-hasPermi="['mdm:type:up']"
                link
                type="primary"
                @click="openTypeDialog(row)"
              >
                编辑
              </el-button>
              <el-button
                v-hasPermi="['mdm:type:up']"
                link
                :type="row.status === 'ENABLED' ? 'warning' : 'success'"
                @click="toggleTypeStatus(row)"
              >
                {{ row.status === 'ENABLED' ? '停用' : '启用' }}
              </el-button>
              <el-button
                v-hasPermi="['mdm:type:del']"
                link
                type="danger"
                @click="removeType(row)"
              >
                删除
              </el-button>
            </template>
          </el-table-column>
        </el-table>
        <el-pagination
          v-model:current-page="typePagination.pageNum"
          v-model:page-size="typePagination.pageSize"
          :total="typePagination.total"
          layout="total, sizes, prev, pager, next"
          class="mdm-pagination"
          @current-change="loadTypes"
          @size-change="handleTypeQuery"
        />
      </el-tab-pane>

      <el-tab-pane
        label="属性定义"
        name="attributes"
      >
        <el-form
          inline
          @submit.prevent
        >
          <el-form-item label="类型">
            <el-select
              v-model="selectedTypeCode"
              placeholder="请选择类型"
              @change="handleTypeSelected"
            >
              <el-option
                v-for="type in types"
                :key="type.code"
                :label="`${type.name}（${type.code}）`"
                :value="type.code"
              />
            </el-select>
          </el-form-item>
          <el-form-item>
            <el-button
              v-hasPermi="['mdm:attribute:add']"
              type="primary"
              :disabled="!selectedTypeCode"
              @click="openAttrDialog()"
            >
              新增属性
            </el-button>
          </el-form-item>
        </el-form>
        <el-table
          v-loading="attrLoading"
          :data="attributes"
          border
        >
          <el-table-column
            prop="attrCode"
            label="属性编码"
            min-width="140"
          />
          <el-table-column
            prop="name"
            label="名称"
            min-width="140"
          />
          <el-table-column
            label="数据类型"
            min-width="110"
          >
            <template #default="{ row }">
              {{ dataTypeLabel(row.dataType) }}
            </template>
          </el-table-column>
          <el-table-column
            label="必填"
            width="70"
          >
            <template #default="{ row }">
              {{ row.required ? '是' : '否' }}
            </template>
          </el-table-column>
          <el-table-column
            label="唯一"
            width="70"
          >
            <template #default="{ row }">
              {{ row.uniqueFlag ? '是' : '否' }}
            </template>
          </el-table-column>
          <el-table-column
            label="敏感"
            width="70"
          >
            <template #default="{ row }">
              {{ row.sensitive ? '是' : '否' }}
            </template>
          </el-table-column>
          <el-table-column
            prop="sortOrder"
            label="排序"
            width="80"
          />
          <el-table-column
            prop="status"
            label="状态"
            width="90"
          />
          <el-table-column
            label="操作"
            width="150"
            fixed="right"
          >
            <template #default="{ row }">
              <el-button
                v-hasPermi="['mdm:attribute:up']"
                link
                type="primary"
                @click="openAttrDialog(row)"
              >
                编辑
              </el-button>
              <el-button
                v-hasPermi="['mdm:attribute:del']"
                link
                type="danger"
                @click="removeAttribute(row)"
              >
                删除
              </el-button>
            </template>
          </el-table-column>
        </el-table>
        <el-pagination
          v-model:current-page="attrPagination.pageNum"
          v-model:page-size="attrPagination.pageSize"
          :total="attrPagination.total"
          layout="total, sizes, prev, pager, next"
          class="mdm-pagination"
          @current-change="loadAttributes"
          @size-change="loadAttributes"
        />
      </el-tab-pane>

      <el-tab-pane
        label="分类树"
        name="categories"
      >
        <el-form
          inline
          @submit.prevent
        >
          <el-form-item label="类型">
            <el-select
              v-model="selectedTypeCode"
              placeholder="请选择类型"
              @change="handleTypeSelected"
            >
              <el-option
                v-for="type in types"
                :key="type.code"
                :label="`${type.name}（${type.code}）`"
                :value="type.code"
              />
            </el-select>
          </el-form-item>
          <el-form-item>
            <el-button
              v-hasPermi="['mdm:category:add']"
              type="primary"
              :disabled="!selectedTypeCode"
              @click="openCategoryDialog()"
            >
              新增根分类
            </el-button>
            <el-button
              :disabled="!selectedTypeCode"
              @click="loadCategoryTree"
            >
              刷新
            </el-button>
          </el-form-item>
        </el-form>
        <el-table
          v-loading="categoryLoading"
          :data="categoryTreeData"
          row-key="id"
          border
          default-expand-all
          :tree-props="{ children: 'children' }"
        >
          <el-table-column
            prop="code"
            label="分类编码"
            min-width="160"
          />
          <el-table-column
            prop="name"
            label="名称"
            min-width="160"
          />
          <el-table-column
            prop="path"
            label="路径"
            min-width="180"
          />
          <el-table-column
            prop="sortOrder"
            label="排序"
            width="80"
          />
          <el-table-column
            label="操作"
            width="220"
            fixed="right"
          >
            <template #default="{ row }">
              <el-button
                v-hasPermi="['mdm:category:add']"
                link
                type="primary"
                @click="openCategoryDialog(null, row)"
              >
                新增子分类
              </el-button>
              <el-button
                v-hasPermi="['mdm:category:up']"
                link
                type="primary"
                @click="openCategoryDialog(row)"
              >
                编辑
              </el-button>
              <el-button
                v-hasPermi="['mdm:category:del']"
                link
                type="danger"
                @click="removeCategory(row)"
              >
                删除
              </el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>

      <el-tab-pane
        label="编码规则"
        name="codeRule"
      >
        <el-form
          inline
          @submit.prevent
        >
          <el-form-item label="类型">
            <el-select
              v-model="selectedTypeCode"
              placeholder="请选择类型"
              @change="handleTypeSelected"
            >
              <el-option
                v-for="type in types"
                :key="type.code"
                :label="`${type.name}（${type.code}）`"
                :value="type.code"
              />
            </el-select>
          </el-form-item>
          <el-form-item>
            <el-button
              :disabled="!selectedTypeCode"
              @click="loadCodeRule"
            >
              刷新
            </el-button>
            <el-button
              v-hasPermi="['mdm:code:save']"
              type="primary"
              :loading="saving"
              :disabled="!selectedTypeCode || !selectedTypeCodeRuleEnabled"
              @click="submitCodeRule"
            >
              保存
            </el-button>
          </el-form-item>
        </el-form>
        <el-alert
          v-if="selectedTypeCode && !selectedTypeCodeRuleEnabled"
          type="info"
          :closable="false"
          show-icon
          title="当前类型未开启编码规则开关，请先在类型定义中开启后再保存启用规则"
        />
        <el-form
          label-width="120px"
          :model="codeRuleForm"
          class="mdm-code-rule-form"
        >
          <el-form-item label="模板">
            <el-input
              v-model="codeRuleForm.pattern"
              placeholder="如 MAT-{YYYYMM}-{SEQ:4}"
            />
          </el-form-item>
          <el-form-item label="前缀">
            <el-input
              v-model="codeRuleForm.prefix"
              placeholder="1–16 位大写字母、数字、_ 或 -"
            />
          </el-form-item>
          <el-form-item label="日期格式">
            <el-select
              v-model="codeRuleForm.dateFormat"
              placeholder="请选择"
            >
              <el-option
                v-for="format in codeDateFormats"
                :key="format"
                :label="format"
                :value="format"
              />
            </el-select>
          </el-form-item>
          <el-form-item label="序列位数">
            <el-input-number
              v-model="codeRuleForm.seqLength"
              :min="1"
              :max="12"
            />
          </el-form-item>
          <el-form-item label="序列起始">
            <el-input-number
              v-model="codeRuleForm.seqStart"
              :min="1"
              :step="1"
            />
          </el-form-item>
          <el-form-item label="序列步长">
            <el-input-number
              v-model="codeRuleForm.seqStep"
              :min="1"
              :step="1"
            />
          </el-form-item>
          <el-form-item label="允许手工编码">
            <el-switch v-model="codeRuleForm.allowManual" />
          </el-form-item>
          <el-form-item label="规则状态">
            <el-tag :type="codeRule?.status === 'ENABLED' ? 'success' : 'info'">
              {{ codeRule ? codeRule.status : '未配置' }}
            </el-tag>
          </el-form-item>
        </el-form>
      </el-tab-pane>
    </el-tabs>

    <el-dialog
      v-model="typeDialog.visible"
      :title="typeDialog.mode === 'add' ? '新增类型' : '编辑类型'"
      width="560px"
    >
      <el-form
        label-width="110px"
        :model="typeDialog.form"
      >
        <el-form-item label="类型编码">
          <el-input
            v-model="typeDialog.form.code"
            :disabled="typeDialog.mode === 'edit'"
            placeholder="如 material"
          />
        </el-form-item>
        <el-form-item label="名称">
          <el-input v-model="typeDialog.form.name" />
        </el-form-item>
        <el-form-item label="说明">
          <el-input
            v-model="typeDialog.form.description"
            type="textarea"
            :rows="2"
          />
        </el-form-item>
        <el-form-item label="维护范围">
          <el-select
            v-model="typeDialog.form.maintainScope"
            :disabled="typeDialog.mode === 'edit'"
          >
            <el-option
              v-for="scope in scopes"
              :key="scope"
              :label="scopeLabel(scope)"
              :value="scope"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="需要审批">
          <el-switch v-model="typeDialog.form.approvalRequired" />
        </el-form-item>
        <el-form-item label="启用查重">
          <el-switch v-model="typeDialog.form.dedupEnabled" />
        </el-form-item>
        <el-form-item label="查重属性">
          <el-select
            v-model="typeDialog.form.dedupKeys"
            multiple
            filterable
            placeholder="最多 5 个已启用属性"
            :disabled="!typeDialog.form.dedupEnabled"
          >
            <el-option
              v-for="attr in typeAttributes"
              :key="attr.attrCode"
              :label="`${attr.name}（${attr.attrCode}）`"
              :value="attr.attrCode"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="编码规则">
          <el-switch v-model="typeDialog.form.codeRuleEnabled" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="typeDialog.visible = false">
          取消
        </el-button>
        <el-button
          type="primary"
          :loading="saving"
          @click="submitType"
        >
          保存
        </el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-model="attrDialog.visible"
      :title="attrDialog.mode === 'add' ? '新增属性' : '编辑属性'"
      width="620px"
    >
      <el-form
        label-width="110px"
        :model="attrDialog.form"
      >
        <el-form-item label="所属类型">
          <el-input
            v-model="attrDialog.form.typeCode"
            disabled
          />
        </el-form-item>
        <el-form-item label="属性编码">
          <el-input
            v-model="attrDialog.form.attrCode"
            :disabled="attrDialog.mode === 'edit'"
          />
        </el-form-item>
        <el-form-item label="名称">
          <el-input v-model="attrDialog.form.name" />
        </el-form-item>
        <el-form-item label="数据类型">
          <el-select v-model="attrDialog.form.dataType">
            <el-option
              v-for="dataType in dataTypes"
              :key="dataType"
              :label="dataTypeLabel(dataType)"
              :value="dataType"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="必填">
          <el-switch v-model="attrDialog.form.required" />
        </el-form-item>
        <el-form-item label="唯一">
          <el-switch v-model="attrDialog.form.uniqueFlag" />
        </el-form-item>
        <el-form-item label="可编辑">
          <el-switch v-model="attrDialog.form.editable" />
        </el-form-item>
        <el-form-item label="敏感">
          <el-switch v-model="attrDialog.form.sensitive" />
        </el-form-item>
        <el-form-item label="默认值">
          <el-input v-model="attrDialog.form.defaultValue" />
        </el-form-item>
        <el-form-item label="单位">
          <el-input v-model="attrDialog.form.unit" />
        </el-form-item>
        <el-form-item label="校验规则">
          <el-input
            v-model="attrDialog.form.validationText"
            type="textarea"
            :rows="3"
            placeholder="JSON，如 {&quot;maxLength&quot;:50}"
          />
        </el-form-item>
        <el-form-item label="排序">
          <el-input-number v-model="attrDialog.form.sortOrder" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="attrDialog.visible = false">
          取消
        </el-button>
        <el-button
          type="primary"
          :loading="saving"
          @click="submitAttribute"
        >
          保存
        </el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-model="categoryDialog.visible"
      :title="categoryDialog.mode === 'add' ? '新增分类' : '编辑分类'"
      width="520px"
    >
      <el-form
        label-width="100px"
        :model="categoryDialog.form"
      >
        <el-form-item label="所属类型">
          <el-input
            v-model="categoryDialog.form.typeCode"
            disabled
          />
        </el-form-item>
        <el-form-item label="父分类">
          <el-input
            :model-value="categoryDialog.parentLabel"
            disabled
          />
        </el-form-item>
        <el-form-item label="分类编码">
          <el-input v-model="categoryDialog.form.code" />
        </el-form-item>
        <el-form-item label="名称">
          <el-input v-model="categoryDialog.form.name" />
        </el-form-item>
        <el-form-item label="排序">
          <el-input-number v-model="categoryDialog.form.sortOrder" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="categoryDialog.visible = false">
          取消
        </el-button>
        <el-button
          type="primary"
          :loading="saving"
          @click="submitCategory"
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
import { newIdempotencyScope } from '@/api/idempotency'

import {
  MAINTAIN_SCOPES,
  MDM_ATTR_DATA_TYPES,
  MDM_CODE_DATE_FORMATS,
  MDM_INSTANCE_STATUSES,
  MDM_OPERATIONS,
  MDM_STATUSES,
  MDM_VISIBILITIES,
  addAttribute,
  addCategory,
  addType,
  attributePage,
  categoryTree,
  deleteAttribute,
  deleteCategory,
  deleteType,
  describeMdmFailure,
  disableType,
  enableType,
  getCodeRule,
  metaEnums,
  saveCodeRule,
  typePage,
  updateAttribute,
  updateCategory,
  updateType,
} from '@/api/mdm/config'

const activeTab = ref('types')
const saving = ref(false)
const submitScope = newIdempotencyScope()
const types = ref([])
const typeLoading = ref(false)
const typePagination = reactive({ pageNum: 1, pageSize: 10, total: 0 })
const typeQuery = reactive({ keyword: '', status: '' })
const selectedTypeCode = ref('')
const selectedTypeName = ref('')
const attributes = ref([])
const typeAttributes = ref([])
const attrLoading = ref(false)
const attrPagination = reactive({ pageNum: 1, pageSize: 10, total: 0 })
const categoryLoading = ref(false)
const categoryNodes = ref([])
const codeRule = ref(null)
const codeDateFormats = [...MDM_CODE_DATE_FORMATS]

const enumOptions = ref({
  MaintainScope: [...MAINTAIN_SCOPES],
  MdVisibility: [...MDM_VISIBILITIES],
  MdInstanceStatus: [...MDM_INSTANCE_STATUSES],
  MdChangeStatus: [],
  MdChangeType: [],
  MdOperation: [...MDM_OPERATIONS],
  MdAttrDataType: [...MDM_ATTR_DATA_TYPES],
})

const scopes = computed(() => enumOptions.value.MaintainScope ?? MAINTAIN_SCOPES)
const statuses = computed(() => enumOptions.value.MdStatus ?? MDM_STATUSES)
const dataTypes = computed(() => enumOptions.value.MdAttrDataType ?? MDM_ATTR_DATA_TYPES)
const selectedTypeCodeRuleEnabled = computed(
  () => types.value.find((row) => row.code === selectedTypeCode.value)?.codeRuleEnabled === true,
)

const categoryTreeData = computed(() => {
  const map = new Map()
  for (const node of categoryNodes.value) {
    map.set(node.id, { ...node, children: [] })
  }
  const roots = []
  for (const item of map.values()) {
    const parent = item.parentId ? map.get(item.parentId) : null
    if (parent) {
      parent.children.push(item)
    } else {
      roots.push(item)
    }
  }
  return roots
})

const typeDialog = reactive({
  visible: false,
  mode: 'add',
  form: {
    id: null,
    code: '',
    name: '',
    description: '',
    maintainScope: 'ORG',
    approvalRequired: false,
    dedupEnabled: false,
    dedupKeys: [],
    codeRuleEnabled: false,
  },
})

const attrDialog = reactive({
  visible: false,
  mode: 'add',
  form: {
    id: null,
    typeCode: '',
    attrCode: '',
    name: '',
    dataType: 'STRING',
    required: false,
    uniqueFlag: false,
    editable: true,
    defaultValue: '',
    unit: '',
    validationText: '{}',
    sortOrder: 0,
  },
})

const categoryDialog = reactive({
  visible: false,
  mode: 'add',
  parentLabel: '无（根分类）',
  form: {
    id: null,
    typeCode: '',
    parentId: null,
    code: '',
    name: '',
    sortOrder: 0,
  },
})

const codeRuleForm = reactive({
  id: null,
  typeCode: '',
  pattern: '',
  prefix: '',
  dateFormat: 'NONE',
  seqLength: 4,
  seqStart: 1,
  seqStep: 1,
  allowManual: true,
})

function scopeLabel(scope) {
  return {
    GLOBAL: '全局',
    ORG: '组织',
    ORG_AND_SUB: '组织及下级',
  }[scope] ?? scope
}

function statusLabel(status) {
  return {
    ENABLED: '启用',
    DISABLED: '停用',
  }[status] ?? status
}

function dataTypeLabel(dataType) {
  return {
    STRING: '字符串',
    TEXT: '长文本',
    NUMBER: '整数',
    DECIMAL: '小数',
    DATE: '日期',
    DATETIME: '日期时间',
    BOOL: '布尔',
    ENUM: '枚举',
    REF: '引用',
    JSON: 'JSON',
  }[dataType] ?? dataType
}

function messageOf(error) {
  return describeMdmFailure(error)
}

async function loadEnums() {
  try {
    const data = await metaEnums()
    if (data && typeof data === 'object') {
      enumOptions.value = { ...enumOptions.value, ...data }
    }
  } catch {
  }
}

async function loadTypes() {
  typeLoading.value = true
  try {
    const page = await typePage({
      ...typeQuery,
      pageNum: typePagination.pageNum,
      pageSize: typePagination.pageSize,
    })
    types.value = page.records ?? []
    typePagination.total = Number(page.total ?? 0)
  } catch (e) {
    ElMessage.error(messageOf(e))
  } finally {
    typeLoading.value = false
  }
}

function handleTypeQuery() {
  typePagination.pageNum = 1
  loadTypes()
}

function handleTypeReset() {
  typeQuery.keyword = ''
  typeQuery.status = ''
  handleTypeQuery()
}

function selectType(row) {
  selectedTypeCode.value = row.code
  selectedTypeName.value = row.name
  activeTab.value = 'attributes'
  loadAttributes()
  loadCategoryTree()
}

async function handleTypeSelected() {
  const item = types.value.find((row) => row.code === selectedTypeCode.value)
  selectedTypeName.value = item?.name ?? selectedTypeCode.value
  await Promise.all([
    loadAttributes(),
    loadCategoryTree(),
    ...(activeTab.value === 'codeRule' ? [loadCodeRule()] : []),
  ])
}

function handleTabChange(name) {
  if (name === 'codeRule') loadCodeRule()
}

async function loadTypeAttributesForDialog(typeCode) {
  if (!typeCode) {
    typeAttributes.value = []
    return
  }
  try {
    const page = await attributePage({ typeCode, pageNum: 1, pageSize: 200 })
    typeAttributes.value = (page.records ?? []).filter((attr) => attr.status === 'ENABLED')
  } catch {
    typeAttributes.value = []
  }
}

async function openTypeDialog(row) {
  if (row) {
    typeDialog.mode = 'edit'
    typeDialog.form = {
      id: row.id,
      code: row.code,
      name: row.name,
      description: row.description ?? '',
      maintainScope: row.maintainScope,
      approvalRequired: Boolean(row.approvalRequired),
      dedupEnabled: Boolean(row.dedupEnabled),
      dedupKeys: [...(row.dedupKeys ?? [])],
      codeRuleEnabled: Boolean(row.codeRuleEnabled),
    }
    await loadTypeAttributesForDialog(row.code)
  } else {
    typeDialog.mode = 'add'
    typeDialog.form = {
      id: null,
      code: '',
      name: '',
      description: '',
      maintainScope: 'ORG',
      approvalRequired: false,
      dedupEnabled: false,
      dedupKeys: [],
      codeRuleEnabled: false,
    }
    typeAttributes.value = []
  }
  typeDialog.visible = true
}

async function submitType() {
  const payload = { ...typeDialog.form }
  const attempt = submitScope.next({ action: typeDialog.mode, ...payload })
  saving.value = true
  try {
    if (typeDialog.mode === 'add') {
      await addType(payload, { idempotencyKey: attempt.key })
      ElMessage.success('类型已新增')
    } else {
      await updateType(payload, { idempotencyKey: attempt.key })
      ElMessage.success('类型已更新')
    }
    submitScope.reset()
    typeDialog.visible = false
    await loadTypes()
  } catch (e) {
    if (e?.code !== undefined && e.code !== -1) {
      submitScope.reset()
    }
    ElMessage.error(messageOf(e))
  } finally {
    saving.value = false
  }
}

async function toggleTypeStatus(row) {
  try {
    if (row.status === 'ENABLED') {
      await ElMessageBox.confirm(`确认停用类型「${row.name}」？`, '停用类型', { type: 'warning' })
    }
    const attempt = submitScope.next({
      action: row.status === 'ENABLED' ? 'disableType' : 'enableType',
      code: row.code,
    })
    if (row.status === 'ENABLED') {
      await disableType(row.code, { idempotencyKey: attempt.key })
    } else {
      await enableType(row.code, { idempotencyKey: attempt.key })
    }
    submitScope.reset()
    ElMessage.success('状态已更新')
    await loadTypes()
  } catch (e) {
    if (e !== 'cancel' && e !== 'close') {
      if (e?.code !== undefined && e.code !== -1) {
        submitScope.reset()
      }
      ElMessage.error(messageOf(e))
    }
  }
}

async function removeType(row) {
  try {
    await ElMessageBox.confirm(`确认删除类型「${row.name}」？`, '删除类型', { type: 'warning' })
    const attempt = submitScope.next({ action: 'deleteType', code: row.code })
    await deleteType(row.code, { idempotencyKey: attempt.key })
    submitScope.reset()
    ElMessage.success('类型已删除')
    if (selectedTypeCode.value === row.code) {
      selectedTypeCode.value = ''
      attributes.value = []
      categoryNodes.value = []
      codeRule.value = null
      resetCodeRuleForm()
    }
    await loadTypes()
  } catch (e) {
    if (e !== 'cancel' && e !== 'close') {
      if (e?.code !== undefined && e.code !== -1) {
        submitScope.reset()
      }
      ElMessage.error(messageOf(e))
    }
  }
}

async function viewCodeRule(row) {
  selectedTypeCode.value = row.code
  selectedTypeName.value = row.name
  activeTab.value = 'codeRule'
  await handleTypeSelected()
}

async function loadCodeRule() {
  if (!selectedTypeCode.value) {
    codeRule.value = null
    resetCodeRuleForm()
    return
  }
  try {
    const data = await getCodeRule(selectedTypeCode.value)
    codeRule.value = data ?? null
    codeRuleForm.id = data?.id ?? null
    codeRuleForm.typeCode = selectedTypeCode.value
    codeRuleForm.pattern = data?.pattern ?? ''
    codeRuleForm.prefix = data?.prefix ?? ''
    codeRuleForm.dateFormat = data?.dateFormat ?? 'NONE'
    codeRuleForm.seqLength = Number(data?.seqLength ?? 4)
    codeRuleForm.seqStart = Number(data?.seqStart ?? 1)
    codeRuleForm.seqStep = Number(data?.seqStep ?? 1)
    codeRuleForm.allowManual = data?.allowManual !== false
  } catch (e) {
    ElMessage.error(messageOf(e))
  }
}

function resetCodeRuleForm() {
  codeRuleForm.id = null
  codeRuleForm.typeCode = selectedTypeCode.value
  codeRuleForm.pattern = ''
  codeRuleForm.prefix = ''
  codeRuleForm.dateFormat = 'NONE'
  codeRuleForm.seqLength = 4
  codeRuleForm.seqStart = 1
  codeRuleForm.seqStep = 1
  codeRuleForm.allowManual = true
}

async function submitCodeRule() {
  if (!selectedTypeCode.value) {
    ElMessage.warning('请先选择类型')
    return
  }
  const payload = { ...codeRuleForm, typeCode: selectedTypeCode.value }
  const attempt = submitScope.next({ action: 'saveCodeRule', ...payload })
  saving.value = true
  try {
    await saveCodeRule(payload, { idempotencyKey: attempt.key })
    submitScope.reset()
    ElMessage.success('编码规则已保存')
    await loadCodeRule()
  } catch (e) {
    if (e?.code !== undefined && e.code !== -1) {
      submitScope.reset()
    }
    ElMessage.error(messageOf(e))
  } finally {
    saving.value = false
  }
}

async function loadAttributes() {
  if (!selectedTypeCode.value) {
    attributes.value = []
    attrPagination.total = 0
    return
  }
  attrLoading.value = true
  try {
    const page = await attributePage({
      typeCode: selectedTypeCode.value,
      pageNum: attrPagination.pageNum,
      pageSize: attrPagination.pageSize,
    })
    attributes.value = page.records ?? []
    attrPagination.total = Number(page.total ?? 0)
  } catch (e) {
    ElMessage.error(messageOf(e))
  } finally {
    attrLoading.value = false
  }
}

function openAttrDialog(row) {
  if (!selectedTypeCode.value) {
    ElMessage.warning('请先选择类型')
    return
  }
  if (row) {
    attrDialog.mode = 'edit'
    attrDialog.form = {
      id: row.id,
      typeCode: row.typeCode,
      attrCode: row.attrCode,
      name: row.name,
      dataType: row.dataType,
      required: Boolean(row.required),
      uniqueFlag: Boolean(row.uniqueFlag),
      editable: row.editable !== false,
      defaultValue: row.defaultValue ?? '',
      unit: row.unit ?? '',
      validationText: JSON.stringify(row.validation ?? {}, null, 2),
      sortOrder: Number(row.sortOrder ?? 0),
    }
  } else {
    attrDialog.mode = 'add'
    attrDialog.form = {
      id: null,
      typeCode: selectedTypeCode.value,
      attrCode: '',
      name: '',
      dataType: 'STRING',
      required: false,
      uniqueFlag: false,
      editable: true,
      defaultValue: '',
      unit: '',
      validationText: '{}',
      sortOrder: 0,
    }
  }
  attrDialog.visible = true
}

function parseValidation(text) {
  if (!text || !text.trim()) {
    return {}
  }
  const parsed = JSON.parse(text)
  if (!parsed || typeof parsed !== 'object' || Array.isArray(parsed)) {
    throw new Error('校验规则必须是 JSON 对象')
  }
  return parsed
}

async function submitAttribute() {
  let validation
  try {
    validation = parseValidation(attrDialog.form.validationText)
  } catch (e) {
    ElMessage.error(e.message)
    return
  }
  saving.value = true
  const payload = { ...attrDialog.form, validation }
  delete payload.validationText
  const attempt = submitScope.next({ action: attrDialog.mode, ...payload })
  try {
    if (attrDialog.mode === 'add') {
      await addAttribute(payload, { idempotencyKey: attempt.key })
      ElMessage.success('属性已新增')
    } else {
      await updateAttribute(payload, { idempotencyKey: attempt.key })
      ElMessage.success('属性已更新')
    }
    submitScope.reset()
    attrDialog.visible = false
    await loadAttributes()
  } catch (e) {
    if (e?.code !== undefined && e.code !== -1) {
      submitScope.reset()
    }
    ElMessage.error(messageOf(e))
  } finally {
    saving.value = false
  }
}

async function removeAttribute(row) {
  try {
    await ElMessageBox.confirm(`确认删除属性「${row.name}」？`, '删除属性', { type: 'warning' })
    const attempt = submitScope.next({
      action: 'deleteAttribute',
      typeCode: row.typeCode,
      attrCode: row.attrCode,
    })
    await deleteAttribute(row.typeCode, row.attrCode, { idempotencyKey: attempt.key })
    submitScope.reset()
    ElMessage.success('属性已删除')
    await loadAttributes()
  } catch (e) {
    if (e !== 'cancel' && e !== 'close') {
      if (e?.code !== undefined && e.code !== -1) {
        submitScope.reset()
      }
      ElMessage.error(messageOf(e))
    }
  }
}

async function loadCategoryTree() {
  if (!selectedTypeCode.value) {
    categoryNodes.value = []
    return
  }
  categoryLoading.value = true
  try {
    const data = await categoryTree(selectedTypeCode.value)
    categoryNodes.value = data?.nodes ?? []
  } catch (e) {
    ElMessage.error(messageOf(e))
  } finally {
    categoryLoading.value = false
  }
}

function openCategoryDialog(row, parent) {
  if (!selectedTypeCode.value) {
    ElMessage.warning('请先选择类型')
    return
  }
  if (parent) {
    categoryDialog.mode = 'add'
    categoryDialog.form = {
      id: null,
      typeCode: selectedTypeCode.value,
      parentId: parent.id,
      code: '',
      name: '',
      sortOrder: 0,
    }
    categoryDialog.parentLabel = `${parent.name}（${parent.code}）`
  } else if (row) {
    categoryDialog.mode = 'edit'
    categoryDialog.form = {
      id: row.id,
      typeCode: row.typeCode,
      parentId: row.parentId ?? null,
      code: row.code,
      name: row.name,
      sortOrder: Number(row.sortOrder ?? 0),
    }
    categoryDialog.parentLabel = row.parentId ? `#${row.parentId}` : '无（根分类）'
  } else {
    categoryDialog.mode = 'add'
    categoryDialog.form = {
      id: null,
      typeCode: selectedTypeCode.value,
      parentId: null,
      code: '',
      name: '',
      sortOrder: 0,
    }
    categoryDialog.parentLabel = '无（根分类）'
  }
  categoryDialog.visible = true
}

async function submitCategory() {
  const payload = { ...categoryDialog.form }
  const attempt = submitScope.next({ action: categoryDialog.mode, ...payload })
  saving.value = true
  try {
    if (categoryDialog.mode === 'add') {
      await addCategory(payload, { idempotencyKey: attempt.key })
      ElMessage.success('分类已新增')
    } else {
      await updateCategory(payload, { idempotencyKey: attempt.key })
      ElMessage.success('分类已更新')
    }
    submitScope.reset()
    categoryDialog.visible = false
    await loadCategoryTree()
  } catch (e) {
    if (e?.code !== undefined && e.code !== -1) {
      submitScope.reset()
    }
    ElMessage.error(messageOf(e))
  } finally {
    saving.value = false
  }
}

async function removeCategory(row) {
  try {
    await ElMessageBox.confirm(`确认删除分类「${row.name}」？`, '删除分类', { type: 'warning' })
    const attempt = submitScope.next({ action: 'deleteCategory', id: row.id })
    await deleteCategory(row.id, { idempotencyKey: attempt.key })
    submitScope.reset()
    ElMessage.success('分类已删除')
    await loadCategoryTree()
  } catch (e) {
    if (e !== 'cancel' && e !== 'close') {
      if (e?.code !== undefined && e.code !== -1) {
        submitScope.reset()
      }
      ElMessage.error(messageOf(e))
    }
  }
}

onMounted(async () => {
  await loadEnums()
  await loadTypes()
})
</script>

<style scoped>
.mdm-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.mdm-pagination {
  margin-top: 12px;
  justify-content: flex-end;
}
</style>
