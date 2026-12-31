import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
vi.mock('element-plus', async (importOriginal) => ({
  ...(await importOriginal()),
  ElMessage: {
    info: vi.fn(),
    error: vi.fn(),
    success: vi.fn(),
    warning: vi.fn(),
  },
  ElMessageBox: {
    confirm: vi.fn(),
  },
}))

vi.mock('@/api/iam/idp', () => ({
  delLdap: vi.fn(),
  delSso: vi.fn(),
  listLdap: vi.fn(),
  listSso: vi.fn(),
  saveLdap: vi.fn(),
  saveSso: vi.fn(),
  syncLdap: vi.fn(),
  testSso: vi.fn(),
}))

import ElementPlus from 'element-plus'
import { createApp, nextTick } from 'vue'
import { listSso, saveSso } from '@/api/iam/idp'
import IdpList from './IdpList.vue'

let host
let app

async function flush() {
  await Promise.resolve()
  await nextTick()
  await Promise.resolve()
  await nextTick()
}

function field(labelText) {
  const items = [...document.body.querySelectorAll('.el-form-item')]
  const item = items.find((node) => node.querySelector('label')?.textContent.trim() === labelText)
  return item?.querySelector('input, textarea')
}

beforeEach(() => {
  vi.clearAllMocks()
  listSso.mockResolvedValue({
    data: [{
      id: 7,
      code: 'saml-corp',
      name: '企业 SAML',
      protocol: 'SAML2',
      entityId: 'urn:corp:idp',
      acsUrl: 'http://localhost:8080/api/saml2/acs',
      metadataXml: '<EntityDescriptor entityID="urn:corp:idp"/>',
      enabled: true,
    }],
  })
  saveSso.mockResolvedValue({ data: 7 })
})

afterEach(() => {
  app?.unmount()
  host?.remove()
  document.body.innerHTML = ''
})

describe('IdpList SAML2 metadataXml 表单', () => {
  it('编辑时回显 metadataXml 并在保存时携带该字段', async () => {
    host = document.createElement('div')
    document.body.appendChild(host)
    app = createApp(IdpList)
    app.directive('hasPermi', {})
    app.use(ElementPlus)
    app.mount(host)
    await flush()

    const editButton = [...document.body.querySelectorAll('button')].find((button) => button.textContent.includes('编辑'))
    expect(editButton).toBeTruthy()
    editButton.click()
    await flush()

    const metadata = field('Metadata XML')
    expect(metadata).toBeTruthy()
    expect(metadata.value).toBe('<EntityDescriptor entityID="urn:corp:idp"/>')

    metadata.value = '<EntityDescriptor entityID="urn:corp:new"/>'
    metadata.dispatchEvent(new Event('input'))
    await flush()

    const saveButton = [...document.body.querySelectorAll('button')].find((button) => button.textContent.includes('保存'))
    saveButton.click()
    await flush()

    expect(saveSso).toHaveBeenCalledTimes(1)
    expect(saveSso.mock.calls[0][0].metadataXml).toBe('<EntityDescriptor entityID="urn:corp:new"/>')
    expect(saveSso.mock.calls[0][0].entityId).toBe('urn:corp:idp')
  })
})
