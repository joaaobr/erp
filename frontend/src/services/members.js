import { api } from './http'

export async function listMembers() {
  const { data } = await api.get('/members')
  return data
}

export async function addMember(payload) {
  const { data } = await api.post('/members', payload)
  return data
}

export async function updateMemberRole(membershipId, role) {
  const { data } = await api.patch(`/members/${membershipId}`, { role })
  return data
}

export async function removeMember(membershipId) {
  await api.delete(`/members/${membershipId}`)
}
