import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { beforeEach, expect, it, vi } from 'vitest'
import { ConfirmProvider } from '../components/ConfirmDialog'
import { ToastProvider } from '../components/Toast'
import { I18nProvider } from '../i18n/I18nProvider'
import { BillingPage } from './BillingPage'

const { api } = vi.hoisted(() => ({ api: vi.fn() }))
vi.mock('../lib/api', async (original) => ({ ...(await original<typeof import('../lib/api')>()), apiFetch: api }))
vi.mock('../auth/AuthContext', () => ({ useAuth: () => ({ hasPermission: () => true, hasRole: () => true }) }))

const group = (id: string, customerName: string, total: number, extra = {}) => ({
  customerId: customerName, customerCode: 'C1', customerName, currency: 'EUR', invoiceDate: '2026-12-24', series: 'Factura',
  netAmount: total, taxAmount: 0, totalAmount: total, warnings: [], notes: [{ id, number: `ALB-${id}`, issueDate: '2026-12-20', reference: null, total }], ...extra,
})
const posted = (path: string) => api.mock.calls.filter(([url, init]) => url === path && init?.method === 'POST').map(([, init]) => JSON.parse(String(init.body)))

beforeEach(() => {
  api.mockReset(); localStorage.clear()
  api.mockImplementation((path: string, init?: RequestInit) => {
    if (path === '/api/v1/billing/pending') return Promise.resolve([
      { calendarId: 'k1', name: 'Fin de mes', through: '2026-11-30', dueNotes: 3, pendingNotes: 5 },
      { calendarId: 'k2', name: 'Viernes', through: '2026-12-18', dueNotes: 0, pendingNotes: 1 },
      { calendarId: null, name: null, through: null, dueNotes: 0, pendingNotes: 2 }])
    if (path === '/api/v1/billing/preview') return Promise.resolve([group('1', 'Ana', 100), group('2', 'Bea', 200), group('3', 'Cero', 0, { warnings: ['ZERO_TOTAL'] }), group('4', 'Dora', 5), group('5', 'Eva', 0, { warnings: ['SIMPLIFIED_SERIES'] })])
    if (path === '/api/v1/documents/issuance-options') return Promise.resolve({ enabled: false, banks: [] })
    if (path === '/api/v1/billing/invoices') {
      return JSON.parse(String(init?.body)).documentIds[0] === '1' ? Promise.reject(new Error('El cliente no tiene NIF.')) : Promise.resolve({ id: 'f2', number: 'FAC-2' })
    }
    return Promise.resolve([])
  })
})

it('propone lo que toca, expide lo elegido y sigue aunque una factura falle', async () => {
  render(<I18nProvider><ToastProvider><ConfirmProvider><BillingPage /></ConfirmProvider></ToastProvider></I18nProvider>)
  expect(await screen.findByLabelText('Facturar Fin de mes')).toBeChecked()
  expect(screen.getByLabelText('Facturar Viernes')).not.toBeChecked()
  fireEvent.change(screen.getByLabelText(/Base mínima/), { target: { value: '0' } })
  fireEvent.click(screen.getByRole('button', { name: 'Preparar facturas' }))
  expect(await screen.findByLabelText('Seleccionar Cero, ALB-3')).not.toBeChecked()
  expect(screen.getByLabelText('Seleccionar Eva, ALB-5')).not.toBeChecked()
  expect(screen.getByText(/no admite completas/)).toBeInTheDocument()
  expect(posted('/api/v1/billing/preview')[0]).toMatchObject({ calendarIds: ['k1'], withoutCalendar: false, through: null, grouping: null })
  fireEvent.change(screen.getByLabelText(/Base mínima/), { target: { value: '50' } })
  expect(screen.queryByText('Dora')).not.toBeInTheDocument()
  const issue = screen.getByRole('button', { name: 'Expedir 2 facturas' })
  await waitFor(() => expect(issue).toBeEnabled())
  fireEvent.click(issue)
  fireEvent.click(await screen.findByRole('button', { name: /Confirmar|Aceptar|Continuar/ }))
  expect(await screen.findByText('1 factura expedida')).toBeInTheDocument()
  expect(screen.getByText(/El cliente no tiene NIF/)).toBeInTheDocument()
  expect(posted('/api/v1/billing/invoices').map((body) => body.documentIds)).toEqual([['1'], ['2']])
})

it('cambiar una condición descarta la propuesta', async () => {
  render(<I18nProvider><ToastProvider><ConfirmProvider><BillingPage /></ConfirmProvider></ToastProvider></I18nProvider>)
  fireEvent.click(await screen.findByRole('button', { name: 'Preparar facturas' }))
  await screen.findByText('Ana')
  fireEvent.change(screen.getByLabelText('Agrupación'), { target: { value: 'DOCUMENT' } })
  expect(screen.queryByText('Ana')).not.toBeInTheDocument()
})
