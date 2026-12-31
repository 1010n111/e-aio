export function normalizeRoutePath(path) {
  const raw = String(path ?? '').trim()
  if (raw === '' || raw === '/') {
    return '/'
  }
  const withSlash = raw.startsWith('/') ? raw : `/${raw}`
  return withSlash.replace(/\/+$/, '')
}

export function flattenMenuNodes(nodes, out = []) {
  for (const node of nodes ?? []) {
    const routePath = node?.routePath ?? node?.path
    if (routePath) {
      const path = normalizeRoutePath(routePath)
      if (path !== '/') {
        out.push({
          path,
          title: node.name ?? node.title ?? path,
          permission: node.code ?? node.permission ?? '',
        })
      }
    }
    if (Array.isArray(node?.children)) {
      flattenMenuNodes(node.children, out)
    }
  }
  return out
}
