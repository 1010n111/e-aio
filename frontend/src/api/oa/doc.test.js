import axios from 'axios'
import { beforeEach, describe, expect, it } from 'vitest'

import { IDEMPOTENCY_KEY_HEADER } from '@/api/codes'
import { http } from '@/api/request'
import {
  DOC_PERMISSIONS,
  buildDocFormData,
  buildVersionFormData,
  createDoc,
  deleteDoc,
  downloadDoc,
  getDoc,
  getDocPermissions,
  getDocVersions,
  getDocPage,
  grantDoc,
  normalizeDocQuery,
  normalizeDocUpdate,
  normalizeGrantCmd,
  restoreDocVersion,
  revokeDoc,
  updateDoc,
  uploadDocVersion,
  validateDocFile,
} from './doc'

function stubServer(data) {
  const captured = []
  http.defaults.adapter = async (config) => {
    captured.push(config)
    return {
      data: { code: 0, message: '成功', data, traceId: 't-oa-doc' },
      status: 200,
      statusText: 'OK',
      headers: new axios.AxiosHeaders(),
      config,
    }
  }
  return captured
}

function fakeFile(name, size = 1024) {
  return { name, size, type: 'application/octet-stream' }
}

describe('OA 文档模块', () => {
  beforeEach(() => {
    localStorage.clear()
  })

  it('权限常量覆盖 8 个文档权限点', () => {
    expect(Object.values(DOC_PERMISSIONS)).toHaveLength(8)
    expect(Object.values(DOC_PERMISSIONS)).toContain('oa:doc:download')
  })

  it('查询/更新/授权命令整形', () => {
    expect(normalizeDocQuery({ keyword: ' 制度 ', visibility: 'private', pageNum: 1 })).toEqual({
      keyword: '制度',
      visibility: 'PRIVATE',
      pageNum: 1,
      pageSize: 10,
    })
    expect(normalizeDocUpdate({ id: '3', name: ' 新名称 ', tags: [' a ', '', 'b'] })).toEqual({
      id: 3,
      name: '新名称',
      tags: ['a', 'b'],
    })
    expect(normalizeGrantCmd({ docId: 3, subjectType: 'user', subjectId: '9', permission: 'read' })).toEqual({
      docId: 3,
      subjectType: 'USER',
      subjectId: 9,
      permission: 'READ',
    })
    expect(() => normalizeGrantCmd({ docId: 3, subjectType: 'X', subjectId: 1, permission: 'READ' })).toThrow('USER/ORG/ROLE')
  })

  it('上传前扩展名校验与 50MB 大小限制', () => {
    expect(validateDocFile(fakeFile('a.pdf'))).toBeNull()
    expect(validateDocFile(fakeFile('a.exe'))).toContain('不支持的文件类型')
    expect(validateDocFile(fakeFile('a.pdf', 51 * 1024 * 1024))).toContain('50MB')
    expect(validateDocFile(null)).toContain('请选择')
    expect(() => buildDocFormData({ name: 'n', file: fakeFile('a.exe') })).toThrow('不支持')
    const form = buildDocFormData({ name: '制度', visibility: 'ORG', tags: ['a', 'b'], file: fakeFile('a.pdf') })
    expect(form).toBeInstanceOf(FormData)
    expect(form.get('name')).toBe('制度')
    expect(form.get('tags')).toBe('a,b')
    expect(form.get('file')).toBeTruthy()
    expect(() => buildVersionFormData({ docId: 1, file: fakeFile('a.exe') })).toThrow('不支持')
    const versionForm = buildVersionFormData({ docId: 1, comment: 'v2', file: fakeFile('a.docx') })
    expect(versionForm.get('id')).toBe('1')
    expect(versionForm.get('comment')).toBe('v2')
  })

  it('请求路径与幂等头：查询无键，写/上传有键', async () => {
    const reads = stubServer({ records: [] })
    await getDocPage({})
    await getDoc(1)
    await getDocVersions(1)
    await getDocPermissions(1)
    await downloadDoc(1)
    expect(reads.map((c) => c.url)).toEqual([
      '/oa/doc/GetPage',
      '/oa/doc/Get',
      '/oa/doc/GetVersions',
      '/oa/doc/GetPermissions',
      '/oa/doc/Download',
    ])
    expect(reads.every((c) => !c.headers[IDEMPOTENCY_KEY_HEADER])).toBe(true)

    const writes = stubServer({})
    await createDoc({ name: 'n', file: fakeFile('a.pdf') })
    await updateDoc({ id: 1, name: 'n' })
    await deleteDoc(1)
    await uploadDocVersion({ docId: 1, file: fakeFile('a.pdf') })
    await restoreDocVersion({ docId: 1, versionId: 2 })
    await grantDoc({ docId: 1, subjectType: 'USER', subjectId: 2, permission: 'READ' })
    await revokeDoc({ docId: 1, subjectType: 'USER', subjectId: 2, permission: 'READ' })
    expect(writes.map((c) => c.url)).toEqual([
      '/oa/doc/Create',
      '/oa/doc/Update',
      '/oa/doc/Delete',
      '/oa/doc/UploadVersion',
      '/oa/doc/RestoreVersion',
      '/oa/doc/Grant',
      '/oa/doc/Revoke',
    ])
    expect(writes.every((c) => Boolean(c.headers[IDEMPOTENCY_KEY_HEADER]))).toBe(true)
    expect(writes[0].data).toBeInstanceOf(FormData)
    expect(writes[3].data).toBeInstanceOf(FormData)
  })
})
