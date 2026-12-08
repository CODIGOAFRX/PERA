import { ArrowRight, Boxes, FileText, Gauge, Plus, ReceiptText, Users } from 'lucide-react'
import { useEffect, useMemo, useRef, useState } from 'react'
import { useAuth } from '../auth/AuthContext'
import { EmptyState, LoadingState } from '../components/DataState'
import { PageHeader } from '../components/PageHeader'
import { StatusBadge } from '../components/StatusBadge'
import { apiFetch, errorMessage } from '../lib/api'
import { formatCurrency, formatDate } from '../lib/format'
import { documentStatusKey, documentTypeKey } from '../i18n/businessLabels'
import { useTranslation } from '../i18n/I18nProvider'
import type { AgendaEntry, CommercialDocument, Customer, DailyRevenuePoint, PageResponse, Product, SalesDashboardAnalytics, Supplier } from '../types/api'
import { Link } from '../routing/Router'
import { appRoutes, isRouteAllowed } from '../routing/routes'

interface DashboardData {
  customers?: PageResponse<Customer>
  suppliers?: PageResponse<Supplier>
  products?: PageResponse<Product>
  documents?: PageResponse<CommercialDocument>
  analytics?: SalesDashboardAnalytics
}

type Language = 'es' | 'en'

export function DashboardPage() {
  const { language, locale, t } = useTranslation()
  const { hasPermission, identity } = useAuth()
  const [data, setData] = useState<DashboardData | null>(null)
  const [agenda, setAgenda] = useState<AgendaEntry[] | null>(null)
  const [error, setError] = useState('')
  const roles = identity?.roles ?? []
  const canVisit = (path: string) => {
    const route = appRoutes.find((candidate) => candidate.path === path)
    return Boolean(route && isRouteAllowed(route, roles))
  }
  const canCustomers = hasPermission('customers:read') && canVisit('/clientes')
  const canSuppliers = hasPermission('suppliers:read') && canVisit('/proveedores')
  const canProducts = hasPermission('products:read') && canVisit('/catalogo')
  const canDocuments = hasPermission('documents:read') && canVisit('/ventas')
  const canAgenda = canVisit('/agenda')

  useEffect(() => {
    let active = true
    const next: DashboardData = {}
    const requests: Promise<unknown>[] = []
    if (canCustomers) requests.push(apiFetch<PageResponse<Customer>>('/api/v1/customers?size=1').then((value) => { next.customers = value }))
    if (canSuppliers) requests.push(apiFetch<PageResponse<Supplier>>('/api/v1/suppliers?size=1').then((value) => { next.suppliers = value }))
    if (canProducts) requests.push(apiFetch<PageResponse<Product>>('/api/v1/products?size=1').then((value) => { next.products = value }))
    if (canDocuments) {
      requests.push(apiFetch<PageResponse<CommercialDocument>>('/api/v1/documents?size=6&sort=issueDate,desc').then((value) => { next.documents = value }))
      requests.push(apiFetch<SalesDashboardAnalytics>('/api/v1/sales-dashboard?months=6').then((value) => { next.analytics = value }))
    }
    Promise.allSettled(requests).then((results) => {
      if (!active) return
      const failure = results.find((result): result is PromiseRejectedResult => result.status === 'rejected')
      setError(failure ? errorMessage(failure.reason) : '')
      setData(next)
    })
    return () => { active = false }
  }, [canCustomers, canDocuments, canProducts, canSuppliers])

  // La agenda de hoy es un añadido: si no se puede leer, el Inicio sigue sin ella y sin avisar de error.
  useEffect(() => {
    if (!canAgenda) return
    let active = true
    const today = isoDate(new Date())
    apiFetch<AgendaEntry[]>(`/api/v1/agenda-entries?${new URLSearchParams({ fromDate: today, toDate: today })}`)
      .then((entries) => { if (active) setAgenda(entries) })
      .catch(() => { if (active) setAgenda(null) })
    return () => { active = false }
  }, [canAgenda])

  const now = new Date()
  const today = new Intl.DateTimeFormat(locale, { weekday: 'long', day: 'numeric', month: 'long' }).format(now)
  const firstName = identity?.displayName?.split(' ')[0] ?? ''
  const analytics = data?.analytics
  const quickLinks = useMemo(() => [
    { to: '/clientes', icon: Users, title: t('dashboard.newCustomer'), count: data?.customers?.page.totalElements, countLabel: t('dashboard.customers') },
    { to: '/catalogo', icon: Boxes, title: t('dashboard.newProduct'), count: data?.products?.page.totalElements, countLabel: t('dashboard.products') },
    { to: '/presupuestos', icon: FileText, title: t('dashboard.createQuote') },
    { to: '/finanzas', icon: ReceiptText, title: t('dashboard.reviewCollections') },
    { to: '/operaciones', icon: Gauge, title: language === 'es' ? 'Gestionar operaciones' : 'Manage operations' },
  ].filter((link) => {
    const route = appRoutes.find((candidate) => candidate.path === link.to)
    return route && isRouteAllowed(route, identity?.roles ?? [])
  }), [data?.customers, data?.products, identity?.roles, language, t])

  return (
    <div className="page-stack dashboard">
      <PageHeader title={greeting(now, firstName, language)} description={capitalize(today)} actions={canDocuments ? <Link className="button button-primary" to="/ventas"><Plus size={16} strokeWidth={2} />{t('dashboard.newDocument')}</Link> : undefined} />
      {error && <div className="inline-error">{error}</div>}
      {!data ? <LoadingState label={t('dashboard.loading')} /> : <>
        {analytics && <>
          <MonthStrip analytics={analytics} locale={locale} language={language} />
          <section className="analytics-grid">
            <div className="panel revenue-chart-panel">
              <div className="panel-heading"><h2>{language === 'es' ? 'Facturación acumulada del mes' : 'Cumulative invoicing this month'}</h2><ChartLegend language={language} /></div>
              <RevenueTrendChart points={analytics.dailyRevenue} currency={analytics.currency} locale={locale} language={language} />
            </div>
            {canAgenda && agenda ? <TodayPanel agenda={agenda} language={language} /> : <MonthlyPanel analytics={analytics} locale={locale} language={language} />}
          </section>
        </>}

        <section className="dashboard-grid">
          {data.documents && <div className="panel recent-panel">
            <div className="panel-heading"><h2>{t('dashboard.recentDocuments')}</h2><Link to="/ventas" className="text-link">{t('dashboard.viewAll')}<ArrowRight size={14} /></Link></div>
            {data.documents.content.length === 0 ? <EmptyState title={t('dashboard.noDocuments')} description={t('dashboard.noDocumentsDescription')} action={<Link to="/ventas" className="button button-secondary">{t('dashboard.goToSales')}</Link>} /> :
              <div className="compact-list">{data.documents.content.map((document) => <div className="compact-row" key={document.id}>
                <span className="row-main"><strong>{document.number}</strong><small>{document.customerName}</small></span>
                <span className="row-date">{formatDate(document.issueDate, locale)}</span>
                <span className="row-type">{t(documentTypeKey[document.type])}</span>
                <StatusBadge tone={document.status === 'CONFIRMED' ? 'success' : document.status === 'CANCELLED' ? 'danger' : 'neutral'}>{t(documentStatusKey[document.status])}</StatusBadge>
                <strong className="row-amount">{formatCurrency(document.totalAmount, document.currency, locale)}</strong>
              </div>)}</div>}
          </div>}

          <aside className="dashboard-side">
            {analytics && canAgenda && agenda && <MonthlyPanel analytics={analytics} locale={locale} language={language} />}
            {!analytics && canAgenda && agenda && <TodayPanel agenda={agenda} language={language} />}
            {quickLinks.length > 0 && <div className="panel quick-panel">
              <div className="panel-heading"><h2>{t('dashboard.frequentTasks')}</h2></div>
              {quickLinks.map((link) => <QuickLink key={link.to} {...link} />)}
              {data.suppliers && <p className="quick-note">{t('dashboard.suppliersActive', { count: data.suppliers.page.totalElements })}</p>}
            </div>}
          </aside>
        </section>
      </>}
    </div>
  )
}

