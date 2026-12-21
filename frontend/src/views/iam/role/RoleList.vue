<template>
  <el-card shadow="never">
    <template #header>
      <div class="iam-header">
        <span class="iam-header__title">角色管理</span>
        <el-button
          v-hasPermi="['iam:role:add']"
          type="primary"
          @click="openAdd"
        >
          新增角色
        </el-button>
      </div>
    </template>

    <el-form
      inline
      @submit.prevent
    >
      <el-form-item label="关键字">
        <el-input
          v-model="form.keyword"
          placeholder="角色名 / 编码"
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
      empty-text="暂无角色"
    >
      <el-table-column
        prop="code"
        label="编码"
        min-width="150"
      />
      <el-table-column
        prop="name"
        label="名称"
        min-width="150"
      />
      <el-table-column
        prop="inheritMode"
        label="继承模式"
        width="120"
      />
      <el-table-column
        label="模板角色"
        width="90"
      >
        <template #default="{ row }">
          {{ row.template ? '是' : '否' }}
        </template>
      </el-table-column>
      <el-table-column
        prop="orgScopeId"
        label="组织范围 ID"
        width="120"
      />
      <el-table-column
        prop="description"
        label="描述"
        min-width="180"
        show-overflow-tooltip
      />
      <el-table-column
        label="操作"
        width="300"
        fixed="right"
      >
        <template #default="{ row }">
          <el-button
            v-hasPermi="['iam:role:up']"
            link
            type="primary"
            @click="openEdit(row)"
          >
            编辑
          </el-button>
          <el-button
            v-hasPermi="['iam:role:assign']"
            link
            type="primary"
            @click="openPermissions(row)"
          >
            分配权限
          </el-button>
          <el-button
            v-hasPermi="['iam:user:role']"
            link
            type="primary"
            @click="openAssignUsers(row)"
          >
            分配用户
          </el-button>
          <el-button
            v-hasPermi="['iam:role:del']"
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
      class="iam-pager"
      :total="page.total"
      :page-sizes="[10, 20, 50, 100]"
      layout="total, sizes, prev, pager, next"
      @change="loadPage"
    />

    <el-dialog
      v-model="editor.visible"
      :title="editor.mode === 'add' ? '新增角色' : '编辑角色'"
      width="540px"
      :close-on-click-modal="false"
    >
      <el-form
        label-width="96px"
        @submit.prevent
      >
        <el-form-item label="编码">
          <el-input
            v-model="editor.form.code"
            placeholder="必填，唯一"
          />
        </el-form-item>
        <el-form-item label="名称">
          <el-input
            v-model="editor.form.name"
            placeholder="必填"
          />
        </el-form-item>
        <el-form-item label="继承模式">
          <el-input
            v-model="editor.form.inheritMode"
            placeholder="可选"
          />
        </el-form-item>
        <el-form-item label="父角色 ID">
          <el-input-number
            v-model="editor.form.parentId"
            :min="0"
            :controls="false"
          />
        </el-form-item>
        <el-form-item label="组织范围 ID">
          <el-input-number
            v-model="editor.form.orgScopeId"
            :min="0"
            :controls="false"
          />
        </el-form-item>
        <el-form-item label="模板角色">
          <el-switch v-model="editor.form.template" />
        </el-form-item>
        <el-form-item label="描述">
          <el-input
            v-model="editor.form.description"
            type="textarea"
            :rows="2"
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

    <el-dialog
      v-model="permDialog.visible"
      :title="`分配权限：${permDialog.role?.name ?? ''}`"
      width="520px"
      :close-on-click-modal="false"
    >
      <el-tree
        ref="permTreeRef"
        :data="permDialog.tree"
        show-checkbox
        node-key="id"
        default-expand-all
        :props="{ label: 'name', children: 'children' }"
        empty-text="暂无权限点"
      />
      <template #footer>
        <el-button @click="permDialog.visible = false">
          取消
        </el-button>
        <el-button
          type="primary"
          :loading="saving"
          @click="handleSavePermissions"
        >
          保存
        </el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-model="assignDialog.visible"
      :title="`分配用户：${assignDialog.role?.name ?? ''}`"
      width="480px"
      :close-on-click-modal="false"
    >
      <el-form
        label-width="110px"
        @submit.prevent
      >
        <el-form-item label="用户 ID 列表">
          <el-input
            v-model="assignDialog.userIdsText"
            type="textarea"
            :rows="3"
            placeholder="多个用英文逗号分隔"
          />
        </el-form-item>
        <el-form-item label="组织范围 ID">
          <el-input-number
            v-model="assignDialog.orgScopeId"
            :min="0"
            :controls="false"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="assignDialog.visible = false">
          取消
        </el-button>
        <el-button
          type="primary"
          :loading="saving"
          @click="handleAssignUsers"
        >
          分配
        </el-button>
      </template>
    </el-dialog>
  </el-card>
</template>

