import { getPage as getUserPage } from '@/api/iam/user'

export async function loadUserOptions() {
  try {
    const { data } = await getUserPage({ pageNum: 1, pageSize: 200 })
    return (data?.records ?? [])
      .map((user) => ({
        id: Number(user.id),
        label: user.nickname || user.realName || user.username || `用户${user.id}`,
      }))
      .filter((user) => Number.isFinite(user.id))
  } catch {
    return []
  }
}

export function formatDateTime(value) {
  if (!value) {
    return '-'
  }
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) {
    return String(value)
  }
  return date.toLocaleString('zh-CN', { hour12: false })
}

export function formatDate(value) {
  if (!value) {
    return '-'
  }
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) {
    return String(value)
  }
  const year = date.getFullYear()
  const month = String(date.getMonth() + 1).padStart(2, '0')
  const day = String(date.getDate()).padStart(2, '0')
  return `${year}-${month}-${day}`
}

export function currentUserId(profile) {
  const id = profile?.user?.id ?? profile?.id ?? profile?.userId
  const numeric = Number(id)
  return Number.isFinite(numeric) ? numeric : null
}
