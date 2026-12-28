import { api } from './http'

export async function listProducts(params = {}) {
  const { data } = await api.get('/products', { params })
  return data
}

export async function createProduct(payload) {
  const { data } = await api.post('/products', payload)
  return data
}

export async function updateProduct(id, payload) {
  const { data } = await api.put(`/products/${id}`, payload)
  return data
}

export async function deactivateProduct(id) {
  await api.delete(`/products/${id}`)
}

export async function fetchAllProducts({ pageSize = 100, maxPages = 20 } = {}) {
  const items = []
  let page = 0
  let totalPages = 1
  while (page < totalPages && page < maxPages) {
    const data = await listProducts({ page, size: pageSize })
    items.push(...(data.content || []))
    totalPages = data.totalPages || 0
    page += 1
  }
  return items
}
