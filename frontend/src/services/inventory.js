import { api } from './http'

export async function listMovements(params = {}) {
  const { data } = await api.get('/inventory/movements', { params })
  return data
}

export async function listLowStockAlerts() {
  const { data } = await api.get('/inventory/alerts')
  return data
}

export async function registerMovement(type, payload) {
  const paths = {
    ENTRY: '/inventory/entries',
    EXIT: '/inventory/exits',
    LOSS: '/inventory/losses',
    ADJUSTMENT: '/inventory/adjustments',
  }
  const { data } = await api.post(paths[type], payload)
  return data
}
