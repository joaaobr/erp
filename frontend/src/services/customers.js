import { api } from './http'

export async function listCustomers(params = {}) {
  const { data } = await api.get('/customers', { params })
  return data
}

export async function fetchAllActiveCustomers({ pageSize = 100, maxPages = 10 } = {}) {
  const items = []
  let page = 0
  let totalPages = 1
  while (page < totalPages && page < maxPages) {
    const data = await listCustomers({ page, size: pageSize, active: true })
    items.push(...(data.content || []))
    totalPages = data.totalPages || 0
    page += 1
  }
  return items
}

export async function createCustomer(payload) {
  const { data } = await api.post('/customers', payload)
  return data
}

export async function updateCustomer(id, payload) {
  const { data } = await api.put(`/customers/${id}`, payload)
  return data
}

export async function deactivateCustomer(id) {
  await api.delete(`/customers/${id}`)
}

export async function getCustomerPurchases(id) {
  const { data } = await api.get(`/customers/${id}/purchases`)
  return data
}
