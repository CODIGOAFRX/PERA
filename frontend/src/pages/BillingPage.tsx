import { CalendarClock, FileStack, Pencil, Plus, ReceiptText, Users } from 'lucide-react'
import { useEffect, useMemo, useState, type FormEvent } from 'react'
import { useAuth } from '../auth/AuthContext'
import { useConfirm } from '../components/ConfirmDialog'
import { EmptyState, LoadingState } from '../components/DataState'
import { Field, FormActions, FormErrors, useFormErrors } from '../components/Form'
import { useBank } from '../components/InvoiceWorkflow'
import { Modal } from '../components/Modal'
import { PageHeader } from '../components/PageHeader'
import { Pagination } from '../components/Pagination'
import { StatusBadge } from '../components/StatusBadge'
import { TableCaption } from '../components/TableCaption'
import { TableToolbar } from '../components/TableToolbar'
import { useToast } from '../components/Toast'
import { useDebouncedValue } from '../hooks/useDebouncedValue'
import { useTranslation } from '../i18n/I18nProvider'
import { apiFetch, errorMessage } from '../lib/api'
import { localIsoDate } from '../lib/date'
import { formatCurrency, formatDate } from '../lib/format'
import { prepareCollections } from '../lib/collections'
import type { CommercialDocument, Customer, PageResponse } from '../types/api'

type Grouping = 'CUSTOMER' | 'REFERENCE' | 'DOCUMENT'
interface Calendar { id: string; name: string; weekDays: number[]; monthDays: number[]; active: boolean }
interface Rule { customerId: string; calendarId: string | null; grouping: Grouping }
interface Pending { calendarId: string | null; name: string | null; through: string | null; dueNotes: number; pendingNotes: number }
interface Group {
  customerId: string; customerCode: string; customerName: string; currency: string; invoiceDate: string; series: string
  netAmount: number; taxAmount: number; totalAmount: number
  notes: { id: string; number: string; issueDate: string; reference: string | null; total: number }[]
  warnings: ('ZERO_TOTAL' | 'MISSING_TAX_ID' | 'SIMPLIFIED_SERIES' | 'LATE')[]
}
interface Outcome { issued: CommercialDocument[]; failed: { group: Group; message: string }[] }

const groupings: Record<Grouping, [string, string]> = {
  CUSTOMER: ['Todo en una factura', 'All in one invoice'],
  REFERENCE: ['Una factura por referencia', 'One invoice per reference'],
  DOCUMENT: ['Una factura por albarán', 'One invoice per delivery note'],
}
const week: [string, string][] = [['Lunes', 'Monday'], ['Martes', 'Tuesday'], ['Miércoles', 'Wednesday'], ['Jueves', 'Thursday'], ['Viernes', 'Friday'], ['Sábado', 'Saturday'], ['Domingo', 'Sunday']]
const NONE = 'none'
const keyOf = (group: Group) => group.notes[0].id

/** Facturación automática: propone las facturas de los albaranes pendientes según el calendario de cada cliente. */
export function BillingPage() {
  const { language } = useTranslation()
  const c = (es: string, en: string) => language === 'es' ? es : en
  const [tab, setTab] = useState<'issue' | 'calendars' | 'customers'>('issue')
  return <div className="page-stack billing-page">
    <PageHeader eyebrow={c('Ventas', 'Sales')} title={c('Facturación automática', 'Automatic invoicing')} description={c('Factura de una vez los albaranes pendientes, según el calendario y la agrupación de cada cliente.', 'Invoice pending delivery notes in one go, following each customer’s calendar and grouping.')} icon={FileStack} />
    <nav className="workspace-tabs" aria-label={c('Áreas de facturación', 'Invoicing areas')}>
      <button type="button" className={tab === 'issue' ? 'active' : ''} onClick={() => setTab('issue')}><ReceiptText size={15} />{c('Facturar', 'Invoice')}</button>
      <button type="button" className={tab === 'calendars' ? 'active' : ''} onClick={() => setTab('calendars')}><CalendarClock size={15} />{c('Calendarios', 'Calendars')}</button>
      <button type="button" className={tab === 'customers' ? 'active' : ''} onClick={() => setTab('customers')}><Users size={15} />{c('Clientes', 'Customers')}</button>
    </nav>
    {tab === 'issue' ? <IssueTab /> : tab === 'calendars' ? <CalendarsTab /> : <CustomersTab />}
  </div>
}

