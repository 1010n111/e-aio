<template>
  <el-card shadow="never">
    <template #header>
      <div class="oa-header">
        <span class="oa-header__title">文档中心</span>
        <el-button
          v-hasPermi="[DOC_PERMISSIONS.create]"
          type="primary"
          @click="openCreate"
        >
          新建文档
        </el-button>
      </div>
    </template>

    <el-form
      inline
      @submit.prevent
    >
      <el-form-item label="关键字">
        <el-input
          v-model="query.keyword"
          clearable
          placeholder="文档名称/摘要"
          style="width: 200px"
          @keyup.enter="handleQuery"
        />
      </el-form-item>
      <el-form-item label="可见性">
        <el-select
          v-model="query.visibility"
          clearable
          placeholder="全部"
          style="width: 130px"
        >
          <el-option
            v-for="item in DOC_VISIBILITIES"
            :key="item"
            :label="visibilityLabel(item)"
            :value="item"
          />
        </el-select>
      </el-form-item>
      <el-form-item label="状态">
        <el-input
          v-model="query.status"
          clearable
          placeholder="状态"
          style="width: 120px"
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
      empty-text="暂无文档"
    >
      <el-table-column
        prop="name"
        label="文档名称"
        min-width="200"
        show-overflow-tooltip
      />
      <el-table-column
        label="标签"
        min-width="140"
      >
        <template #default="{ row }">
          <el-tag
            v-for="tag in row.tags ?? []"
            :key="tag"
            size="small"
            class="doc-tag"
          >
            {{ tag }}
          </el-tag>
          <span v-if="!row.tags || row.tags.length === 0">-</span>
        </template>
      </el-table-column>
      <el-table-column
        prop="ownerName"
        label="所有者"
        width="110"
      />
      <el-table-column
        label="版本"
        width="80"
      >
        <template #default="{ row }">v{{ row.currentVersionNo ?? '-' }}</template>
      </el-table-column>
      <el-table-column
        label="可见性"
        width="90"
      >
        <template #default="{ row }">{{ visibilityLabel(row.visibility) }}</template>
      </el-table-column>
      <el-table-column
        label="更新时间"
        width="170"
      >
        <template #default="{ row }">{{ formatDateTime(row.updatedAt) }}</template>
      </el-table-column>
      <el-table-column
        label="操作"
        width="330"
        fixed="right"
      >
        <template #default="{ row }">
          <el-button
            v-hasPermi="[DOC_PERMISSIONS.edit]"
            link
            type="primary"
            @click="openEdit(row)"
          >
            编辑
          </el-button>
          <el-button
            v-hasPermi="[DOC_PERMISSIONS.upload]"
            link
            type="primary"
            @click="openVersions(row)"
          >
            上传版本
          </el-button>
          <el-button
            v-hasPermi="[DOC_PERMISSIONS.read]"
            link
            @click="openVersions(row)"
          >
            版本
          </el-button>
          <el-button
            v-hasPermi="[DOC_PERMISSIONS.permission]"
            link
            type="warning"
            @click="openPermissions(row)"
          >
            授权
          </el-button>
          <el-button
            v-hasPermi="[DOC_PERMISSIONS.download]"
            link
            type="success"
            @click="handleDownload(row)"
          >
            下载
          </el-button>
          <el-button
            v-hasPermi="[DOC_PERMISSIONS.delete]"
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
      class="oa-pager"
      :total="page.total"
      :page-sizes="[10, 20, 50]"
      layout="total, sizes, prev, pager, next"
      @change="loadPage"
    />

    <el-dialog
      v-model="createVisible"
      title="新建文档"
      width="600px"
    >
      <el-form
        :model="createForm"
        label-width="92px"
      >
        <el-form-item
          label="文档名称"
          required
        >
          <el-input v-model="createForm.name" />
        </el-form-item>
        <el-form-item label="摘要">
          <el-input
            v-model="createForm.summary"
            type="textarea"
            :rows="2"
          />
        </el-form-item>
        <el-form-item label="可见性">
          <el-select
            v-model="createForm.visibility"
            style="width: 100%"
          >
            <el-option
              v-for="item in DOC_VISIBILITIES"
              :key="item"
              :label="visibilityLabel(item)"
              :value="item"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="标签">
          <el-input
            v-model="createForm.tagsText"
            placeholder="多个标签用英文逗号分隔"
          />
        </el-form-item>
        <el-form-item
          label="文件"
          required
        >
          <el-upload
            :auto-upload="false"
            :limit="1"
            :accept="acceptText"
            :on-change="handleCreateFileChange"
            :on-remove="handleCreateFileRemove"
          >
            <el-button>选择文件</el-button>
            <template #tip>
              <div class="upload-tip">
                支持 {{ DOC_ALLOWED_EXTENSIONS.join('、') }}，单个文件不超过 50MB
              </div>
            </template>
          </el-upload>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="createVisible = false">
          取消
        </el-button>
        <el-button
          v-hasPermi="[DOC_PERMISSIONS.create]"
          type="primary"
          :loading="creating"
          @click="submitCreate"
        >
          创建
        </el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-model="editVisible"
      title="编辑文档信息"
      width="560px"
    >
      <el-form
        :model="editForm"
        label-width="92px"
      >
        <el-form-item label="文档名称">
          <el-input v-model="editForm.name" />
        </el-form-item>
        <el-form-item label="摘要">
          <el-input
            v-model="editForm.summary"
            type="textarea"
            :rows="2"
          />
        </el-form-item>
        <el-form-item label="可见性">
          <el-select
            v-model="editForm.visibility"
            style="width: 100%"
          >
            <el-option
              v-for="item in DOC_VISIBILITIES"
              :key="item"
              :label="visibilityLabel(item)"
              :value="item"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="标签">
          <el-input
            v-model="editForm.tagsText"
            placeholder="多个标签用英文逗号分隔"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="editVisible = false">
          取消
        </el-button>
        <el-button
          v-hasPermi="[DOC_PERMISSIONS.edit]"
          type="primary"
          :loading="editing"
          @click="submitEdit"
        >
          保存
        </el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-model="versionVisible"
      title="版本管理"
      width="720px"
    >
      <div class="version-upload">
        <el-input
          v-model="versionForm.comment"
          placeholder="版本说明"
          style="width: 220px"
        />
        <el-upload
          :auto-upload="false"
          :limit="1"
          :accept="acceptText"
          :on-change="handleVersionFileChange"
          :on-remove="handleVersionFileRemove"
        >
          <el-button>选择新版本文件</el-button>
        </el-upload>
        <el-button
          v-hasPermi="[DOC_PERMISSIONS.upload]"
          type="primary"
          :loading="uploading"
          @click="submitVersion"
        >
          上传版本
        </el-button>
      </div>

      <el-table
        :data="versions"
        border
        size="small"
        empty-text="暂无版本"
        class="version-table"
      >
        <el-table-column
          prop="versionNo"
          label="版本"
          width="70"
        >
          <template #default="{ row }">v{{ row.versionNo }}</template>
        </el-table-column>
        <el-table-column
          prop="comment"
          label="说明"
          min-width="140"
          show-overflow-tooltip
        />
        <el-table-column
          prop="uploaderName"
          label="上传人"
          width="100"
        />
        <el-table-column
          label="大小"
          width="100"
        >
          <template #default="{ row }">{{ formatSize(row.size) }}</template>
        </el-table-column>
        <el-table-column
          label="时间"
          width="160"
        >
          <template #default="{ row }">{{ formatDateTime(row.createdAt) }}</template>
        </el-table-column>
        <el-table-column
          label="操作"
          width="90"
        >
          <template #default="{ row }">
            <el-button
              v-hasPermi="[DOC_PERMISSIONS.edit]"
              link
              type="primary"
              @click="handleRestore(row)"
            >
              恢复
            </el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-dialog>

    <el-dialog
      v-model="permissionVisible"
      title="文档授权"
      width="680px"
    >
      <el-form
        :model="grantForm"
        inline
        @submit.prevent
      >
        <el-form-item label="主体类型">
          <el-select
            v-model="grantForm.subjectType"
            style="width: 110px"
          >
            <el-option
              v-for="item in DOC_PERMISSION_TYPES"
              :key="item"
              :label="subjectTypeLabel(item)"
              :value="item"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="主体 ID">
          <el-input-number
            v-model="grantForm.subjectId"
            :min="1"
            :controls="false"
            style="width: 130px"
          />
        </el-form-item>
        <el-form-item label="权限">
          <el-select
            v-model="grantForm.permission"
            style="width: 110px"
          >
            <el-option
              v-for="item in DOC_GRANT_ACTIONS"
              :key="item"
              :label="grantLabel(item)"
              :value="item"
            />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button
            v-hasPermi="[DOC_PERMISSIONS.permission]"
            type="primary"
            :loading="granting"
            @click="submitGrant"
          >
            授权
          </el-button>
        </el-form-item>
      </el-form>

      <el-table
        :data="permissions"
        border
        size="small"
        empty-text="暂无授权记录"
      >
        <el-table-column
          label="主体"
          min-width="160"
        >
          <template #default="{ row }">
            {{ subjectTypeLabel(row.subjectType) }}：{{ row.subjectName ?? row.subjectId }}
          </template>
        </el-table-column>
        <el-table-column
          label="权限"
          width="100"
        >
          <template #default="{ row }">{{ grantLabel(row.permission) }}</template>
        </el-table-column>
        <el-table-column
          prop="grantedBy"
          label="授权人"
          width="100"
        />
        <el-table-column
          label="授权时间"
          width="160"
        >
          <template #default="{ row }">{{ formatDateTime(row.createdAt) }}</template>
        </el-table-column>
        <el-table-column
          label="操作"
          width="80"
        >
          <template #default="{ row }">
            <el-button
              v-hasPermi="[DOC_PERMISSIONS.permission]"
              link
              type="danger"
              @click="handleRevoke(row)"
            >
              撤销
            </el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-dialog>
  </el-card>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'

