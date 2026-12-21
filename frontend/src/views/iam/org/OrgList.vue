<template>
  <el-card shadow="never">
    <template #header>
      <div class="iam-header">
        <span class="iam-header__title">组织管理</span>
        <el-button
          v-hasPermi="['iam:org:add']"
          type="primary"
          @click="openAdd(null)"
        >
          新增根节点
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
          placeholder="节点名称 / 编码"
          clearable
        />
      </el-form-item>
      <el-form-item label="深度">
        <el-input-number
          v-model="depth"
          :min="1"
          :max="6"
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
      empty-text="暂无组织节点"
    >
      <el-table-column
        prop="name"
        label="名称"
        min-width="200"
      />
      <el-table-column
        prop="code"
        label="编码"
        min-width="140"
      />
      <el-table-column
        prop="nodeType"
        label="节点类型"
        width="120"
      />
      <el-table-column
        prop="lifecycle"
        label="状态"
        width="100"
      />
      <el-table-column
        prop="sortOrder"
        label="排序"
        width="80"
      />
      <el-table-column
        label="操作"
        width="280"
        fixed="right"
      >
        <template #default="{ row }">
          <el-button
            v-hasPermi="['iam:org:add']"
            link
            type="primary"
            @click="openAdd(row)"
          >
            新增子节点
          </el-button>
          <el-button
            v-hasPermi="['iam:org:up']"
            link
            type="primary"
            @click="openEdit(row)"
          >
            编辑
          </el-button>
          <el-button
            v-hasPermi="['iam:org:move']"
            link
            type="primary"
            @click="openMove(row)"
          >
            移动
          </el-button>
          <el-button
            v-hasPermi="['iam:org:del']"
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
      :title="editor.mode === 'add' ? '新增组织节点' : '编辑组织节点'"
      width="520px"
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
        <el-form-item label="简称">
          <el-input v-model="editor.form.shortName" />
        </el-form-item>
        <el-form-item label="节点类型">
          <el-input
            v-model="editor.form.nodeType"
            placeholder="必填，如 COMPANY / DEPARTMENT"
          />
        </el-form-item>
        <el-form-item label="父节点 ID">
          <el-input-number
            v-model="editor.form.parentId"
            :min="0"
            :controls="false"
            placeholder="根节点留空"
          />
        </el-form-item>
        <el-form-item label="负责人 ID">
          <el-input-number
            v-model="editor.form.managerUserId"
            :min="0"
            :controls="false"
          />
        </el-form-item>
        <el-form-item label="排序">
          <el-input-number
            v-model="editor.form.sortOrder"
            :min="0"
          />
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
      v-model="mover.visible"
      title="移动组织节点"
      width="460px"
      :close-on-click-modal="false"
    >
      <el-form
        label-width="110px"
        @submit.prevent
      >
        <el-form-item label="节点">
          <span>{{ mover.row?.name }}</span>
        </el-form-item>
        <el-form-item label="新父节点 ID">
          <el-input-number
            v-model="mover.form.newParentId"
            :min="0"
            :controls="false"
            placeholder="留空表示保持"
          />
        </el-form-item>
        <el-form-item label="排序">
          <el-input-number
            v-model="mover.form.sortOrder"
            :min="0"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="mover.visible = false">
          取消
        </el-button>
        <el-button
          type="primary"
          :loading="saving"
          @click="handleMove"
        >
          移动
        </el-button>
      </template>
    </el-dialog>
  </el-card>
</template>

<script setup>
import { computed, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'

import { add, del, move, tree, up } from '@/api/iam/org'
import { describeIamFailure } from '@/api/iam/shared'

const rows = ref([])
const loading = ref(false)
const saving = ref(false)
const keyword = ref('')
const depth = ref(3)

const editor = reactive({
  visible: false,
  mode: 'add',
  form: emptyForm(),
})
const mover = reactive({
  visible: false,
  row: null,
  form: { newParentId: undefined, sortOrder: 0 },
})

function emptyForm(parentId = undefined) {
  return {
    id: undefined,
    code: '',
    name: '',
    shortName: '',
    nodeType: '',
    parentId,
    managerUserId: undefined,
    sortOrder: 0,
    description: '',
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
    const { data } = await tree({ depth: depth.value })
    // 后端 /Tree 返回 OrgTreeDTO { node, children }，表格按扁平节点字段渲染
    const toRow = (item) => ({
      ...(item?.node ?? item ?? {}),
      children: (item?.children ?? []).map(toRow),
    })
    rows.value = data?.node ? [toRow(data)] : Array.isArray(data) ? data.map(toRow) : []
  } catch (error) {
    rows.value = []
    ElMessage.error(describeIamFailure(error))
  } finally {
    loading.value = false
  }
}

function resetQuery() {
  keyword.value = ''
  depth.value = 3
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
    shortName: row.shortName ?? '',
    nodeType: row.nodeType ?? '',
    parentId: row.parentId ?? undefined,
    managerUserId: row.managerUserId ?? undefined,
    sortOrder: row.sortOrder ?? 0,
    description: row.description ?? '',
  }
  editor.visible = true
}

async function handleSave() {
  if (!editor.form.code.trim() || !editor.form.name.trim() || !editor.form.nodeType.trim()) {
    ElMessage.warning('编码、名称、节点类型必填')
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

function openMove(row) {
  mover.row = row
  mover.form = { newParentId: undefined, sortOrder: row.sortOrder ?? 0 }
  mover.visible = true
}

async function handleMove() {
  if (mover.form.newParentId === undefined || mover.form.newParentId === null) {
    ElMessage.warning('请填写新父节点 ID（根节点填 0）')
    return
  }
  saving.value = true
  try {
    await move({
      nodeId: mover.row.id,
      newParentId: mover.form.newParentId,
      sortOrder: mover.form.sortOrder,
    })
    mover.visible = false
    ElMessage.success('移动成功')
    await loadTree()
  } catch (error) {
    ElMessage.error(describeIamFailure(error))
  } finally {
    saving.value = false
  }
}

async function handleDelete(row) {
  try {
    await ElMessageBox.confirm(`确认删除组织「${row.name}」？`, '删除确认', {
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
