<template>
  <el-card shadow="never">
    <template #header>
      <div class="iam-header">
        <span class="iam-header__title">数据范围</span>
        <el-button
          v-hasPermi="['iam:dataScope:save']"
          type="primary"
          :disabled="!form.roleId"
          @click="openAdd"
        >
          新增规则
        </el-button>
      </div>
    </template>

    <el-form
      inline
      @submit.prevent
    >
      <el-form-item label="角色">
        <el-select
          v-model="form.roleId"
          placeholder="选择角色"
          filterable
          class="iam-w240"
          @change="loadRules"
        >
          <el-option
            v-for="role in roles"
            :key="role.id"
            :label="`${role.name}（${role.code}）`"
            :value="role.id"
          />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-button
          type="primary"
          :loading="loading"
          :disabled="!form.roleId"
          @click="loadRules"
        >
          查询
        </el-button>
      </el-form-item>
    </el-form>

    <el-table
      v-loading="loading"
      :data="rows"
      border
      empty-text="请选择角色查看数据范围规则"
    >
      <el-table-column
        prop="resourceCode"
        label="资源"
        min-width="160"
      />
      <el-table-column
        prop="scopeType"
        label="范围类型"
        width="140"
      />
      <el-table-column
        prop="effect"
        label="效果"
        width="100"
      />
      <el-table-column
        prop="priority"
        label="优先级"
        width="90"
      />
      <el-table-column
        label="自定义组织"
        min-width="180"
      >
        <template #default="{ row }">
          {{ Array.isArray(row.customOrgIds) ? row.customOrgIds.join(', ') : '-' }}
        </template>
      </el-table-column>
      <el-table-column
        label="有效期"
        min-width="200"
      >
        <template #default="{ row }">
          {{ formatRange(row.validFrom, row.validTo) }}
        </template>
      </el-table-column>
      <el-table-column
        label="操作"
        width="140"
        fixed="right"
      >
        <template #default="{ row }">
          <el-button
            v-hasPermi="['iam:dataScope:save']"
            link
            type="primary"
            @click="openEdit(row)"
          >
            编辑
          </el-button>
          <el-button
            v-hasPermi="['iam:dataScope:del']"
            link
            type="danger"
            @click="handleDelete(row)"
          >
            删除
          </el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-dialog
      v-model="editor.visible"
      :title="editor.mode === 'add' ? '新增数据范围规则' : '编辑数据范围规则'"
      width="560px"
      :close-on-click-modal="false"
    >
      <el-form
        label-width="110px"
        @submit.prevent
      >
        <el-form-item label="主体类型">
          <el-select
            v-model="editor.form.subjectType"
            class="iam-w240"
          >
            <el-option
              label="角色"
              value="ROLE"
            />
            <el-option
              label="用户"
              value="USER"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="主体 ID">
          <el-input-number
            v-model="editor.form.subjectId"
            :min="1"
            :controls="false"
          />
        </el-form-item>
        <el-form-item label="资源编码">
          <el-input
            v-model="editor.form.resourceCode"
            placeholder="必填"
          />
        </el-form-item>
        <el-form-item label="范围类型">
          <el-select
            v-model="editor.form.scopeType"
            class="iam-w240"
          >
            <el-option
              v-for="scope in SCOPE_TYPES"
              :key="scope"
              :label="scope"
              :value="scope"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="自定义组织 ID">
          <el-input
            v-model="editor.customOrgIdsText"
            placeholder="多个用英文逗号分隔（CUSTOM 范围使用）"
          />
        </el-form-item>
        <el-form-item label="效果">
          <el-select
            v-model="editor.form.effect"
            class="iam-w240"
          >
            <el-option
              label="GRANT"
              value="GRANT"
            />
            <el-option
              label="DENY"
              value="DENY"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="优先级">
          <el-input-number
            v-model="editor.form.priority"
            :min="0"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="editor.visible = false">
          取消
        </el-button>
        <el-button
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
import { reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'

import { del, rules, save } from '@/api/iam/dataScope'
import { getPage as getRolePage } from '@/api/iam/role'
import { describeIamFailure } from '@/api/iam/shared'

const SCOPE_TYPES = ['ALL', 'SELF', 'OWN_ORG', 'ORG_AND_CHILDREN', 'CUSTOM']

const roles = ref([])
const rows = ref([])
const loading = ref(false)
const saving = ref(false)
const form = reactive({ roleId: null })

const editor = reactive({
  visible: false,
  mode: 'add',
  customOrgIdsText: '',
  form: emptyForm(),
})

function emptyForm() {
  return {
    id: undefined,
    subjectType: 'ROLE',
    subjectId: null,
    resourceCode: '',
    scopeType: 'SELF',
    effect: 'GRANT',
    priority: 0,
  }
}

function formatRange(from, to) {
  if (!from && !to) {
    return '长期有效'
  }
  return `${from ?? '-'} ~ ${to ?? '-'}`
}

async function loadRoles() {
  try {
    const { data } = await getRolePage({ pageNum: 1, pageSize: 200 })
    roles.value = data?.records ?? []
  } catch (error) {
    roles.value = []
    ElMessage.error(describeIamFailure(error))
  }
}

async function loadRules() {
  if (!form.roleId) {
    return
  }
  loading.value = true
  try {
    const { data } = await rules({ roleId: form.roleId })
    rows.value = Array.isArray(data) ? data : data?.records ?? []
  } catch (error) {
    rows.value = []
    ElMessage.error(describeIamFailure(error))
  } finally {
    loading.value = false
  }
}

function openAdd() {
  editor.mode = 'add'
  editor.form = emptyForm()
  editor.form.subjectId = form.roleId
  editor.customOrgIdsText = ''
  editor.visible = true
}

function openEdit(row) {
  editor.mode = 'up'
  editor.form = {
    id: row.id,
    subjectType: row.subjectType ?? 'ROLE',
    subjectId: row.subjectId ?? form.roleId,
    resourceCode: row.resourceCode ?? '',
    scopeType: row.scopeType ?? 'SELF',
    effect: row.effect ?? 'GRANT',
    priority: row.priority ?? 0,
  }
  editor.customOrgIdsText = Array.isArray(row.customOrgIds) ? row.customOrgIds.join(',') : ''
  editor.visible = true
}

async function handleSave() {
  if (!editor.form.resourceCode.trim()) {
    ElMessage.warning('资源编码必填')
    return
  }
  const customOrgIds = editor.customOrgIdsText
    .split(/[,\s，]+/)
    .map((item) => Number(item.trim()))
    .filter((item) => Number.isInteger(item) && item > 0)
  saving.value = true
  try {
    await save({ ...editor.form, customOrgIds })
    editor.visible = false
    ElMessage.success('保存成功')
    await loadRules()
  } catch (error) {
    ElMessage.error(describeIamFailure(error))
  } finally {
    saving.value = false
  }
}

async function handleDelete(row) {
  try {
    await ElMessageBox.confirm(`确认删除资源「${row.resourceCode}」的这条数据范围规则？`, '删除确认', {
      type: 'warning',
      confirmButtonText: '删除',
      cancelButtonText: '取消',
    })
  } catch {
    return
  }
  try {
    await del(row.id)
    ElMessage.success('删除成功')
    await loadRules()
  } catch (error) {
    ElMessage.error(describeIamFailure(error))
  }
}

loadRoles()
</script>

<style scoped>
.iam-header {
  display: flex;
  align-items: center;
  gap: 8px;
}

.iam-header__title {
  flex: 1;
  font-weight: 600;
}

.iam-w240 {
  width: 240px;
}
</style>