function IssueTab() {
  const { language, locale } = useTranslation()
  const c = (es: string, en: string) => language === 'es' ? es : en
  const canWrite = useAuth().hasPermission('documents:write')
  const confirm = useConfirm()
  const [pending, setPending] = useState<Pending[] | null>(null)
  const [chosen, setChosen] = useState<string[]>([])
  const [form, setForm] = useState({ invoiceDate: localIsoDate(), through: '', grouping: '', minimum: '' })
  const [groups, setGroups] = useState<Group[] | null>(null)
  const [excluded, setExcluded] = useState<string[]>([])
  const [error, setError] = useState('')
  const [loading, setLoading] = useState(false)
  const [progress, setProgress] = useState<number | null>(null)
  const [outcome, setOutcome] = useState<Outcome | null>(null)
  const [refresh, setRefresh] = useState(0)
  const { bankId, control, waiting } = useBank(!!groups?.length, form.invoiceDate)

  useEffect(() => {
    let active = true
    apiFetch<Pending[]>('/api/v1/billing/pending').then((rows) => {
      if (!active) return
      setPending(rows)
      setChosen(rows.filter((row) => row.dueNotes > 0).map((row) => row.calendarId ?? NONE))
    }).catch((cause) => { if (active) { setPending([]); setError(errorMessage(cause)) } })
    return () => { active = false }
  }, [refresh])

  // Cambiar una condición invalida la propuesta: no se puede expedir algo distinto de lo que se ve.
  const change = (next: Partial<typeof form>) => { setForm((current) => ({ ...current, ...next })); if (next.minimum === undefined) setGroups(null) }
  const toggleCalendar = (id: string) => { setChosen((current) => current.includes(id) ? current.filter((item) => item !== id) : [...current, id]); setGroups(null) }

  const prepare = async () => {
    setLoading(true); setError(''); setOutcome(null)
    try {
      const result = await apiFetch<Group[]>('/api/v1/billing/preview', { method: 'POST', body: JSON.stringify({ calendarIds: chosen.filter((id) => id !== NONE), withoutCalendar: chosen.includes(NONE), through: form.through || null, grouping: form.grouping || null, invoiceDate: form.invoiceDate }) })
      // Una factura a cero o sin NIF se ve, pero la marca quien factura.
      setExcluded(result.filter((group) => group.warnings.some((item) => item !== 'LATE')).map(keyOf))
      setGroups(result)
    } catch (cause) { setGroups(null); setError(errorMessage(cause)) } finally { setLoading(false) }
  }

  // El mínimo se mira por cliente: varias facturas pequeñas del mismo cliente cuentan juntas.
  const visible = useMemo(() => {
    const minimum = Number(form.minimum) || 0
    const totals = new Map<string, number>()
    groups?.forEach((group) => totals.set(group.customerId, (totals.get(group.customerId) ?? 0) + group.netAmount))
    return (groups ?? []).filter((group) => (totals.get(group.customerId) ?? 0) >= minimum)
  }, [groups, form.minimum])
  const selected = visible.filter((group) => !excluded.includes(keyOf(group)))
  const totals = selected.reduce<Record<string, number>>((sum, group) => ({ ...sum, [group.currency]: (sum[group.currency] ?? 0) + group.totalAmount }), {})
  const totalText = Object.entries(totals).map(([currency, total]) => formatCurrency(total, currency, locale)).join(' + ')

  const issue = async () => {
    const batch = selected
    if (progress !== null || !(await confirm({ message: c(`Se van a expedir ${batch.length} ${batch.length === 1 ? 'factura' : 'facturas'} por ${totalText}. Una factura expedida no se puede deshacer, solo rectificar.`, `${batch.length} ${batch.length === 1 ? 'invoice' : 'invoices'} for ${totalText} will be issued. An issued invoice cannot be undone, only corrected.`) }))) return
    const result: Outcome = { issued: [], failed: [] }
    setError(''); setProgress(0)
    // De una en una: conserva el orden de los números y, si una falla, las demás siguen.
    for (const group of batch) {
      try {
        const invoice = await apiFetch<CommercialDocument>('/api/v1/billing/invoices', { method: 'POST', body: JSON.stringify({ documentIds: group.notes.map((note) => note.id), invoiceDate: form.invoiceDate, bankId: bankId || null }) })
        result.issued.push(invoice)
        await prepareCollections(invoice)
      } catch (cause) { result.failed.push({ group, message: errorMessage(cause) }) }
      setProgress(result.issued.length + result.failed.length)
    }
    setProgress(null); setOutcome(result); setGroups(null); setRefresh((value) => value + 1)
  }

  const warning = { ZERO_TOTAL: c('Importe cero', 'Zero amount'), MISSING_TAX_ID: c('Cliente sin NIF', 'Customer without tax ID'), SIMPLIFIED_SERIES: c('Serie de simplificadas', 'Simplified invoice series'), LATE: c('Fuera de plazo', 'Past the deadline') }
  if (!pending) return <LoadingState />
  return <>
    <section className="panel table-panel">
      <div className="table-scroll"><table>
        <TableCaption es="Albaranes pendientes por calendario" en="Pending delivery notes by calendar" />
        <thead><tr><th /><th>{c('Calendario', 'Calendar')}</th><th>{c('Último día de facturación', 'Last invoicing day')}</th><th className="align-right">{c('Toca facturar', 'Due')}</th><th className="align-right">{c('Albaranes pendientes', 'Pending notes')}</th></tr></thead>
        <tbody>{pending.map((row) => {
          const id = row.calendarId ?? NONE
          const name = row.name ?? c('Sin calendario', 'No calendar')
          return <tr key={id}>
            <td><input type="checkbox" aria-label={c(`Facturar ${name}`, `Invoice ${name}`)} checked={chosen.includes(id)} disabled={progress !== null} onChange={() => toggleCalendar(id)} /></td>
            <td><strong>{name}</strong></td>
            <td>{row.through ? formatDate(row.through, locale) : '—'}</td>
            <td className="align-right">{row.dueNotes > 0 ? <StatusBadge tone="warning">{row.dueNotes}</StatusBadge> : row.calendarId ? 0 : '—'}</td>
            <td className="align-right">{row.pendingNotes}</td>
          </tr>
        })}</tbody>
      </table></div>
      <div className="form-grid billing-options">
        <Field label={c('Fecha de las facturas', 'Invoice date')} htmlFor="billing-date" name="invoiceDate" required><input id="billing-date" type="date" max={localIsoDate()} value={form.invoiceDate} onChange={(event) => change({ invoiceDate: event.target.value })} /></Field>
        <Field label={c('Albaranes hasta', 'Notes until')} htmlFor="billing-through" name="through" hint={c('Vacío: hasta el último día de facturación de cada calendario.', 'Empty: until each calendar’s last invoicing day.')}><input id="billing-through" type="date" value={form.through} onChange={(event) => change({ through: event.target.value })} /></Field>
        <Field label={c('Agrupación', 'Grouping')} htmlFor="billing-grouping" name="grouping"><select id="billing-grouping" value={form.grouping} onChange={(event) => change({ grouping: event.target.value })}><option value="">{c('La de cada cliente', 'Each customer’s own')}</option>{(Object.keys(groupings) as Grouping[]).map((item) => <option key={item} value={item}>{c(...groupings[item])}</option>)}</select></Field>
        <Field label={c('Base mínima por cliente', 'Minimum net per customer')} htmlFor="billing-minimum" name="minimum"><input id="billing-minimum" type="number" min="0" step="0.01" value={form.minimum} onChange={(event) => change({ minimum: event.target.value })} /></Field>
      </div>
      {error && <div className="inline-error" role="alert">{error}</div>}
      <div className="modal-action-strip"><button type="button" className="button button-secondary" disabled={loading || progress !== null || !chosen.length || !form.invoiceDate} onClick={() => void prepare()}><FileStack size={17} />{loading ? c('Preparando…', 'Preparing…') : c('Preparar facturas', 'Prepare invoices')}</button></div>
    </section>

    {outcome && <section className="panel billing-outcome" role="status">
      <h2>{c(`${outcome.issued.length} ${outcome.issued.length === 1 ? 'factura expedida' : 'facturas expedidas'}`, `${outcome.issued.length} invoices issued`)}</h2>
      {outcome.issued.length > 0 && <p>{outcome.issued.map((invoice) => invoice.number).join(', ')}</p>}
      {outcome.failed.length > 0 && <><h3>{c('No se han podido expedir', 'Could not be issued')}</h3><ul>{outcome.failed.map(({ group, message }) => <li key={keyOf(group)}><strong>{group.customerName}</strong>: {message}</li>)}</ul></>}
    </section>}

    {groups && <section className="panel table-panel">
      {visible.length === 0 ? <EmptyState title={c('Nada que facturar', 'Nothing to invoice')} description={c('No hay albaranes confirmados pendientes con estas condiciones.', 'There are no confirmed pending delivery notes for these conditions.')} /> : <>
        <div className="table-scroll"><table>
          <TableCaption es="Facturas propuestas" en="Proposed invoices" />
          <thead><tr><th><input type="checkbox" aria-label={c('Seleccionar todas', 'Select all')} checked={selected.length === visible.length} onChange={(event) => setExcluded(event.target.checked ? [] : visible.map(keyOf))} /></th><th>{c('Cliente', 'Customer')}</th><th>{c('Albaranes', 'Delivery notes')}</th><th>{c('Serie', 'Series')}</th><th>{c('Avisos', 'Warnings')}</th><th className="align-right">{c('Base', 'Net')}</th><th className="align-right">Total</th></tr></thead>
          <tbody>{visible.map((group) => {
            const key = keyOf(group)
            const references = [...new Set(group.notes.map((note) => note.reference).filter(Boolean))]
            return <tr key={key}>
              <td><input type="checkbox" aria-label={c(`Seleccionar ${group.customerName}, ${group.notes[0].number}`, `Select ${group.customerName}, ${group.notes[0].number}`)} checked={!excluded.includes(key)} disabled={progress !== null} onChange={() => setExcluded((current) => current.includes(key) ? current.filter((item) => item !== key) : [...current, key])} /></td>
              <td><strong>{group.customerName}</strong><small>{group.customerCode}{references.length > 0 && ` · ${references.join(', ')}`}</small></td>
              <td className="billing-notes">{group.notes.length === 1 ? group.notes[0].number : <details><summary>{group.notes.length} {c('albaranes', 'delivery notes')}</summary><ul>{group.notes.map((note) => <li key={note.id}>{note.number} · {formatDate(note.issueDate, locale)} · {formatCurrency(note.total, group.currency, locale)}</li>)}</ul></details>}</td>
              <td>{group.series}</td>
              <td>{group.warnings.map((item) => <StatusBadge key={item} tone="warning">{warning[item]}</StatusBadge>)}</td>
              <td className="align-right">{formatCurrency(group.netAmount, group.currency, locale)}</td>
              <td className="align-right"><strong>{formatCurrency(group.totalAmount, group.currency, locale)}</strong></td>
            </tr>
          })}</tbody>
        </table></div>
        {visible.some((group) => group.warnings.includes('SIMPLIFIED_SERIES')) && <p className="billing-hint">{c('Serie de simplificadas: esa serie ya tiene facturas simplificadas este año y no admite completas. Crea otra serie de facturas en Configuración y márcala como principal.', 'Simplified invoice series: it already holds simplified invoices this year and cannot take full ones. Create another invoice series in Settings and mark it as main.')}</p>}
        {visible.some((group) => group.warnings.includes('LATE')) && <p className="billing-hint">{c('Fuera de plazo: a una empresa se le factura antes del día 16 del mes siguiente. Consulta con tu asesor si dudas.', 'Past the deadline: businesses must be invoiced before the 16th of the following month. Ask your adviser if in doubt.')}</p>}
        <div className="billing-options">{control}</div>
        {canWrite && <div className="modal-action-strip"><strong>{totalText}</strong><button type="button" className="button button-primary" disabled={!selected.length || waiting || progress !== null} onClick={() => void issue()}><ReceiptText size={17} />{progress !== null ? c(`Expidiendo ${progress} de ${selected.length}…`, `Issuing ${progress} of ${selected.length}…`) : c(`Expedir ${selected.length} ${selected.length === 1 ? 'factura' : 'facturas'}`, `Issue ${selected.length} ${selected.length === 1 ? 'invoice' : 'invoices'}`)}</button></div>}
      </>}
    </section>}
  </>
}

