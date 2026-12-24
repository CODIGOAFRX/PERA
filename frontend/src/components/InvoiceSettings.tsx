import { useEffect, useState } from 'react'
import { useTranslation } from '../i18n/I18nProvider'
import { apiFetch, errorMessage } from '../lib/api'
import { FiscalConnection } from './FiscalConnections'
import { Field } from './Form'

type Bank = { id: string; label: string; iban: string; main: boolean }
export type Issuance = {
  provider: 'AEAT' | 'VERIFACTI' | 'B2B'
  start: string | null
  automatic: boolean
  vies: boolean
  enabled: boolean
  environment: string
  banks: Bank[]
}
const url = '/api/v1/connections/issuance'
export const providers = { AEAT: 'AEAT directa', VERIFACTI: 'Verifacti', B2B: 'B2Brouter' }
export const providerName = (id: Issuance['provider'], language: string) => id === 'AEAT' && language !== 'es' ? 'AEAT direct' : providers[id]

export function InvoiceSettings() {
  const { language } = useTranslation()
  const c = (es: string, en: string) => language === 'es' ? es : en
  const [saved, setSaved] = useState<Issuance>()
  const [form, setForm] = useState<Issuance>()
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')
  const [busy, setBusy] = useState(false)
  const [bank, setBank] = useState({ label: '', iban: '', main: false })

  useEffect(() => {
    let active = true
    apiFetch<Issuance>(url).then(data => {
      if (active) { setSaved(data); setForm(data) }
    }).catch(e => { if (active) setError(errorMessage(e)) })
    return () => { active = false }
  }, [])

  async function save(path: string, method: string, body?: unknown) {
    setBusy(true)
    setError('')
    setNotice('')
    try {
      const result = await apiFetch<Issuance>(url + path, { method, body: JSON.stringify(body) })
      setSaved(result)
      if (!path) setForm(result)
      else if (body === bank) setBank({ label: '', iban: '', main: false })
      setNotice(path ? c('Bancos actualizados.', 'Banks updated.') : c('Configuración guardada. Comprueba la conexión del proveedor.', 'Settings saved. Check the provider connection.'))
    } catch (e) { setError(errorMessage(e)) } finally { setBusy(false) }
  }

  if (!saved || !form) return error ? <p role="alert">{error}</p> : null
  const { provider, start, automatic, vies } = form
  return <>
    <section className="panel connection-panel invoice-settings">
      <h3>{c('Facturación electrónica', 'Electronic invoicing')} · {saved.environment === 'TEST' ? c('Pruebas', 'Test') : c('Producción', 'Live')}</h3>
      <p>{saved.enabled ? c('Activada en la empresa.', 'On for this company.') : c('Desactivada en la empresa.', 'Off for this company.')} {c('Revisa también la propiedad de cada serie. Cambiar de proveedor pausa las conexiones.', 'Check the setting of each series too. Changing provider pauses the connections.')}</p>
      <form className="form-grid" onSubmit={e => { e.preventDefault(); void save('', 'PUT', { provider, start, automatic, vies }) }}>
        <Field label={c('Proveedor fiscal', 'Fiscal provider')} htmlFor="fiscal-provider">
          <select id="fiscal-provider" value={provider} onChange={e => setForm({ ...form, provider: e.target.value as Issuance['provider'] })}>
            {(Object.keys(providers) as Issuance['provider'][]).map(id => <option key={id} value={id} disabled={saved.environment !== 'TEST' && id !== 'AEAT'}>{providerName(id, language)}</option>)}
          </select>
        </Field>
        <Field label={c('Emitir desde', 'Issue from')} htmlFor="fiscal-start">
          <input type="date" id="fiscal-start" value={start ?? ''} onChange={e => setForm({ ...form, start: e.target.value || null })} />
        </Field>
        <label className="switch-row"><input type="checkbox" checked={automatic} disabled={saved.environment !== 'TEST'} onChange={e => setForm({ ...form, automatic: e.target.checked })} />
          <span>{c('Enviar automáticamente', 'Send automatically')}<small>{c('Incluye las facturas pendientes.', 'Includes pending invoices.')}</small></span>
        </label>
        <label className="switch-row"><input type="checkbox" checked={vies} onChange={e => setForm({ ...form, vies: e.target.checked })} />
          <span>{c('Validar el IVA intracomunitario con VIES', 'Validate EU VAT numbers with VIES')}<small>{c('La consulta a la UE es real incluso en pruebas.', 'The EU lookup is real even in test mode.')}</small></span>
        </label>
        <button className="button button-primary invoice-save" disabled={busy}>{c('Guardar proveedor y opciones', 'Save provider and options')}</button>
      </form>
      <h3 className="invoice-banks-title">{c('Bancos de cobro', 'Collection banks')}</h3>
      {saved.banks.map(b => <div key={b.id} className="modal-action-strip">
        <strong>{b.label} · …{b.iban.slice(-4)}</strong>
        {b.main ? c('Principal', 'Main') : <button className="button button-secondary" disabled={busy} onClick={() => save('/banks', 'POST', { ...b, main: true })}>{c('Hacer principal', 'Make main')}</button>}
        <button className="button button-ghost" disabled={busy} onClick={() => save('/banks/' + b.id, 'DELETE')}>{c('Quitar', 'Remove')}</button>
      </div>)}
      <form className="form-grid" onSubmit={e => { e.preventDefault(); void save('/banks', 'POST', bank) }}>
        <Field label={c('Nombre del banco', 'Bank name')} htmlFor="bank-label"><input required maxLength={80} id="bank-label" value={bank.label} onChange={e => setBank({ ...bank, label: e.target.value })} /></Field>
        <Field label="IBAN" htmlFor="bank-iban"><input required id="bank-iban" value={bank.iban} onChange={e => setBank({ ...bank, iban: e.target.value })} /></Field>
        <label className="switch-row"><input type="checkbox" checked={bank.main} onChange={e => setBank({ ...bank, main: e.target.checked })} /> <span>{c('Banco principal', 'Main bank')}</span></label>
        <button className="button button-secondary invoice-save" disabled={busy}>{c('Guardar banco', 'Save bank')}</button>
      </form>
      {error && <p role="alert">{error}</p>}
      {notice && <p role="status">{notice}</p>}
    </section>
    {saved.provider === provider ? <FiscalConnection key={provider} provider={provider} /> : <p>{c('Guarda el proveedor para configurar su conexión.', 'Save the provider to set up its connection.')}</p>}
  </>
}
