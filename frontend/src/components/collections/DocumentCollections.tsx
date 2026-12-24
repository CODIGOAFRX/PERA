import { CalendarClock, HandCoins, Plus, Trash2 } from 'lucide-react'
import { useEffect, useState, type FormEvent } from 'react'
import { useAuth } from '../../auth/AuthContext'
import { useTranslation } from '../../i18n/I18nProvider'
import { apiFetch, errorMessage } from '../../lib/api'
import { collectionMethodLabels, isOverdue, pick, receiptStatusLabels, receiptStatusTone } from '../../lib/collections'
import { localIsoDate } from '../../lib/date'
import { formatCurrency, formatDate } from '../../lib/format'
import type { CollectionAdvance, CollectionPayment, CommercialDocument, DocumentCollection } from '../../types/api'
import { StatusBadge } from '../StatusBadge'
import { TableCaption } from '../TableCaption'
import { useToast } from '../Toast'
import { PaymentForm } from './PaymentForm'

type Panel = 'pay' | 'schedule' | null

/** Lo que ha pagado el cliente de este documento, con qué, y lo que queda por vencer. */
export function DocumentCollections({ document, onChanged }: { document: CommercialDocument; onChanged?: () => void }) {
  const { language, locale } = useTranslation()
  const c = (es: string, en: string) => language === 'es' ? es : en
  const { hasPermission } = useAuth()
  const { notify } = useToast()
  const [data, setData] = useState<DocumentCollection | null>(null)
  const [error, setError] = useState('')
  const [panel, setPanel] = useState<Panel>(null)
  const [refunding, setRefunding] = useState<CollectionAdvance | null>(null)
  const [reason, setReason] = useState('')
  const [busy, setBusy] = useState(false)
  const [refresh, setRefresh] = useState(0)
  const canRead = Boolean(hasPermission?.('finance:read'))
  const canWrite = Boolean(hasPermission?.('finance:write'))
  const path = `/api/v1/receipts/documents/${document.id}`
  const invoice = document.type === 'INVOICE'
  const today = localIsoDate()
  const money = (value: number) => formatCurrency(value, document.currency, locale)

  useEffect(() => {
    if (!canRead) return
    let active = true
    apiFetch<DocumentCollection>(path).then((value) => { if (active) { setData(value); setError('') } })
      .catch((cause) => { if (active) setError(errorMessage(cause)) })
    return () => { active = false }
  }, [canRead, path, refresh])

  if (!canRead) return null
  if (error) return <div className="inline-error" role="alert">{error} <button type="button" className="button button-ghost button-small" onClick={() => setRefresh((value) => value + 1)}>{c('Reintentar', 'Retry')}</button></div>
  if (!data) return null

  const open = document.status === 'CONFIRMED'
  // Un pedido ya convertido o sin entregas no tiene nada que enseñar aquí.
  if (!open && data.advances.length === 0 && data.receipts.length === 0) return null

  const saved = (next: DocumentCollection, message: string) => {
    setData(next); setPanel(null)
    if (next.invoiceUpdated) notify(message)
    else notify(c(`${message} No se pudo actualizar el estado de cobro de la factura en Ventas.`, `${message} The payment status could not be updated in Sales.`), 'error')
    onChanged?.()
  }
  const pay = async (payment: CollectionPayment) => {
    saved(await apiFetch<DocumentCollection>(`${path}/payments`, { method: 'POST', body: JSON.stringify(payment) }), invoice ? c('Cobro registrado.', 'Payment recorded.') : c('Entrega a cuenta registrada.', 'Advance recorded.'))
  }
  const prepare = async () => {
    setBusy(true)
    try { saved(await apiFetch<DocumentCollection>(`${path}/prepare`, { method: 'POST' }), c('Vencimientos generados.', 'Due dates generated.')) }
    catch (cause) { notify(errorMessage(cause), 'error') } finally { setBusy(false) }
  }
  const refund = async (event: FormEvent) => {
    event.preventDefault()
    if (!refunding || busy) return
    setBusy(true)
    try {
      await apiFetch(`/api/v1/receipts/advances/${refunding.id}/refund`, { method: 'POST', body: JSON.stringify({ refundDate: today, reason: reason.trim() }) })
      notify(c('Devolución registrada. Si fue en efectivo, anota la retirada en la caja.', 'Refund recorded. If it was cash, record the withdrawal in the register.'))
      setRefunding(null); setReason(''); setRefresh((value) => value + 1)
    } catch (cause) { notify(errorMessage(cause), 'error') } finally { setBusy(false) }
  }

  const pending = Number(data.pending)
  const payable = data.receipts.filter((item) => item.status === 'PENDING' && !item.remittanceId)
  const payableAmount = data.prepared ? payable.reduce((total, item) => total + Number(item.amount), 0) : pending
  const inBank = data.receipts.some((item) => item.status === 'REMITTED' || (item.status === 'PENDING' && item.remittanceId))
  const showAdvances = data.advances.length > 0 && !data.prepared

  return <section className="document-collections" aria-label={c('Cobros', 'Collections')}>
    {open && <div className="collections-summary">
      <span><small>{c('Cobrado', 'Collected')}</small><strong>{money(Number(data.collected))}</strong></span>
      <span><small>{c('Pendiente', 'Pending')}</small><strong>{money(pending)}</strong></span>
      {canWrite && panel === null && <div className="collections-actions">
        {invoice && !data.prepared && pending > 0 && <button type="button" className="button button-secondary" disabled={busy} onClick={() => void prepare()}><CalendarClock size={16} />{c('Generar vencimientos', 'Generate due dates')}</button>}
        {invoice && data.prepared && pending > 0 && !inBank && <button type="button" className="button button-secondary" onClick={() => setPanel('schedule')}><CalendarClock size={16} />{c('Cambiar vencimientos', 'Change due dates')}</button>}
        {payableAmount > 0 && <button type="button" className="button button-primary" onClick={() => setPanel('pay')}><HandCoins size={16} />{invoice ? c('Registrar cobro', 'Record payment') : c('Entrega a cuenta', 'Advance payment')}</button>}
      </div>}
    </div>}
    {inBank && <p className="billing-hint">{c('Hay recibos en una remesa: sus vencimientos no se pueden cambiar hasta sacarlos.', 'Some receipts are in a remittance: their due dates cannot change until they are removed.')}</p>}

    {panel === 'pay' && <PaymentForm pending={payableAmount} submitLabel={invoice ? c('Registrar cobro', 'Record payment') : c('Registrar entrega', 'Record advance')} onSubmit={pay} onCancel={() => setPanel(null)} />}
    {panel === 'schedule' && <ScheduleForm data={data} money={money} path={path} onCancel={() => setPanel(null)} onSaved={(next) => saved(next, c('Vencimientos cambiados.', 'Due dates changed.'))} />}

    {data.receipts.length > 0 && <div className="table-scroll"><table>
      <TableCaption es="Vencimientos y cobros" en="Due dates and payments" />
      <thead><tr><th>{c('Vencimiento', 'Due date')}</th><th className="align-right">{c('Importe', 'Amount')}</th><th>{c('Estado', 'Status')}</th><th>{c('Cobro', 'Payment')}</th><th>{c('Recibo', 'Receipt')}</th></tr></thead>
      <tbody>{data.receipts.map((item) => <tr key={item.id}>
        <td>{formatDate(item.dueDate, locale)}</td>
        <td className="align-right"><strong>{money(Number(item.amount))}</strong></td>
        <td><StatusBadge tone={isOverdue(item, today) ? 'danger' : receiptStatusTone[item.status]}>{isOverdue(item, today) ? c('Vencido', 'Overdue') : pick(receiptStatusLabels[item.status], language)}</StatusBadge></td>
        <td>{item.status === 'COLLECTED' && item.collectionMethod ? <>{pick(collectionMethodLabels[item.collectionMethod], language)}<small>{formatDate(item.collectionDate, locale)}</small></> : '—'}</td>
        <td>{item.receiptNumber}</td>
      </tr>)}</tbody>
    </table></div>}

    {showAdvances && <div className="table-scroll"><table>
      <TableCaption es="Entregas a cuenta" en="Advance payments" />
      <thead><tr><th>{c('Entrega a cuenta', 'Advance')}</th><th>{c('Fecha', 'Date')}</th><th>{c('Forma', 'Method')}</th><th className="align-right">{c('Importe', 'Amount')}</th><th><span className="sr-only">{c('Acciones', 'Actions')}</span></th></tr></thead>
      <tbody>{data.advances.map((item) => <tr key={item.id}>
        <td>{item.receiptNumber}<small>{item.documentNumber}</small></td>
        <td>{formatDate(item.collectionDate, locale)}</td>
        <td>{pick(collectionMethodLabels[item.method], language)}</td>
        <td className="align-right"><strong>{money(Number(item.amount))}</strong></td>
        <td className="align-right">{item.refundDate ? <StatusBadge tone="neutral">{c('Devuelta', 'Refunded')}</StatusBadge>
          : Number(item.available) < Number(item.amount) ? <StatusBadge tone="success">{c('En factura', 'Invoiced')}</StatusBadge>
            : canWrite && <button type="button" className="button button-ghost button-small" onClick={() => { setRefunding(item); setReason('') }}>{c('Devolver', 'Refund')}</button>}</td>
      </tr>)}</tbody>
    </table></div>}
    {refunding && <form className="billing-reference" onSubmit={refund}>
      <div className="form-field"><label htmlFor="advance-reason">{c(`Motivo de devolver ${money(Number(refunding.amount))}`, `Reason to refund ${money(Number(refunding.amount))}`)}</label><input id="advance-reason" autoFocus maxLength={300} value={reason} onChange={(event) => setReason(event.target.value)} required /></div>
      <button type="button" className="button button-ghost" onClick={() => setRefunding(null)}>{c('Cancelar', 'Cancel')}</button>
      <button type="submit" className="button button-danger" disabled={busy || !reason.trim()}>{c('Registrar devolución', 'Record refund')}</button>
    </form>}
  </section>
}