<script setup>
import { nextTick, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'

import { tree as permissionTree } from '@/api/iam/permission'
import { add, assignPermissions, assignUsers, del, get, getPage, up } from '@/api/iam/role'
import { describeIamFailure } from '@/api/iam/shared'

const form = reactive({ keyword: '' })
const page = reactive({ pageNum: 1, pageSize: 20, total: 0 })
const rows = ref([])
const loading = ref(false)
const saving = ref(false)
const permTreeRef = ref(null)

const editor = reactive({
  visible: false,
  mode: 'add',
  form: emptyForm(),
})

const permDialog = reactive({ visible: false, role: null, tree: [] })

const assignDialog = reactive({
  visible: false,
  role: null,
  userIdsText: '',
  orgScopeId: undefined,
})

function emptyForm() {
  return {
    id: undefined,
    code: '',
    name: '',
    parentId: undefined,
    inheritMode: '',
    template: false,
    orgScopeId: undefined,
    description: '',
  }
}

async function loadPage() {
  loading.value = true
  try {
    const { data } = await getPage({ ...form, pageNum: page.pageNum, pageSize: page.pageSize })
    rows.value = data?.records ?? []
    page.total = data?.total ?? 0
  } catch (error) {
    rows.value = []
    page.total = 0
    ElMessage.error(describeIamFailure(error))
  } finally {
    loading.value = false
  }
}

function handleQuery() {
  page.pageNum = 1
  loadPage()
}

function handleReset() {
  form.keyword = ''
  page.pageSize = 20
  handleQuery()
}

function openAdd() {
  editor.mode = 'add'
  editor.form = emptyForm()
  editor.visible = true
}

function openEdit(row) {
  editor.mode = 'up'
  editor.form = {
    id: row.id,
    code: row.code ?? '',
    name: row.name ?? '',
    parentId: row.parentId ?? undefined,
    inheritMode: row.inheritMode ?? '',
    template: Boolean(row.template),
    orgScopeId: row.orgScopeId ?? undefined,
    description: row.description ?? '',
  }
  editor.visible = true
}

async function handleSave() {
  if (!editor.form.code.trim() || !editor.form.name.trim()) {
    ElMessage.warning('角色编码和名称必填')
    return
  }
  saving.value = true
  try {
    const payload = { ...editor.form }
    for (const key of ['parentId', 'orgScopeId']) {
      if (payload[key] === undefined) {
        payload[key] = null
      }
    }
    if (editor.mode === 'add') {
      await add(payload)
    } else {
      await up(payload)
    }
    editor.visible = false
    ElMessage.success('保存成功')
    await loadPage()
  } catch (error) {
    ElMessage.error(describeIamFailure(error))
  } finally {
    saving.value = false
  }
}

function flattenPermissionIds(nodes, out = []) {
  for (const node of nodes ?? []) {
    if (Array.isArray(node.children)) {
      flattenPermissionIds(node.children, out)
    } else if (node.id !== undefined) {
      out.push(node.id)
    }
  }
  return out
}

async function openPermissions(row) {
  try {
    const [treeRes, detailRes] = await Promise.all([permissionTree(), get(row.id)])
    permDialog.tree = Array.isArray(treeRes.data) ? treeRes.data : treeRes.data?.records ?? []
    permDialog.role = row
    permDialog.visible = true
    const checked = new Set(detailRes.data?.permissionIds ?? [])
    const leafIds = flattenPermissionIds(permDialog.tree).filter((id) => checked.has(id))
    // 详情返回全部权限 ID 时，树里只勾叶子，父节点由 el-tree 半选补齐
    await nextTick()
    permTreeRef.value?.setCheckedKeys(leafIds.length > 0 ? leafIds : [...checked])
  } catch (error) {
    ElMessage.error(describeIamFailure(error))
  }
}

async function handleSavePermissions() {
  const checked = permTreeRef.value?.getCheckedKeys(false) ?? []
  const halfChecked = permTreeRef.value?.getHalfCheckedKeys() ?? []
  saving.value = true
  try {
    await assignPermissions({
      roleId: permDialog.role.id,
      permissionIds: [...new Set([...checked, ...halfChecked])],
    })
    permDialog.visible = false
    ElMessage.success('权限已保存')
    await loadPage()
  } catch (error) {
    ElMessage.error(describeIamFailure(error))
  } finally {
    saving.value = false
  }
}

function openAssignUsers(row) {
  assignDialog.role = row
  assignDialog.userIdsText = ''
  assignDialog.orgScopeId = row.orgScopeId ?? undefined
  assignDialog.visible = true
}

async function handleAssignUsers() {
  const userIds = assignDialog.userIdsText
    .split(/[,\s，]+/)
    .map((item) => Number(item.trim()))
    .filter((item) => Number.isInteger(item) && item > 0)
  if (userIds.length === 0) {
    ElMessage.warning('请填写至少一个合法用户 ID')
    return
  }
  saving.value = true
  try {
    await assignUsers({
      roleId: assignDialog.role.id,
      userIds,
      orgScopeId: assignDialog.orgScopeId ?? null,
    })
    assignDialog.visible = false
    ElMessage.success('用户已分配')
    await loadPage()
  } catch (error) {
    ElMessage.error(describeIamFailure(error))
  } finally {
    saving.value = false
  }
}

async function handleDelete(row) {
  try {
    await ElMessageBox.confirm(`确认删除角色「${row.name}」？`, '删除确认', {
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
    await loadPage()
  } catch (error) {
    ElMessage.error(describeIamFailure(error))
  }
}

loadPage()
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

.iam-pager {
  margin-top: 12px;
  justify-content: flex-end;
}
</style>
