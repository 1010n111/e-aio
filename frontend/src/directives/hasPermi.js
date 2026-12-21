import { hasPermission } from '@/auth/session'

/**
 * 按钮级权限指令（P1-4 册 5.7，RuoYi-Vue3 同款语义）：
 * `v-hasPermi="['iam:user:add']"` 任一权限码命中即保留，否则从 DOM 移除。
 * 空值/空数组不隐藏（如登录即可用的按钮）。仅控制展示，权威判定仍在后端。
 */
function apply(el, binding) {
  const required = binding.value
  if (required === undefined || required === null || (Array.isArray(required) && required.length === 0)) {
    return
  }
  if (!hasPermission(required)) {
    el.style.display = 'none'
    if (el.parentNode) {
      el.parentNode.removeChild(el)
    }
  }
}

export const hasPermi = {
  mounted: apply,
  updated: apply,
}

export default hasPermi
