import { SecurityButton } from './SecurityPanel'
import { FlaskConical, LogOut, Menu, PanelLeftClose, PanelLeftOpen, Search, X } from 'lucide-react'
import { DEMO_EXIT_URL, DEMO_MODE } from '../lib/demo'
import { useEffect, useMemo, useState, type CSSProperties, type KeyboardEvent, type PointerEvent, type ReactNode } from 'react'
import { useAuth } from '../auth/AuthContext'
import { useTranslation } from '../i18n/I18nProvider'
import { apiFetch } from '../lib/api'
import { Link, useRouter } from '../routing/Router'
import { appRoutes, isRouteActive, isRouteAllowed, type NavigationGroup } from '../routing/routes'
import { GlobalSearch } from './GlobalSearch'
import { LanguageSelector } from './LanguageSelector'
import { PearLogo } from './PearBrandMark'
import { ThemeToggle } from './ThemeToggle'

const SIDEBAR_WIDTH_KEY = 'pera.sidebar.width'
const DEFAULT_WIDTH = 244
const MIN_VISIBLE_WIDTH = 104
const HIDE_THRESHOLD = 88
const COMPACT_THRESHOLD = 184
const MAX_WIDTH = 360

function readSidebarWidth() {
  const raw = localStorage.getItem(SIDEBAR_WIDTH_KEY)
  // Sin nada guardado (primera visita), Number(null) daría 0 y la barra arrancaría oculta.
  if (raw === null) return DEFAULT_WIDTH
  const stored = Number(raw)
  return stored === 0 || (stored >= MIN_VISIBLE_WIDTH && stored <= MAX_WIDTH) ? stored : DEFAULT_WIDTH
}

function normalizeWidth(value: number) {
  if (value < HIDE_THRESHOLD) return 0
  return Math.min(MAX_WIDTH, Math.max(MIN_VISIBLE_WIDTH, value))
}

