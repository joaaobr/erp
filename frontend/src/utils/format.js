const currencyFormatter = new Intl.NumberFormat('pt-BR', {
  style: 'currency',
  currency: 'BRL',
})

const numberFormatter = new Intl.NumberFormat('pt-BR')

const compactCurrencyFormatter = new Intl.NumberFormat('pt-BR', {
  style: 'currency',
  currency: 'BRL',
  notation: 'compact',
  maximumFractionDigits: 1,
})

const dateFormatter = new Intl.DateTimeFormat('pt-BR', { dateStyle: 'short' })
const dateTimeFormatter = new Intl.DateTimeFormat('pt-BR', {
  dateStyle: 'short',
  timeStyle: 'short',
})
const timeFormatter = new Intl.DateTimeFormat('pt-BR', {
  hour: '2-digit',
  minute: '2-digit',
})

export const ROLE_LABELS = {
  OWNER: 'Proprietário',
  ADMIN: 'Administrador',
  OPERATOR: 'Operador',
}

export const ROLE_DESCRIPTIONS = {
  OWNER: 'Controle total da empresa, incluindo membros e permissões.',
  ADMIN: 'Gerencia produtos, empresa e equipe (exceto o perfil Proprietário).',
  OPERATOR: 'Consulta o catálogo e, em breve, realiza vendas e movimentações.',
}

export const ROLE_TONES = {
  OWNER: 'badge--indigo',
  ADMIN: 'badge--blue',
  OPERATOR: 'badge--slate',
}

export function formatCurrency(value) {
  const number = Number(value ?? 0)
  return currencyFormatter.format(Number.isFinite(number) ? number : 0)
}

export function formatCompactCurrency(value) {
  const number = Number(value ?? 0)
  return compactCurrencyFormatter.format(Number.isFinite(number) ? number : 0)
}

export function formatNumber(value) {
  const number = Number(value ?? 0)
  return numberFormatter.format(Number.isFinite(number) ? number : 0)
}

export function formatDate(value) {
  if (!value) return '—'
  const date = new Date(value)
  return Number.isNaN(date.getTime()) ? '—' : dateFormatter.format(date)
}

export function formatDateTime(value) {
  if (!value) return '—'
  const date = new Date(value)
  return Number.isNaN(date.getTime()) ? '—' : dateTimeFormatter.format(date)
}

export function formatTime(value) {
  if (!value) return '—'
  const date = new Date(value)
  return Number.isNaN(date.getTime()) ? '—' : timeFormatter.format(date)
}

export function roleLabel(role) {
  return ROLE_LABELS[role] || role || '—'
}

export function roleTone(role) {
  return ROLE_TONES[role] || 'badge--slate'
}

export function initials(name = '') {
  const parts = String(name ?? '')
    .trim()
    .split(/\s+/)
    .filter(Boolean)
  if (parts.length === 0) return '?'
  if (parts.length === 1) return parts[0].slice(0, 2).toUpperCase()
  return `${parts[0][0]}${parts[parts.length - 1][0]}`.toUpperCase()
}

export const PAYMENT_LABELS = {
  CASH: 'Dinheiro',
  PIX: 'PIX',
  CREDIT_CARD: 'Cartão de crédito',
  DEBIT_CARD: 'Cartão de débito',
}

export const PAYMENT_TONES = {
  CASH: 'badge--green',
  PIX: 'badge--blue',
  CREDIT_CARD: 'badge--indigo',
  DEBIT_CARD: 'badge--slate',
}

export const SALE_STATUS_LABELS = {
  COMPLETED: 'Concluída',
  CANCELLED: 'Cancelada',
}

export const MOVEMENT_LABELS = {
  ENTRY: 'Entrada',
  EXIT: 'Saída',
  ADJUSTMENT: 'Ajuste',
  LOSS: 'Perda',
  SALE: 'Venda',
  SALE_CANCELLATION: 'Estorno de venda',
}

export const MOVEMENT_TONES = {
  ENTRY: 'badge--green',
  EXIT: 'badge--slate',
  ADJUSTMENT: 'badge--indigo',
  LOSS: 'badge--amber',
  SALE: 'badge--blue',
  SALE_CANCELLATION: 'badge--green',
}

export function paymentLabel(method) {
  return PAYMENT_LABELS[method] || method || '—'
}

export function paymentTone(method) {
  return PAYMENT_TONES[method] || 'badge--slate'
}

export function saleStatusLabel(status) {
  return SALE_STATUS_LABELS[status] || status || '—'
}

export function movementLabel(type) {
  return MOVEMENT_LABELS[type] || type || '—'
}

export function movementTone(type) {
  return MOVEMENT_TONES[type] || 'badge--slate'
}

export function formatDocument(document) {
  const digits = String(document || '').replace(/\D/g, '')
  if (digits.length === 11) {
    return digits.replace(/(\d{3})(\d{3})(\d{3})(\d{2})/, '$1.$2.$3-$4')
  }
  if (digits.length === 14) {
    return digits.replace(/(\d{2})(\d{3})(\d{3})(\d{4})(\d{2})/, '$1.$2.$3/$4-$5')
  }
  return document || '—'
}

export function formatZipCode(zipCode) {
  const digits = String(zipCode || '').replace(/\D/g, '')
  if (digits.length === 8) return digits.replace(/(\d{5})(\d{3})/, '$1-$2')
  return zipCode || '—'
}

export function formatSignedQuantity(quantity) {
  const number = Number(quantity ?? 0)
  return `${number > 0 ? '+' : ''}${formatNumber(number)}`
}

export function shortId(id) {
  return String(id || '')
    .slice(0, 8)
    .toUpperCase()
}

export function toDateInputValue(date = new Date()) {
  const year = date.getFullYear()
  const month = String(date.getMonth() + 1).padStart(2, '0')
  const day = String(date.getDate()).padStart(2, '0')
  return `${year}-${month}-${day}`
}

export function daysAgoDateInputValue(days) {
  const date = new Date()
  date.setDate(date.getDate() - days)
  return toDateInputValue(date)
}

export function monthStartDateInputValue() {
  const date = new Date()
  return toDateInputValue(new Date(date.getFullYear(), date.getMonth(), 1))
}

export function localDayStartIso(dateValue) {
  const [year, month, day] = String(dateValue).split('-').map(Number)
  return new Date(year, month - 1, day, 0, 0, 0, 0).toISOString()
}

export function localDayEndIso(dateValue) {
  const [year, month, day] = String(dateValue).split('-').map(Number)
  return new Date(year, month - 1, day, 23, 59, 59, 999).toISOString()
}

export function extractErrorMessage(error, fallback = 'Não foi possível concluir a operação.') {
  return error?.friendlyMessage || error?.response?.data?.message || error?.message || fallback
}

export function extractFieldErrors(error) {
  return error?.response?.data?.fieldErrors || {}
}
