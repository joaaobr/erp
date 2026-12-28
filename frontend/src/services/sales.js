import { api } from './http'

export async function listSales(params = {}) {
  const { data } = await api.get('/sales', { params })
  return data
}

export async function getSale(id) {
  const { data } = await api.get(`/sales/${id}`)
  return data
}

export async function createSale(payload) {
  const { data } = await api.post('/sales', payload)
  return data
}

export async function cancelSale(id, reason = null) {
  const { data } = await api.post(`/sales/${id}/cancel`, reason ? { reason } : {})
  return data
}
