import { useEffect, useState } from 'react'
import { ShieldCheck } from 'lucide-react'
import QRCode from 'qrcode'
import { useAuth } from '../auth/AuthContext'
import { useTranslation } from '../i18n/I18nProvider'
import { apiFetch, errorMessage } from '../lib/api'
import { DEMO_MODE } from '../lib/demo'
import { Modal } from './Modal'
import './security.css'

interface Device {
  id: string
  device: string
  company: string
  created: string
  seen: string
  expires: string
  current: boolean
}
interface Status { enabled: boolean; required: boolean; remaining: number; devices: Device[] }
const base = '/api/v1/auth/'

/** `compact` deja solo el icono, para las cabeceras estrechas del TPV y del almacén móvil. */
export function SecurityButton({ compact = false, className }: { compact?: boolean; className?: string }) {
  const { language } = useTranslation()
  const [open, setOpen] = useState(false)
  const label = language === 'es' ? 'Seguridad y dispositivos' : 'Security and devices'
  if (DEMO_MODE) return null
  return <>
    <button type="button" className={className ?? (compact ? undefined : 'nav-link')} aria-label={label} title={label} onClick={() => setOpen(true)}>
      <ShieldCheck size={compact ? 18 : 17} />{!compact && <span>{label}</span>}
    </button>
    {open && <SecurityPanel onClose={() => setOpen(false)} />}
  </>
}

