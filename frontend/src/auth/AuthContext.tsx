import { createContext, useContext, useEffect, useMemo, useState, type ReactNode } from 'react'
import { apiFetch, clearStoredToken, getStoredToken, storeToken } from '../lib/api'
import { useRouter } from '../routing/Router'
import { DEMO_MODE } from '../lib/demo'
import type { CompanyOption, LoginResponse } from '../types/api'

const COMPANY_KEY = 'pera.auth.company'

export type UserRoleCode = 'OWNER' | 'ADMIN' | 'ECONOMY' | 'LOGISTICS' | 'CATALOG' | string

export interface AuthIdentity {
  enrollOnly?: boolean
  id: string
  username: string
  displayName: string
  roles: UserRoleCode[]
  permissions: string[]
}

interface AuthContextValue {
  authenticated: boolean
  company: CompanyOption | null
  identity: AuthIdentity | null
  hasPermission: (permission: string) => boolean
  hasRole: (role: string) => boolean
  login: (username: string, password: string, companyId?: string, otp?: string) => Promise<LoginResponse>
  logout: (localOnly?: unknown) => void
  /** Demo pública: error al entrar como visitante (null mientras entra o si ya ha entrado). */
  demoError: string | null
  retryDemo: () => void
}

const AuthContext = createContext<AuthContextValue | null>(null)

function readCompany(): CompanyOption | null {
  const value = sessionStorage.getItem(COMPANY_KEY)
  if (!value) return null
  try {
    return JSON.parse(value) as CompanyOption
  } catch {
    sessionStorage.removeItem(COMPANY_KEY)
    return null
  }
}

export function decodeAccessToken(token: string | null): AuthIdentity | null {
  if (!token) return null
  try {
    const encoded = token.split('.')[1]
    if (!encoded) return null
    const normalized = encoded.replace(/-/g, '+').replace(/_/g, '/')
    // atob devuelve bytes: hay que leerlos como UTF-8 o «Lucía» y «Administración» salen con caracteres rotos.
    const binary = atob(normalized.padEnd(Math.ceil(normalized.length / 4) * 4, '='))
    const payload = JSON.parse(new TextDecoder().decode(Uint8Array.from(binary, (char) => char.charCodeAt(0)))) as Record<string, unknown>
    if (typeof payload.exp === 'number' && payload.exp <= Date.now() / 1000) return null
    if (typeof payload.sub !== 'string' || typeof payload.username !== 'string') return null
    return {
      ...(payload.enroll_only === true ? { enrollOnly: true } : {}),
      id: payload.sub,
      username: payload.username,
      displayName: typeof payload.display_name === 'string' ? payload.display_name : payload.username,
      roles: Array.isArray(payload.roles) ? payload.roles.filter((value): value is string => typeof value === 'string') : [],
      permissions: Array.isArray(payload.permissions) ? payload.permissions.filter((value): value is string => typeof value === 'string') : [],
    }
  } catch {
    return null
  }
}

/** Margen de inactividad tras el que la sesión deja de renovarse sola y caduca a su hora. */
const IDLE_LIMIT = 15 * 60_000

function tokenTimes(token: string | null) {
  try {
    const payload = JSON.parse(atob(token!.split('.')[1].replace(/-/g, '+').replace(/_/g, '/'))) as { iat?: number; exp?: number }
    return typeof payload.iat === 'number' && typeof payload.exp === 'number' ? { iat: payload.iat * 1000, exp: payload.exp * 1000 } : null
  } catch { return null }
}

/** Toca renovar cuando ha pasado la mitad de la vida del token y alguien sigue trabajando. */
export function shouldRenew(token: string | null, lastActivity: number, now = Date.now()) {
  const times = tokenTimes(token)
  return times !== null && now < times.exp && now > (times.iat + times.exp) / 2 && now - lastActivity < IDLE_LIMIT
}

