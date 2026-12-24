import { useSyncExternalStore } from 'react'
import { currentPlace, isNight } from './daylight'

// Tema claro u oscuro. Por defecto es automático: claro de día y oscuro de noche. Con el botón se
// puede fijar uno, y la elección se recuerda en este navegador.
export type Theme = 'light' | 'dark'
export type ThemeMode = 'auto' | Theme

const STORAGE_KEY = 'pera.theme.mode'
const listeners = new Set<() => void>()
let mode: ThemeMode = 'auto'
let started = false

export const automaticTheme = (now = new Date()): Theme => isNight(now, currentPlace(now)) ? 'dark' : 'light'

/** Pone el tema en <html> antes de pintar nada, para que no se vea un destello del otro tema. */
export function applyStoredTheme() {
  try {
    const stored = localStorage.getItem(STORAGE_KEY)
    mode = stored === 'dark' || stored === 'light' ? stored : 'auto'
  } catch {
    mode = 'auto'
  }
  refresh()
  if (started) return
  started = true
  // Anochece con la aplicación abierta, o el ordenador vuelve de estar suspendido.
  window.setInterval(refresh, 60_000)
  document.addEventListener('visibilitychange', refresh)
  window.addEventListener('focus', refresh)
}

function refresh() {
  const theme = mode === 'auto' ? automaticTheme() : mode
  const root = document.documentElement
  if (theme === 'dark') root.dataset.theme = 'dark'
  else delete root.dataset.theme
  document.querySelector('meta[name="theme-color"]')?.setAttribute('content', theme === 'dark' ? '#0b0b0c' : '#fafafa')
  listeners.forEach((listener) => listener())
}

export function setThemeMode(next: ThemeMode) {
  mode = next
  try {
    localStorage.setItem(STORAGE_KEY, next)
  } catch {
    // Sin almacenamiento (modo privado estricto): el cambio vale solo para esta visita.
  }
  refresh()
}

/** Automático → el contrario al de ahora → el otro → automático: así cada pulsación se nota. */
export function nextThemeMode(current: ThemeMode, automatic = automaticTheme()): ThemeMode {
  if (current === 'auto') return automatic === 'dark' ? 'light' : 'dark'
  return current === automatic ? 'auto' : automatic
}

function subscribe(listener: () => void) {
  listeners.add(listener)
  return () => { listeners.delete(listener) }
}

const themeNow = (): Theme => document.documentElement.dataset.theme === 'dark' ? 'dark' : 'light'

export function useTheme() {
  const theme = useSyncExternalStore(subscribe, themeNow, () => 'light' as Theme)
  const current = useSyncExternalStore(subscribe, () => mode, () => 'auto' as ThemeMode)
  return { theme, mode: current, cycle: () => setThemeMode(nextThemeMode(mode)) }
}
