import { read, write } from '@/api/iam/shared'

const PROFILE_BASE = '/portal/profile'
const PREFERENCE_BASE = '/portal/preference'

export function getProfile() {
  return read(PROFILE_BASE, 'Get')
}

export function updateProfile(cmd, options = {}) {
  return write(PROFILE_BASE, 'Update', cmd, options)
}

export function changeProfilePassword(cmd, options = {}) {
  return write(PROFILE_BASE, 'ChangePassword', cmd, options)
}

export function getPreferences() {
  return read(PREFERENCE_BASE, 'Get')
}

export function savePreferences(cmd, options = {}) {
  return write(PREFERENCE_BASE, 'Save', { values: cmd }, options)
}

export default {
  getProfile,
  updateProfile,
  changeProfilePassword,
  getPreferences,
  savePreferences,
}
