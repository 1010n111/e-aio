import {
  normalizePage,
  oaAction,
  oaQuery,
  optionalText,
  positiveInteger,
  requireEnum,
  requirePositive,
  stringList,
} from './shared'

export const KB_PERMISSIONS = Object.freeze({
  list: 'oa:kb:list',
  create: 'oa:kb:create',
  edit: 'oa:kb:edit',
  articleList: 'oa:kbArticle:list',
  articleRead: 'oa:kbArticle:read',
  articleCreate: 'oa:kbArticle:create',
  articleEdit: 'oa:kbArticle:edit',
  articlePublish: 'oa:kbArticle:publish',
  articleArchive: 'oa:kbArticle:archive',
  articleDelete: 'oa:kbArticle:delete',
})

export const KB_VISIBILITIES = Object.freeze(['PRIVATE', 'ORG', 'SPECIFIED'])
export const KB_STATUSES = Object.freeze(['ENABLED', 'DISABLED'])
export const ARTICLE_STATUSES = Object.freeze(['DRAFT', 'PUBLISHED', 'ARCHIVED'])
export const ARTICLE_FORMATS = Object.freeze(['MARKDOWN', 'TEXT'])

const KB_BASE = '/oa/kb'
const CATEGORY_BASE = '/oa/kbCategory'
const ARTICLE_BASE = '/oa/kbArticle'

export function normalizeKbQuery(input = {}) {
  const body = {}
  const keyword = optionalText(input.keyword)
  if (keyword !== undefined) {
    body.keyword = keyword
  }
  return { ...body, ...normalizePage(input) }
}

export function normalizeKbSave(input = {}) {
  const name = optionalText(input.name)
  if (name === undefined) {
    throw new Error('知识库名称不能为空')
  }
  const body = { name }
  const id = positiveInteger(input.id)
  if (id !== undefined) {
    body.id = id
  }
  const description = optionalText(input.description)
  if (description !== undefined) {
    body.description = description
  }
  const visibility = optionalText(input.visibility)
  if (visibility !== undefined) {
    body.visibility = visibility
  }
  return body
}

export function normalizeChangeStatusCmd(input = {}) {
  const id = requirePositive(input.id, '知识库缺少 id')
  const status = optionalText(input.status)
  if (status === undefined) {
    throw new Error('知识库状态不能为空')
  }
  return { id, status }
}

export function normalizeCategoryTreeQuery(input = {}) {
  const kbId = requirePositive(input.kbId, '分类树查询缺少 kbId')
  return { kbId }
}

export function normalizeCategorySave(input = {}) {
  const kbId = requirePositive(input.kbId, '分类缺少 kbId')
  const name = optionalText(input.name)
  if (name === undefined) {
    throw new Error('分类名称不能为空')
  }
  const body = { kbId, name }
  const id = positiveInteger(input.id)
  if (id !== undefined) {
    body.id = id
  }
  const parentId = positiveInteger(input.parentId)
  if (parentId !== undefined) {
    body.parentId = parentId
  }
  const sortOrder = positiveInteger(input.sortOrder)
  if (sortOrder !== undefined) {
    body.sortOrder = sortOrder
  }
  return body
}

export function normalizeArticleQuery(input = {}) {
  const body = {}
  const kbId = positiveInteger(input.kbId)
  if (kbId !== undefined) {
    body.kbId = kbId
  }
  const categoryId = positiveInteger(input.categoryId)
  if (categoryId !== undefined) {
    body.categoryId = categoryId
  }
  const status = optionalText(input.status)
  if (status !== undefined) {
    body.status = status
  }
  const keyword = optionalText(input.keyword)
  if (keyword !== undefined) {
    body.keyword = keyword
  }
  return { ...body, ...normalizePage(input) }
}

export function normalizeArticleSave(input = {}) {
  const kbId = requirePositive(input.kbId, '文章缺少 kbId')
  const title = optionalText(input.title)
  if (title === undefined) {
    throw new Error('文章标题不能为空')
  }
  const body = { kbId, title }
  const id = positiveInteger(input.id)
  if (id !== undefined) {
    body.id = id
  }
  const categoryId = positiveInteger(input.categoryId)
  if (categoryId !== undefined) {
    body.categoryId = categoryId
  }
  const content = optionalText(input.content)
  if (content !== undefined) {
    body.content = content
  }
  body.contentFormat = requireEnum(input.contentFormat ?? 'MARKDOWN', ARTICLE_FORMATS, '文章格式仅支持 MARKDOWN/TEXT')
  const tags = stringList(input.tags)
  if (tags !== undefined) {
    body.tags = tags
  }
  return body
}

export function getKbPage(query = {}) {
  return oaQuery(KB_BASE, 'GetPage', normalizeKbQuery(query))
}

export function saveKb(cmd, options = {}) {
  return oaAction(KB_BASE, 'Save', normalizeKbSave(cmd), options)
}

export function changeKbStatus(cmd, options = {}) {
  return oaAction(KB_BASE, 'ChangeStatus', normalizeChangeStatusCmd(cmd), options)
}

export function getCategoryTree(query = {}) {
  return oaQuery(CATEGORY_BASE, 'GetTree', normalizeCategoryTreeQuery(query))
}

export function saveCategory(cmd, options = {}) {
  return oaAction(CATEGORY_BASE, 'Save', normalizeCategorySave(cmd), options)
}

export function deleteCategory(id, options = {}) {
  const categoryId = requirePositive(id, '删除分类缺少 id')
  return oaAction(CATEGORY_BASE, 'Delete', { id: categoryId }, options)
}

export function getArticlePage(query = {}) {
  return oaQuery(ARTICLE_BASE, 'GetPage', normalizeArticleQuery(query))
}

export function getArticle(id) {
  const articleId = requirePositive(id, '文章详情缺少 id')
  return oaQuery(ARTICLE_BASE, 'Get', { id: articleId })
}

export function searchArticles(query = {}) {
  return oaAction(ARTICLE_BASE, 'Search', normalizeArticleQuery(query))
}

export function saveArticle(cmd, options = {}) {
  return oaAction(ARTICLE_BASE, 'Save', normalizeArticleSave(cmd), options)
}

export function publishArticle(id, options = {}) {
  const articleId = requirePositive(id, '发布文章缺少 id')
  return oaAction(ARTICLE_BASE, 'Publish', { id: articleId }, options)
}

export function archiveArticle(id, options = {}) {
  const articleId = requirePositive(id, '归档文章缺少 id')
  return oaAction(ARTICLE_BASE, 'Archive', { id: articleId }, options)
}

export function deleteArticle(id, options = {}) {
  const articleId = requirePositive(id, '删除文章缺少 id')
  return oaAction(ARTICLE_BASE, 'Delete', { id: articleId }, options)
}