import {
  DOC_ALLOWED_EXTENSIONS,
  DOC_GRANT_ACTIONS,
  DOC_PERMISSION_TYPES,
  DOC_PERMISSIONS,
  DOC_VISIBILITIES,
  createDoc,
  deleteDoc,
  downloadDoc,
  getDoc,
  getDocPermissions,
  getDocVersions,
  getDocPage,
  grantDoc,
  restoreDocVersion,
  revokeDoc,
  updateDoc,
  uploadDocVersion,
  validateDocFile,
} from '@/api/oa/doc'
import { formatDateTime } from '../oa-utils'

const acceptText = DOC_ALLOWED_EXTENSIONS.map((ext) => `.${ext}`).join(',')

const loading = ref(false)
const rows = ref([])
const page = reactive({ pageNum: 1, pageSize: 10, total: 0 })
const query = reactive({ keyword: '', visibility: '', status: '' })

const createVisible = ref(false)
const creating = ref(false)
const createForm = reactive({ name: '', summary: '', visibility: 'PRIVATE', tagsText: '' })
let createFile = null

const editVisible = ref(false)
const editing = ref(false)
const editForm = reactive({ id: undefined, name: '', summary: '', visibility: 'PRIVATE', tagsText: '' })

const versionVisible = ref(false)
const uploading = ref(false)
const versionDocId = ref(null)
const versions = ref([])
const versionForm = reactive({ comment: '' })
let versionFile = null

