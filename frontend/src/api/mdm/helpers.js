export function trimOrUndefined(value) {
  if (typeof value !== 'string') {
    return value === null || value === undefined ? undefined : value
  }
  const text = value.trim()
  return text === '' ? undefined : text
}

export function intOr(value, fallback) {
  const num = Number(value)
  return Number.isFinite(num) ? Math.trunc(num) : fallback
}