export function SecurityPanel({ mandatory = false, onClose }: { mandatory?: boolean; onClose?: () => void }) {
  const { identity, logout } = useAuth()
  const { language, locale } = useTranslation()
  const c = (es: string, en: string) => language === 'es' ? es : en
  const date = (value: string) => new Date(value).toLocaleString(locale)
  const [status, setStatus] = useState<Status>()
  const [secret, setSecret] = useState('')
  const [qr, setQr] = useState('')
  const [codes, setCodes] = useState<string[]>([])
  const [password, setPassword] = useState('')
  const [replacement, setReplacement] = useState('')
  const [code, setCode] = useState('')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [saved, setSaved] = useState(false)

  async function load() {
    setStatus(await apiFetch<Status>(base + 'security'))
  }
  useEffect(() => { void load().catch(e => setError(errorMessage(e))) }, [])

  async function run(action: () => Promise<void>) {
    setError('')
    setBusy(true)
    try { await action(); await load() }
    catch (e) { setError(errorMessage(e)) }
    finally { setBusy(false) }
  }
  function change(op: string) {
    if (op === 'disable' && !window.confirm(c('¿Desactivar el doble factor y anular tus códigos de recuperación?', 'Turn off two-factor sign-in and cancel your recovery codes?'))) return
    if (op === 'renew' && !window.confirm(c('¿Sustituir todos los códigos de recuperación?', 'Replace all recovery codes?'))) return
    void run(async () => {
      const result = await apiFetch<{ secret?: string; codes?: string[] }>(base + 'factor/' + op, {
        method: 'POST', body: JSON.stringify({ password, code: code.trim() }),
      })
      setCode('')
      setSecret(result.secret || '')
      setCodes(result.codes || [])
      setSaved(false)
      if (result.secret) {
        const label = encodeURIComponent(identity?.username || 'Cuenta')
        setQr(await QRCode.toDataURL('otpauth://totp/PERA:' + label + '?issuer=PERA&secret=' + result.secret, { width: 200 }))
      } else {
        setPassword('')
        setQr('')
      }
    })
  }
  async function changePassword() {
    setBusy(true)
    try {
      await apiFetch(base + 'password', { method: 'POST', body: JSON.stringify({ password, code: code.trim(), replacement }) })
      logout(true)
    } catch (e) { setError(errorMessage(e)) }
    finally { setBusy(false) }
  }
  function revoke(id: string) {
    void run(() => apiFetch<void>(base + 'sessions/' + id, { method: 'DELETE' }))
  }
  function close() {
    if (codes.length && !saved) { setError(c('Confirma que has guardado tus códigos antes de salir.', 'Confirm that you have saved your codes before leaving.')); return }
    if (mandatory) logout()
    else onClose?.()
  }
  return <Modal open title={c('Seguridad y dispositivos', 'Security and devices')} description={identity?.username} onClose={close}>
    <div className="modal-body security-panel">
      {error && <div role="alert" className="form-error">{error}</div>}
      {codes.length > 0 ? <>
        <strong>{c('Doble factor activo · Guarda estos códigos ahora', 'Two-factor sign-in is on · Save these codes now')}</strong>
        <p>{c('Guárdalos fuera de PERA en un lugar seguro. Cada uno sirve una vez en lugar del código del móvil. Solo se muestran ahora.', 'Keep them somewhere safe outside PERA. Each one works once instead of the phone code. They are only shown now.')}</p>
        <pre>{codes.join('\n')}</pre>
        <label><input type="checkbox" checked={saved} onChange={e => setSaved(e.target.checked)} /> {c('He guardado mis códigos', 'I have saved my codes')}</label>
        <button className="button button-primary" disabled={!saved} onClick={close}>{mandatory ? c('Volver a entrar con el siguiente código', 'Sign in again with the next code') : c('Terminar', 'Finish')}</button>
      </> : status && <>
        <strong>{c('Doble factor', 'Two-factor sign-in')} · {status.enabled ? c('Activado', 'On') : status.required ? c('Obligatorio', 'Required') : c('Sin activar', 'Off')}</strong>
        <p>{status.enabled ? c('Códigos de recuperación disponibles', 'Recovery codes left') + ' — ' + status.remaining :
          c('Usa una aplicación como Google Authenticator o Microsoft Authenticator. Confirma tu contraseña para empezar.', 'Use an app such as Google Authenticator or Microsoft Authenticator. Confirm your password to start.')}</p>
        {mandatory && status.enabled ? <button className="button button-primary" onClick={logout}>{c('Volver a entrar', 'Sign in again')}</button> : <>
          <label>{c('Contraseña actual', 'Current password')}<input type="password" autoComplete="current-password" value={password} onChange={e => setPassword(e.target.value)} /></label>
          {secret && <>
            <p>{c('Escanea el QR con tu aplicación o introduce esta clave manualmente. Caduca en 10 minutos. No la compartas.', 'Scan the QR with your app or type this key. It expires in 10 minutes. Do not share it.')}</p>
            {qr && <img width="200" height="200" src={qr} alt={c('QR de configuración del autenticador', 'Authenticator setup QR')} />}
            <code>{secret}</code>
          </>}
          {(secret || status.enabled) && <label>{c('Código del móvil', 'Phone code')}{status.enabled && c(' o de recuperación', ' or recovery code')}
            <input autoComplete="one-time-code" maxLength={24} value={code} onChange={e => setCode(e.target.value)} /></label>}
          <small>{c('Al confirmar un cambio se cerrarán las otras sesiones. Espera al siguiente código para volver a entrar.', 'Confirming a change signs out the other sessions. Wait for the next code to sign in again.')}</small>
          <div className="security-actions">
            <button className="button button-primary" disabled={busy || !password || (!!secret || status.enabled) && !code}
              onClick={() => change(status.enabled ? 'renew' : secret ? 'confirm' : 'start')}>
              {status.enabled ? c('Renovar códigos', 'Renew codes') : secret ? c('Confirmar y activar', 'Confirm and turn on') : c('Configurar doble factor', 'Set up two-factor sign-in')}
            </button>
            {status.enabled && !status.required && <button className="button" disabled={busy || !password || !code} onClick={() => change('disable')}>{c('Desactivar', 'Turn off')}</button>}
            {secret && <button className="button" disabled={busy} onClick={() => { setSecret(''); setQr(''); setCode('') }}>{c('Cancelar', 'Cancel')}</button>}
          </div>
        </>}
        {!mandatory && !secret && <details>
          <summary>{c('Cambiar contraseña', 'Change password')}</summary>
          <p>{c('Rellena arriba la contraseña actual y, si usas doble factor, un código sin utilizar. El cambio cerrará todas las sesiones.', 'Fill in the current password above and, with two-factor sign-in, an unused code. The change signs out every session.')}</p>
          <label>{c('Nueva contraseña · mínimo 15 caracteres', 'New password · at least 15 characters')}<input type="password" autoComplete="new-password" value={replacement} onChange={e => setReplacement(e.target.value)} /></label>
          <button className="button" disabled={busy || replacement.length < 15 || !password || status.enabled && !code} onClick={changePassword}>{c('Cambiar y cerrar sesiones', 'Change and sign out')}</button>
        </details>}
        <strong>{c('Sesiones activas', 'Active sessions')} ({status.devices.length})</strong>
        {status.devices.map(d => <div key={d.id} className="security-device">
          <div><strong>{d.device} {d.current && c('· Esta sesión', '· This session')}</strong>
            <small>{d.company} · {c('Inicio', 'Started')} {date(d.created)}</small>
            <small>{c('Último acceso', 'Last seen')} {date(d.seen)} · {c('Caduca', 'Expires')} {date(d.expires)}</small></div>
          <button className="button" disabled={busy} onClick={() => d.current ? logout() : revoke(d.id)}>{c('Cerrar sesión', 'Sign out')}</button>
        </div>)}
        {status.devices.length > 1 && <button className="button" disabled={busy} onClick={() => revoke('others')}>{c('Cerrar las demás sesiones', 'Sign out the other sessions')}</button>}
      </>}
    </div>
  </Modal>
}
