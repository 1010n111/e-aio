/* global process */
import { readFileSync } from 'node:fs'
import { dirname, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'

import { describe, expect, it } from 'vitest'

import { DOC_PERMISSIONS } from './doc'
import { KB_PERMISSIONS } from './kb'
import { MEETING_PERMISSIONS } from './meeting'
import { MESSAGE_PERMISSIONS } from './message'
import { SCHEDULE_PERMISSIONS } from './schedule'
import { TODO_PERMISSIONS } from './todo'

const currentDir = dirname(fileURLToPath(import.meta.url))

function readV18Sql() {
  const candidates = [
    resolve(currentDir, '../../../../backend/e-aio/e-aio-iam/src/main/resources/db/migration/iam/V18__seed_oa_permissions.sql'),
    resolve(process.cwd(), '../backend/e-aio/e-aio-iam/src/main/resources/db/migration/iam/V18__seed_oa_permissions.sql'),
    resolve(process.cwd(), 'backend/e-aio/e-aio-iam/src/main/resources/db/migration/iam/V18__seed_oa_permissions.sql'),
  ]
  let lastError
  for (const file of candidates) {
    try {
      return readFileSync(file, 'utf8')
    } catch (error) {
      lastError = error
    }
  }
  throw lastError ?? new Error('未找到 V18__seed_oa_permissions.sql')
}

describe('OA 权限码与 V18 种子 SQL 一致性', () => {
  it('SQL 中恰好声明 38 个 oa 权限码', () => {
    const sql = readV18Sql()
    const codes = [...new Set(sql.match(/'oa:[a-zA-Z0-9:]+'/g) ?? [])].map((token) => token.slice(1, -1)).sort()
    expect(codes).toHaveLength(38)
    expect(codes.every((code) => code.startsWith('oa:'))).toBe(true)
  })

  it('前端六个 api/oa 模块导出的权限常量集合与 SQL 逐字一致', () => {
    const sql = readV18Sql()
    const sqlCodes = new Set(
      [...new Set(sql.match(/'oa:[a-zA-Z0-9:]+'/g) ?? [])].map((token) => token.slice(1, -1)),
    )

    const frontendGroups = [
      TODO_PERMISSIONS,
      SCHEDULE_PERMISSIONS,
      MEETING_PERMISSIONS,
      DOC_PERMISSIONS,
      KB_PERMISSIONS,
      MESSAGE_PERMISSIONS,
    ]
    const frontendCodes = new Set(frontendGroups.flatMap((group) => Object.values(group)))

    expect(frontendCodes.size).toBe(38)
    expect([...frontendCodes].sort()).toEqual([...sqlCodes].sort())
    expect([...sqlCodes].filter((code) => !frontendCodes.has(code))).toEqual([])
    expect([...frontendCodes].filter((code) => !sqlCodes.has(code))).toEqual([])
  })
})
