import { hasPermission } from '@/auth/session'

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
