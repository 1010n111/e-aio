import axios from 'axios'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { IDEMPOTENCY_KEY_HEADER } from '@/api/codes'
import { http } from '@/api/request'
import {
  MDM_ERROR_CODES,
  addAttribute,
  addCategory,
  addType,
  attributePage,
  categoryTree,
  deleteAttribute,
  deleteCategory,
  deleteType,
  describeMdmFailure,
  disableType,
  enableType,
  getCodeRule,
  getType,
  metaEnums,
  normalizeAttributeQuery,
  normalizeAttributeSave,
  normalizeCategorySave,
  normalizeCodeRuleSave,
  normalizeTypeQuery,
  normalizeTypeSave,
  saveCodeRule,
  typePage,
  updateAttribute,
  updateCategory,
  updateType,
} from '@/api/mdm/config'

function stubServer(data) {
  const captured = []
  http.defaults.adapter = async (config) => {
    captured.push(config)
    return {
      data: { code: 0, message: '成功', data, traceId: 't-mdm' },
      status: 200,
      statusText: 'OK',
      headers: new axios.AxiosHeaders(),
      config,
    }
  }
  return captured
}

describe('主数据配置请求模块', () => {
  beforeEach(() => {
    vi.restoreAllMocks()
    localStorage.clear()
  })

  it('类型与属性查询/保存参数整形', () => {
    expect(normalizeTypeQuery({ keyword: ' 物料 ', status: 'BAD', pageNum: 0, pageSize: 999 })).toEqual({
      keyword: '物料',
      pageNum: 1,
      pageSize: 200,
    })
    expect(
      normalizeTypeSave({
        id: 3,
        code: ' material ',
        name: ' 物料 ',
        maintainScope: 'BAD',
        dedupEnabled: true,
        dedupKeys: ['spec', 'spec', 'unit', ' '],
        description: ' ',
      }),
    ).toEqual({
      id: 3,
      code: 'material',
      name: '物料',
      maintainScope: 'GLOBAL',
      approvalRequired: false,
      dedupEnabled: true,
      dedupKeys: ['spec', 'unit'],
      codeRuleEnabled: false,
    })
    expect(normalizeAttributeQuery({ typeCode: ' material ', pageSize: 20 })).toEqual({
      typeCode: 'material',
      pageNum: 1,
      pageSize: 20,
    })
    expect(
      normalizeAttributeSave({
        typeCode: 'material',
        attrCode: ' spec ',
        name: '规格',
        dataType: 'STRING',
        required: true,
        validation: { maxLength: 50 },
        sortOrder: '2',
      }),
    ).toMatchObject({
      typeCode: 'material',
      attrCode: 'spec',
      name: '规格',
      dataType: 'STRING',
      required: true,
      editable: true,
      validation: { maxLength: 50 },
      sortOrder: 2,
    })
    expect(normalizeCategorySave({ typeCode: 'material', parentId: '12', code: ' c1 ', name: ' 原料 ' })).toEqual({
      typeCode: 'material',
      parentId: 12,
      code: 'c1',
      name: '原料',
      sortOrder: 0,
    })
    expect(
      normalizeCodeRuleSave({
        id: 9,
        typeCode: ' material ',
        pattern: ' MAT-{YYYYMM}-{SEQ:4} ',
        prefix: ' MAT ',
        dateFormat: 'YYYYMM',
        seqLength: '6',
        seqStart: '10',
        seqStep: '2',
        allowManual: true,
      }),
    ).toEqual({
      id: 9,
      typeCode: 'material',
      pattern: 'MAT-{YYYYMM}-{SEQ:4}',
      prefix: 'MAT',
      dateFormat: 'YYYYMM',
      seqLength: 6,
      seqStart: 10,
      seqStep: 2,
      allowManual: true,
    })
    expect(normalizeCodeRuleSave({ typeCode: 'material', pattern: 'M{SEQ:4}' })).toEqual({
      typeCode: 'material',
      pattern: 'M{SEQ:4}',
      seqLength: 4,
      seqStart: 1,
      seqStep: 1,
      allowManual: false,
    })
  })

  it('读动作与枚举不带幂等键，写动作带幂等键', async () => {
    const readCaptured = stubServer({ nodes: [] })
    await typePage({ keyword: 'x' })
    await getType('material')
    await attributePage({ typeCode: 'material' })
    await categoryTree('material')
    await getCodeRule('material')
    await metaEnums()
    expect(readCaptured.map((c) => c.url)).toEqual([
      '/mdm/type/GetPage',
      '/mdm/type/Get',
      '/mdm/attribute/GetPage',
      '/mdm/category/Tree',
      '/mdm/codeRule/Get',
      '/mdm/meta/Enums',
    ])
    expect(readCaptured.every((c) => !c.headers[IDEMPOTENCY_KEY_HEADER])).toBe(true)

    const writeCaptured = stubServer({})
    await addType({ code: 'material', name: '物料', maintainScope: 'ORG_AND_SUB' })
    await updateType({ id: 1, code: 'material', name: '物料', maintainScope: 'ORG_AND_SUB' })
    await disableType('material')
    await enableType('material')
    await deleteType('material')
    await addAttribute({ typeCode: 'material', attrCode: 'spec', name: '规格', dataType: 'STRING' })
    await updateAttribute({ typeCode: 'material', attrCode: 'spec', name: '规格', dataType: 'STRING' })
    await deleteAttribute('material', 'spec')
    await addCategory({ typeCode: 'material', code: 'raw', name: '原料' })
    await updateCategory({ id: 2, typeCode: 'material', code: 'raw', name: '原料' })
    await deleteCategory(2)
    await saveCodeRule({ typeCode: 'material', pattern: 'MAT-{SEQ:4}', prefix: '', seqLength: 4 })
    expect(writeCaptured.map((c) => c.url)).toEqual([
      '/mdm/type/Add',
      '/mdm/type/Up',
      '/mdm/type/Disable',
      '/mdm/type/Enable',
      '/mdm/type/Del',
      '/mdm/attribute/Add',
      '/mdm/attribute/Up',
      '/mdm/attribute/Del',
      '/mdm/category/Add',
      '/mdm/category/Up',
      '/mdm/category/Del',
      '/mdm/codeRule/Save',
    ])
    expect(writeCaptured.every((c) => Boolean(c.headers[IDEMPOTENCY_KEY_HEADER]))).toBe(true)
  })

  it('失败提示按业务码映射', () => {
    expect(describeMdmFailure({ code: MDM_ERROR_CODES.TYPE_CODE_DUPLICATE, message: '重复' })).toContain('重复')
    expect(describeMdmFailure({ code: 25041, message: '版本冲突' })).toContain('25041')
    expect(describeMdmFailure({ code: 10001 })).toContain('幂等键')
    expect(MDM_ERROR_CODES.CODE_RULE_NOT_FOUND).toBe(25021)
    expect(MDM_ERROR_CODES.CODE_DUPLICATE).toBe(25023)
    expect(MDM_ERROR_CODES.CODE_GENERATE_FAILED).toBe(25024)
    expect(MDM_ERROR_CODES.CODE_MANUAL_NOT_ALLOWED).toBe(25025)
  })
})
