// Node 22+. Only run against an isolated, disposable PERA instance.
import { setTimeout as sleep } from 'node:timers/promises'
import { performance } from 'node:perf_hooks'

const port = Number(process.env.PERA_LOAD_PORT || 18080)
const limit = Number(process.env.PERA_LOAD_USERS || 400)
const seconds = Number(process.env.PERA_LOAD_SECONDS || 60)
const password = process.env.PERA_LOAD_PASSWORD
const username = process.env.PERA_LOAD_USER
if (process.env.PERA_LOAD_CONFIRM !== 'LOCAL_TEST' || !username || !password ||
    ![8080,18080].includes(port) || ![1,10,100,200,300,400].includes(limit) ||
    !Number.isInteger(seconds) || seconds < 10 || seconds > 600) {
  throw Error('Usa solo el entorno de pruebas local. Consulta docs/37-pruebas-docker-y-carga.md')
}
const base = 'http://127.0.0.1:' + port + '/api/v1/'
if (port === 18080 && process.env.PERA_LAB_MFA_REQUIRED !== 'false')
  throw Error('Primero prepara el laboratorio de carga. Consulta docs/37-pruebas-docker-y-carga.md')
const sessions = []
const routes = ['customers?size=10','documents?size=10','products?size=10','auth/session']
let stopping = false
process.on('SIGINT', () => { stopping = true })

async function request(path, token, body) {
  const response = await fetch(base + path, {
    method: body || path === 'auth/logout' ? 'POST' : 'GET',
    headers: token ? { Authorization: 'Bearer ' + token } : { 'Content-Type': 'application/json' },
    body: body && JSON.stringify(body), redirect: 'error', signal: AbortSignal.timeout(8000)
  })
  const data = await response.text()
  if (response.status !== (path === 'auth/session' || path === 'auth/logout' ? 204 : 200))
    throw Error('HTTP ' + response.status)
  if (data) return JSON.parse(data)
}
async function enroll(target) {
  // Rate-limit logins separately. Do not retry failed credentials.
  while (!stopping && sessions.length < target) {
    const started = performance.now()
    const result = await request('auth/login', null, { username, password })
    if (!result?.accessToken || result.otpRequired || result.companySelectionRequired)
      throw Error('Se requiere una cuenta de laboratorio de una empresa sin MFA. No desactives MFA en el cliente.')
    sessions.push(result.accessToken)
    await sleep(Math.max(0,250 - (performance.now()-started)))
  }
}
async function stage(target) {
  await enroll(target)
  if (stopping) return
  const started = performance.now()
  const end = started + seconds * 1000
  const timings = []
  const errors = {}
  let failed = 0
  await Promise.all(sessions.map(async (token, n) => {
    await sleep(n * 4000 / target)
    let i = n
    while (!stopping && performance.now() < end) {
      const path = routes[i++ % routes.length]
      const t = performance.now()
      try {
        const response = await request(path, token)
        if (path !== 'auth/session' && !Array.isArray(response?.content)) throw Error('unexpected payload')
      } catch (e) {
        const key = path + ' ' + e.message
        errors[key] = (errors[key] || 0) + 1
        failed++
      }
      timings.push(performance.now()-t)
      if (failed >= 10 && failed / timings.length > 0.05) stopping = true
      await sleep(3500 + Math.random()*1000)
    }
  }))
  timings.sort((a,b) => a-b)
  const percentile = p => Math.round(timings[Math.ceil(p*timings.length)-1])
  const p95 = percentile(.95)
  const ok = !stopping && timings.length >= target && failed/timings.length < .01 && p95 < 1000
  console.log(JSON.stringify({sessions:target,seconds,requests:timings.length,failed,errors,
    p50ms:percentile(.5),p95ms:p95,p99ms:percentile(.99),ok}))
  if (!ok) throw Error('Prueba detenida por interrupción o umbral de calidad.')
}
try {
  for (const target of (limit<100 ? [limit] : [100,200,300,400].filter(n => n<=limit))) await stage(target)
} catch (e) {
  console.error(e.message)
  process.exitCode = 1
} finally {
  let failed = 0
  while (sessions.length) {
    await Promise.all(sessions.splice(0,5).map(token =>
      request('auth/logout',token).catch(() => { failed++ })))
    await sleep(75)
  }
  console.log('Cierres sin confirmar:',failed)
  if (failed) process.exitCode = 1
}
