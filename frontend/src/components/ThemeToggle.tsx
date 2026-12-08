import { Moon, Sun } from 'lucide-react'
import { useTranslation } from '../i18n/I18nProvider'
import { useTheme } from '../lib/theme'

/** Botón para pasar del tema claro al oscuro y volver. */
export function ThemeToggle({ className = '' }: { className?: string }) {
  const { theme, toggle } = useTheme()
  const { language } = useTranslation()
  const dark = theme === 'dark'
  const label = language === 'es' ? (dark ? 'Pasar a tema claro' : 'Pasar a tema oscuro') : (dark ? 'Switch to light theme' : 'Switch to dark theme')
  return (
    <button type="button" className={`icon-button theme-toggle ${className}`} onClick={toggle} aria-label={label} title={label}>
      {dark ? <Sun size={17} strokeWidth={1.8} aria-hidden="true" /> : <Moon size={17} strokeWidth={1.8} aria-hidden="true" />}
    </button>
  )
}
