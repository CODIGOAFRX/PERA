import { useEffect, useState } from 'react'
import { useTranslation } from '../i18n/I18nProvider'
import { apiFetch, errorMessage } from '../lib/api'
import type { CommercialDocument, DocumentType, InvoiceKind, PageResponse, RectificationType, TaxIdentificationType } from '../types/api'
import { Field } from './Form'

export type Fiscal = { invoiceKind: InvoiceKind; rectificationType: RectificationType | null; rectifiedDocumentId: string | null }
export function fiscalDefaults(type: DocumentType): Fiscal {
  return type === 'RECTIFYING_INVOICE'
    ? { invoiceKind: 'R4', rectificationType: 'DIFFERENCES', rectifiedDocumentId: null }
    : { invoiceKind: 'F1', rectificationType: null, rectifiedDocumentId: null }
}

const reasons: Record<string, [string, string]> = {
  R1: ['Error fundado en derecho y supuestos del art. 80.1, 2 y 6', 'Legal error and cases of art. 80.1, 2 and 6'],
  R2: ['Concurso de acreedores', 'Insolvency proceedings'], R3: ['Crédito incobrable', 'Bad debt'],
  R4: ['Otras causas', 'Other reasons'], R5: ['Factura simplificada', 'Simplified invoice'],
}

export function InvoiceFiscal({ type, customerId, currency, date, value, change }: {
  type: DocumentType; customerId: string; currency: string; date: string; value: Fiscal; change: (data: Fiscal) => void
}) {
  const { language } = useTranslation()
  const c = (es: string, en: string) => language === 'es' ? es : en
  const [originals, setOriginals] = useState<CommercialDocument[]>([])
  const [error, setError] = useState('')
  const rectifying = type === 'RECTIFYING_INVOICE'
  useEffect(() => {
    if (!rectifying || !customerId) return
    let active = true
    setOriginals([])
    setError('')
    async function load() {
      const result: CommercialDocument[] = []
      for (let page = 0; active; page++) {
        const response = await apiFetch<PageResponse<CommercialDocument>>('/api/v1/documents?type=INVOICE&status=CONFIRMED&customerId=' + customerId + '&size=50&page=' + page)
        result.push(...response.content.filter(d => d.issued && d.customerId === customerId && d.currency === currency && d.issueDate <= date))
        if (page + 1 >= response.page.totalPages || !response.content.length) break
      }
      if (active) setOriginals(result)
    }
    load().catch(e => { if (active) setError(errorMessage(e)) })
    return () => { active = false }
  }, [customerId, currency, date, rectifying])

  if (type === 'INVOICE') return <Field label={c('Tipo de factura fiscal', 'Fiscal invoice type')} htmlFor="invoice-kind"
    hint={value.invoiceKind === 'F2' ? c('Sin destinatario en el registro. Hasta 400 € con IVA. Usa una serie exclusiva para simplificadas.', 'No recipient in the record. Up to €400 including VAT. Use a series only for simplified invoices.') : c('La factura completa requiere identificar al destinatario para Veri*Factu.', 'A full invoice must identify the recipient for Veri*Factu.')}>
    <select id="invoice-kind" value={value.invoiceKind} onChange={e => change({ ...value, invoiceKind: e.target.value as InvoiceKind })}>
      <option value="F1">F1 · {c('Factura completa', 'Full invoice')}</option>
      <option value="F2">F2 · {c('Factura simplificada', 'Simplified invoice')}</option>
    </select>
  </Field>
  if (!rectifying) return null
  const simple = originals.find(d => d.id === value.rectifiedDocumentId)?.invoiceKind === 'F2'
  return <>
    <Field label={c('Factura original', 'Original invoice')} htmlFor="original" required hint={error || c('Facturas emitidas de este cliente, en la misma moneda y hasta la fecha indicada.', 'Invoices issued to this customer, in the same currency and up to the given date.')}>
      <select id="original" required value={value.rectifiedDocumentId ?? ''} disabled={!customerId} onChange={e => {
        const original = originals.find(d => d.id === e.target.value)
        change({ ...value, rectifiedDocumentId: original?.id ?? null, invoiceKind: original?.invoiceKind === 'F2' ? 'R5' : 'R4' })
      }}>
        <option value="">{customerId ? c('Selecciona la factura', 'Select the invoice') : c('Selecciona primero el cliente', 'Select the customer first')}</option>
        {originals.map(d => <option key={d.id} value={d.id}>{d.number} · {d.invoiceKind} · {d.totalAmount} {currency}</option>)}
      </select>
    </Field>
    <Field label={c('Motivo de rectificación', 'Reason for correction')} htmlFor="reason">
      <select id="reason" value={value.invoiceKind} disabled={!value.rectifiedDocumentId || simple} onChange={e => change({ ...value, invoiceKind: e.target.value as InvoiceKind })}>
        {Object.entries(reasons).map(([id, label]) => <option key={id} value={id} disabled={(id === 'R5') !== simple}>{id} · {c(...label)}</option>)}
      </select>
    </Field>
    <Field label={c('Método de rectificación', 'Correction method')} htmlFor="method" hint={value.rectificationType === 'DIFFERENCES' ? c('Indica la variación. Para abonar, usa una línea libre con precio negativo.', 'Enter the difference. To credit, use a free line with a negative price.') : c('Indica los importes completos corregidos.', 'Enter the full corrected amounts.')}>
      <select id="method" value={value.rectificationType ?? ''} onChange={e => change({ ...value, rectificationType: e.target.value as RectificationType })}>
        <option value="DIFFERENCES">{c('Por diferencias', 'By differences')}</option>
        <option value="SUBSTITUTION">{c('Por sustitución', 'By substitution')}</option>
      </select>
    </Field>
  </>
}

