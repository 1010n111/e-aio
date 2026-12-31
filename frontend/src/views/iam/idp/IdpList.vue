<template>
  <el-card shadow="never">
    <template #header>
      <div class="iam-header">
        <span class="iam-header__title">外部身份源</span>
        <el-radio-group v-model="activeTab">
          <el-radio-button value="sso">
            SSO 身份源
          </el-radio-button>
          <el-radio-button value="ldap">
            LDAP 目录
          </el-radio-button>
        </el-radio-group>
      </div>
    </template>

    <template v-if="activeTab === 'sso'">
      <div class="iam-toolbar">
        <el-button
          v-hasPermi="['iam:idp:save']"
          type="primary"
          @click="openSsoAdd"
        >
          新增 SSO
        </el-button>
        <el-button
          :disabled="loading"
          @click="loadSso"
        >
          刷新
        </el-button>
      </div>
      <el-table
        v-loading="loading"
        :data="ssoList"
        border
        empty-text="暂无 SSO 身份源"
      >
        <el-table-column
          prop="code"
          label="编码"
          min-width="120"
        />
        <el-table-column
          prop="name"
          label="名称"
          min-width="140"
        />
        <el-table-column
          prop="protocol"
          label="协议"
          width="100"
        />
        <el-table-column
          prop="issuer"
          label="Issuer"
          min-width="180"
          show-overflow-tooltip
        />
        <el-table-column
          prop="clientId"
          label="Client ID"
          min-width="140"
          show-overflow-tooltip
        />
        <el-table-column
          label="默认"
          width="80"
        >
          <template #default="{ row }">
            <el-tag :type="row.isDefault ? 'success' : 'info'">
              {{ row.isDefault ? '是' : '否' }}
            </el-tag>
          </template>
        </el-table-column>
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
          label="操作"
          width="220"
          fixed="right"
        >
          <template #default="{ row }">
            <el-button
              v-hasPermi="['iam:idp:save']"
              link
              type="primary"
              @click="openSsoEdit(row)"
            >
              编辑
            </el-button>
            <el-button
              v-hasPermi="['iam:idp:test']"
              link
              type="primary"
              @click="handleSsoTest(row)"
            >
              测试
            </el-button>
            <el-button
              v-hasPermi="['iam:idp:save']"
              link
              type="danger"
              @click="handleSsoDelete(row)"
            >
              删除
            </el-button>
          </template>
        </el-table-column>
      </el-table>
    </template>

    <template v-else>
      <div class="iam-toolbar">
        <el-button
          v-hasPermi="['iam:idp:save']"
          type="primary"
          @click="openLdapAdd"
        >
          新增 LDAP
        </el-button>
        <el-button
          :disabled="loading"
          @click="loadLdap"
        >
          刷新
        </el-button>
      </div>
      <el-table
        v-loading="loading"
        :data="ldapList"
        border
        empty-text="暂无 LDAP 目录"
      >
        <el-table-column
          prop="code"
          label="编码"
          min-width="120"
        />
        <el-table-column
          prop="name"
          label="名称"
          min-width="140"
        />
        <el-table-column
          prop="host"
          label="主机"
          min-width="160"
          show-overflow-tooltip
        />
        <el-table-column
          prop="port"
          label="端口"
          width="80"
        />
        <el-table-column
          prop="baseDn"
          label="Base DN"
          min-width="180"
          show-overflow-tooltip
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
          label="操作"
          width="220"
          fixed="right"
        >
          <template #default="{ row }">
            <el-button
              v-hasPermi="['iam:idp:save']"
              link
              type="primary"
              @click="openLdapEdit(row)"
            >
              编辑
            </el-button>
            <el-button
              v-hasPermi="['iam:idp:test']"
              link
              type="primary"
              @click="handleLdapSync(row)"
            >
              同步
            </el-button>
            <el-button
              v-hasPermi="['iam:idp:save']"
              link
              type="danger"
              @click="handleLdapDelete(row)"
            >
              删除
            </el-button>
          </template>
        </el-table-column>
      </el-table>
    </template>

    <el-dialog
      v-model="ssoDialog.visible"
      :title="ssoDialog.mode === 'add' ? '新增 SSO 身份源' : '编辑 SSO 身份源'"
      width="640px"
      :close-on-click-modal="false"
    >
      <el-form
        label-width="120px"
        @submit.prevent
      >
        <el-form-item label="编码">
          <el-input v-model="ssoDialog.form.code" />
        </el-form-item>
        <el-form-item label="名称">
          <el-input v-model="ssoDialog.form.name" />
        </el-form-item>
        <el-form-item label="协议">
          <el-input
            v-model="ssoDialog.form.protocol"
            placeholder="如 OIDC / SAML"
          />
        </el-form-item>
        <el-form-item label="Issuer">
          <el-input v-model="ssoDialog.form.issuer" />
        </el-form-item>
        <el-form-item label="Client ID">
          <el-input v-model="ssoDialog.form.clientId" />
        </el-form-item>
        <el-form-item label="Client Secret">
          <el-input
            v-model="ssoDialog.form.clientSecret"
            show-password
          />
        </el-form-item>
        <el-form-item label="Authorize URL">
          <el-input v-model="ssoDialog.form.authorizeUrl" />
        </el-form-item>
        <el-form-item label="Token URL">
          <el-input v-model="ssoDialog.form.tokenUrl" />
        </el-form-item>
        <el-form-item label="JWKS URL">
          <el-input v-model="ssoDialog.form.jwksUrl" />
        </el-form-item>
        <el-form-item label="Metadata URL">
          <el-input v-model="ssoDialog.form.metadataUrl" />
        </el-form-item>
        <el-form-item label="Entity ID">
          <el-input v-model="ssoDialog.form.entityId" />
        </el-form-item>
        <el-form-item label="ACS URL">
          <el-input v-model="ssoDialog.form.acsUrl" />
        </el-form-item>
        <el-form-item label="Metadata XML">
          <el-input
            v-model="ssoDialog.form.metadataXml"
            type="textarea"
            :rows="4"
            placeholder="SAML2 IdP 元数据 XML"
          />
        </el-form-item>
        <el-form-item label="Scopes">
          <el-input
            v-model="ssoDialog.form.scopes"
            placeholder="逗号分隔"
          />
        </el-form-item>
        <el-form-item label="属性映射 JSON">
          <el-input
            v-model="ssoDialog.form.attributeMappingJson"
            type="textarea"
            :rows="2"
          />
        </el-form-item>
        <el-form-item label="自动建用户">
          <el-switch v-model="ssoDialog.form.autoCreateUser" />
        </el-form-item>
        <el-form-item label="默认身份源">
          <el-switch v-model="ssoDialog.form.isDefault" />
        </el-form-item>
        <el-form-item label="启用">
          <el-switch v-model="ssoDialog.form.enabled" />
        </el-form-item>
        <el-form-item label="排序">
          <el-input-number
            v-model="ssoDialog.form.sortOrder"
            :min="0"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="ssoDialog.visible = false">
          取消
        </el-button>
        <el-button
          type="primary"
          :loading="saving"
          @click="handleSsoSave"
        >
          保存
        </el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-model="ldapDialog.visible"
      :title="ldapDialog.mode === 'add' ? '新增 LDAP 目录' : '编辑 LDAP 目录'"
      width="620px"
      :close-on-click-modal="false"
    >
      <el-form
        label-width="120px"
        @submit.prevent
      >
        <el-form-item label="编码">
          <el-input v-model="ldapDialog.form.code" />
        </el-form-item>
        <el-form-item label="名称">
          <el-input v-model="ldapDialog.form.name" />
        </el-form-item>
        <el-form-item label="主机">
          <el-input v-model="ldapDialog.form.host" />
        </el-form-item>
        <el-form-item label="端口">
          <el-input-number
            v-model="ldapDialog.form.port"
            :min="1"
            :max="65535"
          />
        </el-form-item>
        <el-form-item label="使用 SSL">
          <el-switch v-model="ldapDialog.form.useSsl" />
        </el-form-item>
        <el-form-item label="Base DN">
          <el-input v-model="ldapDialog.form.baseDn" />
        </el-form-item>
        <el-form-item label="User DN 模式">
          <el-input v-model="ldapDialog.form.userDnPattern" />
        </el-form-item>
        <el-form-item label="Bind DN">
          <el-input v-model="ldapDialog.form.bindDn" />
        </el-form-item>
        <el-form-item label="Bind 密码">
          <el-input
            v-model="ldapDialog.form.bindPassword"
            show-password
          />
        </el-form-item>
        <el-form-item label="用户过滤器">
          <el-input v-model="ldapDialog.form.userFilter" />
        </el-form-item>
        <el-form-item label="属性映射 JSON">
          <el-input
            v-model="ldapDialog.form.attributeMappingJson"
            type="textarea"
            :rows="2"
          />
        </el-form-item>
        <el-form-item label="开启同步">
          <el-switch v-model="ldapDialog.form.syncEnabled" />
        </el-form-item>
        <el-form-item label="同步 Cron">
          <el-input v-model="ldapDialog.form.syncCron" />
        </el-form-item>
        <el-form-item label="启用">
          <el-switch v-model="ldapDialog.form.enabled" />
        </el-form-item>
        <el-form-item label="排序">
          <el-input-number
            v-model="ldapDialog.form.sortOrder"
            :min="0"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="ldapDialog.visible = false">
          取消
        </el-button>
        <el-button
          type="primary"
          :loading="saving"
          @click="handleLdapSave"
        >
          保存
        </el-button>
      </template>
    </el-dialog>
  </el-card>
