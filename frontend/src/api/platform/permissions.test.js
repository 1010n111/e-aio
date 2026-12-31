import { readFileSync } from 'node:fs'
import { dirname, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'

import { describe, expect, it } from 'vitest'

import { PARAM_PERMISSIONS } from './param'
import { EXCEL_TASK_PERMISSIONS } from './excel'
import { NOTIFY_TEMPLATE_PERMISSIONS } from './notifyTemplate'
import { NOTICE_PERMISSIONS } from './notice'
import { PLATFORM_PERMISSIONS } from './permissions'

const currentDir = dirname(fileURLToPath(import.meta.url))
const root = resolve(currentDir, '../../../..')

function read(relativePath) {
  return readFileSync(resolve(root, relativePath), 'utf8')
}

const PAGES = [
  ['param/ParamList.vue', PARAM_PERMISSIONS, 'ParamController.java'],
  ['excel/ExcelTaskList.vue', EXCEL_TASK_PERMISSIONS, 'ExcelTaskController.java'],
  ['notice/NoticeList.vue', NOTICE_PERMISSIONS, 'NoticeController.java'],
  ['notice/TemplateList.vue', NOTIFY_TEMPLATE_PERMISSIONS, 'NotifyTemplateController.java'],
  ['monitor/MonitorView.vue', PLATFORM_PERMISSIONS, ['MonitorController.java', 'EventDeliveryController.java']],
]

const CANCEL_HANDLERS = ['handleReset', 'dialogVisible = false', 'editor.visible = false', 'visible = false']

describe('platform 页面 v-hasPermi 与后端权限码一致性', () => {
  it.each(PAGES)('%s 中所有操作按钮均挂载 v-hasPermi 且权限码存在于后端 @PreAuthorize', (page, constants, controller) => {
    const source = read(`frontend/src/views/platform/${page}`)
    const backendSource = (Array.isArray(controller) ? controller : [controller])
      .map((file) => read(`backend/e-aio/e-aio-platform/src/main/java/com/eaio/platform/infrastructure/web/${file}`))
      .join('\n')
    const authorized = new Set(
      [...backendSource.matchAll(/hasAuthority\('([^']+)'\)/g)].map((match) => match[1]),
    )

    const buttons = [...source.matchAll(/<el-button\b([\s\S]*?)>/g)].map((match) => match[1])
    expect(buttons.length).toBeGreaterThan(0)
    const unguarded = buttons.filter((attrs) => {
      if (attrs.includes('v-hasPermi')) {
        return false
      }
      return attrs.includes('@click') && !CANCEL_HANDLERS.some((handler) => attrs.includes(handler))
    })
    expect(unguarded).toEqual([])

    const references = [...source.matchAll(/\b([A-Z_]+_PERMISSIONS)\.([a-zA-Z]+)\b/g)]
    expect(references.length).toBeGreaterThan(0)
    for (const [, , key] of references) {
      expect(constants).toHaveProperty(key)
      expect(authorized.has(constants[key])).toBe(true)
    }
  })

  it('新增页面的路由 meta、FALLBACK_MENUS 与 V14 权限种子一致', () => {
    const router = read('frontend/src/router/index.js')
    const layout = read('frontend/src/layout/AppLayout.vue')
    const seed = read('backend/e-aio/e-aio-iam/src/main/resources/db/migration/iam/V14__seed_baseline.sql')

    const expected = [
      ['iam/position', 'iam:position:list'],
      ['iam/employee', 'iam:employee:list'],
      ['platform/template', 'platform:notifyTemplate:list'],
      ['platform/param', 'platform:param:list'],
      ['platform/excelTask', 'platform:excelTask:list'],
      ['platform/monitor', 'platform:monitor:metrics'],
    ]
    for (const [path, permission] of expected) {
      expect(router).toContain(`path: '${path}'`)
      expect(router).toContain(`permission: '${permission}'`)
      expect(layout).toContain(`path: '/${path}'`)
      expect(layout).toContain(`permission: '${permission}'`)
    }
    expect(router).toContain("alias: 'platform/notifyTemplate'")
    expect(seed).toContain("'iam:position:list'")
    expect(seed).toContain("'iam:employee:list'")
  })
})
