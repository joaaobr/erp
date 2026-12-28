import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import { api } from '@/services/http'
import { useAuthStore } from './auth'

vi.mock('@/services/http', () => ({
  api: {
    get: vi.fn(),
    post: vi.fn(),
  },
}))

const SESSION_KEY = 'comercialhub.session.v1'
const SELECTION_KEY = 'comercialhub.selection.v1'

const futureIso = (offsetMs = 60 * 60 * 1000) => new Date(Date.now() + offsetMs).toISOString()

const companyA = { id: 'company-a', name: 'Loja A', status: 'ACTIVE' }
const companyB = { id: 'company-b', name: 'Loja B', status: 'ACTIVE' }

const companies = [
  { companyId: 'company-a', companyName: 'Loja A', role: 'OWNER' },
  { companyId: 'company-b', companyName: 'Loja B', role: 'OPERATOR' },
]

function makeSession(overrides = {}) {
  return {
    accessToken: 'access-a',
    tokenType: 'Bearer',
    expiresInSeconds: 7200,
    expiresAt: futureIso(),
    user: { id: 'user-1', name: 'Maria', email: 'maria@exemplo.com', status: 'ACTIVE' },
    activeCompany: companyA,
    role: 'OWNER',
    companies: [companies[0]],
    ...overrides,
  }
}

function makeSelection(overrides = {}) {
  return {
    selectionToken: 'selection-1',
    tokenType: 'Bearer',
    expiresInSeconds: 600,
    expiresAt: futureIso(),
    companies,
    ...overrides,
  }
}

