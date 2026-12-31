<template>
  <el-card shadow="never">
    <template #header>
      <PageHeader title="用户管理">
        <template #actions>
          <el-button
            v-hasPermi="['iam:user:add']"
            type="primary"
            @click="openAdd"
          >
            新增用户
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
          v-model="form.keyword"
          placeholder="用户名 / 姓名 / 手机号"
          clearable
        />
      </el-form-item>
      <el-form-item label="状态">
        <el-select
          v-model="form.status"
          placeholder="全部"
          clearable
          class="iam-w160"
        >
          <el-option
            label="启用"
            value="ACTIVE"
          />
          <el-option
            label="停用"
            value="DISABLED"
          />
          <el-option
            label="锁定"
            value="LOCKED"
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
        prop="username"
        label="用户名"
        min-width="140"
      />
      <el-table-column
        prop="nickname"
        label="昵称"
        min-width="120"
      />
      <el-table-column
        prop="realName"
        label="姓名"
        min-width="100"
      />
      <el-table-column
        prop="mobile"
        label="手机号"
        width="130"
      />
      <el-table-column
        prop="email"
        label="邮箱"
        min-width="180"
      />
      <el-table-column
        label="状态"
        width="90"
      >
        <template #default="{ row }">
          <el-tag :type="row.status === 'ACTIVE' ? 'success' : 'info'">
            {{ row.status ?? '-' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column
        label="MFA"
        width="80"
      >
        <template #default="{ row }">
          {{ row.mfaEnabled ? '已开启' : '未开启' }}
        </template>
      </el-table-column>
      <el-table-column
        label="操作"
        width="300"
        fixed="right"
      >
        <template #default="{ row }">
          <el-button
            v-hasPermi="['iam:user:up']"
            link
            type="primary"
            @click="openEdit(row)"
          >
            编辑
          </el-button>
          <el-button
            v-hasPermi="['iam:user:disable']"
            link
            type="warning"
            @click="handleToggleDisabled(row)"
          >
            {{ row.status === 'DISABLED' ? '启用' : '停用' }}
          </el-button>
          <el-button
            v-hasPermi="['iam:user:resetPwd']"
            link
            type="primary"
            @click="handleResetPassword(row)"
          >
            重置密码
          </el-button>
          <el-button
            v-hasPermi="['iam:user:del']"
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
              v-if="!hasActiveFilter(form)"
              v-hasPermi="['iam:user:add']"
              type="primary"
              @click="openAdd"
            >
              新增用户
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
      :title="editor.mode === 'add' ? '新增用户' : '编辑用户'"
      width="560px"
      :close-on-click-modal="false"
    >
      <el-form
        label-width="84px"
        @submit.prevent
      >
        <el-form-item label="用户名">
          <el-input
            v-model="editor.form.username"
            :disabled="editor.mode === 'up'"
            placeholder="必填"
          />
        </el-form-item>
        <el-form-item label="昵称">
          <el-input v-model="editor.form.nickname" />
        </el-form-item>
        <el-form-item label="姓名">
          <el-input v-model="editor.form.realName" />
        </el-form-item>
        <el-form-item label="手机号">
          <el-input v-model="editor.form.mobile" />
        </el-form-item>
        <el-form-item label="邮箱">
          <el-input v-model="editor.form.email" />
        </el-form-item>
        <el-form-item
          v-if="editor.mode === 'add'"
          label="所属组织"
        >
          <el-input
            v-model="editor.orgIdText"
            placeholder="组织 ID（可选）"
          />
        </el-form-item>
        <el-form-item label="备注">
          <el-input
            v-model="editor.form.remark"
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
  </el-card>
</template>

<script setup>
import { computed, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'

import { add, del, disable, getPage, resetPassword, up } from '@/api/iam/user'
import { describeIamFailure } from '@/api/iam/shared'
import { getCurrentOrgId } from '@/auth/session'
import FilterBar from '@/components/FilterBar.vue'
import PageEmpty from '@/components/PageEmpty.vue'
import PageError from '@/components/PageError.vue'
import PageHeader from '@/components/PageHeader.vue'
import { emptyStateFor, hasActiveFilter } from '@/components/pageState'

const form = reactive({ keyword: '', status: null })
const page = reactive({ pageNum: 1, pageSize: 20, total: 0 })
const rows = ref([])
const loading = ref(false)
const pageError = ref('')
const emptyState = computed(() => emptyStateFor('用户', hasActiveFilter(form)))
const saving = ref(false)

const editor = reactive({
  visible: false,
  mode: 'add',
  orgIdText: '',
  orgs: [],
  form: emptyForm(),
})

function emptyForm() {
  return {
    id: undefined,
    username: '',
    nickname: '',
    realName: '',
    mobile: '',
    email: '',
    remark: '',
  }
}

async function loadPage() {
  loading.value = true
  pageError.value = ''
  try {
    const { data } = await getPage({ ...form, pageNum: page.pageNum, pageSize: page.pageSize })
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
  form.keyword = ''
  form.status = null
  page.pageSize = 20
  handleQuery()
}

function openAdd() {
  editor.mode = 'add'
  editor.form = emptyForm()
  const orgId = getCurrentOrgId()
  editor.orgIdText = orgId ?? ''
  editor.orgs = []
  editor.visible = true
}

function openEdit(row) {
  editor.mode = 'up'
  editor.orgs = row.orgs ?? []
  editor.orgIdText = ''
  editor.form = {
    id: row.id,
    username: row.username ?? '',
    nickname: row.nickname ?? '',
    realName: row.realName ?? '',
    mobile: row.mobile ?? '',
    email: row.email ?? '',
    remark: row.remark ?? '',
  }
  editor.visible = true
}

async function handleSave() {
  if (!editor.form.username.trim()) {
    ElMessage.warning('用户名必填')
    return
  }
  saving.value = true
  try {
    const payload = { ...editor.form }
    if (editor.mode === 'add') {
      const orgText = String(editor.orgIdText ?? '').trim()
      payload.orgs = orgText ? [{ orgId: Number(orgText), primaryOrg: true }] : []
    } else {
      payload.orgs = editor.orgs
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

async function handleToggleDisabled(row) {
  const disabled = row.status !== 'DISABLED'
  try {
    await disable({ userId: row.id, disabled, reason: disabled ? '管理端停用' : '管理端启用' })
    ElMessage.success(disabled ? '已停用' : '已启用')
    await loadPage()
  } catch (error) {
    ElMessage.error(describeIamFailure(error))
  }
}

async function handleResetPassword(row) {
  try {
    await ElMessageBox.confirm(`确认重置「${row.username}」的密码？将生成一次性初始口令。`, '重置密码', {
      type: 'warning',
      confirmButtonText: '重置',
      cancelButtonText: '取消',
    })
  } catch {
    return
  }
  try {
    const { data } = await resetPassword(row.id)
    const pwd = typeof data === 'string' ? data : data?.initialPassword ?? data?.password ?? JSON.stringify(data ?? '')
    ElMessageBox.alert(`初始口令：${pwd}（仅显示一次，请转交用户并引导首次登录改密）`, '密码已重置', {
      confirmButtonText: '知道了',
    })
  } catch (error) {
    ElMessage.error(describeIamFailure(error))
  }
}

async function handleDelete(row) {
  try {
    await ElMessageBox.confirm(`确认删除用户「${row.username}」？`, '删除确认', {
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

.iam-w160 {
  width: 160px;
}

.iam-pager {
  margin-top: 12px;
  justify-content: flex-end;
}
</style>
