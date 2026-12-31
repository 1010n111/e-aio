import { beforeEach, describe, expect, it } from 'vitest'

import { authState } from '@/auth/session'
import { hasPermi } from '@/directives/hasPermi'

describe('v-hasPermi 权限指令', () => {
  beforeEach(() => {
    document.body.innerHTML = ''
    authState.permissions = []
  })

  it('无权限移除元素，持有权限保留元素', () => {
    const host = document.createElement('div')
    document.body.appendChild(host)

    const denied = document.createElement('button')
    host.appendChild(denied)
    hasPermi.mounted(denied, { value: ['iam:position:add'] })
    expect(denied.parentNode).toBeNull()

    authState.permissions = ['iam:position:add']
    const allowed = document.createElement('button')
    host.appendChild(allowed)
    hasPermi.mounted(allowed, { value: ['iam:position:add'] })
    expect(allowed.parentNode).toBe(host)
  })

  it('通配权限与空值放行，权限变更后 updated 再次判定', () => {
    const host = document.createElement('div')
    document.body.appendChild(host)
    const button = document.createElement('button')
    host.appendChild(button)

    hasPermi.mounted(button, { value: [] })
    expect(button.parentNode).toBe(host)

    authState.permissions = ['*:*:*']
    hasPermi.updated(button, { value: ['any:code:list'] })
    expect(button.parentNode).toBe(host)

    authState.permissions = ['other:code:list']
    hasPermi.updated(button, { value: ['any:code:list'] })
    expect(button.parentNode).toBeNull()
  })
})
