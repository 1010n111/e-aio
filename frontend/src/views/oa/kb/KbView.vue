<template>
  <el-row
    :gutter="12"
    class="kb-layout"
  >
    <el-col :span="6">
      <el-card
        shadow="never"
        class="kb-side"
      >
        <template #header>
          <div class="kb-side__header">
            <span>知识库</span>
            <el-button
              v-hasPermi="[KB_PERMISSIONS.create]"
              link
              type="primary"
              @click="openKbCreate"
            >
              新建
            </el-button>
          </div>
        </template>

        <el-table
          v-loading="kbLoading"
          :data="kbs"
          border
          size="small"
          highlight-current-row
          @current-change="handleSelectKb"
        >
          <el-table-column
            prop="name"
            label="名称"
            min-width="120"
          />
          <el-table-column
            label="状态"
            width="70"
          >
            <template #default="{ row }">
              <el-tag
                size="small"
                :type="row.status === 'ACTIVE' ? 'success' : 'info'"
              >
                {{ row.status === 'ACTIVE' ? '启用' : '停用' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column
            label="操作"
            width="90"
          >
            <template #default="{ row }">
              <el-button
                v-hasPermi="[KB_PERMISSIONS.edit]"
                link
                type="primary"
                @click.stop="openKbEdit(row)"
              >
                编辑
              </el-button>
              <el-button
                v-hasPermi="[KB_PERMISSIONS.edit]"
                link
                :type="row.status === 'ACTIVE' ? 'warning' : 'success'"
                @click.stop="toggleKbStatus(row)"
              >
                {{ row.status === 'ACTIVE' ? '停用' : '启用' }}
              </el-button>
            </template>
          </el-table-column>
        </el-table>

        <div class="kb-tree-header">
          <span>分类树</span>
          <el-button
            v-hasPermi="[KB_PERMISSIONS.edit]"
            link
            type="primary"
            :disabled="!currentKbId"
            @click="openCategoryCreate(null)"
          >
            新增分类
          </el-button>
        </div>
        <el-tree
          v-loading="categoryLoading"
          :data="categories"
          node-key="id"
          highlight-current
          :props="{ label: 'name', children: 'children' }"
          @node-click="handleCategoryClick"
        >
          <template #default="{ data }">
            <span class="kb-tree-node">
              <span>{{ data.name }}</span>
              <span class="kb-tree-node__ops">
                <el-button
                  v-hasPermi="[KB_PERMISSIONS.edit]"
                  link
                  type="primary"
                  size="small"
                  @click.stop="openCategoryCreate(data)"
                >
                  子级
                </el-button>
                <el-button
                  v-hasPermi="[KB_PERMISSIONS.edit]"
                  link
                  type="primary"
                  size="small"
                  @click.stop="openCategoryEdit(data)"
                >
                  编辑
                </el-button>
                <el-button
                  v-hasPermi="[KB_PERMISSIONS.edit]"
                  link
                  type="danger"
                  size="small"
                  @click.stop="handleDeleteCategory(data)"
                >
                  删除
                </el-button>
              </span>
            </span>
          </template>
        </el-tree>
      </el-card>
    </el-col>

    <el-col :span="18">
      <el-card shadow="never">
        <template #header>
          <div class="oa-header">
            <span class="oa-header__title">文章列表{{ currentKb ? ` · ${currentKb.name}` : '' }}</span>
            <el-button
              v-hasPermi="[KB_PERMISSIONS.articleCreate]"
              type="primary"
              :disabled="!currentKbId"
              @click="openArticleCreate"
            >
              新建文章
            </el-button>
          </div>
        </template>

        <el-form
          inline
          @submit.prevent
        >
          <el-form-item label="分类">
            <el-select
              v-model="articleQuery.categoryId"
              clearable
              placeholder="全部分类"
              style="width: 160px"
            >
              <el-option
                v-for="category in flatCategories"
                :key="category.id"
                :label="category.path ? `${category.path} / ${category.name}` : category.name"
                :value="category.id"
              />
            </el-select>
          </el-form-item>
          <el-form-item label="状态">
            <el-select
              v-model="articleQuery.status"
              clearable
              placeholder="全部"
              style="width: 120px"
            >
              <el-option
                v-for="status in ARTICLE_STATUSES"
                :key="status"
                :label="articleStatusLabel(status)"
                :value="status"
              />
            </el-select>
          </el-form-item>
          <el-form-item label="关键字">
            <el-input
              v-model="articleQuery.keyword"
              clearable
              placeholder="标题/内容"
              style="width: 200px"
              @keyup.enter="handleArticleQuery(false)"
            />
          </el-form-item>
          <el-form-item>
            <el-button
              type="primary"
              :loading="articleLoading"
              @click="handleArticleQuery(false)"
            >
              查询
            </el-button>
            <el-button
              :loading="articleLoading"
              @click="handleArticleQuery(true)"
            >
              搜索
            </el-button>
            <el-button
              :disabled="articleLoading"
              @click="resetArticleQuery"
            >
              重置
            </el-button>
          </el-form-item>
        </el-form>

        <el-table
          v-loading="articleLoading"
          :data="articles"
          border
          empty-text="暂无文章"
        >
          <el-table-column
            prop="title"
            label="标题"
            min-width="200"
            show-overflow-tooltip
          />
          <el-table-column
            label="状态"
            width="90"
          >
            <template #default="{ row }">
              <el-tag
                size="small"
                :type="articleStatusType(row.status)"
              >
                {{ articleStatusLabel(row.status) }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column
            prop="authorName"
            label="作者"
            width="110"
          />
          <el-table-column
            prop="viewCount"
            label="浏览"
            width="80"
          />
          <el-table-column
            label="发布时间"
            width="170"
          >
            <template #default="{ row }">{{ formatDateTime(row.publishedAt) }}</template>
          </el-table-column>
          <el-table-column
            label="操作"
            width="260"
            fixed="right"
          >
            <template #default="{ row }">
              <el-button
                link
                type="primary"
                @click="openPreview(row)"
              >
                预览
              </el-button>
              <el-button
                v-hasPermi="[KB_PERMISSIONS.articleEdit]"
                link
                type="primary"
                @click="openArticleEdit(row)"
              >
                编辑
              </el-button>
              <el-button
                v-hasPermi="[KB_PERMISSIONS.articlePublish]"
                link
                type="success"
                :disabled="row.status === 'PUBLISHED'"
                @click="handlePublish(row)"
              >
                发布
              </el-button>
              <el-button
                v-hasPermi="[KB_PERMISSIONS.articleArchive]"
                link
                type="warning"
                :disabled="row.status === 'ARCHIVED'"
                @click="handleArchive(row)"
              >
                归档
              </el-button>
              <el-button
                v-hasPermi="[KB_PERMISSIONS.articleDelete]"
                link
                type="danger"
                @click="handleDeleteArticle(row)"
              >
                删除
              </el-button>
            </template>
          </el-table-column>
        </el-table>

        <el-pagination
          v-model:current-page="articlePage.pageNum"
          v-model:page-size="articlePage.pageSize"
          class="oa-pager"
          :total="articlePage.total"
          :page-sizes="[10, 20, 50]"
          layout="total, sizes, prev, pager, next"
          @change="loadArticles(false)"
        />
      </el-card>
    </el-col>

    <el-dialog
      v-model="kbDialogVisible"
      :title="kbForm.id ? '编辑知识库' : '新建知识库'"
      width="520px"
    >
      <el-form
        :model="kbForm"
        label-width="84px"
      >
        <el-form-item
          label="名称"
          required
        >
          <el-input v-model="kbForm.name" />
        </el-form-item>
        <el-form-item label="描述">
          <el-input
            v-model="kbForm.description"
            type="textarea"
            :rows="3"
          />
        </el-form-item>
        <el-form-item label="可见性">
          <el-select
            v-model="kbForm.visibility"
            style="width: 100%"
          >
            <el-option
              v-for="item in KB_VISIBILITIES"
              :key="item"
              :label="kbVisibilityLabel(item)"
              :value="item"
            />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="kbDialogVisible = false">
          取消
        </el-button>
        <el-button
          v-hasPermi="[kbForm.id ? KB_PERMISSIONS.edit : KB_PERMISSIONS.create]"
          type="primary"
          :loading="kbSaving"
          @click="submitKb"
        >
          保存
        </el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-model="categoryDialogVisible"
      :title="categoryForm.id ? '编辑分类' : '新增分类'"
      width="480px"
    >
      <el-form
        :model="categoryForm"
        label-width="84px"
      >
        <el-form-item label="父分类">
          <el-select
            v-model="categoryForm.parentId"
            clearable
            placeholder="顶级分类"
            style="width: 100%"
          >
            <el-option
              v-for="category in flatCategories"
              :key="category.id"
              :label="category.name"
              :value="category.id"
            />
          </el-select>
        </el-form-item>
        <el-form-item
          label="名称"
          required
        >
          <el-input v-model="categoryForm.name" />
        </el-form-item>
        <el-form-item label="排序">
          <el-input-number
            v-model="categoryForm.sortOrder"
            :min="0"
            :controls="false"
            style="width: 100%"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="categoryDialogVisible = false">
          取消
        </el-button>
        <el-button
          v-hasPermi="[KB_PERMISSIONS.edit]"
          type="primary"
          :loading="categorySaving"
          @click="submitCategory"
        >
          保存
        </el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-model="articleDialogVisible"
      :title="articleForm.id ? '编辑文章' : '新建文章'"
      width="820px"
      top="6vh"
    >
      <el-form
        :model="articleForm"
        label-width="84px"
      >
        <el-row :gutter="12">
          <el-col :span="12">
            <el-form-item
              label="标题"
              required
            >
              <el-input v-model="articleForm.title" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="分类">
              <el-select
                v-model="articleForm.categoryId"
                clearable
                style="width: 100%"
              >
                <el-option
                  v-for="category in flatCategories"
                  :key="category.id"
                  :label="category.name"
                  :value="category.id"
                />
              </el-select>
            </el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="12">
          <el-col :span="12">
            <el-form-item label="格式">
              <el-radio-group v-model="articleForm.contentFormat">
                <el-radio value="MARKDOWN">Markdown</el-radio>
                <el-radio value="TEXT">纯文本</el-radio>
              </el-radio-group>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="标签">
              <el-input
                v-model="articleForm.tagsText"
                placeholder="英文逗号分隔"
              />
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item
          label="正文"
          required
        >
          <el-input
            v-model="articleForm.content"
            type="textarea"
            :rows="16"
            placeholder="支持纯文本换行"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="articleDialogVisible = false">
          取消
        </el-button>
        <el-button
          v-hasPermi="[articleForm.id ? KB_PERMISSIONS.articleEdit : KB_PERMISSIONS.articleCreate]"
          type="primary"
          :loading="articleSaving"
          @click="submitArticle"
        >
          保存
        </el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-model="previewVisible"
      :title="previewArticle?.title ?? '文章预览'"
      width="760px"
      top="6vh"
    >
      <div class="kb-preview">
        <div class="kb-preview__meta">
          <span>作者：{{ previewArticle?.authorName ?? '-' }}</span>
          <span>发布时间：{{ formatDateTime(previewArticle?.publishedAt) }}</span>
          <span>浏览：{{ previewArticle?.viewCount ?? 0 }}</span>
        </div>
        <div class="kb-preview__content">{{ previewArticle?.content ?? '' }}</div>
      </div>
    </el-dialog>
  </el-row>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'

import {
  ARTICLE_STATUSES,
  KB_PERMISSIONS,
  KB_VISIBILITIES,
  archiveArticle,
  changeKbStatus,
  deleteArticle,
  deleteCategory,
  getArticle,
  getArticlePage,
  getCategoryTree,
  getKbPage,
  publishArticle,
  saveArticle,
  saveCategory,
  saveKb,
  searchArticles,
} from '@/api/oa/kb'
import { formatDateTime } from '../oa-utils'

const kbLoading = ref(false)
const kbs = ref([])
const currentKbId = ref(null)
const currentKb = computed(() => kbs.value.find((item) => item.id === currentKbId.value) ?? null)

const categoryLoading = ref(false)
const categories = ref([])

const articleLoading = ref(false)
const articles = ref([])
const articlePage = reactive({ pageNum: 1, pageSize: 10, total: 0 })
const articleQuery = reactive({ categoryId: undefined, status: '', keyword: '' })

const kbDialogVisible = ref(false)
const kbSaving = ref(false)
const kbForm = reactive({ id: undefined, name: '', description: '', visibility: 'PRIVATE' })

const categoryDialogVisible = ref(false)
const categorySaving = ref(false)
const categoryForm = reactive({ id: undefined, kbId: undefined, parentId: undefined, name: '', sortOrder: 0 })

const articleDialogVisible = ref(false)
const articleSaving = ref(false)
const articleForm = reactive({
  id: undefined,
  kbId: undefined,
  categoryId: undefined,
  title: '',
  content: '',
  contentFormat: 'MARKDOWN',
  tagsText: '',
})

const previewVisible = ref(false)
const previewArticle = ref(null)

const flatCategories = computed(() => {
  const result = []
  const walk = (nodes, path = '') => {
    for (const node of nodes ?? []) {
      const currentPath = path ? `${path}/${node.name}` : node.name
      result.push({ ...node, path: currentPath })
      walk(node.children, currentPath)
    }
  }
  walk(categories.value)
  return result
})

function kbVisibilityLabel(value) {
  return { PRIVATE: '私有', ORG: '组织内', PUBLIC: '公开' }[value] ?? value
}

function articleStatusLabel(status) {
  return { DRAFT: '草稿', PUBLISHED: '已发布', ARCHIVED: '已归档' }[status] ?? status ?? '-'
}

function articleStatusType(status) {
  return { DRAFT: 'info', PUBLISHED: 'success', ARCHIVED: 'warning' }[status] ?? 'info'
}

function splitTags(text) {
  return String(text ?? '')
    .split(/[,，]/)
    .map((tag) => tag.trim())
    .filter(Boolean)
}

async function loadKbs(selectFirst = false) {
  kbLoading.value = true
  try {
    const { data } = await getKbPage({ pageNum: 1, pageSize: 200 })
    kbs.value = data?.records ?? []
    if (selectFirst && kbs.value.length > 0) {
      await selectKb(kbs.value[0])
    } else if (currentKbId.value && !kbs.value.some((item) => item.id === currentKbId.value)) {
      currentKbId.value = null
      categories.value = []
      articles.value = []
    }
  } catch (error) {
    ElMessage.error(error?.message ?? '知识库加载失败')
  } finally {
    kbLoading.value = false
  }
}

async function selectKb(kb) {
  if (!kb) {
    return
  }
  currentKbId.value = kb.id
  articleQuery.categoryId = undefined
  articlePage.pageNum = 1
  await Promise.all([loadCategories(), loadArticles(false)])
}

function handleSelectKb(row) {
  if (row && row.id !== currentKbId.value) {
    selectKb(row)
  }
}

async function loadCategories() {
  if (!currentKbId.value) {
    categories.value = []
    return
  }
  categoryLoading.value = true
  try {
    const { data } = await getCategoryTree({ kbId: currentKbId.value })
    categories.value = Array.isArray(data) ? data : []
  } catch (error) {
    categories.value = []
    ElMessage.error(error?.message ?? '分类树加载失败')
  } finally {
    categoryLoading.value = false
  }
}

function handleCategoryClick(node) {
  articleQuery.categoryId = node.id
  articlePage.pageNum = 1
  loadArticles(false)
}

async function loadArticles(useSearch) {
  if (!currentKbId.value) {
    articles.value = []
    return
  }
  articleLoading.value = true
  const params = {
    kbId: currentKbId.value,
    categoryId: articleQuery.categoryId || undefined,
    status: articleQuery.status || undefined,
    keyword: articleQuery.keyword || undefined,
    pageNum: articlePage.pageNum,
    pageSize: articlePage.pageSize,
  }
  try {
    const request = useSearch ? searchArticles : getArticlePage
    const { data } = await request(params)
    articles.value = data?.records ?? []
    articlePage.total = data?.total ?? 0
  } catch (error) {
    articles.value = []
    articlePage.total = 0
    ElMessage.error(error?.message ?? '文章加载失败')
  } finally {
    articleLoading.value = false
  }
}

function handleArticleQuery(useSearch) {
  articlePage.pageNum = 1
  loadArticles(useSearch)
}

function resetArticleQuery() {
  articleQuery.categoryId = undefined
  articleQuery.status = ''
  articleQuery.keyword = ''
  articlePage.pageNum = 1
  loadArticles(false)
}

function openKbCreate() {
  Object.assign(kbForm, { id: undefined, name: '', description: '', visibility: 'PRIVATE' })
  kbDialogVisible.value = true
}

function openKbEdit(row) {
  Object.assign(kbForm, {
    id: row.id,
    name: row.name ?? '',
    description: row.description ?? '',
    visibility: row.visibility ?? 'PRIVATE',
  })
  kbDialogVisible.value = true
}

async function submitKb() {
  if (!kbForm.name) {
    ElMessage.warning('请填写知识库名称')
    return
  }
  kbSaving.value = true
  try {
    const { data } = await saveKb({ ...kbForm })
    ElMessage.success('知识库已保存')
    kbDialogVisible.value = false
    await loadKbs(false)
    if (!kbForm.id && data?.id) {
      await selectKb(data)
    }
  } catch (error) {
    ElMessage.error(error?.message ?? '保存失败')
  } finally {
    kbSaving.value = false
  }
}

async function toggleKbStatus(row) {
  const next = row.status === 'ACTIVE' ? 'DISABLED' : 'ACTIVE'
  try {
    await changeKbStatus({ id: row.id, status: next })
    ElMessage.success(next === 'ACTIVE' ? '已启用' : '已停用')
    loadKbs(false)
  } catch (error) {
    ElMessage.error(error?.message ?? '状态更新失败')
  }
}

function openCategoryCreate(parent) {
  Object.assign(categoryForm, {
    id: undefined,
    kbId: currentKbId.value,
    parentId: parent?.id,
    name: '',
    sortOrder: 0,
  })
  categoryDialogVisible.value = true
}

function openCategoryEdit(node) {
  Object.assign(categoryForm, {
    id: node.id,
    kbId: currentKbId.value,
    parentId: node.parentId ?? undefined,
    name: node.name ?? '',
    sortOrder: node.sortOrder ?? 0,
  })
  categoryDialogVisible.value = true
}

async function submitCategory() {
  if (!categoryForm.name) {
    ElMessage.warning('请填写分类名称')
    return
  }
  categorySaving.value = true
  try {
    await saveCategory({ ...categoryForm })
    ElMessage.success('分类已保存')
    categoryDialogVisible.value = false
    loadCategories()
  } catch (error) {
    ElMessage.error(error?.message ?? '分类保存失败')
  } finally {
    categorySaving.value = false
  }
}

async function handleDeleteCategory(node) {
  try {
    await ElMessageBox.confirm(`确认删除分类「${node.name}」？`, '删除分类', { type: 'warning' })
  } catch {
    return
  }
  try {
    await deleteCategory(node.id)
    ElMessage.success('分类已删除')
    if (articleQuery.categoryId === node.id) {
      articleQuery.categoryId = undefined
    }
    await loadCategories()
    loadArticles(false)
  } catch (error) {
    ElMessage.error(error?.message ?? '删除失败')
  }
}

function openArticleCreate() {
  Object.assign(articleForm, {
    id: undefined,
    kbId: currentKbId.value,
    categoryId: articleQuery.categoryId,
    title: '',
    content: '',
    contentFormat: 'MARKDOWN',
    tagsText: '',
  })
  articleDialogVisible.value = true
}

async function openArticleEdit(row) {
  try {
    const { data } = await getArticle(row.id)
    Object.assign(articleForm, {
      id: data.id,
      kbId: data.kbId,
      categoryId: data.categoryId,
      title: data.title ?? '',
      content: data.content ?? '',
      contentFormat: data.contentFormat ?? 'MARKDOWN',
      tagsText: Array.isArray(data.tags) ? data.tags.join(',') : '',
    })
    articleDialogVisible.value = true
  } catch (error) {
    ElMessage.error(error?.message ?? '文章详情加载失败')
  }
}

async function submitArticle() {
  if (!articleForm.title || !articleForm.content) {
    ElMessage.warning('请填写标题与正文')
    return
  }
  articleSaving.value = true
  try {
    await saveArticle({
      id: articleForm.id,
      kbId: articleForm.kbId,
      categoryId: articleForm.categoryId || undefined,
      title: articleForm.title,
      content: articleForm.content,
      contentFormat: articleForm.contentFormat,
      tags: splitTags(articleForm.tagsText),
    })
    ElMessage.success('文章已保存')
    articleDialogVisible.value = false
    loadArticles(false)
  } catch (error) {
    ElMessage.error(error?.message ?? '保存失败')
  } finally {
    articleSaving.value = false
  }
}

async function openPreview(row) {
  previewArticle.value = row
  previewVisible.value = true
  try {
    const { data } = await getArticle(row.id)
    previewArticle.value = data
  } catch {
  }
}

async function handlePublish(row) {
  try {
    await publishArticle(row.id)
    ElMessage.success('文章已发布')
    loadArticles(false)
  } catch (error) {
    ElMessage.error(error?.message ?? '发布失败')
  }
}

async function handleArchive(row) {
  try {
    await archiveArticle(row.id)
    ElMessage.success('文章已归档')
    loadArticles(false)
  } catch (error) {
    ElMessage.error(error?.message ?? '归档失败')
  }
}

async function handleDeleteArticle(row) {
  try {
    await ElMessageBox.confirm(`确认删除文章「${row.title}」？`, '删除文章', { type: 'warning' })
  } catch {
    return
  }
  try {
    await deleteArticle(row.id)
    ElMessage.success('文章已删除')
    loadArticles(false)
  } catch (error) {
    ElMessage.error(error?.message ?? '删除失败')
  }
}

onMounted(() => {
  loadKbs(true)
})
</script>

<style scoped>
.kb-layout {
  min-height: 600px;
}

.kb-side {
  height: 100%;
}

.kb-side__header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-weight: 600;
}

.kb-tree-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin: 14px 0 8px;
  font-weight: 600;
  font-size: 14px;
}

.kb-tree-node {
  flex: 1;
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding-right: 4px;
}

.kb-tree-node__ops {
  display: none;
}

.el-tree-node__content:hover .kb-tree-node__ops {
  display: inline-flex;
}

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

.kb-preview__meta {
  display: flex;
  gap: 16px;
  color: var(--el-text-color-secondary);
  font-size: 13px;
  margin-bottom: 12px;
}

.kb-preview__content {
  white-space: pre-wrap;
  word-break: break-word;
  line-height: 1.7;
  max-height: 60vh;
  overflow-y: auto;
}
</style>
