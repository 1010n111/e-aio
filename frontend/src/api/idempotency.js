export function newIdempotencyKey() {
  if (typeof crypto === 'undefined' || typeof crypto.randomUUID !== 'function') {
    throw new Error('当前运行环境不支持 crypto.randomUUID，无法生成幂等键')
  }
  return crypto.randomUUID()
}

export function withIdempotencyKey(config, key) {
  if (!key) {
    throw new Error('缺少幂等键：写操作必须由调用方生成一次并复用')
  }
  return { ...config, headers: { ...config.headers, 'X-Idempotency-Key': key } }
}

export function idempotencyKeyFor(previous, payload) {
  const signature = JSON.stringify(payload ?? null)
  if (previous?.key && previous.signature === signature) {
    return { key: previous.key, signature }
  }
  return { key: newIdempotencyKey(), signature }
}

export function newIdempotencyScope() {
  let previous = { key: null, signature: null }
  return {
    next(payload) {
      previous = idempotencyKeyFor(previous, payload)
      return previous
    },
    reset() {
      previous = { key: null, signature: null }
    },
  }
}
