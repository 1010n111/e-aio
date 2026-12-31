export function emptyStateFor(noun, hasFilter = false) {
  return hasFilter
    ? { description: `没有匹配的${noun}`, hint: '调整或清空筛选条件后重试' }
    : { description: `暂无${noun}`, hint: '使用页面主动作创建第一条记录' }
}

export function hasActiveFilter(form) {
  return Object.values(form).some((value) => value !== '' && value !== null && value !== undefined)
}
