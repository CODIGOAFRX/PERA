import { render, screen, fireEvent, waitFor } from '@testing-library/react'
import { vi, it, expect } from 'vitest'
import { I18nProvider } from '../i18n/I18nProvider'
import { SecurityPanel } from './SecurityPanel'
import { apiFetch } from '../lib/api'

vi.mock('../auth/AuthContext', () => ({ useAuth: () => ({ identity: { username: 'QA' }, logout: vi.fn() }) }))
vi.mock('../lib/api', () => ({ apiFetch: vi.fn(), errorMessage: String }))
vi.mock('qrcode', () => ({ default: { toDataURL: async () => 'data:image/png;base64,QQ==' } }))

it('requires confirmation of saved recovery codes and never offers disabling mandatory MFA', async () => {
  const state = { required: true, enabled: false, devices: [] }
  vi.mocked(apiFetch).mockResolvedValueOnce(state).mockResolvedValueOnce({ secret: 'TEMP' })
    .mockResolvedValueOnce(state).mockResolvedValueOnce({ codes: ['temporary-code'] }).mockResolvedValueOnce({ ...state, enabled: true })
  render(<I18nProvider><SecurityPanel mandatory /></I18nProvider>)
  fireEvent.change(await screen.findByLabelText('Contraseña actual'), { target: { value: 'sample' } })
  fireEvent.click(screen.getByText('Configurar doble factor'))
  fireEvent.change(await screen.findByLabelText('Código del móvil'), { target: { value: '123456' } })
  await waitFor(() => expect(screen.getByText('Confirmar y activar')).toBeEnabled())
  fireEvent.click(screen.getByText('Confirmar y activar'))
  expect(await screen.findByText('temporary-code')).toBeInTheDocument()
  expect(screen.queryByText('Desactivar')).not.toBeInTheDocument()
  expect(screen.getByText(/Volver a entrar/)).toBeDisabled()
  fireEvent.click(screen.getByRole('checkbox'))
  expect(screen.getByText(/Volver a entrar/)).toBeEnabled()
})
