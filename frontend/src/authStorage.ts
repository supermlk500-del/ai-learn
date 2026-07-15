export type AuthScope = 'student' | 'admin'

type StoredSession = {
  accessToken: string
  refreshToken: string
  role: string
}

const keys: Record<AuthScope, Record<keyof StoredSession, string>> = {
  student: {
    accessToken: 'auth.student.accessToken',
    refreshToken: 'auth.student.refreshToken',
    role: 'auth.student.role'
  },
  admin: {
    accessToken: 'auth.admin.accessToken',
    refreshToken: 'auth.admin.refreshToken',
    role: 'auth.admin.role'
  }
}

const legacyKeys = {
  accessToken: 'accessToken',
  refreshToken: 'refreshToken',
  role: 'currentUserRole'
}

export function authScopeFromPath(pathname = window.location.pathname): AuthScope {
  return pathname.startsWith('/admin') ? 'admin' : 'student'
}

export function getAccessToken(scope = authScopeFromPath()) {
  migrateLegacySession(scope)
  return localStorage.getItem(keys[scope].accessToken) || ''
}

export function getRefreshToken(scope = authScopeFromPath()) {
  migrateLegacySession(scope)
  return localStorage.getItem(keys[scope].refreshToken) || ''
}

export function saveAuthSession(scope: AuthScope, result: any) {
  localStorage.setItem(keys[scope].accessToken, result.accessToken || '')
  localStorage.setItem(keys[scope].refreshToken, result.refreshToken || '')
  localStorage.setItem(keys[scope].role, result.user?.role || '')
  clearLegacySession()
}

export function updateAccessToken(scope: AuthScope, accessToken: string) {
  localStorage.setItem(keys[scope].accessToken, accessToken)
}

export function clearAuthSession(scope = authScopeFromPath()) {
  localStorage.removeItem(keys[scope].accessToken)
  localStorage.removeItem(keys[scope].refreshToken)
  localStorage.removeItem(keys[scope].role)
  clearLegacySession()
}

function migrateLegacySession(scope: AuthScope) {
  if (localStorage.getItem(keys[scope].accessToken)) return
  const accessToken = localStorage.getItem(legacyKeys.accessToken) || ''
  const refreshToken = localStorage.getItem(legacyKeys.refreshToken) || ''
  if (!accessToken || !refreshToken) return

  const expectedRole = scope === 'admin' ? 'ADMIN' : 'STUDENT'
  if (tokenRole(accessToken) !== expectedRole || tokenRole(refreshToken) !== expectedRole) return

  localStorage.setItem(keys[scope].accessToken, accessToken)
  localStorage.setItem(keys[scope].refreshToken, refreshToken)
  localStorage.setItem(keys[scope].role, expectedRole)
  clearLegacySession()
}

function clearLegacySession() {
  localStorage.removeItem(legacyKeys.accessToken)
  localStorage.removeItem(legacyKeys.refreshToken)
  localStorage.removeItem(legacyKeys.role)
}

function tokenRole(token: string) {
  try {
    const encoded = token.split('.')[1].replace(/-/g, '+').replace(/_/g, '/')
    const padded = encoded.padEnd(Math.ceil(encoded.length / 4) * 4, '=')
    const bytes = Uint8Array.from(atob(padded), (char) => char.charCodeAt(0))
    return String(JSON.parse(new TextDecoder().decode(bytes)).role || '')
  } catch {
    return ''
  }
}
