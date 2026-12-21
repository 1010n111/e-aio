<template>
  <el-card shadow="never">
    <template #header>
      <div class="iam-header">
        <span class="iam-header__title">职责分离（SoD）</span>
        <el-button
          v-hasPermi="['iam:sod:save']"
          type="primary"
          @click="openAdd"
        >
          新增规则
        </el-button>
        <el-button
          :disabled="loading"
          @click="loadRules"
        >
          刷新
        </el-button>
      </div>
    </template>

    <el-table
      v-loading="loading"
      :data="rules"
      border
      empty-text="暂无 SoD 规则"
    >
      <el-table-column
        prop="code"
        label="编码"
        min-width="140"
      />
      <el-table-column
        prop="name"
        label="名称"
        min-width="160"
      />
      <el-table-column
        prop="severity"
        label="严重级"
        width="100"
      />
      <el-table-column
        prop="scopeType"
        label="范围"
        width="120"
      />
      <el-table-column
        label="强制"
        width="80"
      >
        <template #default="{ row }">
          <el-tag :type="row.enforce ? 'danger' : 'info'">
            {{ row.enforce ? '是' : '否' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column
        prop="status"
        label="状态"
        width="100"
      />
      <el-table-column
        label="互斥权限组"
        min-width="260"
      >
        <template #default="{ row }">
          <span v-if="!(row.groups ?? []).length">-</span>
          <el-tag
            v-for="(group, index) in row.groups ?? []"
            :key="index"
            class="iam-tag"
            type="info"
          >
            {{ (group.permissionCodes ?? []).join(' / ') }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column
        label="操作"
        width="220"
        fixed="right"
      >
        <template #default="{ row }">
          <el-button
            v-hasPermi="['iam:sod:save']"
            link
            type="primary"
            @click="openEdit(row)"
          >
            编辑
          </el-button>
          <el-button
            v-hasPermi="['iam:sod:check']"
            link
            type="primary"
            @click="openCheck"
          >
            试算
          </el-button>
          <el-button
            v-hasPermi="['iam:sod:del']"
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
      :title="editor.mode === 'add' ? '新增 SoD 规则' : '编辑 SoD 规则'"
      width="600px"
      :close-on-click-modal="false"
    >
      <el-form
        label-width="100px"
        @submit.prevent
      >
        <el-form-item label="编码">
          <el-input
            v-model="editor.form.code"
            placeholder="必填"
          />
        </el-form-item>
        <el-form-item label="名称">
          <el-input
            v-model="editor.form.name"
            placeholder="必填"
          />
        </el-form-item>
        <el-form-item label="严重级">
          <el-select
            v-model="editor.form.severity"
            class="iam-w200"
          >
            <el-option
              label="HIGH"
              value="HIGH"
            />
            <el-option
              label="MEDIUM"
              value="MEDIUM"
            />
            <el-option
              label="LOW"
              value="LOW"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="范围类型">
          <el-input
            v-model="editor.form.scopeType"
            placeholder="如 GLOBAL / ORG"
          />
        </el-form-item>
        <el-form-item label="组织 ID">
          <el-input-number
            v-model="editor.form.orgId"
            :min="0"
            :controls="false"
          />
        </el-form-item>
        <el-form-item label="强制">
          <el-switch v-model="editor.form.enforce" />
        </el-form-item>
        <el-form-item label="状态">
          <el-input
            v-model="editor.form.status"
            placeholder="如 ACTIVE"
          />
        </el-form-item>
        <el-form-item label="互斥权限组">
          <el-input
            v-model="editor.groupsText"
            type="textarea"
            :rows="3"
            placeholder="每行一组，组内权限码用英文逗号分隔（同组互斥）"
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
      v-model="checker.visible"
      title="SoD 试算"
      width="520px"
      :close-on-click-modal="false"
    >
      <el-form
        label-width="96px"
        @submit.prevent
      >
        <el-form-item label="用户 ID">
          <el-input-number
            v-model="checker.form.userId"
            :min="1"
            :controls="false"
          />
        </el-form-item>
        <el-form-item label="权限码">
          <el-input
            v-model="checker.form.codesText"
            type="textarea"
            :rows="2"
            placeholder="多个用逗号分隔"
          />
        </el-form-item>
      </el-form>
      <el-alert
        v-if="checker.result"
        class="iam-alert"
        :type="checker.result.passed ? 'success' : 'error'"
        :closable="false"
        :title="checker.result.passed ? '试算通过：无 SoD 冲突' : '试算发现 SoD 冲突'"
        :description="checker.result.description"
      />
      <template #footer>
        <el-button @click="checker.visible = false">
          关闭
        </el-button>
        <el-button
          type="primary"
          :loading="saving"
          @click="handleCheck"
        >
          试算
        </el-button>
      </template>
    </el-dialog>
  </el-card>
</template>

<script setup>
import { reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'

import { check, del, listRules, save } from '@/api/iam/sod'
import { describeIamFailure } from '@/api/iam/shared'

const rules = ref([])
const loading = ref(false)
const saving = ref(false)

const editor = reactive({
  visible: false,
  mode: 'add',
  groupsText: '',
  form: emptyForm(),
})

const checker = reactive({
  visible: false,
  result: null,
  form: { userId: null, codesText: '' },
})

function emptyForm() {
  return {
    id: undefined,
    code: '',
    name: '',
    severity: 'HIGH',
    scopeType: 'GLOBAL',
    orgId: undefined,
    enforce: true,
    status: 'ACTIVE',
    description: '',
  }
}

async function loadRules() {
  loading.value = true
  try {
    const { data } = await listRules()
    rules.value = Array.isArray(data) ? data : data?.records ?? []
  } catch (error) {
    rules.value = []
    ElMessage.error(describeIamFailure(error))
  } finally {
    loading.value = false
  }
}

function parseCodes(text) {
  return String(text ?? '')
    .split(/[,\s，]+/)
    .map((item) => item.trim())
    .filter(Boolean)
}

function openAdd() {
  editor.mode = 'add'
  editor.form = emptyForm()
  editor.groupsText = ''
  editor.visible = true
}

function openEdit(row) {
  editor.mode = 'up'
  editor.form = {
    id: row.id,
    code: row.code ?? '',
    name: row.name ?? '',
    severity: row.severity ?? 'HIGH',
    scopeType: row.scopeType ?? 'GLOBAL',
    orgId: row.orgId ?? undefined,
    enforce: Boolean(row.enforce),
    status: row.status ?? 'ACTIVE',
    description: row.description ?? '',
  }
  editor.groupsText = (row.groups ?? [])
    .map((group) => (group.permissionCodes ?? []).join(', '))
    .join('\n')
  editor.visible = true
}

async function handleSave() {
  if (!editor.form.code.trim() || !editor.form.name.trim()) {
    ElMessage.warning('规则编码和名称必填')
    return
  }
  const groups = editor.groupsText
    .split('\n')
    .map((line) => parseCodes(line))
    .filter((codes) => codes.length > 0)
    .map((permissionCodes, index) => ({ mutualGroup: index + 1, permissionCodes }))
  if (groups.length < 2) {
    ElMessage.warning('至少配置两组互斥权限')
    return
  }
  saving.value = true
  try {
    const payload = { ...editor.form, groups }
    if (payload.orgId === undefined) {
      payload.orgId = null
    }
    await save(payload)
    editor.visible = false
    ElMessage.success('保存成功')
    await loadRules()
  } catch (error) {
    ElMessage.error(describeIamFailure(error))
  } finally {
    saving.value = false
  }
}

function openCheck() {
  checker.result = null
  checker.form = { userId: null, codesText: '' }
  checker.visible = true
}

async function handleCheck() {
  if (!checker.form.userId) {
    ElMessage.warning('请填写用户 ID')
    return
  }
  saving.value = true
  checker.result = null
  try {
    const { data } = await check({
      userId: checker.form.userId,
      permissionCodes: parseCodes(checker.form.codesText),
    })
    const conflicts = data?.conflicts ?? []
    checker.result = {
      passed: Boolean(data?.passed),
      description: conflicts.length > 0
        ? conflicts
          .map((item) => {
            const detail = [item.permissionA, item.permissionB].filter(Boolean).join(' / ')
            return `${item.ruleCode ?? ''} ${item.ruleName ?? ''}${detail ? `：${detail}` : ''}`.trim()
          })
          .join('；')
        : '',
    }
  } catch (error) {
    ElMessage.error(describeIamFailure(error))
  } finally {
    saving.value = false
  }
}

async function handleDelete(row) {
  try {
    await ElMessageBox.confirm(`确认删除 SoD 规则「${row.name}」？`, '删除确认', {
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

loadRules()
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

.iam-w200 {
  width: 200px;
}

.iam-tag {
  margin: 2px 4px 2px 0;
}

.iam-alert {
  margin-top: 8px;
}
</style>