function TodayPanel({ agenda, language }: { agenda: AgendaEntry[]; language: Language }) {
  const es = language === 'es'
  return <div className="panel today-panel">
    <div className="panel-heading"><h2>{es ? 'Hoy' : 'Today'}</h2><Link to="/agenda" className="text-link">{es ? 'Agenda' : 'Agenda'}<ArrowRight size={14} /></Link></div>
    {agenda.length === 0
      ? <p className="today-empty">{es ? 'No hay citas para hoy.' : 'Nothing scheduled for today.'}</p>
      : <ul className="today-list">{[...agenda].sort((a, b) => (a.startTime ?? '99').localeCompare(b.startTime ?? '99')).slice(0, 6).map((entry) => <li key={entry.id} className={entry.status === 'PENDING' ? '' : 'today-closed'}>
        <time>{entry.startTime ? entry.startTime.slice(0, 5) : (es ? 'Día' : 'All day')}</time>
        <span><strong>{entry.title}</strong>{(entry.customerName || entry.assigneeName) && <small>{[entry.customerName, entry.assigneeName].filter(Boolean).join(' · ')}</small>}</span>
      </li>)}</ul>}
  </div>
}

function MonthlyPanel({ analytics, locale, language }: { analytics: SalesDashboardAnalytics; locale: string; language: Language }) {
  return <div className="panel monthly-chart-panel">
    <div className="panel-heading"><h2>{language === 'es' ? 'Últimos 6 meses' : 'Last 6 months'}</h2></div>
    <MonthlyRevenueChart analytics={analytics} locale={locale} language={language} />
  </div>
}