export function DraftFiscal({ document: d, saved, cancel }: { document: CommercialDocument; saved: (doc: CommercialDocument) => void; cancel: () => void }) {
  const { language } = useTranslation()
  const c = (es: string, en: string) => language === 'es' ? es : en
  const [value, change] = useState<Fiscal>({ invoiceKind: d.invoiceKind ?? fiscalDefaults(d.type).invoiceKind,
    rectifiedDocumentId: d.rectifiedDocumentId ?? null, rectificationType: d.rectificationType ?? fiscalDefaults(d.type).rectificationType })
  const [tax, setTax] = useState(d.customerTaxId ?? '')
  const [type, setType] = useState<TaxIdentificationType>(d.customerTaxIdentificationType ?? 'NIF')
  const [country, setCountry] = useState(d.customerTaxCountry ?? 'ES')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  async function submit() {
    setBusy(true)
    try {
      saved(await apiFetch<CommercialDocument>('/api/v1/documents/' + d.id + '/fiscal', {
        method: 'PUT', body: JSON.stringify({ ...value, customerTaxId: tax.trim() || null, customerTaxIdentificationType: type,
          customerTaxCountry: type === 'NIF' ? 'ES' : country || null }),
      }))
    } catch (e) { setError(errorMessage(e)) } finally { setBusy(false) }
  }
  return <form className="form-grid" onSubmit={e => { e.preventDefault(); void submit() }}>
    <InvoiceFiscal type={d.type} customerId={d.customerId} date={d.issueDate} currency={d.currency} value={value} change={change} />
    {!['F2', 'R5'].includes(value.invoiceKind) && <>
      <Field label={c('Identificación fiscal del cliente', 'Customer tax ID')} htmlFor="draft-tax" hint={c('Solo cambia este borrador.', 'Only this draft changes.')}>
        <input id="draft-tax" value={tax} maxLength={30} onChange={e => setTax(e.target.value)} />
      </Field>
      <Field label={c('Tipo de identificación', 'ID type')} htmlFor="draft-id">
        <select id="draft-id" value={type} onChange={e => setType(e.target.value as TaxIdentificationType)}>
          <option value="NIF">{c('NIF español', 'Spanish tax ID')}</option><option value="VAT_NUMBER">{c('NIF-IVA', 'VAT number')}</option><option value="PASSPORT">{c('Pasaporte', 'Passport')}</option>
          <option value="FOREIGN_OFFICIAL_ID">{c('Documento oficial', 'Official document')}</option><option value="RESIDENCE_CERTIFICATE">{c('Certificado de residencia', 'Residence certificate')}</option>
          <option value="OTHER_DOCUMENT">{c('Otro documento', 'Other document')}</option><option value="NOT_REGISTERED">{c('No censado', 'Not registered')}</option>
        </select>
      </Field>
      {type !== 'NIF' && <Field label={c('País ISO', 'ISO country')} htmlFor="draft-country"><input id="draft-country" maxLength={2} pattern="[A-Z]{2}" required value={country} onChange={e => setCountry(e.target.value.toUpperCase())} /></Field>}
    </>}
    {error && <p role="alert">{error}</p>}
    <div className="modal-action-strip fiscal-actions">
      <button type="button" className="button button-ghost" disabled={busy} onClick={cancel}>{c('Cancelar edición', 'Cancel editing')}</button>
      <button className="button button-primary" disabled={busy || (d.type === 'RECTIFYING_INVOICE' && !value.rectifiedDocumentId)}>{c('Guardar datos fiscales', 'Save fiscal data')}</button>
    </div>
  </form>
}
