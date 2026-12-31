<template>
  <el-card shadow="never">
    <template #header>
      <PageHeader title="员工档案" />
    </template>

    <FilterBar
      :loading="loading"
      @query="handleQuery"
      @reset="handleReset"
    >
      <el-form-item label="关键字">
        <el-input
          v-model="query.keyword"
          placeholder="工号 / 姓名"
          clearable
        />
      </el-form-item>
      <el-form-item label="组织 ID">
        <el-input-number
          v-model="query.orgId"
          :min="1"
          :controls="false"
          placeholder="全部"
        />
      </el-form-item>
      <el-form-item label="状态">
        <el-select
          v-model="query.status"
          placeholder="全部"
          clearable
          style="width: 130px"
        >
          <el-option
            label="试用期"
            value="PROBATION"
          />
          <el-option
            label="在职"
            value="ACTIVE"
          />
          <el-option
            label="休假"
            value="LEAVE"
          />
          <el-option
            label="离职"
            value="RESIGNED"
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
        prop="employeeNo"
        label="工号"
        min-width="120"
      />
      <el-table-column
        prop="name"
        label="姓名"
        min-width="120"
      />
      <el-table-column
        prop="gender"
        label="性别"
        width="80"
      />
      <el-table-column
        prop="employmentType"
        label="用工类型"
        width="120"
      />
      <el-table-column
        prop="hireDate"
        label="入职日期"
        width="120"
      />
      <el-table-column
        prop="workEmail"
        label="工作邮箱"
        min-width="180"
      />
      <el-table-column
        prop="workPhone"
        label="工作电话"
        min-width="140"
      />
      <el-table-column
        prop="idCardMasked"
        label="证件号"
        min-width="160"
      />
      <el-table-column
        prop="bankAccountMasked"
        label="银行账户"
        min-width="160"
      />
      <el-table-column
        prop="status"
        label="状态"
        width="100"
      />
      <el-table-column
        label="操作"
        width="90"
        fixed="right"
      >
        <template #default="{ row }">
          <el-button
            v-hasPermi="[EMPLOYEE_PERMISSIONS.up]"
            link
            type="primary"
            @click="openEdit(row)"
          >
            编辑
          </el-button>
        </template>
      </el-table-column>
      <template #empty>
        <PageEmpty
          :description="emptyState.description"
          :hint="hasActiveFilter(query) ? emptyState.hint : '请先在组织管理中维护员工数据'"
        >
          <template #action>
            <el-button
              v-if="hasActiveFilter(query)"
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
      title="编辑员工档案"
      width="560px"
      :close-on-click-modal="false"
    >
      <el-form
        label-width="100px"
        @submit.prevent
      >
        <el-form-item label="用户 ID">
          <span>{{ editor.form.userId }}</span>
        </el-form-item>
        <el-form-item label="工号">
          <el-input v-model="editor.form.employeeNo" />
        </el-form-item>
        <el-form-item label="姓名">
          <el-input v-model="editor.form.name" />
        </el-form-item>
        <el-form-item label="入职日期">
          <el-input
            v-model="editor.form.hireDate"
            placeholder="YYYY-MM-DD"
          />
        </el-form-item>
        <el-form-item label="离职日期">
          <el-input
            v-model="editor.form.leaveDate"
            placeholder="YYYY-MM-DD"
          />
        </el-form-item>
        <el-form-item label="用工类型">
          <el-select v-model="editor.form.employmentType">
            <el-option
              label="全职"
              value="FULL_TIME"
            />
            <el-option
              label="兼职"
              value="PART_TIME"
            />
            <el-option
              label="实习"
              value="INTERN"
            />
            <el-option
              label="外包"
              value="OUTSOURCE"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="editor.form.status">
            <el-option
              label="试用期"
              value="PROBATION"
            />
            <el-option
              label="在职"
              value="ACTIVE"
            />
            <el-option
              label="休假"
              value="LEAVE"
            />
            <el-option
              label="离职"
              value="RESIGNED"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="身份证号">
          <el-input
            v-model="editor.form.idCard"
            placeholder="留空则不修改"
          />
        </el-form-item>
        <el-form-item label="银行账户">
          <el-input
            v-model="editor.form.bankAccount"
            placeholder="留空则不修改"
          />
        </el-form-item>
        <el-form-item label="开户行">
          <el-input
            v-model="editor.form.bankName"
            placeholder="留空则不修改"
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
import { ElMessage } from 'element-plus'

import { EMPLOYEE_PERMISSIONS } from '@/api/iam/permissions'
import { getPage, up } from '@/api/iam/employee'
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
const query = reactive({ keyword: '', orgId: undefined, status: '' })
const page = reactive({ pageNum: 1, pageSize: 20, total: 0 })
const editor = reactive({ visible: false, form: {} })
const emptyState = computed(() => emptyStateFor('员工档案', hasActiveFilter(query)))

async function loadPage() {
  loading.value = true
  pageError.value = ''
  try {
    const { data } = await getPage({
      keyword: query.keyword.trim() || undefined,
      orgId: query.orgId,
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
  query.orgId = undefined
  query.status = ''
  handleQuery()
}

function openEdit(row) {
  editor.form = {
    id: row.id,
    userId: row.userId,
    employeeNo: row.employeeNo ?? '',
    name: row.name ?? '',
    hireDate: row.hireDate ?? '',
    leaveDate: row.leaveDate ?? '',
    employmentType: row.employmentType ?? '',
    status: row.status ?? '',
    idCard: '',
    bankAccount: '',
    bankName: '',
  }
  editor.visible = true
}

async function handleSave() {
  saving.value = true
  try {
    await up({ ...editor.form })
    editor.visible = false
    ElMessage.success('保存成功')
    await loadPage()
  } catch (error) {
    ElMessage.error(describeIamFailure(error))
  } finally {
    saving.value = false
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