export function AppShell({ children }: { children: ReactNode }) {
  const { company, identity, logout } = useAuth()
  const { path } = useRouter()
  const { language, t } = useTranslation()
  const [mobileOpen, setMobileOpen] = useState(false)
  const [sidebarWidth, setSidebarWidth] = useState(readSidebarWidth)
  const [resizing, setResizing] = useState(false)
  const [accountingPending, setAccountingPending] = useState(0)
  const compact = sidebarWidth > 0 && sidebarWidth < COMPACT_THRESHOLD
  const visibleRoutes = useMemo(() => appRoutes.filter((route) => isRouteAllowed(route, identity?.roles ?? [])), [identity?.roles])
  const navigationGroups = visibleRoutes.reduce<Array<{ id: NavigationGroup; labelKey: typeof appRoutes[number]['navigation']['groupLabelKey']; routes: typeof appRoutes }>>((groups, route) => {
    const existing = groups.find((group) => group.id === route.navigation.group)
    if (existing) existing.routes.push(route)
    else groups.push({ id: route.navigation.group, labelKey: route.navigation.groupLabelKey, routes: [route] })
    return groups
  }, [])

  useEffect(() => localStorage.setItem(SIDEBAR_WIDTH_KEY, String(sidebarWidth)), [sidebarWidth])

  useEffect(() => {
    if (!mobileOpen) return
    const onKeyDown = (event: globalThis.KeyboardEvent) => { if (event.key === 'Escape') setMobileOpen(false) }
    window.addEventListener('keydown', onKeyDown)
    return () => window.removeEventListener('keydown', onKeyDown)
  }, [mobileOpen])

  useEffect(() => {
    if (!identity?.permissions.includes('accounting:read')) { setAccountingPending(0); return }
    let active = true
    const refreshAccounting = () => apiFetch<{ pending: number }>('/api/v1/accounting/inbox/count')
      .then((response) => { if (active) setAccountingPending(response.pending) })
      .catch(() => undefined)
    void refreshAccounting()
    const timer = window.setInterval(refreshAccounting, 30_000)
    window.addEventListener('pera:accounting-updated', refreshAccounting)
    return () => { active = false; window.clearInterval(timer); window.removeEventListener('pera:accounting-updated', refreshAccounting) }
  }, [identity?.permissions])

  const resize = (event: PointerEvent<HTMLButtonElement>) => {
    if (resizing) setSidebarWidth(normalizeWidth(event.clientX))
  }
  const stopResize = (event: PointerEvent<HTMLButtonElement>) => {
    if (!resizing) return
    event.currentTarget.releasePointerCapture(event.pointerId)
    setResizing(false)
  }
  const startResize = (event: PointerEvent<HTMLButtonElement>) => {
    event.currentTarget.setPointerCapture(event.pointerId)
    setResizing(true)
  }
  const resizeWithKeyboard = (event: KeyboardEvent<HTMLButtonElement>) => {
    if (event.key === 'ArrowLeft') {
      event.preventDefault()
      setSidebarWidth((width) => width <= MIN_VISIBLE_WIDTH ? 0 : normalizeWidth(width - 12))
    } else if (event.key === 'ArrowRight') {
      event.preventDefault()
      setSidebarWidth((width) => normalizeWidth((width || MIN_VISIBLE_WIDTH) + 12))
    } else if (event.key === 'Home') {
      event.preventDefault(); setSidebarWidth(0)
    } else if (event.key === 'End') {
      event.preventDefault(); setSidebarWidth(MAX_WIDTH)
    }
  }

  const shellStyle = { '--sidebar-width': `${sidebarWidth}px` } as CSSProperties
  const role = identity?.roles[0] ?? ''
  const activeRoute = visibleRoutes.find((route) => isRouteActive(route, path))
  const openSearch = () => window.dispatchEvent(new Event('pera:open-search'))

  return (
    <div className={`${resizing ? 'app-shell resizing' : 'app-shell'} ${compact ? 'sidebar-compact' : ''}`} style={shellStyle}>
      <a className="skip-link" href="#main-content" onClick={(event) => { event.preventDefault(); document.getElementById('main-content')?.focus() }}>{t('nav.skipToContent')}</a>
      <aside id="app-sidebar" className={`sidebar ${sidebarWidth === 0 ? 'sidebar-hidden' : ''} ${mobileOpen ? 'sidebar-open' : ''}`}>
        <div className="brand">
          <PearLogo className="brand-wordmark" />
          <button type="button" className="icon-button sidebar-collapse" onClick={() => setSidebarWidth(0)} aria-label={t('nav.collapseSidebar')} title={t('nav.collapseSidebar')}><PanelLeftClose size={17} strokeWidth={1.8} aria-hidden="true" /></button>
          <button type="button" className="icon-button sidebar-close" onClick={() => setMobileOpen(false)} aria-label={t('nav.closeMenu')}><X size={18} aria-hidden="true" /></button>
        </div>
        <div className="company-chip">
          <span className="company-avatar">{company?.code?.slice(0, 2) || 'PE'}</span>
          <span className="company-copy"><small>{t('nav.activeCompany')}</small><strong>{company?.name || 'PERA ERP'}</strong></span>
        </div>
        <nav className="main-nav" aria-label={t('nav.main')}>
          {navigationGroups.map((group) => <div className="nav-group" key={group.id}>
            <span className="nav-label">{t(group.labelKey)}</span>
            {group.routes.map((route) => {
              const Icon = route.navigation.icon
              return <Link key={route.id} to={route.path} title={compact ? t(route.navigation.labelKey) : undefined} onClick={() => setMobileOpen(false)} className={isRouteActive(route, path) ? 'nav-link active' : 'nav-link'} aria-current={isRouteActive(route, path) ? 'page' : undefined}>
                <Icon size={17} strokeWidth={1.8} aria-hidden="true" /><span>{t(route.navigation.labelKey)}</span>
                {route.id === 'accounting' && accountingPending > 0 && <b className="nav-notification" aria-label={language === 'es' ? `${accountingPending} pendientes` : `${accountingPending} pending`}>{accountingPending > 99 ? '99+' : accountingPending}</b>}
              </Link>
            })}
          </div>)}
        </nav>
        <div className="sidebar-footer">
          <div className="user-chip" title={`${identity?.displayName ?? ''} · ${roleLabel(role, language)}`}>
            <span>{identity?.displayName?.slice(0, 2).toUpperCase() || 'US'}</span>
            <div><strong>{identity?.displayName}</strong><small>{roleLabel(role, language)}</small></div>
          </div>
          {!DEMO_MODE && <SecurityButton />}
          <LanguageSelector compact={compact} />
          <div className="sidebar-version"><span>PERA ERP <small>v{__APP_VERSION__.split('.').slice(0, 2).join('.')}</small></span></div>
          {DEMO_MODE
            // En la demo no se cierra sesión (se volvería a entrar como visitante): se vuelve al proyecto.
            ? <a className="nav-link logout-link" href={DEMO_EXIT_URL} title={compact ? t('demo.exit') : undefined}><LogOut size={17} strokeWidth={1.8} aria-hidden="true" /><span>{t('demo.exit')}</span></a>
            : <button type="button" className="nav-link logout-link" onClick={logout} title={compact ? t('nav.logout') : undefined}><LogOut size={17} strokeWidth={1.8} aria-hidden="true" /><span>{t('nav.logout')}</span></button>}
        </div>
        <button type="button" className="sidebar-resizer" role="separator" aria-label={t('nav.resizeSidebar')} aria-orientation="vertical" aria-valuemin={MIN_VISIBLE_WIDTH} aria-valuemax={MAX_WIDTH} aria-valuenow={sidebarWidth || MIN_VISIBLE_WIDTH} onPointerDown={startResize} onPointerMove={resize} onPointerUp={stopResize} onPointerCancel={stopResize} onDoubleClick={() => setSidebarWidth(DEFAULT_WIDTH)} onKeyDown={resizeWithKeyboard} />
      </aside>
      {sidebarWidth === 0 && <button type="button" className="sidebar-reveal" onClick={() => setSidebarWidth(DEFAULT_WIDTH)} aria-label={t('nav.expandSidebar')} title={t('nav.expandSidebar')}><PanelLeftOpen size={19} aria-hidden="true" /></button>}
      {mobileOpen && <button className="sidebar-scrim" type="button" aria-label={t('nav.closeMenu')} onClick={() => setMobileOpen(false)} />}
      <GlobalSearch />
      <div className="content-shell">
        {DEMO_MODE && <div className="demo-banner" role="note"><FlaskConical size={15} aria-hidden="true" /><span>{t('demo.banner')}</span><a href={DEMO_EXIT_URL}>{t('demo.back')}</a></div>}
        <div className="app-sheet">
          <header className="app-topbar">
            <button type="button" className="icon-button topbar-menu" onClick={() => setMobileOpen(true)} aria-label={t('nav.openMenu')} aria-expanded={mobileOpen} aria-controls="app-sidebar"><Menu size={18} aria-hidden="true" /></button>
            <p className="topbar-trail">{activeRoute ? <><span>{t(activeRoute.navigation.groupLabelKey)}</span><strong>{t(activeRoute.navigation.labelKey)}</strong></> : <strong>PERA</strong>}</p>
            <button type="button" className="global-search-trigger" onClick={openSearch} title={language === 'es' ? 'Buscar en PERA (Ctrl+K)' : 'Search PERA (Ctrl+K)'}>
              <Search size={16} strokeWidth={1.8} aria-hidden="true" /><span>{language === 'es' ? 'Buscar pantallas, clientes, documentos…' : 'Search screens, customers, documents…'}</span><kbd>Ctrl K</kbd>
            </button>
            <ThemeToggle />
          </header>
          <main id="main-content" className="app-main" tabIndex={-1}>{children}</main>
        </div>
      </div>
    </div>
  )
}

function roleLabel(role: string, language: 'es' | 'en') {
  const labels: Record<string, [string, string]> = {
    OWNER: ['Propietario', 'Owner'], ADMIN: ['Administrador', 'Administrator'], ECONOMY: ['Economía', 'Economy'],
    LOGISTICS: ['Logística', 'Logistics'], CATALOG: ['Catálogo', 'Catalogue'],
    CASHIER: ['Caja', 'Cashier'], WAREHOUSE: ['Almacén', 'Warehouse'],
  }
  return labels[role]?.[language === 'es' ? 0 : 1] ?? role
}
