import type { ProblemDetail } from '../types/api'
import { translate } from '../i18n/catalogs'
import { getStoredLanguage, getStoredLocale } from '../i18n/language'
import { API_BASE } from './demo'

const TOKEN_KEY = 'pera.auth.token'

export class ApiError extends Error {
  readonly status: number
  readonly problem?: ProblemDetail

  constructor(status: number, message: string, problem?: ProblemDetail) {
    super(message)
    this.name = 'ApiError'
    this.status = status
    this.problem = problem
  }
}

export function getStoredToken() {
  return sessionStorage.getItem(TOKEN_KEY)
}

export function storeToken(token: string) {
  sessionStorage.setItem(TOKEN_KEY, token)
}

export function clearStoredToken() {
  sessionStorage.removeItem(TOKEN_KEY)
}

/** Las rutas del servidor se escriben como `/api/...`; en la demo pública cuelgan de otro prefijo. */
export function apiUrl(path: string) {
  return API_BASE && path.startsWith('/api/') ? `${API_BASE}${path}` : path
}

export async function apiFetch<T>(path: string, init: RequestInit = {}): Promise<T> {
  const token = getStoredToken()
  const headers = new Headers(init.headers)
  if (init.body && !(init.body instanceof FormData) && !headers.has('Content-Type')) headers.set('Content-Type', 'application/json')
  if (!headers.has('Accept-Language')) headers.set('Accept-Language', getStoredLocale())
  if (token) headers.set('Authorization', `Bearer ${token}`)

  const response = await fetch(apiUrl(path), { ...init, headers })
  if (response.status === 204) return undefined as T
  if (!response.ok) {
    const problem = await readProblem(response)
    if (response.status === 401 && token && getStoredToken() === token) window.dispatchEvent(new Event('pera:unauthorized'))
    notifyServerError(path, response.status, problem)
    throw new ApiError(response.status, problem?.detail || problem?.title || `Error HTTP ${response.status}`, problem)
  }
  return response.json() as Promise<T>
}

/**
 * Igual que apiFetch pero devuelve el cuerpo sin interpretar.
 *
 * Existe para recursos que no son JSON —el XML de un registro Veri*Factu, por ejemplo— y que hay
 * que poder mostrar y guardar exactamente como los sirve el servidor.
 */
export async function apiFetchText(path: string): Promise<string> {
  const token = getStoredToken()
  const headers = new Headers({ 'Accept-Language': getStoredLocale() })
  if (token) headers.set('Authorization', `Bearer ${token}`)
  const response = await fetch(apiUrl(path), { headers })
  if (!response.ok) {
    const problem = await readProblem(response)
    if (response.status === 401 && token && getStoredToken() === token) window.dispatchEvent(new Event('pera:unauthorized'))
    notifyServerError(path, response.status, problem)
    throw new ApiError(response.status, problem?.detail || problem?.title || `Error HTTP ${response.status}`, problem)
  }
  return response.text()
}

export async function apiDownload(path: string): Promise<{ blob: Blob; filename: string }> {
  const token = getStoredToken()
  const headers = new Headers({ 'Accept-Language': getStoredLocale() })
  if (token) headers.set('Authorization', `Bearer ${token}`)
  const response = await fetch(apiUrl(path), { headers })
  if (!response.ok) {
    const problem = await readProblem(response)
    if (response.status === 401 && token && getStoredToken() === token) window.dispatchEvent(new Event('pera:unauthorized'))
    notifyServerError(path, response.status, problem)
    throw new ApiError(response.status, problem?.detail || problem?.title || `Error HTTP ${response.status}`, problem)
  }
  const disposition = response.headers.get('Content-Disposition') ?? ''
  const filename = /filename="?([^";]+)"?/i.exec(disposition)?.[1] ?? 'download'
  return { blob: await response.blob(), filename }
}

/** Un error interno del servidor se avisa a soporte (lo recoge lib/errorReport.ts): la pantalla solo enseña el mensaje. */
function notifyServerError(path: string, status: number, problem?: ProblemDetail) {
  if (status < 500) return
  window.dispatchEvent(new CustomEvent('pera:server-error', { detail: {
    path, message: problem?.detail || problem?.title || `Error HTTP ${status}`, errorId: problem?.errorId, exception: problem?.exception,
  } }))
}

async function readProblem(response: Response): Promise<ProblemDetail | undefined> {
  try {
    return (await response.json()) as ProblemDetail
  } catch {
    return undefined
  }
}

export function errorMessage(error: unknown) {
  if (error instanceof ApiError) {
    const violations = error.problem?.violations
    if (violations && Object.keys(violations).length > 0) return Object.values(violations).join(' · ')
    return error.message
  }
  if (error instanceof Error) return error.message
  return translate(getStoredLanguage(), 'common.unexpectedError')
}