/** Las cuatro cifras del mes. Cada una lleva debajo su prueba: cómo ha llegado hasta ahí. */
function MonthStrip({ analytics, locale, language }: { analytics: SalesDashboardAnalytics; locale: string; language: Language }) {
  const es = language === 'es'
  const current = Number(analytics.currentMonthTotal)
  const previousToDate = Number(analytics.previousMonthToDate)
  const expected = Number(analytics.expectedByToday)
  const change = previousToDate !== 0 ? ((current - previousToDate) / previousToDate) * 100 : null
  const hasBaseline = expected > 0
  const performance = Number(analytics.performancePercentage)
  const onPace = !hasBaseline || Number(analytics.varianceAmount) >= 0
  const money = (value: number) => formatCurrency(value, analytics.currency, locale)
  const elapsed = Number(analytics.monthProgressPercentage).toLocaleString(locale, { maximumFractionDigits: 0 })
  // Los datos pueden ser de otro mes (la demo es una instantánea): las etiquetas dicen de cuál.
  const month = new Intl.DateTimeFormat(locale, { month: 'long' }).format(new Date(`${analytics.asOfDate}T12:00:00`))
  const asOf = new Intl.DateTimeFormat(locale, { day: 'numeric', month: 'long' }).format(new Date(`${analytics.asOfDate}T12:00:00`))
  return (
    <section className="kpi-strip" aria-label={es ? 'Cifras del mes' : 'This month in figures'}>
      <article className="kpi">
        <h2 className="kpi-label">{es ? `Facturado en ${month}` : `Invoiced in ${month}`}</h2>
        <strong className="kpi-value">{money(current)}</strong>
        <Sparkline points={analytics.dailyRevenue} series="current" label={es ? 'Evolución del mes' : 'Month so far'} />
        <p className="kpi-detail">{es ? `Hasta el ${formatDate(analytics.asOfDate, locale)}` : `Through ${formatDate(analytics.asOfDate, locale)}`}</p>
      </article>
      <article className="kpi">
        <h2 className="kpi-label">{es ? 'Frente al mismo día' : 'Versus the same day'}</h2>
        <strong className={`kpi-value ${change === null ? '' : change >= 0 ? 'positive' : 'negative'}`}>{change === null ? '—' : `${change >= 0 ? '+' : '−'}${Math.abs(change).toLocaleString(locale, { maximumFractionDigits: 1 })} %`}</strong>
        <Sparkline points={analytics.dailyRevenue} series="both" label={es ? 'Este mes frente al anterior' : 'This month against the previous one'} />
        <p className="kpi-detail">{es ? `${money(previousToDate)} el mes anterior` : `${money(previousToDate)} last month`}</p>
      </article>
      <article className="kpi">
        <h2 className="kpi-label">{es ? `Esperado a ${asOf}` : `Expected by ${asOf}`}</h2>
        <strong className="kpi-value">{money(expected)}</strong>
        <Sparkline points={analytics.dailyRevenue} series="previous" label={es ? 'Lo que llevaba el mes anterior, día a día' : 'Last month, day by day'} />
        <p className="kpi-detail">{es ? 'Lo que llevaba el mes anterior a estas alturas' : 'What last month had by this day'}</p>
      </article>
      <article className="kpi">
        <h2 className="kpi-label">{!hasBaseline ? (es ? 'Sin mes anterior' : 'No previous month') : onPace ? (es ? 'Mes en buen ritmo' : 'Month on track') : (es ? 'Mes por debajo del ritmo' : 'Month below pace')}</h2>
        <strong className={`kpi-value ${hasBaseline ? (onPace ? 'positive' : 'negative') : ''}`}>{hasBaseline ? `${performance.toLocaleString(locale, { maximumFractionDigits: 0 })} %` : '—'}</strong>
        {hasBaseline ? <PaceMeter value={performance} target={100} label={es ? 'Facturado frente al ritmo esperado; la marca es el 100 %' : 'Invoiced against expected pace; the mark is 100%'} /> : <div className="kpi-proof" />}
        <p className="kpi-detail">{hasBaseline
          ? (es ? `${onPace ? '+' : '−'}${money(Math.abs(Number(analytics.varianceAmount)))} · ${elapsed} % del mes` : `${onPace ? '+' : '−'}${money(Math.abs(Number(analytics.varianceAmount)))} · ${elapsed}% of month`)
          : (es ? `${elapsed} % del mes transcurrido` : `${elapsed}% of month elapsed`)}</p>
      </article>
    </section>
  )
}

