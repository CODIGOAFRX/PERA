import { useEffect, useState, type FormEvent } from 'react'
import { useTranslation } from '../../i18n/I18nProvider'
import { apiFetch } from '../../lib/api'
import { collectionMethodLabels, collectionMethods, pick } from '../../lib/collections'
import { localIsoDate } from '../../lib/date'
import type { CashRegister, CollectionMethod, CollectionPayment } from '../../types/api'
import { Field, FormActions, FormErrors, useFormErrors } from '../Form'

/** Un pago del cliente: todo lo pendiente o solo una parte, y cómo lo entrega. */
export function PaymentForm({ pending, submitLabel, onSubmit, onCancel }: { pending: number; submitLabel: string; onSubmit: (payment: CollectionPayment) => Promise<void>; onCancel: () => void }) {
  const { language } = useTranslation()
  const c = (es: string, en: string) => language === 'es' ? es : en
  const [registers, setRegisters] = useState<CashRegister[]>([])
  const [form, setForm] = useState({ amount: pending.toFixed(2), collectionDate: localIsoDate(), method: 'CASH' as CollectionMethod, cashSessionId: '', notes: '' })
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState('')
  const formErrors = useFormErrors()

  // Un cobro en efectivo puede anotarse en una caja que tenga sesión abierta.
  useEffect(() => {
    let active = true
    apiFetch<CashRegister[]>('/api/v1/cash-registers').then((list) => { if (active) setRegisters(list.filter((item) => item.openSessionId)) }).catch(() => undefined)
    return () => { active = false }
  }, [])

  const submit = async (event: FormEvent) => {
    event.preventDefault()
    if (saving) return
    setSaving(true); setError('')
    try {
      await onSubmit({ amount: Number(form.amount), collectionDate: form.collectionDate, method: form.method, cashSessionId: form.method === 'CASH' && form.cashSessionId ? form.cashSessionId : null, notes: form.notes.trim() || null })
    } catch (cause) { setError(formErrors.capture(cause)); setSaving(false) }
  }

  return <form className="payment-form" onSubmit={submit}><FormErrors value={formErrors.context}><div className="form-grid">
    <Field label={c('Importe que entrega', 'Amount received')} htmlFor="payment-amount" name="amount" hint={c('Puede ser solo una parte.', 'It can be just a part.')} required><input id="payment-amount" type="number" inputMode="decimal" min="0.01" max={pending.toFixed(2)} step="0.01" value={form.amount} onChange={(event) => setForm({ ...form, amount: event.target.value })} required /></Field>
    <Field label={c('Forma de cobro', 'Collection method')} htmlFor="payment-method" name="method" required><select id="payment-method" value={form.method} onChange={(event) => setForm({ ...form, method: event.target.value as CollectionMethod })}>{collectionMethods.filter((item) => item !== 'DIRECT_DEBIT').map((item) => <option key={item} value={item}>{pick(collectionMethodLabels[item], language)}</option>)}</select></Field>
    <Field label={c('Fecha de cobro', 'Collection date')} htmlFor="payment-date" name="collectionDate" required><input id="payment-date" type="date" value={form.collectionDate} max={localIsoDate()} onChange={(event) => setForm({ ...form, collectionDate: event.target.value })} required /></Field>
    {form.method === 'CASH' && <Field label={c('Caja', 'Cash register')} htmlFor="payment-cash" name="cashSessionId" hint={registers.length ? undefined : c('No hay ninguna caja con sesión abierta.', 'There is no register with an open session.')}><select id="payment-cash" value={form.cashSessionId} onChange={(event) => setForm({ ...form, cashSessionId: event.target.value })}><option value="">{c('No anotar en caja', 'Do not record in a register')}</option>{registers.map((register) => <option key={register.id} value={register.openSessionId ?? ''}>{register.code} · {register.name}</option>)}</select></Field>}
    <Field label={c('Notas', 'Notes')} htmlFor="payment-notes" name="notes" wide><input id="payment-notes" maxLength={500} value={form.notes} onChange={(event) => setForm({ ...form, notes: event.target.value })} /></Field>
  </div>{error && <div className="form-error" role="alert">{error}</div>}<FormActions onCancel={onCancel} saving={saving} submitLabel={submitLabel} /></FormErrors></form>
}
