<template>
  <el-card shadow="never">
    <template #header>
      <div class="iam-header">
        <span class="iam-header__title">权限点与菜单</span>
        <el-button
          v-hasPermi="['iam:permission:add']"
          type="primary"
          @click="openAdd(null)"
        >
          新增权限点
        </el-button>
      </div>
    </template>

    <el-form
      inline
      @submit.prevent
    >
      <el-form-item label="关键字">
        <el-input
          v-model="keyword"
          placeholder="权限码 / 名称"
          clearable
        />
      </el-form-item>
      <el-form-item>
        <el-button
          type="primary"
          :loading="loading"
          @click="loadTree"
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
      :data="displayRows"
      row-key="id"
      :tree-props="{ children: 'children' }"
      border
      empty-text="暂无权限点"
    >
      <el-table-column
        prop="name"
        label="名称"
        min-width="180"
      />
      <el-table-column
        prop="code"
        label="权限码"
        min-width="220"
      />
      <el-table-column
        prop="permType"
        label="类型"
        width="100"
      />
      <el-table-column
        prop="module"
        label="模块"
        width="120"
      />
      <el-table-column
        prop="routePath"
        label="路由"
        min-width="160"
      />
      <el-table-column
        prop="icon"
        label="图标"
        width="100"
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
            v-hasPermi="['iam:permission:add']"
            link
            type="primary"
            @click="openAdd(row)"
          >
            新增子项
          </el-button>
          <el-button
            v-hasPermi="['iam:permission:up']"
            link
            type="primary"
            @click="openEdit(row)"
          >
            编辑
          </el-button>
          <el-button
            v-hasPermi="['iam:permission:del']"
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
      :title="editor.mode === 'add' ? '新增权限点' : '编辑权限点'"
      width="540px"
      :close-on-click-modal="false"
    >
      <el-form
        label-width="96px"
        @submit.prevent
      >
        <el-form-item label="权限码">
          <el-input
            v-model="editor.form.code"
            placeholder="如 iam:user:list（必填）"
          />
        </el-form-item>
        <el-form-item label="名称">
          <el-input
            v-model="editor.form.name"
            placeholder="必填"
          />
        </el-form-item>
        <el-form-item label="权限类型">
          <el-input
            v-model="editor.form.permType"
            placeholder="如 MENU / BUTTON / API"
          />
        </el-form-item>
        <el-form-item label="父级 ID">
          <el-input-number
            v-model="editor.form.parentId"
            :min="0"
            :controls="false"
          />
        </el-form-item>
        <el-form-item label="模块">
          <el-input v-model="editor.form.module" />
        </el-form-item>
        <el-form-item label="路由路径">
          <el-input
            v-model="editor.form.routePath"
            placeholder="如 /iam/user"
          />
        </el-form-item>
        <el-form-item label="图标">
          <el-input v-model="editor.form.icon" />
        </el-form-item>
        <el-form-item label="排序">
          <el-input-number
            v-model="editor.form.sortOrder"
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
import { computed, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'

import { add, del, getPage, up } from '@/api/iam/permission'
import { describeIamFailure } from '@/api/iam/shared'

const rows = ref([])
const loading = ref(false)
const saving = ref(false)
const keyword = ref('')

const editor = reactive({
  visible: false,
  mode: 'add',
  form: emptyForm(),
})

function emptyForm(parentId = undefined) {
  return {
    id: undefined,
    code: '',
    name: '',
    permType: '',
    parentId,
    module: '',
    routePath: '',
    icon: '',
    sortOrder: 0,
  }
}

const displayRows = computed(() => filterTree(rows.value, keyword.value.trim()))

function filterTree(nodes, word) {
  if (!word) {
    return nodes
  }
  const lower = word.toLowerCase()
  const walk = (list) => {
    const out = []
    for (const node of list) {
      const children = Array.isArray(node.children) ? walk(node.children) : []
      const hit = `${node.name ?? ''} ${node.code ?? ''}`.toLowerCase().includes(lower)
      if (hit || children.length > 0) {
        out.push({ ...node, children })
      }
    }
    return out
  }
  return walk(nodes)
}

async function loadTree() {
  loading.value = true
  try {
    // /Tree 只返回菜单节点（无 permType/module/parentId），管理表格用 GetPage 全量权限点自行组树
    const { data } = await getPage({ pageNum: 1, pageSize: 500 })
    rows.value = buildTree(data?.records ?? [])
  } catch (error) {
    rows.value = []
    ElMessage.error(describeIamFailure(error))
  } finally {
    loading.value = false
  }
}

function buildTree(list) {
  const byId = new Map(list.map((item) => [item.id, { ...item, children: [] }]))
  const roots = []
  for (const node of byId.values()) {
    const parent = node.parentId != null ? byId.get(node.parentId) : null
    if (parent) {
      parent.children.push(node)
    } else {
      roots.push(node)
    }
  }
  const prune = (nodes) => {
    for (const node of nodes) {
      if (node.children.length > 0) {
        prune(node.children)
      } else {
        delete node.children
      }
    }
  }
  prune(roots)
  return roots
}

function resetQuery() {
  keyword.value = ''
  loadTree()
}

function openAdd(parent) {
  editor.mode = 'add'
  editor.form = emptyForm(parent?.id ?? undefined)
  editor.visible = true
}

function openEdit(row) {
  editor.mode = 'up'
  editor.form = {
    id: row.id,
    code: row.code ?? '',
    name: row.name ?? '',
    permType: row.permType ?? '',
    parentId: row.parentId ?? undefined,
    module: row.module ?? '',
    routePath: row.routePath ?? '',
    icon: row.icon ?? '',
    sortOrder: row.sortOrder ?? 0,
  }
  editor.visible = true
}

async function handleSave() {
  if (!editor.form.code.trim() || !editor.form.name.trim()) {
    ElMessage.warning('权限码和名称必填')
    return
  }
  saving.value = true
  try {
    const payload = { ...editor.form }
    if (payload.parentId === undefined) {
      payload.parentId = null
    }
    if (editor.mode === 'add') {
      await add(payload)
    } else {
      await up(payload)
    }
    editor.visible = false
    ElMessage.success('保存成功')
    await loadTree()
  } catch (error) {
    ElMessage.error(describeIamFailure(error))
  } finally {
    saving.value = false
  }
}

async function handleDelete(row) {
  try {
    await ElMessageBox.confirm(`确认删除权限点「${row.code}」？`, '删除确认', {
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
    await loadTree()
  } catch (error) {
    ElMessage.error(describeIamFailure(error))
  }
}

loadTree()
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
</style>