</template>

<script setup>
import { reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'

import {
  delLdap,
  delSso,
  listLdap,
  listSso,
  saveLdap,
  saveSso,
  syncLdap,
  testSso,
} from '@/api/iam/idp'
import { describeIamFailure } from '@/api/iam/shared'

const activeTab = ref('sso')
const loading = ref(false)
const saving = ref(false)
const ssoList = ref([])
const ldapList = ref([])

const ssoDialog = reactive({
  visible: false,
  mode: 'add',
  form: emptySso(),
})

const ldapDialog = reactive({
  visible: false,
  mode: 'add',
  form: emptyLdap(),
})

function emptySso() {
  return {
    id: undefined,
    code: '',
    name: '',
    protocol: '',
    issuer: '',
    clientId: '',
    clientSecret: '',
    authorizeUrl: '',
    tokenUrl: '',
    jwksUrl: '',
    metadataUrl: '',
    certificate: '',
    entityId: '',
    acsUrl: '',
    metadataXml: '',
    scopes: '',
    attributeMappingJson: '',
    autoCreateUser: false,
    enabled: true,
    isDefault: false,
    sortOrder: 0,
  }
}

function emptyLdap() {
  return {
    id: undefined,
    code: '',
    name: '',
    host: '',
    port: 389,
    useSsl: false,
    baseDn: '',
    userDnPattern: '',
    bindDn: '',
    bindPassword: '',
    userFilter: '',
    attributeMappingJson: '',
    syncEnabled: false,
    syncCron: '',
    enabled: true,
    sortOrder: 0,
  }
}

async function loadSso() {
  loading.value = true
  try {
    const { data } = await listSso()
    ssoList.value = Array.isArray(data) ? data : data?.records ?? []
  } catch (error) {
    ssoList.value = []
    ElMessage.error(describeIamFailure(error))
  } finally {
    loading.value = false
  }
}

async function loadLdap() {
  loading.value = true
  try {
    const { data } = await listLdap()
    ldapList.value = Array.isArray(data) ? data : data?.records ?? []
  } catch (error) {
    ldapList.value = []
    ElMessage.error(describeIamFailure(error))
  } finally {
    loading.value = false
  }
}

function openSsoAdd() {
  ssoDialog.mode = 'add'
  ssoDialog.form = emptySso()
  ssoDialog.visible = true
}

function openSsoEdit(row) {
  ssoDialog.mode = 'up'
  ssoDialog.form = {
    ...emptySso(),
    ...row,
    attributeMappingJson: row.attributeMappingJson ?? '',
  }
  ssoDialog.visible = true
}

async function handleSsoSave() {
  if (!ssoDialog.form.code.trim() || !ssoDialog.form.name.trim()) {
    ElMessage.warning('编码和名称必填')
    return
  }
  if (ssoDialog.form.attributeMappingJson.trim()) {
    try {
      JSON.parse(ssoDialog.form.attributeMappingJson)
    } catch {
      ElMessage.warning('属性映射不是合法 JSON')
      return
    }
  }
  saving.value = true
  try {
    await saveSso({ ...ssoDialog.form })
    ssoDialog.visible = false
    ElMessage.success('保存成功')
    await loadSso()
  } catch (error) {
    ElMessage.error(describeIamFailure(error))
  } finally {
    saving.value = false
  }
}

async function handleSsoTest(row) {
  try {
    const { data } = await testSso({ id: row.id, code: row.code, protocol: row.protocol })
    ElMessage.success(data?.message ?? '连接测试通过')
  } catch (error) {
    ElMessage.error(describeIamFailure(error))
  }
}

async function handleSsoDelete(row) {
  try {
    await ElMessageBox.confirm(`确认删除 SSO 身份源「${row.name}」？`, '删除确认', {
      type: 'warning',
      confirmButtonText: '删除',
      cancelButtonText: '取消',
    })
  } catch {
    return
  }
  try {
    await delSso(row.id)
    ElMessage.success('删除成功')
    await loadSso()
  } catch (error) {
    ElMessage.error(describeIamFailure(error))
  }
}

function openLdapAdd() {
  ldapDialog.mode = 'add'
  ldapDialog.form = emptyLdap()
  ldapDialog.visible = true
}

function openLdapEdit(row) {
  ldapDialog.mode = 'up'
  ldapDialog.form = {
    ...emptyLdap(),
    ...row,
    bindPassword: '',
    attributeMappingJson: row.attributeMappingJson ?? '',
  }
  ldapDialog.visible = true
}

async function handleLdapSave() {
  if (!ldapDialog.form.code.trim() || !ldapDialog.form.name.trim()) {
    ElMessage.warning('编码和名称必填')
    return
  }
  if (ldapDialog.form.attributeMappingJson.trim()) {
    try {
      JSON.parse(ldapDialog.form.attributeMappingJson)
    } catch {
      ElMessage.warning('属性映射不是合法 JSON')
      return
    }
  }
  saving.value = true
  try {
    await saveLdap({ ...ldapDialog.form })
    ldapDialog.visible = false
    ElMessage.success('保存成功')
    await loadLdap()
  } catch (error) {
    ElMessage.error(describeIamFailure(error))
  } finally {
    saving.value = false
  }
}

async function handleLdapSync(row) {
  try {
    await syncLdap(row.id)
    ElMessage.success('同步任务已提交')
  } catch (error) {
    ElMessage.error(describeIamFailure(error))
  }
}

async function handleLdapDelete(row) {
  try {
    await ElMessageBox.confirm(`确认删除 LDAP 目录「${row.name}」？`, '删除确认', {
      type: 'warning',
      confirmButtonText: '删除',
      cancelButtonText: '取消',
    })
  } catch {
    return
  }
  try {
    await delLdap(row.id)
    ElMessage.success('删除成功')
    await loadLdap()
  } catch (error) {
    ElMessage.error(describeIamFailure(error))
  }
}

loadSso()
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

.iam-toolbar {
  display: flex;
  gap: 8px;
  margin-bottom: 12px;
}
</style>