export function AuthProvider({ children }: { children: ReactNode }) {
  const [identity, setIdentity] = useState<AuthIdentity | null>(() => decodeAccessToken(getStoredToken()))
  const [company, setCompany] = useState<CompanyOption | null>(readCompany)
  const [demoError, setDemoError] = useState<string | null>(null)
  const [demoAttempt, setDemoAttempt] = useState(0)
  const authenticated = identity !== null

  const { navigate } = useRouter()
  // Al salir se vuelve al inicio: si no, el siguiente usuario que entra en este navegador aparece en la
  // pantalla del anterior (el TPV, la caja...) en vez de en la suya.
  const clearSession = () => {
    clearStoredToken()
    sessionStorage.removeItem(COMPANY_KEY)
    setIdentity(null)
    setCompany(null)
    navigate('/', true)
  }

  const logout = (localOnly?: unknown) => {
    if (localOnly !== true && getStoredToken()) {
      void apiFetch('/api/v1/auth/logout', { method: 'POST', keepalive: true }).catch(() => {
        window.alert('Se ha cerrado la sesión local. No se pudo confirmar el cierre en el servidor. Revisa tus dispositivos al volver a entrar.')
      })
    }
    clearSession()
  }

  useEffect(() => {
    if (!identity) return
    let lastActivity = Date.now()
    const active = () => { lastActivity = Date.now() }
    const check = async () => {
      const token = getStoredToken()
      try {
        if (DEMO_MODE || identity.enrollOnly || !shouldRenew(token, lastActivity)) { await apiFetch('/api/v1/auth/session'); return }
        // Quien está cobrando o escribiendo una factura no debe quedarse fuera a mitad de faena.
        const renewed = (await apiFetch<LoginResponse>('/api/v1/auth/renew', { method: 'POST' })).accessToken
        const next = decodeAccessToken(renewed ?? null)
        if (!renewed || !next || getStoredToken() !== token) return
        storeToken(renewed)
        if (JSON.stringify(next) !== JSON.stringify(identity)) setIdentity(next)
      } catch { /* sin red se reintenta; una sesión cerrada la trata apiFetch */ }
    }
    void check()
    const timer = window.setInterval(() => void check(), 60000)
    window.addEventListener('pointerdown', active)
    window.addEventListener('keydown', active)
    return () => {
      window.clearInterval(timer)
      window.removeEventListener('pointerdown', active)
      window.removeEventListener('keydown', active)
    }
  }, [identity])

  useEffect(() => {
    window.addEventListener('pera:unauthorized', clearSession)
    return () => window.removeEventListener('pera:unauthorized', clearSession)
  }, [])

  // En la demo no hay pantalla de acceso: sin sesión (al llegar o al caducar) se entra como visitante.
  useEffect(() => {
    if (!DEMO_MODE || identity) return
    let active = true
    setDemoError(null)
    apiFetch<LoginResponse>('/api/v1/auth/demo', { method: 'POST' })
      .then((response) => { if (active) startSession(response) })
      .catch((error: unknown) => { if (active) setDemoError(error instanceof Error ? error.message : String(error)) })
    return () => { active = false }
  }, [identity, demoAttempt])

  const startSession = (response: LoginResponse) => {
    if (!response.accessToken) return
    const nextIdentity = decodeAccessToken(response.accessToken)
    if (!nextIdentity) throw new Error('El servidor devolvió una sesión no válida.')
    const selected = response.companies[0] ?? null
    storeToken(response.accessToken)
    if (selected) sessionStorage.setItem(COMPANY_KEY, JSON.stringify(selected))
    setCompany(selected)
    setIdentity(nextIdentity)
  }

  const login = async (username: string, password: string, companyId?: string, otp?: string) => {
    const response = await apiFetch<LoginResponse>('/api/v1/auth/login', {
      method: 'POST',
      body: JSON.stringify({ username, password, companyId: companyId || null, otp }),
    })
    startSession(response)
    return response
  }

  const value = useMemo<AuthContextValue>(() => ({
    authenticated,
    company,
    identity,
    hasPermission: (permission) => identity?.permissions.includes(permission) ?? false,
    hasRole: (role) => identity?.roles.some((assigned) => assigned.toUpperCase() === role.toUpperCase()) ?? false,
    login,
    logout,
    demoError,
    retryDemo: () => setDemoAttempt((attempt) => attempt + 1),
  }), [authenticated, company, identity, demoError])
  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}

export function useAuth() {
  const context = useContext(AuthContext)
  if (!context) throw new Error('useAuth debe utilizarse dentro de AuthProvider')
  return context
}
