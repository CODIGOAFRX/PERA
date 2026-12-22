import { useEffect, useState } from 'react'
import { ShieldCheck } from 'lucide-react'
import QRCode from 'qrcode'
import { useAuth } from '../auth/AuthContext'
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
const date = (value: string) => new Date(value).toLocaleString()

export function SecurityButton() {
  const [open, setOpen] = useState(false)
  if (DEMO_MODE) return null
  return <>
    <button type="button" className="nav-link" aria-label="Seguridad y dispositivos" title="Seguridad y dispositivos" onClick={() => setOpen(true)}>
      <ShieldCheck size={17} /><span>Seguridad y dispositivos</span>
    </button>
    {open && <SecurityPanel onClose={() => setOpen(false)} />}
  </>
}

export function SecurityPanel({ mandatory = false, onClose }: { mandatory?: boolean; onClose?: () => void }) {
  const { identity, logout } = useAuth()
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
    if (op === 'disable' && !window.confirm('¿Desactivar el doble factor y anular tus códigos de recuperación?')) return
    if (op === 'renew' && !window.confirm('¿Sustituir todos los códigos de recuperación?')) return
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
    if (codes.length && !saved) { setError('Confirma que has guardado tus códigos antes de salir.'); return }
    if (mandatory) logout()
    else onClose?.()
  }
  return <Modal open title="Seguridad y dispositivos" description={identity?.username} onClose={close}>
    <div className="modal-body security-panel">
      {error && <div role="alert" className="form-error">{error}</div>}
      {codes.length > 0 ? <>
        <strong>Doble factor activo · Guarda estos códigos ahora</strong>
        <p>Guárdalos fuera de PERA en un lugar seguro. Cada uno sirve una vez en lugar del código del móvil. Solo se muestran ahora.</p>
        <pre>{codes.join('\n')}</pre>
        <label><input type="checkbox" checked={saved} onChange={e => setSaved(e.target.checked)} /> He guardado mis códigos</label>
        <button className="button button-primary" disabled={!saved} onClick={close}>{mandatory ? 'Volver a entrar con el siguiente código' : 'Terminar'}</button>
      </> : status && <>
        <strong>Doble factor · {status.enabled ? 'Activado' : status.required ? 'Obligatorio' : 'Sin activar'}</strong>
        <p>{status.enabled ? 'Códigos de recuperación disponibles — ' + status.remaining :
          'Usa una aplicación como Google Authenticator o Microsoft Authenticator. Confirma tu contraseña para empezar.'}</p>
        {mandatory && status.enabled ? <button className="button button-primary" onClick={logout}>Volver a entrar</button> : <>
          <label>Contraseña actual<input type="password" autoComplete="current-password" value={password} onChange={e => setPassword(e.target.value)} /></label>
          {secret && <>
            <p>Escanea el QR con tu aplicación o introduce esta clave manualmente. Caduca en 10 minutos. No la compartas.</p>
            {qr && <img width="200" height="200" src={qr} alt="QR de configuración del autenticador" />}
            <code>{secret}</code>
          </>}
          {(secret || status.enabled) && <label>Código del móvil{status.enabled && ' o de recuperación'}
            <input autoComplete="one-time-code" maxLength={24} value={code} onChange={e => setCode(e.target.value)} /></label>}
          <small>Al confirmar un cambio se cerrarán las otras sesiones. Espera al siguiente código para volver a entrar.</small>
          <div className="security-actions">
            <button className="button button-primary" disabled={busy || !password || (!!secret || status.enabled) && !code}
              onClick={() => change(status.enabled ? 'renew' : secret ? 'confirm' : 'start')}>
              {status.enabled ? 'Renovar códigos' : secret ? 'Confirmar y activar' : 'Configurar doble factor'}
            </button>
            {status.enabled && !status.required && <button className="button" disabled={busy || !password || !code} onClick={() => change('disable')}>Desactivar</button>}
            {secret && <button className="button" disabled={busy} onClick={() => { setSecret(''); setQr(''); setCode('') }}>Cancelar</button>}
          </div>
        </>}
        {!mandatory && !secret && <details>
          <summary>Cambiar contraseña</summary>
          <p>Rellena arriba la contraseña actual y, si usas doble factor, un código sin utilizar. El cambio cerrará todas las sesiones.</p>
          <label>Nueva contraseña · mínimo 15 caracteres<input type="password" autoComplete="new-password" value={replacement} onChange={e => setReplacement(e.target.value)} /></label>
          <button className="button" disabled={busy || replacement.length < 15 || !password || status.enabled && !code} onClick={changePassword}>Cambiar y cerrar sesiones</button>
        </details>}
        <strong>Sesiones activas ({status.devices.length})</strong>
        {status.devices.map(d => <div key={d.id} className="security-device">
          <div><strong>{d.device} {d.current && '· Esta sesión'}</strong>
            <small>{d.company} · Inicio {date(d.created)}</small>
            <small>Último acceso {date(d.seen)} · Caduca {date(d.expires)}</small></div>
          <button className="button" disabled={busy} onClick={() => d.current ? logout() : revoke(d.id)}>Cerrar sesión</button>
        </div>)}
        {status.devices.length > 1 && <button className="button" disabled={busy} onClick={() => revoke('others')}>Cerrar las demás sesiones</button>}
      </>}
    </div>
  </Modal>
}
