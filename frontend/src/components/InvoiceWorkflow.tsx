import { useEffect, useState, type ReactNode } from 'react'
import QRCode from 'qrcode'
import { useAuth } from '../auth/AuthContext'
import { useTranslation } from '../i18n/I18nProvider'
import { apiFetch, errorMessage } from '../lib/api'
import { providerName, type Issuance } from './InvoiceSettings'
import { useConfirm } from './ConfirmDialog'
import { Field } from './Form'

export function issueQuery(acknowledged: boolean, bankId?: string) {
  const params = new URLSearchParams()
  if (acknowledged) params.set('riskAcknowledged', 'true')
  if (bankId) params.set('bankId', bankId)
  return params.size ? '?' + params.toString() : ''
}

export function useBank(eligible: boolean, date: string, initial?: string | null) {
  const { language } = useTranslation()
  const c = (es: string, en: string) => language === 'es' ? es : en
  const [options, setOptions] = useState<Issuance>()
  const [selected, setSelected] = useState(initial ?? '')
  const [error, setError] = useState('')
  useEffect(() => {
    if (!eligible) return
    let active = true
    apiFetch<Issuance>('/api/v1/documents/issuance-options')
      .then(data => { if (active) { setOptions(data); setError('') } })
      .catch(e => { if (active) setError(errorMessage(e)) })
    return () => { active = false }
  }, [eligible])
  if (!eligible) return {}
  if (error) return { control: <p role="alert">{error}</p>, waiting: true }
  if (!options) return { waiting: true }
  if (!options.enabled || (options.start && date < options.start)) return {}
  const bankId = selected || options.banks.find(b => b.main)?.id || ''
  const missing = !!bankId && !options.banks.some(b => b.id === bankId)
  const label = providerName(options.provider, language) + ' · ' + (options.environment === 'TEST' ? c('Pruebas', 'Test') : c('Producción', 'Live'))
  return { bankId, waiting: missing, control: <>
    <div className={'invoice-environment ' + (options.environment === 'TEST' ? 'test' : 'live')}>
      <strong>{label}</strong>
      <span>{options.automatic ? c('Envío automático', 'Automatic submission') : c('Envío manual', 'Manual submission')}{!options.banks.length && c(' · Sin banco configurado', ' · No bank configured')}</span>
    </div>
    {(options.banks.length || missing) ?
    <Field label={c('Banco de cobro', 'Collection bank')} htmlFor="invoice-bank">
      <select id="invoice-bank" value={bankId} onChange={e => setSelected(e.target.value)}>
        {missing && <option disabled value={bankId}>{c('Banco retirado. Selecciona otro', 'Bank removed. Select another')}</option>}
        {!options.banks.some(b => b.main) && <option value="">{c('Sin banco', 'No bank')}</option>}
        {options.banks.map(b => <option key={b.id} value={b.id}>{b.label} · {b.iban}</option>)}
      </select>
    </Field> : null}</> }
}

