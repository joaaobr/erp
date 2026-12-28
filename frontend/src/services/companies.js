import { api } from './http'

export async function updateCurrentCompany(payload) {
  const { data } = await api.patch('/companies/current', payload)
  return data
}