const permissionVisible = ref(false)
const granting = ref(false)
const permissionDocId = ref(null)
const permissions = ref([])
const grantForm = reactive({ subjectType: 'USER', subjectId: undefined, permission: 'READ' })

function visibilityLabel(value) {
  return { PRIVATE: '私有', ORG: '组织内', SHARED: '指定人员' }[value] ?? value ?? '-'
}

function subjectTypeLabel(value) {
  return { USER: '用户', ORG: '组织', ROLE: '角色' }[value] ?? value
}

function grantLabel(value) {
  return { READ: '可读', WRITE: '可写', MANAGE: '管理' }[value] ?? value
}

function formatSize(size) {
  const numeric = Number(size)
  if (!Number.isFinite(numeric) || numeric <= 0) {
    return '-'
  }
  if (numeric < 1024) {
    return `${numeric} B`
  }
  if (numeric < 1024 * 1024) {
    return `${(numeric / 1024).toFixed(1)} KB`
  }
  return `${(numeric / 1024 / 1024).toFixed(1)} MB`
}

function splitTags(text) {
  return String(text ?? '')
    .split(/[,，]/)
    .map((tag) => tag.trim())
    .filter(Boolean)
}

async function loadPage() {
  loading.value = true
  try {
    const { data } = await getDocPage({
      keyword: query.keyword || undefined,
      visibility: query.visibility || undefined,
      status: query.status || undefined,
      pageNum: page.pageNum,
      pageSize: page.pageSize,
    })
    rows.value = data?.records ?? []
    page.total = data?.total ?? 0
  } catch (error) {
    rows.value = []
    page.total = 0
    ElMessage.error(error?.message ?? '文档加载失败')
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
  query.visibility = ''
  query.status = ''
  page.pageNum = 1
  loadPage()
}

function handleCreateFileChange(uploadFile) {
  const file = uploadFile?.raw ?? null
  const error = validateDocFile(file)
  if (error) {
    ElMessage.error(error)
    createFile = null
    return
  }
  createFile = file
}

function handleCreateFileRemove() {
  createFile = null
}

function openCreate() {
  Object.assign(createForm, { name: '', summary: '', visibility: 'PRIVATE', tagsText: '' })
  createFile = null
  createVisible.value = true
}

async function submitCreate() {
  if (!createForm.name) {
    ElMessage.warning('请填写文档名称')
    return
  }
  const fileError = validateDocFile(createFile)
  if (fileError) {
    ElMessage.warning(fileError)
    return
  }
  creating.value = true
  try {
    await createDoc({
      name: createForm.name,
      summary: createForm.summary || undefined,
      visibility: createForm.visibility,
      tags: splitTags(createForm.tagsText),
      file: createFile,
    })
    ElMessage.success('文档已创建')
    createVisible.value = false
    loadPage()
  } catch (error) {
    ElMessage.error(error?.message ?? '创建失败')
  } finally {
    creating.value = false
  }
}

async function openEdit(row) {
  try {
    const { data } = await getDoc(row.id)
    Object.assign(editForm, {
      id: data.id,
      name: data.name ?? '',
      summary: data.summary ?? '',
      visibility: data.visibility ?? 'PRIVATE',
      tagsText: Array.isArray(data.tags) ? data.tags.join(',') : '',
    })
    editVisible.value = true
  } catch (error) {
    ElMessage.error(error?.message ?? '文档详情加载失败')
  }
}

async function submitEdit() {
  editing.value = true
  try {
    await updateDoc({
      id: editForm.id,
      name: editForm.name,
      summary: editForm.summary || undefined,
      visibility: editForm.visibility,
      tags: splitTags(editForm.tagsText),
    })
    ElMessage.success('文档已更新')
    editVisible.value = false
    loadPage()
  } catch (error) {
    ElMessage.error(error?.message ?? '更新失败')
  } finally {
    editing.value = false
  }
}

async function openVersions(row) {
  versionDocId.value = row.id
  versionForm.comment = ''
  versionFile = null
  versions.value = []
  versionVisible.value = true
  try {
    const { data } = await getDocVersions(row.id)
    versions.value = Array.isArray(data) ? data : []
  } catch (error) {
    ElMessage.error(error?.message ?? '版本加载失败')
  }
}

function handleVersionFileChange(uploadFile) {
  const file = uploadFile?.raw ?? null
  const error = validateDocFile(file)
  if (error) {
    ElMessage.error(error)
    versionFile = null
    return
  }
  versionFile = file
}

function handleVersionFileRemove() {
  versionFile = null
}

async function submitVersion() {
  const fileError = validateDocFile(versionFile)
  if (fileError) {
    ElMessage.warning(fileError)
    return
  }
  uploading.value = true
  try {
    await uploadDocVersion({
      docId: versionDocId.value,
      comment: versionForm.comment || undefined,
      file: versionFile,
    })
    ElMessage.success('新版本已上传')
    versionForm.comment = ''
    versionFile = null
    const { data } = await getDocVersions(versionDocId.value)
    versions.value = Array.isArray(data) ? data : []
    loadPage()
  } catch (error) {
    ElMessage.error(error?.message ?? '上传失败')
  } finally {
    uploading.value = false
  }
}

async function handleRestore(row) {
  try {
    await ElMessageBox.confirm(`确认恢复到 v${row.versionNo}？`, '恢复版本', { type: 'warning' })
  } catch {
    return
  }
  try {
    await restoreDocVersion({ docId: versionDocId.value, versionId: row.id })
    ElMessage.success('版本已恢复')
    const { data } = await getDocVersions(versionDocId.value)
    versions.value = Array.isArray(data) ? data : []
    loadPage()
  } catch (error) {
    ElMessage.error(error?.message ?? '恢复失败')
  }
}

async function openPermissions(row) {
  permissionDocId.value = row.id
  permissions.value = []
  Object.assign(grantForm, { subjectType: 'USER', subjectId: undefined, permission: 'READ' })
  permissionVisible.value = true
  await loadPermissions()
}

async function loadPermissions() {
  try {
    const { data } = await getDocPermissions(permissionDocId.value)
    permissions.value = Array.isArray(data) ? data : []
  } catch (error) {
    ElMessage.error(error?.message ?? '授权列表加载失败')
  }
}

async function submitGrant() {
  if (!grantForm.subjectId) {
    ElMessage.warning('请填写主体 ID')
    return
  }
  granting.value = true
  try {
    await grantDoc({ docId: permissionDocId.value, ...grantForm })
    ElMessage.success('授权成功')
    await loadPermissions()
  } catch (error) {
    ElMessage.error(error?.message ?? '授权失败')
  } finally {
    granting.value = false
  }
}

async function handleRevoke(row) {
  try {
    await ElMessageBox.confirm('确认撤销该授权？', '撤销授权', { type: 'warning' })
  } catch {
    return
  }
  try {
    await revokeDoc({
      docId: permissionDocId.value,
      subjectType: row.subjectType,
      subjectId: row.subjectId,
      permission: row.permission,
    })
    ElMessage.success('授权已撤销')
    await loadPermissions()
  } catch (error) {
    ElMessage.error(error?.message ?? '撤销失败')
  }
}

async function handleDownload(row) {
  try {
    const { data } = await downloadDoc(row.id)
    if (typeof data === 'string' && data) {
      window.open(data, '_blank')
    } else {
      ElMessage.warning('未获取到下载地址')
    }
  } catch (error) {
    ElMessage.error(error?.message ?? '下载失败')
  }
}

async function handleDelete(row) {
  try {
    await ElMessageBox.confirm(`确认删除文档「${row.name}」？`, '删除文档', { type: 'warning' })
  } catch {
    return
  }
  try {
    await deleteDoc(row.id)
    ElMessage.success('文档已删除')
    loadPage()
  } catch (error) {
    ElMessage.error(error?.message ?? '删除失败')
  }
}

onMounted(loadPage)
</script>

<style scoped>
.oa-header {
  display: flex;
  align-items: center;
  gap: 8px;
}

.oa-header__title {
  flex: 1;
  font-weight: 600;
}

.oa-pager {
  margin-top: 12px;
  justify-content: flex-end;
}

.doc-tag {
  margin-right: 4px;
}

.upload-tip {
  font-size: 12px;
  color: var(--el-text-color-secondary);
  margin-top: 4px;
}

.version-upload {
  display: flex;
  gap: 8px;
  align-items: center;
  margin-bottom: 12px;
  flex-wrap: wrap;
}

.version-table {
  margin-top: 8px;
}
</style>