type Route = {
  provider: Issuance['provider'] | 'NONE'
  environment: string
  bank_label?: string
  state: string
  message: string
  remote_id?: string
  attempts: number
  qr?: string
  history: { state: string; message: string; at_time: string }[]
}
const labels: Record<string, [string, string]> = {
  PENDING: ['Pendiente', 'Pending'], RETRY: ['Revisar conexión', 'Check connection'], SUBMITTED: ['En trámite', 'In progress'], SENDING: ['En curso', 'Sending'],
  ACCEPTED: ['Aceptada', 'Accepted'], REJECTED: ['Rechazada', 'Rejected'], UNKNOWN: ['Alta sin confirmar', 'Unconfirmed submission'], REVIEW: ['Revisar respuesta', 'Review the answer'],
}
type Outcome = 'FOUND' | 'NOT_FOUND' | 'REVIEWED' | 'DISCARD'
export function InvoiceStatus({ id, children, legacy }: { id: string; children: ReactNode; legacy: ReactNode }) {
  const { language } = useTranslation()
  const c = (es: string, en: string) => language === 'es' ? es : en
  const label = (state: string) => labels[state] ? c(...labels[state]) : state
  const confirm = useConfirm()
  const [remote, setRemote] = useState('')
  const { hasPermission } = useAuth()
  const [row, setRow] = useState<Route>()
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)
  const [qr, setQr] = useState('')
  const url = '/api/v1/documents/' + id + '/fiscal-route'
  useEffect(() => {
    let active = true
    apiFetch<Route>(url).then(data => { if (active) setRow(data) })
      .catch(e => { if (active) setError(errorMessage(e)) })
    return () => { active = false }
  }, [url])
  useEffect(() => {
    let active = true
    if (row?.qr) QRCode.toDataURL(row.qr).then(data => { if (active) setQr(data) }).catch(() => { if (active) setError(c('No se pudo dibujar el QR.', 'The QR could not be drawn.')) })
    return () => { active = false }
  }, [row?.qr])
  async function refresh(method: string, resolution?: { outcome: Outcome; remoteId?: string }) {
    setBusy(true)
    setError('')
    try {
      setRow(await apiFetch<Route>(resolution ? url + '/resolution' : url, { method, body: resolution && JSON.stringify(resolution) }))
      setRemote('')
    }
    catch (e) { setError(errorMessage(e)) } finally { setBusy(false) }
  }
  if (!row) return error ? <p role="alert">{error} <button type="button" onClick={() => refresh('GET')}>{c('Reintentar', 'Retry')}</button></p> : null
  if (row.provider === 'NONE') return <>{children}{legacy}</>
  const bank = row.bank_label && <p>{c('Banco de cobro', 'Collection bank')} · {row.bank_label}</p>
  if (row.provider === 'AEAT') return <>{bank}{children}</>
  const consult = !!row.remote_id
  const provider = providerName(row.provider, language)
  const canWrite = hasPermission('verifactu:write')
  // Lo que PERA no puede saber por sí solo lo cierra una persona tras mirarlo en el panel del proveedor.
  const canLink = ['UNKNOWN', 'REVIEW', 'SUBMITTED'].includes(row.state)
  const canDiscard = ['PENDING', 'RETRY'].includes(row.state) && !consult && row.environment === 'TEST'
  const withErrors = row.state === 'REVIEW' && /(aceptado|registered)[ _]+(con|with)[ _]+(errores|errors)/i.test(row.message)
  const resolve = async (outcome: Outcome, message: string) => {
    if (await confirm({ message })) await refresh('POST', { outcome, remoteId: remote.trim() || undefined })
  }
  return <section className="panel connection-panel">
    <h3>{provider} · {row.environment === 'TEST' ? c('Pruebas', 'Test') : c('Producción', 'Live')}</h3>
    {bank}
    <strong>{label(row.state)}</strong>
    <p>{row.state === 'ACCEPTED' ? c('Puedes descargar el PDF o enviarlo manualmente.', 'You can download the PDF or send it manually.') : c('El PDF y el correo estarán disponibles tras la aceptación.', 'The PDF and email will be available once accepted.')}</p>
    <p>{row.message} {row.remote_id}</p>
    {error && <p role="alert">{error}</p>}
    {qr && <img src={qr} alt={c('QR de cotejo de la factura', 'Invoice verification QR')} />}
    <details><summary>{c('Historial', 'History')} · {row.attempts} {c('intentos', 'attempts')}</summary>
      {row.history.map((item, index) => <p key={index}>{new Date(item.at_time).toLocaleString()} · {label(item.state)} · {item.message}</p>)}
    </details>
    {canWrite && (canLink || canDiscard) && <details open={row.state === 'UNKNOWN' || withErrors}><summary>{c('Resolver a mano', 'Resolve manually')}</summary>
      {canLink && <>
        <p>{c(`Busca la factura en el panel de ${provider} antes de elegir.`, `Look for the invoice in the ${provider} dashboard before choosing.`)}</p>
        <Field label={c('Identificador en el proveedor', 'Provider identifier')} htmlFor="route-remote"><input id="route-remote" value={remote} maxLength={60} onChange={e => setRemote(e.target.value)} /></Field>
      </>}
      <div className="modal-action-strip">
        {canLink && <button type="button" className="button button-secondary" disabled={busy || !remote.trim()} onClick={() => void resolve('FOUND', c('¿Es el identificador de esta misma factura? PERA consultará su estado.', 'Is this the identifier of this very invoice? PERA will check its status.'))}>{c('Está en el proveedor', 'It is in the provider')}</button>}
        {row.state === 'UNKNOWN' && <button type="button" className="button button-secondary" disabled={busy} onClick={() => void resolve('NOT_FOUND', c(`¿Has comprobado que la factura no está en ${provider}? Si estuviera, al enviarla de nuevo se duplicaría.`, `Have you checked that the invoice is not in ${provider}? If it were, sending it again would duplicate it.`))}>{c('No está: permitir otro envío', 'Not there: allow another submission')}</button>}
        {withErrors && <button type="button" className="button button-secondary" disabled={busy} onClick={() => void resolve('REVIEWED', c('La factura consta como registrada con errores. ¿Los has revisado y la das por aceptada?', 'The invoice is registered with errors. Have you reviewed them and accept it?'))}>{c('Errores revisados: aceptar', 'Errors reviewed: accept')}</button>}
        {canDiscard && <button type="button" className="button button-ghost" disabled={busy} onClick={() => void resolve('DISCARD', c('Se descartará esta prueba sin enviarla y no se podrá enviar después. ¿Continuar?', 'This test will be discarded without sending and cannot be sent later. Continue?'))}>{c('Descartar la prueba', 'Discard the test')}</button>}
      </div>
    </details>}
    <div className="modal-action-strip">
      <button type="button" className="button button-secondary" disabled={busy} onClick={() => refresh('GET')}>{c('Actualizar', 'Refresh')}</button>
      {(['PENDING', 'RETRY', 'SUBMITTED'].includes(row.state) || (row.state === 'REVIEW' && consult)) && canWrite &&
        <button type="button" className="button button-primary" disabled={busy} onClick={() => refresh('POST')}>{consult ? c('Consultar estado', 'Check status') : c('Enviar a ', 'Send to ') + provider}</button>}
    </div>
  </section>
}