/** Fechas e importes de lo que falta por cobrar. Tienen que sumar lo pendiente. */
function ScheduleForm({ data, money, path, onCancel, onSaved }: { data: DocumentCollection; money: (value: number) => string; path: string; onCancel: () => void; onSaved: (next: DocumentCollection) => void }) {
  const { language } = useTranslation()
  const c = (es: string, en: string) => language === 'es' ? es : en
  const pending = Math.round(Number(data.pending) * 100)
  const [rows, setRows] = useState(() => data.receipts.filter((item) => item.status !== 'COLLECTED').map((item) => ({ dueDate: item.dueDate, amount: Number(item.amount).toFixed(2) })))
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState('')
  const left = pending - rows.reduce((total, row) => total + Math.round(Number(row.amount || 0) * 100), 0)
  const change = (index: number, value: Partial<{ dueDate: string; amount: string }>) => setRows((current) => current.map((row, position) => position === index ? { ...row, ...value } : row))
  const submit = async (event: FormEvent) => {
    event.preventDefault()
    if (saving || left !== 0) return
    setSaving(true); setError('')
    try {
      onSaved(await apiFetch<DocumentCollection>(`${path}/schedule`, { method: 'PUT', body: JSON.stringify({ installments: rows.map((row) => ({ dueDate: row.dueDate, amount: Number(row.amount) })) }) }))
    } catch (cause) { setError(errorMessage(cause)); setSaving(false) }
  }
  return <form className="schedule-form" onSubmit={submit}>
    {rows.map((row, index) => <div className="schedule-row" key={index}>
      <label><span>{c(`Vencimiento ${index + 1}`, `Due date ${index + 1}`)}</span><input type="date" value={row.dueDate} onChange={(event) => change(index, { dueDate: event.target.value })} required /></label>
      <label><span>{c('Importe', 'Amount')}</span><input type="number" inputMode="decimal" min="0.01" step="0.01" aria-label={c(`Importe del vencimiento ${index + 1}`, `Amount of due date ${index + 1}`)} value={row.amount} onChange={(event) => change(index, { amount: event.target.value })} required /></label>
      <button type="button" className="icon-button" disabled={rows.length === 1} onClick={() => setRows((current) => current.filter((_, position) => position !== index))} aria-label={c(`Quitar el vencimiento ${index + 1}`, `Remove due date ${index + 1}`)}><Trash2 size={16} /></button>
    </div>)}
    <div className="schedule-total">
      <button type="button" className="button button-ghost button-small" onClick={() => setRows((current) => [...current, { dueDate: current.at(-1)?.dueDate ?? localIsoDate(), amount: left > 0 ? (left / 100).toFixed(2) : '' }])}><Plus size={15} />{c('Añadir vencimiento', 'Add due date')}</button>
      <span role="status">{left === 0 ? c('Cuadra con lo pendiente', 'Matches the pending amount') : left > 0 ? c(`Faltan ${money(left / 100)}`, `${money(left / 100)} missing`) : c(`Sobran ${money(-left / 100)}`, `${money(-left / 100)} too much`)}</span>
    </div>
    {error && <div className="form-error" role="alert">{error}</div>}
    <div className="form-actions"><button type="button" className="button button-ghost" onClick={onCancel} disabled={saving}>{c('Cancelar', 'Cancel')}</button><button type="submit" className="button button-primary" disabled={saving || left !== 0}>{c('Guardar vencimientos', 'Save due dates')}</button></div>
  </form>
}
