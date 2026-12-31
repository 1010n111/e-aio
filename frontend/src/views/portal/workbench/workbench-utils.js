export const QUICK_ENTRY_MAX_COUNT = 12

export const SECTION_LABELS = Object.freeze({
  profile: '个人信息',
  menus: '常用菜单',
  todos: '待办预览',
  notices: '公告预览',
  messages: '消息预览',
})

export function sectionLabel(section) {
  return SECTION_LABELS[section] ?? section
}

export function visibleQuickEntries(entries, canAccess) {
  return (entries ?? []).filter((entry) => !entry.permission || canAccess(entry.permission))
}

export function normalizeQuickEntryDraft(entries) {
  return (entries ?? []).map((entry) => {
    const body = {
      name: String(entry.name ?? '').trim(),
      route: String(entry.route ?? '').trim(),
    }
    if (entry.id !== undefined && entry.id !== null && entry.id !== '') {
      body.id = Number(entry.id)
    }
    const icon = String(entry.icon ?? '').trim()
    if (icon) {
      body.icon = icon
    }
    const permission = String(entry.permission ?? '').trim()
    if (permission) {
      body.permission = permission
    }
    return body
  })
}

export function formatInstant(value) {
  if (!value) {
    return ''
  }
  const date = new Date(value)
  return Number.isNaN(date.getTime()) ? '' : date.toLocaleString('zh-CN', { hour12: false })
}