function CalendarsTab() {
  const { language } = useTranslation()
  const c = (es: string, en: string) => language === 'es' ? es : en
  const canWrite = useAuth().hasPermission('documents:write')
  const [calendars, setCalendars] = useState<Calendar[] | null>(null)
  const [editing, setEditing] = useState<Calendar | 'new' | null>(null)
  const [error, setError] = useState('')
  const [refresh, setRefresh] = useState(0)
  const { notify } = useToast()
  useEffect(() => {
    let active = true
    apiFetch<Calendar[]>('/api/v1/billing/calendars').then((rows) => { if (active) { setCalendars(rows); setError('') } })
      .catch((cause) => { if (active) { setCalendars([]); setError(errorMessage(cause)) } })
    return () => { active = false }
  }, [refresh])
  const days = (calendar: Calendar) => calendar.weekDays.length ? calendar.weekDays.map((day) => c(...week[day - 1])).join(', ')
    : c('Día ', 'Day ') + calendar.monthDays.map((day) => day === 31 ? c('31 (fin de mes)', '31 (end of month)') : day).join(', ')
  return <section className="panel table-panel">
    {canWrite && <div className="panel-heading table-toolbar"><button type="button" className="button button-primary" onClick={() => setEditing('new')}><Plus size={17} />{c('Nuevo calendario', 'New calendar')}</button></div>}
    {error && <div className="inline-error" role="alert">{error}</div>}
    {!calendars ? <LoadingState /> : calendars.length === 0 ? <EmptyState title={c('Sin calendarios', 'No calendars')} description={c('Crea, por ejemplo, «Fin de mes» o «Viernes» y asígnalo a tus clientes.', 'Create, for example, “End of month” or “Fridays” and assign it to your customers.')} />
      : <div className="table-scroll"><table><TableCaption es="Calendarios de facturación" en="Invoicing calendars" />
        <thead><tr><th>{c('Nombre', 'Name')}</th><th>{c('Factura', 'Invoices on')}</th><th>{c('Estado', 'Status')}</th><th /></tr></thead>
        <tbody>{calendars.map((calendar) => <tr key={calendar.id}><td><strong>{calendar.name}</strong></td><td>{days(calendar)}</td><td><StatusBadge tone={calendar.active ? 'success' : 'neutral'}>{calendar.active ? c('Activo', 'Active') : c('Inactivo', 'Inactive')}</StatusBadge></td><td className="align-right">{canWrite && <button type="button" className="icon-button" aria-label={c(`Editar ${calendar.name}`, `Edit ${calendar.name}`)} onClick={() => setEditing(calendar)}><Pencil size={16} /></button>}</td></tr>)}</tbody>
      </table></div>}
    <Modal open={editing !== null} title={editing === 'new' ? c('Nuevo calendario', 'New calendar') : c('Editar calendario', 'Edit calendar')} description={c('Elige días de la semana o días del mes.', 'Choose days of the week or days of the month.')} onClose={() => setEditing(null)}>
      {editing && <CalendarForm calendar={editing === 'new' ? null : editing} onCancel={() => setEditing(null)} onSaved={() => { setEditing(null); setRefresh((value) => value + 1); notify(c('Calendario guardado.', 'Calendar saved.')) }} />}
    </Modal>
  </section>
}

