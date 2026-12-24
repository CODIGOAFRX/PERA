import { Moon, Sun, SunMoon } from 'lucide-react'
import { useTranslation } from '../i18n/I18nProvider'
import { nextThemeMode, useTheme, type ThemeMode } from '../lib/theme'

/** Tema automático según el día y la noche, o fijo en claro u oscuro. */
export function ThemeToggle({ className = '' }: { className?: string }) {
  const { mode, cycle } = useTheme()
  const { language } = useTranslation()
  const names: Record<ThemeMode, string> = language === 'es'
    ? { auto: 'automático', light: 'claro', dark: 'oscuro' } : { auto: 'automatic', light: 'light', dark: 'dark' }
  const label = language === 'es' ? `Tema ${names[mode]}. Pasar a ${names[nextThemeMode(mode)]}` : `Theme: ${names[mode]}. Switch to ${names[nextThemeMode(mode)]}`
  const Icon = mode === 'auto' ? SunMoon : mode === 'dark' ? Moon : Sun
  return (
    <button type="button" className={`icon-button theme-toggle ${className}`} onClick={cycle} aria-label={label} title={label}>
      <Icon size={17} strokeWidth={1.8} aria-hidden="true" />
    </button>
  )
}