function Sparkline({ points, series, label }: { points: DailyRevenuePoint[]; series: 'current' | 'previous' | 'both'; label: string }) {
  const withPrevious = series !== 'current'
  const withCurrent = series !== 'previous'
  const width = 200; const height = 36
  const values = points.flatMap((point) => [withCurrent ? point.currentCumulative : null, withPrevious ? point.previousCumulative : null]).filter((value): value is number => value !== null).map(Number)
  const maximum = Math.max(...values, 1)
  const x = (day: number) => ((day - 1) / Math.max(1, points.length - 1)) * width
  const y = (value: number) => 2 + (1 - value / maximum) * (height - 4)
  const line = (selector: (point: DailyRevenuePoint) => number | null) => points.filter((point) => selector(point) !== null).map((point, index) => `${index === 0 ? 'M' : 'L'}${x(point.day).toFixed(1)},${y(Number(selector(point))).toFixed(1)}`).join(' ')
  return <svg className="kpi-proof" viewBox={`0 0 ${width} ${height}`} preserveAspectRatio="none" role="img" aria-label={label}>
    {withPrevious && <path d={line((point) => point.previousCumulative)} className={withCurrent ? 'spark-previous' : 'spark-current'} />}
    {withCurrent && <path d={line((point) => point.currentCumulative)} className="spark-current" />}
  </svg>
}

function PaceMeter({ value, target, label }: { value: number; target: number; label: string }) {
  const scale = Math.max(value, target, 1)
  return <div className="kpi-proof kpi-meter" role="img" aria-label={label}>
    <span className="kpi-meter-track"><span className="kpi-meter-fill" style={{ width: `${Math.min(100, (value / scale) * 100)}%` }} /><span className="kpi-meter-target" style={{ left: `${Math.min(100, (target / scale) * 100)}%` }}><small>100 %</small></span></span>
  </div>
}

function ChartLegend({ language }: { language: Language }) {
  return <div className="chart-legend"><span className="current">{language === 'es' ? 'Este mes' : 'This month'}</span><span className="previous">{language === 'es' ? 'Mes anterior' : 'Previous month'}</span></div>
}

