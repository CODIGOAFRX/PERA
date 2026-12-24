import { afterEach, expect, it, vi } from 'vitest'
import { isNight } from './daylight'
import { applyStoredTheme, nextThemeMode, setThemeMode } from './theme'

const madrid: [number, number] = [40.4, -3.7]
afterEach(() => { vi.useRealTimers(); localStorage.clear() })

it('is night at six in winter but not in summer', () => {
  expect(isNight(new Date('2026-12-24T18:00:00+01:00'), madrid)).toBe(true)
  expect(isNight(new Date('2026-12-24T17:30:00+01:00'), madrid)).toBe(false)
  expect(isNight(new Date('2026-07-15T21:30:00+02:00'), madrid)).toBe(false)
  expect(isNight(new Date('2026-07-15T22:00:00+02:00'), madrid)).toBe(true)
  expect(isNight(new Date('2026-12-24T08:15:00+01:00'), madrid)).toBe(true)
  expect(isNight(new Date('2026-12-24T09:00:00+01:00'), madrid)).toBe(false)
})

it('follows the clock unless the user fixes a theme', () => {
  vi.useFakeTimers({ now: new Date('2026-12-24T23:30:00Z') })
  vi.spyOn(Intl.DateTimeFormat.prototype, 'resolvedOptions').mockReturnValue({ timeZone: 'Europe/Madrid' } as Intl.ResolvedDateTimeFormatOptions)
  localStorage.setItem('pera.theme', 'light') // Elección del botón anterior: ya no cuenta.
  applyStoredTheme()
  expect(document.documentElement.dataset.theme).toBe('dark')
  vi.setSystemTime(new Date('2026-12-25T12:00:00Z'))
  vi.advanceTimersByTime(60_000)
  expect(document.documentElement.dataset.theme).toBeUndefined()
  setThemeMode('dark')
  expect(document.documentElement.dataset.theme).toBe('dark')
  setThemeMode('auto')
  expect(document.documentElement.dataset.theme).toBeUndefined()
})

it('every press changes something and always returns to automatic', () => {
  expect(nextThemeMode('auto', 'dark')).toBe('light')
  expect(nextThemeMode('light', 'dark')).toBe('dark')
  expect(nextThemeMode('dark', 'dark')).toBe('auto')
})