function CalendarForm({ calendar, onCancel, onSaved }: { calendar: Calendar | null; onCancel: () => void; onSaved: () => void }) {
  const { language } = useTranslation()
  const c = (es: string, en: string) => language === 'es' ? es : en
  const [form, setForm] = useState({ name: calendar?.name ?? '', kind: calendar?.weekDays.length ? 'week' : 'month', days: calendar ? [...calendar.weekDays, ...calendar.monthDays] : [31], active: calendar?.active ?? true })
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState('')
  const formErrors = useFormErrors()
  const submit = async (event: FormEvent) => {
    event.preventDefault()
    if (!form.days.length) { setError(c('Elige al menos un día.', 'Choose at least one day.')); return }
    setSaving(true); setError('')
    try {
      await apiFetch(`/api/v1/billing/calendars${calendar ? `/${calendar.id}` : ''}`, { method: calendar ? 'PUT' : 'POST', body: JSON.stringify({ name: form.name, weekDays: form.kind === 'week' ? form.days : [], monthDays: form.kind === 'month' ? form.days : [], active: form.active }) })
      onSaved()
    } catch (cause) { setError(formErrors.capture(cause)) } finally { setSaving(false) }
  }
  const options = form.kind === 'week' ? week.map((names, index) => ({ value: index + 1, label: c(...names) })) : Array.from({ length: 31 }, (_, index) => ({ value: index + 1, label: String(index + 1) }))
  return <form onSubmit={submit}><FormErrors value={formErrors.context}><div className="form-grid">
    <Field label={c('Nombre', 'Name')} htmlFor="calendar-name" name="name" required><input id="calendar-name" value={form.name} maxLength={80} required onChange={(event) => setForm({ ...form, name: event.target.value })} /></Field>
    <Field label={c('Factura por', 'Invoices by')} htmlFor="calendar-kind" name="kind"><select id="calendar-kind" value={form.kind} onChange={(event) => setForm({ ...form, kind: event.target.value, days: event.target.value === 'month' ? [31] : [5] })}><option value="month">{c('Días del mes', 'Days of the month')}</option><option value="week">{c('Días de la semana', 'Days of the week')}</option></select></Field>
    <fieldset className={`billing-days ${form.kind}`}><legend>{c('Días', 'Days')}</legend>{options.map((option) => <label key={option.value}><input type="checkbox" checked={form.days.includes(option.value)} onChange={() => setForm({ ...form, days: form.days.includes(option.value) ? form.days.filter((day) => day !== option.value) : [...form.days, option.value] })} />{option.label}</label>)}</fieldset>
    {form.kind === 'month' && <p className="billing-hint">{c('El 31 vale como fin de mes: en los meses más cortos factura el último día.', 'Day 31 means end of month: in shorter months it invoices on the last day.')}</p>}
    <label className="switch-row" htmlFor="calendar-active"><input id="calendar-active" type="checkbox" checked={form.active} onChange={(event) => setForm({ ...form, active: event.target.checked })} /><span>{c('Activo', 'Active')}</span></label>
  </div>{error && <div className="form-error" role="alert">{error}</div>}<FormActions onCancel={onCancel} saving={saving} submitLabel={c('Guardar', 'Save')} /></FormErrors></form>
}

