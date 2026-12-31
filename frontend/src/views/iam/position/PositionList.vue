<template>
  <el-card shadow="never">
    <template #header>
      <PageHeader title="岗位管理">
        <template #actions>
          <el-button
            v-hasPermi="[POSITION_PERMISSIONS.add]"
            type="primary"
            @click="openAdd"
          >
            新增岗位
          </el-button>
        </template>
      </PageHeader>
    </template>

    <FilterBar
      :loading="loading"
      @query="handleQuery"
      @reset="handleReset"
    >
      <el-form-item label="关键字">
        <el-input
          v-model="query.keyword"
          placeholder="岗位编码 / 名称"
          clearable
        />
      </el-form-item>
      <el-form-item label="状态">
        <el-select
          v-model="query.status"
          placeholder="全部"
          clearable
          style="width: 120px"
        >
          <el-option
            label="启用"
            value="ENABLED"
          />
          <el-option
            label="停用"
            value="DISABLED"
          />
        </el-select>
      </el-form-item>
    </FilterBar>

    <PageError
      v-if="pageError"
      :message="pageError"
      @retry="loadPage"
    />
    <el-table
      v-else
      v-loading="loading"
      :data="rows"
      border
    >
      <el-table-column
        prop="code"
        label="岗位编码"
        min-width="140"
      />
      <el-table-column
        prop="name"
        label="岗位名称"
        min-width="180"
      />
      <el-table-column
        prop="positionLevel"
        label="职级"
        width="90"
      />
      <el-table-column
        prop="headcountLimit"
        label="编制上限"
        width="100"
      />
      <el-table-column
        label="状态"
        width="100"
      >
        <template #default="{ row }">
          <el-tag :type="row.status === 'ENABLED' ? 'success' : 'info'">
            {{ row.status ?? '-' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column
        label="操作"
        width="240"
        fixed="right"
      >
        <template #default="{ row }">
          <el-button
            v-hasPermi="[POSITION_PERMISSIONS.up]"
            link
            type="primary"
            @click="openAssign(row)"
          >
            组织挂载
          </el-button>
          <el-button
            v-hasPermi="[POSITION_PERMISSIONS.up]"
            link
            type="primary"
            @click="openEdit(row)"
          >
            编辑
          </el-button>
          <el-button
            v-hasPermi="[POSITION_PERMISSIONS.del]"
            link
            type="danger"
            @click="handleDelete(row)"
          >
            删除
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
              v-if="!hasActiveFilter(query)"
              v-hasPermi="[POSITION_PERMISSIONS.add]"
              type="primary"
              @click="openAdd"
            >
              新增岗位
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
      :title="editor.mode === 'add' ? '新增岗位' : '编辑岗位'"
      width="480px"
      :close-on-click-modal="false"
    >
      <el-form
        label-width="96px"
        @submit.prevent
      >
        <el-form-item label="岗位编码">
          <el-input
            v-model="editor.form.code"
            :disabled="editor.mode === 'up'"
          />
        </el-form-item>
        <el-form-item label="岗位名称">
          <el-input v-model="editor.form.name" />
        </el-form-item>
        <el-form-item label="职级">
          <el-input-number
            v-model="editor.form.positionLevel"
            :min="1"
            :controls="false"
          />
        </el-form-item>
        <el-form-item label="编制上限">
          <el-input-number
            v-model="editor.form.headcountLimit"
            :min="0"
            :controls="false"
          />
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="editor.form.status">
            <el-option
              label="启用"
              value="ENABLED"
            />
            <el-option
              label="停用"
              value="DISABLED"
            />
          </el-select>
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
      v-model="assignForm.visible"
      title="组织岗位挂载"
      width="480px"
      :close-on-click-modal="false"
    >
      <el-form
        label-width="100px"
        @submit.prevent
      >
        <el-form-item label="岗位">
          <span>{{ assignForm.form.positionId }} {{ assignForm.form.positionName }}</span>
        </el-form-item>
        <el-form-item label="组织 ID">
          <el-input-number
            v-model="assignForm.form.orgId"
            :min="1"
            :controls="false"
          />
        </el-form-item>
        <el-form-item label="编制数">
          <el-input-number
            v-model="assignForm.form.headcount"
            :min="0"
            :controls="false"
          />
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="assignForm.form.status">
            <el-option
              label="启用"
              value="ENABLED"
            />
            <el-option
              label="停用"
              value="DISABLED"
            />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button
          v-hasPermi="[POSITION_PERMISSIONS.up]"
          type="warning"
          :loading="saving"
          @click="handleUnassign"
        >
          解除挂载
        </el-button>
        <el-button @click="assignForm.visible = false">
          取消
        </el-button>
        <el-button
          v-hasPermi="[POSITION_PERMISSIONS.up]"
          type="primary"
          :loading="saving"
          @click="handleAssign"
        >
          挂载
        </el-button>
      </template>
    </el-dialog>
  </el-card>
</template>

<script setup>
import { computed, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'

import { POSITION_PERMISSIONS } from '@/api/iam/permissions'
import { add, del, assign, getPage, unassign, up } from '@/api/iam/position'
import { describeIamFailure } from '@/api/iam/shared'
import FilterBar from '@/components/FilterBar.vue'
import PageEmpty from '@/components/PageEmpty.vue'
import PageError from '@/components/PageError.vue'
import PageHeader from '@/components/PageHeader.vue'
import { emptyStateFor, hasActiveFilter } from '@/components/pageState'

const rows = ref([])
const loading = ref(false)
const pageError = ref('')
const saving = ref(false)
const query = reactive({ keyword: '', status: '' })
const page = reactive({ pageNum: 1, pageSize: 20, total: 0 })
const emptyState = computed(() => emptyStateFor('岗位', hasActiveFilter(query)))

const editor = reactive({
  visible: false,
  mode: 'add',
  form: emptyForm(),
})
const assignForm = reactive({
  visible: false,
  form: { orgId: undefined, positionId: undefined, positionName: '', headcount: 1, status: 'ENABLED' },
})

function emptyForm() {
  return {
    id: undefined,
    code: '',
    name: '',
    positionLevel: 1,
    headcountLimit: 0,
    status: 'ENABLED',
  }
}

async function loadPage() {
  loading.value = true
  pageError.value = ''
  try {
    const { data } = await getPage({
      keyword: query.keyword.trim() || undefined,
      status: query.status || undefined,
      pageNum: page.pageNum,
      pageSize: page.pageSize,
    })
    rows.value = data?.records ?? []
    page.total = data?.total ?? 0
  } catch (error) {
    rows.value = []
    page.total = 0
    pageError.value = describeIamFailure(error)
  } finally {
    loading.value = false
  }
}

function handleQuery() {
  page.pageNum = 1
  loadPage()
}

function handleReset() {
  query.keyword = ''
  query.status = ''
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
    positionLevel: row.positionLevel ?? 1,
    headcountLimit: row.headcountLimit ?? 0,
    status: row.status ?? 'ENABLED',
  }
  editor.visible = true
}

async function handleSave() {
  if (!editor.form.code.trim() || !editor.form.name.trim()) {
    ElMessage.warning('岗位编码、名称必填')
    return
  }
  saving.value = true
  try {
    if (editor.mode === 'add') {
      await add({ ...editor.form })
    } else {
      await up({ ...editor.form })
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

function openAssign(row) {
  assignForm.form = {
    orgId: undefined,
    positionId: row.id,
    positionName: row.name ?? '',
    headcount: 1,
    status: 'ENABLED',
  }
  assignForm.visible = true
}

async function handleAssign() {
  if (!assignForm.form.orgId) {
    ElMessage.warning('请填写组织 ID')
    return
  }
  saving.value = true
  try {
    await assign({
      orgId: assignForm.form.orgId,
      positionId: assignForm.form.positionId,
      headcount: assignForm.form.headcount,
      status: assignForm.form.status,
    })
    assignForm.visible = false
    ElMessage.success('挂载成功')
  } catch (error) {
    ElMessage.error(describeIamFailure(error))
  } finally {
    saving.value = false
  }
}

async function handleUnassign() {
  if (!assignForm.form.orgId) {
    ElMessage.warning('请填写组织 ID')
    return
  }
  try {
    await ElMessageBox.confirm('确认解除该组织与岗位的挂载？', '解除挂载', {
      type: 'warning',
      confirmButtonText: '解除',
      cancelButtonText: '取消',
    })
  } catch {
    return
  }
  saving.value = true
  try {
    await unassign({ orgId: assignForm.form.orgId, positionId: assignForm.form.positionId })
    assignForm.visible = false
    ElMessage.success('已解除挂载')
  } catch (error) {
    ElMessage.error(describeIamFailure(error))
  } finally {
    saving.value = false
  }
}

async function handleDelete(row) {
  try {
    await ElMessageBox.confirm(`确认删除岗位「${row.name}」？`, '删除确认', {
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
  margin-top: 16px;
  justify-content: flex-end;
}
</style>
