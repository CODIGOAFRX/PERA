import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { beforeEach, expect, it, vi } from 'vitest'
import { I18nProvider } from '../../i18n/I18nProvider'
import type { CommercialDocument } from '../../types/api'
import { ToastProvider } from '../Toast'
import { DocumentCollections } from './DocumentCollections'

const { api, permissions } = vi.hoisted(() => ({ api: vi.fn(), permissions: { list: [] as string[] } }))
vi.mock('../../lib/api', async (original) => ({ ...(await original<typeof import('../../lib/api')>()), apiFetch: api }))
vi.mock('../../auth/AuthContext', () => ({ useAuth: () => ({ hasPermission: (permission: string) => permissions.list.includes(permission) }) }))

const document = (type: string) => ({ id: 'd1', number: 'F-1', type, status: 'CONFIRMED', currency: 'EUR', totalAmount: 121 }) as CommercialDocument
const receipt = { id: 'r1', receiptNumber: 'REC-1', dueDate: '2099-01-10', amount: 121, status: 'PENDING', remittanceId: null }
let state: Record<string, unknown>

beforeEach(() => {
  permissions.list = ['finance:read', 'finance:write']
  state = { total: 121, collected: 0, pending: 121, prepared: true, receipts: [receipt], advances: [], invoiceUpdated: true }
  api.mockReset()
  api.mockImplementation((path: string) => Promise.resolve(path === '/api/v1/cash-registers' ? [] : state))
})

const view = (type = 'INVOICE') => render(<I18nProvider><ToastProvider><DocumentCollections document={document(type)} /></ToastProvider></I18nProvider>)
const body = (method: string, path: string) => JSON.parse(String(api.mock.calls.find(([url, init]) => url === path && init?.method === method)?.[1].body))

it('records a part payment with its own method', async () => {
  view()
  fireEvent.click(await screen.findByRole('button', { name: 'Registrar cobro' }))
  fireEvent.change(screen.getByLabelText(/^Importe que entrega/), { target: { value: '50.25' } })
  fireEvent.change(screen.getByLabelText(/^Forma de cobro/), { target: { value: 'CARD' } })
  fireEvent.click(screen.getByRole('button', { name: 'Registrar cobro' }))
  expect(await screen.findByText('Cobro registrado.')).toBeInTheDocument()
  expect(body('POST', '/api/v1/receipts/documents/d1/payments')).toMatchObject({ amount: 50.25, method: 'CARD', cashSessionId: null })
})

it('only saves due dates that add up to the pending amount', async () => {
  view()
  fireEvent.click(await screen.findByRole('button', { name: 'Cambiar vencimientos' }))
  fireEvent.change(screen.getByLabelText('Importe del vencimiento 1'), { target: { value: '60.10' } })
  expect(screen.getByRole('button', { name: 'Guardar vencimientos' })).toBeDisabled()
  fireEvent.click(screen.getByRole('button', { name: 'Añadir vencimiento' }))
  expect(screen.getByLabelText('Importe del vencimiento 2')).toHaveValue(60.9)
  fireEvent.click(screen.getByRole('button', { name: 'Guardar vencimientos' }))
  await waitFor(() => expect(body('PUT', '/api/v1/receipts/documents/d1/schedule').installments).toEqual([
    { dueDate: '2099-01-10', amount: 60.1 }, { dueDate: '2099-01-10', amount: 60.9 }]))
})

it('offers advances on an order and hides everything without permission', async () => {
  state = { ...state, prepared: false, receipts: [] }
  const { unmount } = view('SALES_ORDER')
  expect(await screen.findByRole('button', { name: 'Entrega a cuenta' })).toBeInTheDocument()
  expect(screen.queryByRole('button', { name: 'Generar vencimientos' })).toBeNull()
  unmount(); api.mockClear(); permissions.list = []
  view('SALES_ORDER')
  expect(api).not.toHaveBeenCalled()
})