function CustomersTab() {
  const { language } = useTranslation()
  const c = (es: string, en: string) => language === 'es' ? es : en
  const canWrite = useAuth().hasPermission('documents:write')
  const [query, setQuery] = useState('')
  const search = useDebouncedValue(query.trim(), 250)
  const [page, setPage] = useState(0)
  const [data, setData] = useState<PageResponse<Customer> | null>(null)
  const [rules, setRules] = useState<Rule[]>([])
  const [calendars, setCalendars] = useState<Calendar[]>([])
  const [error, setError] = useState('')
  const [saving, setSaving] = useState('')
  const { notify } = useToast()
  useEffect(() => {
    let active = true
    Promise.all([apiFetch<Rule[]>('/api/v1/billing/customer-rules'), apiFetch<Calendar[]>('/api/v1/billing/calendars')])
      .then(([ruleList, calendarList]) => { if (active) { setRules(ruleList); setCalendars(calendarList) } })
      .catch((cause) => { if (active) setError(errorMessage(cause)) })
    return () => { active = false }
  }, [])
  useEffect(() => {
    let active = true
    const params = new URLSearchParams({ page: String(page), size: '20', sort: 'legalName,asc', active: 'true' })
    if (search) params.set('q', search)
    apiFetch<PageResponse<Customer>>(`/api/v1/customers?${params}`).then((value) => { if (active) setData(value) })
      .catch((cause) => { if (active) setError(errorMessage(cause)) })
    return () => { active = false }
  }, [page, search])
  const ruleOf = (id: string): Rule => rules.find((rule) => rule.customerId === id) ?? { customerId: id, calendarId: null, grouping: 'DOCUMENT' }
  const save = async (customer: Customer, change: Partial<Rule>) => {
    setSaving(customer.id); setError('')
    try {
      const { calendarId, grouping } = { ...ruleOf(customer.id), ...change }
      const saved = await apiFetch<Rule>(`/api/v1/billing/customer-rules/${customer.id}`, { method: 'PUT', body: JSON.stringify({ calendarId, grouping }) })
      setRules((current) => [...current.filter((rule) => rule.customerId !== customer.id), saved])
      notify(c(`Facturación de ${customer.legalName} guardada.`, `Invoicing for ${customer.legalName} saved.`))
    } catch (cause) { setError(errorMessage(cause)) } finally { setSaving('') }
  }
  return <section className="panel table-panel">
    <TableToolbar value={query} onChange={(value) => { setQuery(value); setPage(0) }} placeholder={c('Buscar cliente', 'Search customer')} />
    {error && <div className="inline-error" role="alert">{error}</div>}
    {!data ? !error && <LoadingState /> : data.content.length === 0 ? <EmptyState title={c('Sin clientes', 'No customers')} description={c('No hay clientes activos con esa búsqueda.', 'No active customers match this search.')} /> : <>
      <div className="table-scroll"><table><TableCaption es="Facturación de cada cliente" en="Invoicing of each customer" />
        <thead><tr><th>{c('Cliente', 'Customer')}</th><th>{c('Calendario', 'Calendar')}</th><th>{c('Agrupación', 'Grouping')}</th></tr></thead>
        <tbody>{data.content.map((customer) => {
          const rule = ruleOf(customer.id)
          return <tr key={customer.id}><td><strong>{customer.legalName}</strong><small>{customer.code}</small></td>
            <td><select aria-label={c(`Calendario de ${customer.legalName}`, `Calendar of ${customer.legalName}`)} value={rule.calendarId ?? ''} disabled={!canWrite || saving !== ''} onChange={(event) => void save(customer, { calendarId: event.target.value || null })}><option value="">{c('Sin calendario', 'No calendar')}</option>{calendars.filter((calendar) => calendar.active || calendar.id === rule.calendarId).map((calendar) => <option key={calendar.id} value={calendar.id}>{calendar.name}{calendar.active ? '' : c(' (inactivo)', ' (inactive)')}</option>)}</select></td>
            <td><select aria-label={c(`Agrupación de ${customer.legalName}`, `Grouping of ${customer.legalName}`)} value={rule.grouping} disabled={!canWrite || saving !== ''} onChange={(event) => void save(customer, { grouping: event.target.value as Grouping })}>{(Object.keys(groupings) as Grouping[]).map((item) => <option key={item} value={item}>{c(...groupings[item])}</option>)}</select></td></tr>
        })}</tbody>
      </table></div>
      <Pagination page={data.page.number} totalPages={data.page.totalPages} totalElements={data.page.totalElements} onChange={setPage} />
    </>}
  </section>
}