function RevenueTrendChart({ points, currency, locale, language }: { points: DailyRevenuePoint[]; currency: string; locale: string; language: Language }) {
  // El dibujo se hace al ancho real del hueco: así el texto de los ejes mide lo mismo en escritorio y en móvil.
  const wrapRef = useRef<HTMLDivElement>(null)
  const [measured, setMeasured] = useState(760)
  useEffect(() => {
    const element = wrapRef.current
    if (!element || typeof ResizeObserver === 'undefined') return
    const observer = new ResizeObserver(([entry]) => setMeasured(Math.round(entry.contentRect.width)))
    observer.observe(element)
    return () => observer.disconnect()
  }, [])
  const width = Math.max(300, measured); const height = width < 560 ? 220 : 260; const left = 56; const right = 12; const top = 14; const bottom = 30
  const values = points.flatMap((point) => [point.currentCumulative, point.previousCumulative]).filter((value): value is number => value !== null).map(Number)
  const maximum = Math.max(...values, 1)
  const x = (day: number) => left + ((day - 1) / Math.max(1, points.length - 1)) * (width - left - right)
  const y = (value: number) => top + (1 - value / maximum) * (height - top - bottom)
  const path = (selector: (point: DailyRevenuePoint) => number | null) => points.filter((point) => selector(point) !== null).map((point, index) => `${index === 0 ? 'M' : 'L'}${x(point.day).toFixed(1)},${y(Number(selector(point))).toFixed(1)}`).join(' ')
  const currentPoints = points.filter((point) => point.currentCumulative !== null)
  const lastPoint = currentPoints.at(-1)
  const currentPath = path((point) => point.currentCumulative)
  const previousPath = path((point) => point.previousCumulative)
  const areaPath = currentPoints.length ? `${currentPath} L${x(currentPoints.at(-1)!.day).toFixed(1)},${height - bottom} L${x(currentPoints[0].day).toFixed(1)},${height - bottom} Z` : ''
  const yTicks = [0, .5, 1]
  return <div className="chart-wrap" ref={wrapRef}><svg className="revenue-line-chart" viewBox={`0 0 ${width} ${height}`} role="img" aria-label={language === 'es' ? 'Facturación acumulada de este mes frente al anterior' : 'Cumulative invoicing this month against the previous one'}>
    {yTicks.map((tick) => <g key={tick}><line x1={left} x2={width - right} y1={y(maximum * tick)} y2={y(maximum * tick)} className="chart-grid-line" /><text x={left - 10} y={y(maximum * tick) + 4} textAnchor="end">{compactAmount(maximum * tick, currency, locale)}</text></g>)}
    {[1, Math.ceil(points.length / 2), points.length].map((day) => <text key={day} x={x(day)} y={height - 8} textAnchor={day === 1 ? 'start' : day === points.length ? 'end' : 'middle'}>{language === 'es' ? `Día ${day}` : `Day ${day}`}</text>)}
    {areaPath && <path d={areaPath} className="chart-area" />}
    <path d={previousPath} className="previous-line" />
    <path d={currentPath} className="current-line" />
    {lastPoint && <circle cx={x(lastPoint.day)} cy={y(Number(lastPoint.currentCumulative))} r="3.5" className="current-point"><title>{`${language === 'es' ? 'Día' : 'Day'} ${lastPoint.day}: ${formatCurrency(lastPoint.currentCumulative ?? 0, currency, locale)}`}</title></circle>}
  </svg></div>
}

function MonthlyRevenueChart({ analytics, locale, language }: { analytics: SalesDashboardAnalytics; locale: string; language: Language }) {
  const maximum = Math.max(...analytics.monthlyRevenue.map((point) => Number(point.total)), 1)
  return <div className="monthly-bars">{analytics.monthlyRevenue.map((point, index) => {
    const total = Number(point.total); const current = index === analytics.monthlyRevenue.length - 1
    const month = new Intl.DateTimeFormat(locale, { month: 'short' }).format(new Date(`${point.month}T12:00:00`)).replace('.', '')
    return <div className={current ? 'monthly-bar current' : 'monthly-bar'} key={point.month}><span className="bar-value">{compactAmount(total, analytics.currency, locale)}</span><div className="bar-track"><span style={{ height: `${Math.max(total > 0 ? 3 : 0, (total / maximum) * 100)}%` }} title={`${month}: ${formatCurrency(total, analytics.currency, locale)}`} /></div><strong>{month}</strong></div>
  })}<p>{language === 'es' ? 'El mes actual, hasta hoy.' : 'Current month, through today.'}</p></div>
}

function compactAmount(value: number, currency: string, locale: string) {
  return new Intl.NumberFormat(locale, { style: 'currency', currency, notation: 'compact', maximumFractionDigits: 1 }).format(value)
}

function QuickLink({ to, icon: Icon, title, count, countLabel }: { to: string; icon: typeof Users; title: string; count?: number; countLabel?: string }) {
  return <Link to={to} className="quick-link"><Icon size={16} strokeWidth={1.8} aria-hidden="true" /><strong>{title}</strong>{count !== undefined ? <small>{count.toLocaleString()} {countLabel?.toLowerCase()}</small> : <ArrowRight size={14} aria-hidden="true" />}</Link>
}

function greeting(now: Date, name: string, language: Language) {
  const hour = now.getHours()
  const base = language === 'es'
    ? hour < 14 ? 'Buenos días' : hour < 21 ? 'Buenas tardes' : 'Buenas noches'
    : hour < 12 ? 'Good morning' : hour < 18 ? 'Good afternoon' : 'Good evening'
  return name ? `${base}, ${name}` : base
}

function capitalize(text: string) {
  return text.charAt(0).toUpperCase() + text.slice(1)
}

function isoDate(date: Date) {
  return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`
}