describe('useAuthStore', () => {
  let store

  beforeEach(() => {
    setActivePinia(createPinia())
    store = useAuthStore()
    localStorage.clear()
    sessionStorage.clear()
    vi.clearAllMocks()
  })

  it('faz login e seleciona automaticamente a única empresa disponível', async () => {
    const session = makeSession()
    api.post
      .mockResolvedValueOnce({ data: makeSelection({ companies: [companies[0]] }) })
      .mockResolvedValueOnce({ data: session })

    const result = await store.login({ email: 'maria@exemplo.com', password: 'SenhaForte123' })

    expect(result).toEqual({ requiresSelection: false })
    expect(api.post).toHaveBeenNthCalledWith(1, '/auth/login', {
      email: 'maria@exemplo.com',
      password: 'SenhaForte123',
    })
    expect(api.post).toHaveBeenNthCalledWith(
      2,
      '/auth/select-company',
      { companyId: 'company-a' },
      { headers: { Authorization: 'Bearer selection-1' } },
    )
    expect(store.isAuthenticated).toBe(true)
    expect(store.isAdmin).toBe(true)
    expect(store.isOwner).toBe(true)
    expect(store.activeCompany).toEqual(companyA)
    expect(store.role).toBe('OWNER')
    expect(JSON.parse(localStorage.getItem(SESSION_KEY)).accessToken).toBe('access-a')
    expect(sessionStorage.getItem(SELECTION_KEY)).toBeNull()
  })

  it('mantém o token de seleção quando o usuário tem mais de uma empresa', async () => {
    api.post.mockResolvedValueOnce({ data: makeSelection() })

    const result = await store.login({ email: 'maria@exemplo.com', password: 'SenhaForte123' })

    expect(result).toEqual({ requiresSelection: true, companies })
    expect(api.post).toHaveBeenCalledTimes(1)
    expect(store.isAuthenticated).toBe(false)
    expect(store.hasPendingSelection).toBe(true)
    expect(JSON.parse(sessionStorage.getItem(SELECTION_KEY)).selectionToken).toBe('selection-1')
    expect(localStorage.getItem(SESSION_KEY)).toBeNull()
  })

  it('troca o token de seleção pela sessão da empresa escolhida', async () => {
    const sessionB = makeSession({
      accessToken: 'access-b',
      activeCompany: companyB,
      role: 'OPERATOR',
      companies,
    })
    api.post
      .mockResolvedValueOnce({ data: makeSelection({ selectionToken: 'selection-2' }) })
      .mockResolvedValueOnce({ data: sessionB })
    await store.login({ email: 'maria@exemplo.com', password: 'SenhaForte123' })

    const result = await store.selectCompany('company-b')

    expect(api.post).toHaveBeenLastCalledWith(
      '/auth/select-company',
      { companyId: 'company-b' },
      { headers: { Authorization: 'Bearer selection-2' } },
    )
    expect(result.role).toBe('OPERATOR')
    expect(store.activeCompany).toEqual(companyB)
    expect(store.role).toBe('OPERATOR')
    expect(store.isAdmin).toBe(false)
    expect(store.isAuthenticated).toBe(true)
    expect(store.hasPendingSelection).toBe(false)
    expect(sessionStorage.getItem(SELECTION_KEY)).toBeNull()
    expect(JSON.parse(localStorage.getItem(SESSION_KEY)).activeCompany.id).toBe('company-b')
  })

  it('recusa selecionar empresa sem um token de seleção pendente', async () => {
    await expect(store.selectCompany('company-a')).rejects.toThrow(
      'A seleção de empresa expirou. Faça login novamente.',
    )
    expect(api.post).not.toHaveBeenCalled()
  })

  it('troca de empresa usando o access token e atualiza a sessão persistida', async () => {
    store.setSession(makeSession())
    const sessionB = makeSession({
      accessToken: 'access-b',
      activeCompany: companyB,
      role: 'OPERATOR',
      companies,
    })
    api.post.mockResolvedValueOnce({ data: sessionB })

    await store.switchCompany('company-b')

    expect(api.post).toHaveBeenCalledWith('/auth/switch-company', { companyId: 'company-b' })
    expect(store.activeCompany).toEqual(companyB)
    expect(store.role).toBe('OPERATOR')
    expect(JSON.parse(localStorage.getItem(SESSION_KEY)).accessToken).toBe('access-b')
  })

  it('restaura a sessão armazenada e atualiza os dados com /auth/me', async () => {
    localStorage.setItem(SESSION_KEY, JSON.stringify(makeSession()))
    api.get.mockResolvedValueOnce({
      data: {
        user: { id: 'user-1', name: 'Maria Atualizada', email: 'maria@exemplo.com', status: 'ACTIVE' },
        activeCompany: companyA,
        role: 'OWNER',
        companies: [companies[0], companies[1]],
      },
    })

    await store.bootstrap()

    expect(api.get).toHaveBeenCalledWith('/auth/me')
    expect(store.initialized).toBe(true)
    expect(store.isAuthenticated).toBe(true)
    expect(store.user.name).toBe('Maria Atualizada')
    expect(store.companies).toHaveLength(2)
    expect(JSON.parse(localStorage.getItem(SESSION_KEY)).user.name).toBe('Maria Atualizada')

    await store.bootstrap()
    expect(api.get).toHaveBeenCalledTimes(1)
  })

  it('descarta sessão e seleção expiradas durante o bootstrap', async () => {
    const expired = futureIso(-60 * 1000)
    localStorage.setItem(SESSION_KEY, JSON.stringify(makeSession({ expiresAt: expired })))
    sessionStorage.setItem(
      SELECTION_KEY,
      JSON.stringify({ selectionToken: 'selection-old', expiresAt: expired, companies }),
    )

    await store.bootstrap()

    expect(api.get).not.toHaveBeenCalled()
    expect(store.initialized).toBe(true)
    expect(store.isAuthenticated).toBe(false)
    expect(store.hasPendingSelection).toBe(false)
    expect(localStorage.getItem(SESSION_KEY)).toBeNull()
    expect(sessionStorage.getItem(SELECTION_KEY)).toBeNull()
  })

  it('faz logout limpando sessão, seleção e armazenamento local', () => {
    store.setSession(makeSession())
    store.setSelection(makeSelection())

    store.logout()

    expect(store.isAuthenticated).toBe(false)
    expect(store.hasPendingSelection).toBe(false)
    expect(store.user).toBeNull()
    expect(store.activeCompany).toBeNull()
    expect(store.companies).toEqual([])
    expect(localStorage.getItem(SESSION_KEY)).toBeNull()
    expect(sessionStorage.getItem(SELECTION_KEY)).toBeNull()
  })
})
