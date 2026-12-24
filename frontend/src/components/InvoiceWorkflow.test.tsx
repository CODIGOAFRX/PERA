import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { beforeEach, expect, it, vi } from 'vitest'
import { I18nProvider } from '../i18n/I18nProvider'
import { ConfirmProvider } from './ConfirmDialog'
import { InvoiceStatus } from './InvoiceWorkflow'

const { api } = vi.hoisted(() => ({ api: vi.fn() }))
vi.mock('../lib/api', async (original) => ({ ...(await original<typeof import('../lib/api')>()), apiFetch: api }))
vi.mock('../auth/AuthContext', () => ({ useAuth: () => ({ hasPermission: () => true }) }))

const route = { provider: 'VERIFACTI', environment: 'TEST', state: 'UNKNOWN', message: 'Alta sin confirmar.', attempts: 1, history: [] }
const view = () => render(<I18nProvider><ConfirmProvider><InvoiceStatus id="d1" legacy={null}>{null}</InvoiceStatus></ConfirmProvider></I18nProvider>)

beforeEach(() => api.mockReset())

it('lets an administrator settle an unconfirmed submission, only after confirming', async () => {
  api.mockResolvedValueOnce(route).mockResolvedValueOnce({ ...route, state: 'RETRY', message: 'No consta en el proveedor' })
  view()
  expect(await screen.findByRole('button', { name: 'Está en el proveedor' })).toBeDisabled()
  fireEvent.click(screen.getByRole('button', { name: 'No está: permitir otro envío' }))
  expect(await screen.findByText(/se duplicaría/)).toBeInTheDocument()
  expect(api).toHaveBeenCalledTimes(1)
  fireEvent.click(screen.getByRole('button', { name: 'Confirmar' }))
  await waitFor(() => expect(api).toHaveBeenCalledWith('/api/v1/documents/d1/fiscal-route/resolution',
    { method: 'POST', body: JSON.stringify({ outcome: 'NOT_FOUND' }) }))
  expect(await screen.findByRole('button', { name: 'Enviar a Verifacti' })).toBeInTheDocument()
})

it('offers no manual resolution for an accepted invoice', async () => {
  api.mockResolvedValue({ ...route, state: 'ACCEPTED' })
  view()
  expect(await screen.findByText('Aceptada')).toBeInTheDocument()
  expect(screen.queryByText('Resolver a mano')).not.toBeInTheDocument()
})
