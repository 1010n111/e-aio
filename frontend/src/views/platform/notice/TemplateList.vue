<template>
  <el-card shadow="never">
    <template #header>
      <PageHeader title="通知模板">
        <template #actions>
          <el-button
            v-hasPermi="[NOTIFY_TEMPLATE_PERMISSIONS.save]"
            type="primary"
            @click="openAdd"
          >
            新增模板
          </el-button>
        </template>
      </PageHeader>
    </template>

    <FilterBar
      :loading="loading"
      @query="handleQuery"
      @reset="handleReset"
    >
      <el-form-item label="编码">
        <el-input
          v-model="query.templateCode"
          placeholder="模板编码"
          clearable
        />
      </el-form-item>
      <el-form-item label="渠道">
        <el-select
          v-model="query.channel"
          placeholder="全部"
          clearable
          style="width: 120px"
        >
          <el-option
            label="站内"
            value="SITE"
          />
          <el-option
            label="邮件"
            value="EMAIL"
          />
          <el-option
            label="短信"
            value="SMS"
          />
        </el-select>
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
      @retry="load"
    />
    <el-table
      v-else
      v-loading="loading"
      :data="rows"
      row-key="id"
      border
    >
      <el-table-column
        prop="templateCode"
        label="编码"
        min-width="180"
      />
      <el-table-column
        prop="templateName"
        label="名称"
        min-width="160"
      />
      <el-table-column
        prop="channel"
        label="渠道"
        width="90"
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
        prop="titleTemplate"
        label="标题模板"
        min-width="180"
        show-overflow-tooltip
      />
      <el-table-column
        prop="contentTemplate"
        label="正文模板"
        min-width="260"
        show-overflow-tooltip
      />
      <el-table-column
        label="变量"
        min-width="160"
      >
        <template #default="{ row }">
          {{ (row.variables ?? []).join(', ') || '-' }}
        </template>
      </el-table-column>
      <el-table-column
        label="操作"
        width="260"
        fixed="right"
      >
        <template #default="{ row }">
          <el-button
            v-hasPermi="[NOTIFY_TEMPLATE_PERMISSIONS.get]"
            link
            type="primary"
            @click="openPreview(row)"
          >
            预览
          </el-button>
          <el-button
            v-hasPermi="[NOTIFY_TEMPLATE_PERMISSIONS.save]"
            link
            type="primary"
            @click="openEdit(row)"
          >
            编辑
          </el-button>
          <el-button
            v-hasPermi="[NOTIFY_TEMPLATE_PERMISSIONS.save]"
            link
            :type="row.status === 'ENABLED' ? 'warning' : 'success'"
            @click="toggleStatus(row)"
          >
            {{ row.status === 'ENABLED' ? '停用' : '启用' }}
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
              v-hasPermi="[NOTIFY_TEMPLATE_PERMISSIONS.save]"
              type="primary"
              @click="openAdd"
            >
              新增模板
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
      class="template__pager"
      :total="page.total"
      :page-sizes="[10, 20, 50, 100]"
      layout="total, sizes, prev, pager, next"
      @change="load"
    />

    <el-dialog
      v-model="visible"
      :title="editing ? '编辑模板' : '新增模板'"
      width="650px"
    >
      <el-form
        :model="form"
        label-width="100px"
        @submit.prevent
      >
        <el-form-item label="编码">
          <el-input
            v-model="form.templateCode"
            :disabled="editing"
          />
        </el-form-item>
        <el-form-item label="名称">
          <el-input v-model="form.templateName" />
        </el-form-item>
        <el-form-item label="渠道">
          <el-select v-model="form.channel">
            <el-option
              label="站内"
              value="SITE"
            />
            <el-option
              label="邮件"
              value="EMAIL"
            />
            <el-option
              label="短信"
              value="SMS"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="form.status">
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
        <el-form-item label="标题模板">
          <el-input v-model="form.titleTemplate" />
        </el-form-item>
        <el-form-item label="正文模板">
          <el-input
            v-model="form.contentTemplate"
            type="textarea"
            :rows="8"
          />
        </el-form-item>
        <el-form-item label="变量">
          <el-input
            v-model="form.variablesText"
            placeholder="多个变量用逗号分隔"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="visible = false">
          取消
        </el-button>
        <el-button
          v-hasPermi="[NOTIFY_TEMPLATE_PERMISSIONS.save]"
          type="primary"
          :loading="saving"
          @click="saveRow"
        >
          保存
        </el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-model="preview.visible"
      :title="`预览模板：${preview.row?.templateName ?? ''}`"
      width="600px"
    >
      <el-form
        v-if="preview.variables.length"
        label-width="120px"
        @submit.prevent
      >
        <el-form-item
          v-for="variable in preview.variables"
          :key="variable"
          :label="variable"
        >
          <el-input
            v-model="preview.params[variable]"
            :placeholder="variable"
          />
        </el-form-item>
      </el-form>
      <el-button
        v-hasPermi="[NOTIFY_TEMPLATE_PERMISSIONS.get]"
        type="primary"
        :loading="preview.loading"
        @click="renderPreview"
      >
        渲染
      </el-button>
      <div
        v-if="preview.rendered"
        class="template__preview"
      >
        <div><strong>标题：</strong>{{ preview.rendered.title }}</div>
        <div><strong>正文：</strong>{{ preview.rendered.content }}</div>
      </div>
      <template #footer>
        <el-button @click="preview.visible = false">
          关闭
        </el-button>
      </template>
    </el-dialog>
  </el-card>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'

