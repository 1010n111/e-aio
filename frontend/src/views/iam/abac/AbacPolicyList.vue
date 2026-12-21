<template>
  <el-card shadow="never">
    <template #header>
      <div class="iam-header">
        <span class="iam-header__title">ABAC 策略</span>
        <el-button
          v-hasPermi="['iam:abac:add']"
          type="primary"
          @click="openAdd"
        >
          新增策略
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
          placeholder="可选"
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
      empty-text="暂无 ABAC 策略"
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
        prop="effect"
        label="效果"
        width="100"
      />
      <el-table-column
        prop="resourceCode"
        label="资源"
        min-width="140"
      />
      <el-table-column
        prop="action"
        label="动作"
        width="100"
      />
      <el-table-column
        prop="priority"
        label="优先级"
        width="90"
      />
      <el-table-column
        label="启用"
        width="80"
      >
        <template #default="{ row }">
          <el-tag :type="row.enabled ? 'success' : 'info'">
            {{ row.enabled ? '是' : '否' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column
        prop="conditionExpression"
        label="条件表达式"
        min-width="200"
        show-overflow-tooltip
      />
      <el-table-column
        label="操作"
        width="240"
        fixed="right"
      >
        <template #default="{ row }">
          <el-button
            v-hasPermi="['iam:abac:up']"
            link
            type="primary"
            @click="openEdit(row)"
          >
            编辑
          </el-button>
          <el-button
            v-hasPermi="['iam:abac:test']"
            link
            type="primary"
            @click="openTest(row)"
          >
            试算
          </el-button>
          <el-button
            v-hasPermi="['iam:abac:del']"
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
      :title="editor.mode === 'add' ? '新增 ABAC 策略' : '编辑 ABAC 策略'"
      width="580px"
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
        <el-form-item label="效果">
          <el-select
            v-model="editor.form.effect"
            class="iam-w240"
          >
            <el-option
              label="ALLOW"
              value="ALLOW"
            />
            <el-option
              label="DENY"
              value="DENY"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="资源编码">
          <el-input v-model="editor.form.resourceCode" />
        </el-form-item>
        <el-form-item label="动作">
          <el-input v-model="editor.form.action" />
        </el-form-item>
        <el-form-item label="优先级">
          <el-input-number
            v-model="editor.form.priority"
            :min="0"
          />
        </el-form-item>
        <el-form-item label="启用">
          <el-switch v-model="editor.form.enabled" />
        </el-form-item>
        <el-form-item label="条件表达式">
          <el-input
            v-model="editor.form.conditionExpression"
            type="textarea"
            :rows="2"
            placeholder="如 subject.deptId == resource.deptId"
          />
        </el-form-item>
        <el-form-item label="条件 JSON">
          <el-input
            v-model="editor.form.conditionJson"
            type="textarea"
            :rows="3"
            placeholder="可选，结构化条件"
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
      v-model="tester.visible"
      title="ABAC 策略试算"
      width="540px"
      :close-on-click-modal="false"
    >
      <el-form
        label-width="96px"
        @submit.prevent
      >
        <el-form-item label="策略 ID">
          <el-input-number
            v-model="tester.form.policyId"
            :min="1"
            :controls="false"
          />
        </el-form-item>
        <el-form-item label="用户 ID">
          <el-input-number
            v-model="tester.form.userId"
            :min="1"
            :controls="false"
          />
        </el-form-item>
        <el-form-item label="资源编码">
          <el-input v-model="tester.form.resourceCode" />
        </el-form-item>
        <el-form-item label="动作">
          <el-input v-model="tester.form.action" />
        </el-form-item>
      </el-form>
      <el-alert
        v-if="tester.result"
        class="iam-alert"
        :type="tester.result.allowed ? 'success' : 'warning'"
        :closable="false"
        :title="tester.result.allowed ? '试算结果：允许' : '试算结果：拒绝'"
        :description="tester.result.reason ?? ''"
      />
      <template #footer>
        <el-button @click="tester.visible = false">
          关闭
        </el-button>
        <el-button
          type="primary"
          :loading="saving"
          @click="handleTest"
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

import { add, del, getPage, test, up } from '@/api/iam/abac'
import { describeIamFailure } from '@/api/iam/shared'

const query = reactive({ resourceCode: '' })
const page = reactive({ pageNum: 1, pageSize: 20, total: 0 })
const rows = ref([])
const loading = ref(false)
const saving = ref(false)

const editor = reactive({
  visible: false,
  mode: 'add',
  form: emptyForm(),
})

const tester = reactive({
  visible: false,
  result: null,
  form: { policyId: null, userId: null, resourceCode: '', action: '' },
})

function emptyForm() {
  return {
    id: undefined,
    code: '',
    name: '',
    effect: 'ALLOW',
    resourceCode: '',
    action: '',
    priority: 0,
    enabled: true,
    conditionExpression: '',
    conditionJson: '',
  }
}

async function loadPage() {
  loading.value = true
  try {
    const { data } = await getPage({ ...query, pageNum: page.pageNum, pageSize: page.pageSize })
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
  query.resourceCode = ''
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
    effect: row.effect ?? 'ALLOW',
    resourceCode: row.resourceCode ?? '',
    action: row.action ?? '',
    priority: row.priority ?? 0,
    enabled: Boolean(row.enabled),
    conditionExpression: row.conditionExpression ?? '',
    conditionJson: row.conditionJson ?? '',
  }
  editor.visible = true
}

async function handleSave() {
  if (!editor.form.code.trim() || !editor.form.name.trim()) {
    ElMessage.warning('策略编码和名称必填')
    return
  }
  if (editor.form.conditionJson.trim()) {
    try {
      JSON.parse(editor.form.conditionJson)
    } catch {
      ElMessage.warning('条件 JSON 不是合法 JSON')
      return
    }
  }
  saving.value = true
  try {
    const payload = { ...editor.form }
    if (!payload.conditionJson.trim()) {
      payload.conditionJson = null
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

function openTest(row) {
  tester.result = null
  tester.form = {
    policyId: row?.id ?? null,
    userId: null,
    resourceCode: row?.resourceCode ?? '',
    action: row?.action ?? '',
  }
  tester.visible = true
}

async function handleTest() {
  saving.value = true
  tester.result = null
  try {
    const { data } = await test({ ...tester.form })
    const reasons = Array.isArray(data?.reasons) ? data.reasons.filter(Boolean) : []
    tester.result = {
      allowed: Boolean(data?.allowed ?? data?.match ?? data?.result === 'ALLOW'),
      reason: [
        data?.matchedPolicyCode ? `命中策略：${data.matchedPolicyCode}` : '',
        ...reasons,
      ].filter(Boolean).join('；') || data?.reason || data?.message || '',
    }
  } catch (error) {
    ElMessage.error(describeIamFailure(error))
  } finally {
    saving.value = false
  }
}

async function handleDelete(row) {
  try {
    await ElMessageBox.confirm(`确认删除 ABAC 策略「${row.name}」？`, '删除确认', {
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

.iam-w240 {
  width: 240px;
}

.iam-pager {
  margin-top: 12px;
  justify-content: flex-end;
}

.iam-alert {
  margin-top: 8px;
}
</style>
