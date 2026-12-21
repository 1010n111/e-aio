<template>
  <el-card shadow="never">
    <template #header>
      <div class="iam-header">
        <span class="iam-header__title">字段权限</span>
        <el-button
          v-hasPermi="['iam:field:save']"
          type="primary"
          @click="openAdd"
        >
          新增字段权限
        </el-button>
      </div>
    </template>

    <el-form
      inline
      @submit.prevent
    >
      <el-form-item label="资源编码">
        <el-input
          v-model="query.resourceCode"
          placeholder="如 iam.user"
          clearable
        />
      </el-form-item>
      <el-form-item label="角色">
        <el-select
          v-model="query.roleId"
          placeholder="全部"
          filterable
          clearable
          class="iam-w220"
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
          @click="loadList"
        >
          查询
        </el-button>
        <el-button
          :disabled="loading"
          @click="resetQuery"
        >
          重置
        </el-button>
      </el-form-item>
    </el-form>

    <el-table
      v-loading="loading"
      :data="rows"
      border
      empty-text="暂无字段权限配置"
    >
      <el-table-column
        prop="resourceCode"
        label="资源"
        min-width="160"
      />
      <el-table-column
        prop="fieldName"
        label="字段"
        min-width="160"
      />
      <el-table-column
        label="可见"
        width="90"
      >
        <template #default="{ row }">
          <el-tag :type="row.visible ? 'success' : 'info'">
            {{ row.visible ? '是' : '否' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column
        label="可编辑"
        width="90"
      >
        <template #default="{ row }">
          <el-tag :type="row.editable ? 'success' : 'warning'">
            {{ row.editable ? '是' : '否' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column
        prop="maskType"
        label="脱敏方式"
        width="120"
      />
      <el-table-column
        label="操作"
        width="180"
        fixed="right"
      >
        <template #default="{ row }">
          <el-button
            v-hasPermi="['iam:field:save']"
            link
            type="primary"
            @click="openEdit(row)"
          >
            编辑
          </el-button>
          <el-button
            v-hasPermi="['iam:field:del']"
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
      :title="editor.mode === 'add' ? '新增字段权限' : '编辑字段权限'"
      width="520px"
      :close-on-click-modal="false"
    >
      <el-alert
        class="iam-alert"
        type="info"
        :closable="false"
        title="字段裁剪与掩码由后端执行；前端只配置规则，不自行二次判断隐藏。"
      />
      <el-form
        label-width="96px"
        @submit.prevent
      >
        <el-form-item label="资源编码">
          <el-input
            v-model="editor.form.resourceCode"
            placeholder="必填"
          />
        </el-form-item>
        <el-form-item label="字段名">
          <el-input
            v-model="editor.form.fieldName"
            placeholder="必填"
          />
        </el-form-item>
        <el-form-item label="可见">
          <el-switch v-model="editor.form.visible" />
        </el-form-item>
        <el-form-item label="可编辑">
          <el-switch v-model="editor.form.editable" />
        </el-form-item>
        <el-form-item label="脱敏方式">
          <el-input
            v-model="editor.form.maskType"
            placeholder="如 MOBILE / EMAIL / ID_CARD"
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

import { del, list, save } from '@/api/iam/field'
import { getPage as getRolePage } from '@/api/iam/role'
import { describeIamFailure } from '@/api/iam/shared'

const roles = ref([])
const rows = ref([])
const loading = ref(false)
const saving = ref(false)
const query = reactive({ resourceCode: '', roleId: null })

const editor = reactive({
  visible: false,
  mode: 'add',
  form: emptyForm(),
})

function emptyForm() {
  return {
    id: undefined,
    resourceCode: '',
    fieldName: '',
    visible: true,
    editable: true,
    maskType: '',
  }
}

async function loadRoles() {
  try {
    const { data } = await getRolePage({ pageNum: 1, pageSize: 200 })
    roles.value = data?.records ?? []
  } catch {
    roles.value = []
  }
}

async function loadList() {
  loading.value = true
  try {
    const { data } = await list({ ...query })
    rows.value = Array.isArray(data) ? data : data?.records ?? []
  } catch (error) {
    rows.value = []
    ElMessage.error(describeIamFailure(error))
  } finally {
    loading.value = false
  }
}

function resetQuery() {
  query.resourceCode = ''
  query.roleId = null
  loadList()
}

function openAdd() {
  editor.mode = 'add'
  editor.form = emptyForm()
  editor.form.resourceCode = query.resourceCode
  editor.visible = true
}

function openEdit(row) {
  editor.mode = 'up'
  editor.form = {
    id: row.id,
    resourceCode: row.resourceCode ?? '',
    fieldName: row.fieldName ?? '',
    visible: Boolean(row.visible),
    editable: Boolean(row.editable),
    maskType: row.maskType ?? '',
  }
  editor.visible = true
}

async function handleSave() {
  if (!editor.form.resourceCode.trim() || !editor.form.fieldName.trim()) {
    ElMessage.warning('资源编码和字段名必填')
    return
  }
  saving.value = true
  try {
    await save({ ...editor.form, roleId: query.roleId ?? null })
    editor.visible = false
    ElMessage.success('保存成功')
    await loadList()
  } catch (error) {
    ElMessage.error(describeIamFailure(error))
  } finally {
    saving.value = false
  }
}

async function handleDelete(row) {
  try {
    await ElMessageBox.confirm(`确认删除字段「${row.resourceCode}.${row.fieldName}」的权限配置？`, '删除确认', {
      type: 'warning',
      confirmButtonText: '删除',
      cancelButtonText: '取消',
    })
  } catch {
    return
  }
  try {
    await del(row.id ?? { resourceCode: row.resourceCode, fieldName: row.fieldName })
    ElMessage.success('删除成功')
    await loadList()
  } catch (error) {
    ElMessage.error(describeIamFailure(error))
  }
}

loadRoles()
loadList()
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

.iam-w220 {
  width: 220px;
}

.iam-alert {
  margin-bottom: 12px;
}
</style>
