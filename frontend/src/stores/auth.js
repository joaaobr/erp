import { defineStore } from 'pinia'
import { api } from '@/services/http'

const SESSION_KEY = 'comercialhub.session.v1'
const SELECTION_KEY = 'comercialhub.selection.v1'

let bootstrapPromise = null

function readStorage(storage, key) {
  try {
    const raw = storage.getItem(key)
    return raw ? JSON.parse(raw) : null
  } catch {
    return null
  }
}

function isFuture(value) {
  return Boolean(value) && new Date(value).getTime() > Date.now()
}

export const useAuthStore = defineStore('auth', {
  state: () => ({
    accessToken: null,
    expiresAt: null,
    user: null,
    activeCompany: null,
    role: null,
    companies: [],

    selectionToken: null,
    selectionExpiresAt: null,
    selectionCompanies: [],

    initialized: false,
  }),

  getters: {
    isAuthenticated: (state) =>
      Boolean(state.accessToken && state.user && state.activeCompany && isFuture(state.expiresAt)),
    isAdmin: (state) => state.role === 'OWNER' || state.role === 'ADMIN',
    isOwner: (state) => state.role === 'OWNER',
    hasPendingSelection: (state) =>
      Boolean(
        state.selectionToken && state.selectionCompanies?.length > 0 && isFuture(state.selectionExpiresAt),
      ),
  },

  actions: {
    async bootstrap() {
      if (this.initialized) return
      if (!bootstrapPromise) {
        bootstrapPromise = (async () => {
          const stored = readStorage(localStorage, SESSION_KEY)
          if (stored?.accessToken && isFuture(stored.expiresAt)) {
            this.applySession(stored)
            try {
              await this.fetchSession()
            } catch {
              this.clearSession()
            }
          } else {
            this.clearSession()
          }

          const selection = readStorage(sessionStorage, SELECTION_KEY)
          if (selection?.selectionToken && isFuture(selection.expiresAt)) {
            this.selectionToken = selection.selectionToken
            this.selectionExpiresAt = selection.expiresAt
            this.selectionCompanies = selection.companies || []
          } else {
            this.clearSelection()
          }
          this.initialized = true
        })().finally(() => {
          bootstrapPromise = null
        })
      }
      return bootstrapPromise
    },

    applySession(data) {
      this.accessToken = data.accessToken
      this.expiresAt = data.expiresAt
      this.user = data.user
      this.activeCompany = data.activeCompany
      this.role = data.role
      this.companies = data.companies || []
    },

    persistSession() {
      if (!this.accessToken) return
      localStorage.setItem(
        SESSION_KEY,
        JSON.stringify({
          accessToken: this.accessToken,
          expiresAt: this.expiresAt,
          user: this.user,
          activeCompany: this.activeCompany,
          role: this.role,
          companies: this.companies,
        }),
      )
    },

    setSession(data) {
      this.applySession(data)
      this.persistSession()
      this.clearSelection()
    },

    clearSession() {
      this.accessToken = null
      this.expiresAt = null
      this.user = null
      this.activeCompany = null
      this.role = null
      this.companies = []
      localStorage.removeItem(SESSION_KEY)
    },

    setSelection(data) {
      this.selectionToken = data.selectionToken
      this.selectionExpiresAt = data.expiresAt
      this.selectionCompanies = data.companies || []
      sessionStorage.setItem(
        SELECTION_KEY,
        JSON.stringify({
          selectionToken: this.selectionToken,
          expiresAt: this.selectionExpiresAt,
          companies: this.selectionCompanies,
        }),
      )
    },

    clearSelection() {
      this.selectionToken = null
      this.selectionExpiresAt = null
      this.selectionCompanies = []
      sessionStorage.removeItem(SELECTION_KEY)
    },

    async registerCompany(payload) {
      const { data } = await api.post('/auth/register-company', payload)
      this.setSession(data)
      return data
    },

    async login(payload) {
      const { data } = await api.post('/auth/login', payload)
      this.setSelection(data)
      if ((data.companies?.length || 0) === 1) {
        await this.selectCompany(data.companies[0].companyId)
        return { requiresSelection: false }
      }
      return { requiresSelection: true, companies: data.companies }
    },

    async selectCompany(companyId) {
      if (!this.selectionToken) {
        throw new Error('A seleção de empresa expirou. Faça login novamente.')
      }
      const { data } = await api.post(
        '/auth/select-company',
        { companyId },
        { headers: { Authorization: `Bearer ${this.selectionToken}` } },
      )
      this.setSession(data)
      return data
    },

    async switchCompany(companyId) {
      const { data } = await api.post('/auth/switch-company', { companyId })
      this.setSession(data)
      return data
    },

    async fetchSession() {
      const { data } = await api.get('/auth/me')
      this.user = data.user
      this.activeCompany = data.activeCompany
      this.role = data.role
      this.companies = data.companies || []
      this.persistSession()
      return data
    },

    async createCompany(name) {
      const { data } = await api.post('/companies', { name })
      await this.switchCompany(data.id)
      return data
    },

    logout() {
      this.clearSession()
      this.clearSelection()
    },
  },
})
