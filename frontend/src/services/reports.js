import { api } from './http'

export async function getDashboard(params = {}) {
  const { data } = await api.get('/dashboard', { params })
  return data
}

export async function getSalesReport(params = {}) {
  const { data } = await api.get('/reports/sales', { params })
  return data
}

export async function getInventoryReport(params = {}) {
  const { data } = await api.get('/reports/inventory', { params })
  return data
}
