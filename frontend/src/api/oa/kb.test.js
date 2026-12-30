import axios from 'axios'
import { beforeEach, describe, expect, it } from 'vitest'

import { IDEMPOTENCY_KEY_HEADER } from '@/api/codes'
import { http } from '@/api/request'
import {
  KB_PERMISSIONS,
  archiveArticle,
  changeKbStatus,
  deleteArticle,
  deleteCategory,
  getArticle,
  getArticlePage,
  getCategoryTree,
  getKbPage,
  normalizeArticleSave,
  normalizeArticleQuery,
  normalizeCategorySave,
  normalizeKbSave,
  publishArticle,
  saveArticle,
  saveCategory,
  saveKb,
  searchArticles,
} from './kb'

function stubServer(data) {
  const captured = []
  http.defaults.adapter = async (config) => {
    captured.push(config)
    return {
      data: { code: 0, message: '成功', data, traceId: 't-oa-kb' },
      status: 200,
      statusText: 'OK',
      headers: new axios.AxiosHeaders(),
      config,
    }
  }
  return captured
}

describe('OA 知识库模块', () => {
  beforeEach(() => {
    localStorage.clear()
  })

  it('权限常量覆盖 10 个知识库权限点', () => {
    expect(Object.values(KB_PERMISSIONS)).toHaveLength(10)
    expect(Object.values(KB_PERMISSIONS)).toContain('oa:kbArticle:archive')
  })

  it('知识库/分类/文章命令整形', () => {
    expect(normalizeKbSave({ id: '1', name: ' 产品库 ', description: 'd' })).toEqual({
      id: 1,
      name: '产品库',
      description: 'd',
    })
    expect(() => normalizeKbSave({})).toThrow('名称')
    expect(normalizeCategorySave({ kbId: 1, parentId: '0', name: ' 分类 ' })).toEqual({
      kbId: 1,
      name: '分类',
    })
    expect(normalizeArticleQuery({ kbId: '2', categoryId: '3', status: 'PUBLISHED', keyword: 'q' })).toEqual({
      kbId: 2,
      categoryId: 3,
      status: 'PUBLISHED',
      keyword: 'q',
      pageNum: 1,
      pageSize: 10,
    })
    expect(
      normalizeArticleSave({ kbId: 2, title: ' 标题 ', content: '正文', tags: ['a', 'b'], contentFormat: 'text' }),
    ).toMatchObject({ kbId: 2, title: '标题', content: '正文', tags: ['a', 'b'], contentFormat: 'TEXT' })
    expect(() => normalizeArticleSave({ kbId: 2 })).toThrow('标题')
  })

  it('请求路径与幂等头：Get/Tree 无键，Search 与写操作有键', async () => {
    const reads = stubServer({ records: [] })
    await getKbPage({})
    await getCategoryTree({ kbId: 1 })
    await getArticlePage({ kbId: 1 })
    await getArticle(1)
    expect(reads.map((c) => c.url)).toEqual([
      '/oa/kb/GetPage',
      '/oa/kbCategory/GetTree',
      '/oa/kbArticle/GetPage',
      '/oa/kbArticle/Get',
    ])
    expect(reads.every((c) => !c.headers[IDEMPOTENCY_KEY_HEADER])).toBe(true)

    const writes = stubServer({})
    await saveKb({ name: 'k' })
    await changeKbStatus({ id: 1, status: 'DISABLED' })
    await saveCategory({ kbId: 1, name: 'c' })
    await deleteCategory(1)
    await searchArticles({ kbId: 1, keyword: 'q' })
    await saveArticle({ kbId: 1, title: 'a' })
    await publishArticle(1)
    await archiveArticle(1)
    await deleteArticle(1)
    expect(writes.map((c) => c.url)).toEqual([
      '/oa/kb/Save',
      '/oa/kb/ChangeStatus',
      '/oa/kbCategory/Save',
      '/oa/kbCategory/Delete',
      '/oa/kbArticle/Search',
      '/oa/kbArticle/Save',
      '/oa/kbArticle/Publish',
      '/oa/kbArticle/Archive',
      '/oa/kbArticle/Delete',
    ])
    expect(writes.every((c) => Boolean(c.headers[IDEMPOTENCY_KEY_HEADER]))).toBe(true)
    expect(JSON.parse(writes[4].data)).toMatchObject({ kbId: 1, keyword: 'q' })
  })
})
