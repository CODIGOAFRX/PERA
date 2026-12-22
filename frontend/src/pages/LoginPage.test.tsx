import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { LoginPage } from './LoginPage'
import { I18nProvider } from '../i18n/I18nProvider'

const { loginMock } = vi.hoisted(() => ({ loginMock: vi.fn() }))
vi.mock('../auth/AuthContext', () => ({ useAuth: () => ({ login: loginMock }) }))

describe('LoginPage', () => {
  beforeEach(() => loginMock.mockReset())

  const fillCredentials = () => {
    fireEvent.change(document.getElementById('username')!, { target: { value: 'usuario.prueba' } })
    fireEvent.change(document.getElementById('password')!, { target: { value: 'clave-de-prueba' } })
  }

  it('starts empty and submits the credentials typed by the user', async () => {
    loginMock.mockResolvedValueOnce({ accessToken: 'token', companySelectionRequired: false, companies: [], expiresInSeconds: 3600, tokenType: 'Bearer' })
    render(<I18nProvider><LoginPage /></I18nProvider>)

    // No default account or password may ship in the login form.
    expect(document.getElementById('username')).toHaveValue('')
    expect(document.getElementById('password')).toHaveValue('')
    fillCredentials()
    fireEvent.click(screen.getByRole('button', { name: /entrar/i }))

    await waitFor(() => expect(loginMock).toHaveBeenCalledWith('usuario.prueba', 'clave-de-prueba', undefined))
  })

  it('shows company choices returned by the backend', async () => {
    loginMock.mockResolvedValueOnce({ accessToken: null, companySelectionRequired: true, companies: [{ id: '1', code: 'DEMO', name: 'PERA Demo' }], expiresInSeconds: 0, tokenType: null })
    render(<I18nProvider><LoginPage /></I18nProvider>)
    fillCredentials()
    fireEvent.click(screen.getByRole('button', { name: /entrar/i }))

    expect(await screen.findByText('Elige una empresa')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: /PERA Demo/i })).toBeInTheDocument()
  })
  it('requests a second factor without starting a session', async () => {
    loginMock.mockResolvedValueOnce({ otpRequired: true, companies: [] }).mockResolvedValueOnce({ companies: [] })
    render(<I18nProvider><LoginPage /></I18nProvider>)
    fillCredentials()
    fireEvent.click(screen.getByRole('button', { name: /entrar/i }))
    fireEvent.change(await screen.findByLabelText(/Código de autenticación/), { target: { value: '001234' } })
    fireEvent.click(screen.getByRole('button', { name: /entrar/i }))
    await waitFor(() => expect(loginMock).toHaveBeenLastCalledWith('usuario.prueba', 'clave-de-prueba', undefined, '001234'))
  })
})
