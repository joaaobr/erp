import axios from 'axios'

export const api = axios.create({
  baseURL: import.meta.env.VITE_API_URL || '/api/v1',
  timeout: 20000,
  headers: { 'Content-Type': 'application/json' },
})

let hooks = {
  getToken: () => null,
  onUnauthorized: () => {},
}

export function configureHttp(nextHooks) {
  hooks = { ...hooks, ...nextHooks }
}

api.interceptors.request.use((config) => {
  const token = hooks.getToken()
  const hasAuthorization = Boolean(config.headers?.Authorization || config.headers?.authorization)
  if (token && !hasAuthorization) {
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})

api.interceptors.response.use(
  (response) => response,
  (error) => {
    const response = error.response
    const url = error.config?.url || ''
    const isCredentialEndpoint =
      url.includes('/auth/login') ||
      url.includes('/auth/register-company') ||
      url.includes('/auth/select-company')

    if (!response) {
      error.friendlyMessage =
        'Não foi possível conectar ao servidor. Verifique sua conexão e se o backend está em execução.'
    } else {
      error.friendlyMessage =
        response.data?.message || 'Não foi possível concluir a operação. Tente novamente.'
    }

    const code = response?.data?.code
    if (code === 'TENANT_ACCESS_DENIED') {
      hooks.onUnauthorized('tenant')
    } else if (response?.status === 401 && !isCredentialEndpoint) {
      hooks.onUnauthorized('expired')
    }

    return Promise.reject(error)
  },
)