import { NOTIFY_TEMPLATE_PERMISSIONS, getPage, render, save } from '@/api/platform/notifyTemplate'
import FilterBar from '@/components/FilterBar.vue'
import PageEmpty from '@/components/PageEmpty.vue'
import PageError from '@/components/PageError.vue'
import PageHeader from '@/components/PageHeader.vue'
import { emptyStateFor, hasActiveFilter } from '@/components/pageState'

const loading = ref(false)
const pageError = ref('')
const saving = ref(false)
const rows = ref([])
const visible = ref(false)
const editing = ref(false)
const query = reactive({ templateCode: '', channel: '', status: '' })
const emptyState = computed(() => emptyStateFor('通知模板', hasActiveFilter(query)))
const page = reactive({ pageNum: 1, pageSize: 20, total: 0 })
const form = reactive({
  templateCode: '',
  templateName: '',
  channel: 'SITE',
  status: 'ENABLED',
  titleTemplate: '',
  contentTemplate: '',
  variablesText: '',
  version: null,
})
const preview = reactive({
  visible: false,
  row: null,
  variables: [],
  params: {},
  rendered: null,
  loading: false,
})

async function load() {
  loading.value = true
  pageError.value = ''
  try {
    const { data } = await getPage({
      templateCode: query.templateCode.trim() || undefined,
      channel: query.channel || undefined,
      status: query.status || undefined,
      pageNum: page.pageNum,
      pageSize: page.pageSize,
    })
    rows.value = data?.records ?? []
    page.total = data?.total ?? 0
  } catch (error) {
    rows.value = []
    page.total = 0
    pageError.value = error?.message ?? '加载模板失败'
  } finally {
    loading.value = false
  }
}

function handleQuery() {
  page.pageNum = 1
  load()
}

function handleReset() {
  query.templateCode = ''
  query.channel = ''
  query.status = ''
  handleQuery()
}

function openAdd() {
  Object.assign(form, {
    templateCode: '',
    templateName: '',
    channel: 'SITE',
    status: 'ENABLED',
    titleTemplate: '',
    contentTemplate: '',
    variablesText: '',
    version: null,
  })
  editing.value = false
  visible.value = true
}

function openEdit(row) {
  Object.assign(form, {
    templateCode: row.templateCode ?? '',
    templateName: row.templateName ?? '',
    channel: row.channel ?? 'SITE',
    status: row.status ?? 'ENABLED',
    titleTemplate: row.titleTemplate ?? '',
    contentTemplate: row.contentTemplate ?? '',
    variablesText: (row.variables ?? []).join(','),
    version: row.version,
  })
  editing.value = true
  visible.value = true
}

async function saveRow() {
  saving.value = true
  try {
    await save({
      ...form,
      variables: form.variablesText.split(',').map((value) => value.trim()).filter(Boolean),
    })
    visible.value = false
    ElMessage.success('保存成功')
    await load()
  } catch (error) {
    ElMessage.error(error?.message ?? '保存模板失败')
  } finally {
    saving.value = false
  }
}

async function toggleStatus(row) {
  try {
    await save({
      templateCode: row.templateCode,
      templateName: row.templateName,
      channel: row.channel,
      titleTemplate: row.titleTemplate,
      contentTemplate: row.contentTemplate,
      variables: row.variables ?? [],
      status: row.status === 'ENABLED' ? 'DISABLED' : 'ENABLED',
      version: row.version,
    })
    ElMessage.success('状态已更新')
    await load()
  } catch (error) {
    ElMessage.error(error?.message ?? '更新状态失败')
  }
}

function openPreview(row) {
  preview.row = row
  preview.variables = row.variables ?? []
  preview.params = Object.fromEntries(preview.variables.map((variable) => [variable, '']))
  preview.rendered = null
  preview.visible = true
}

async function renderPreview() {
  preview.loading = true
  try {
    const { data } = await render(preview.row.templateCode, preview.params)
    preview.rendered = data
  } catch (error) {
    ElMessage.error(error?.message ?? '渲染模板失败')
  } finally {
    preview.loading = false
  }
}

onMounted(load)
</script>

<style scoped>
.template__header {
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.template__pager {
  margin-top: 16px;
  justify-content: flex-end;
}

.template__preview {
  margin-top: 16px;
  padding: 12px;
  border: 1px solid var(--el-border-color);
  border-radius: 4px;
  white-space: pre-wrap;
}
</style>
