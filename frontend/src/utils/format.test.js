import { describe, expect, it } from 'vitest'
import {
  daysAgoDateInputValue,
  extractErrorMessage,
  extractFieldErrors,
  formatCompactCurrency,
  formatCurrency,
  formatDate,
  formatDateTime,
  formatDocument,
  formatNumber,
  formatSignedQuantity,
  formatTime,
  formatZipCode,
  initials,
  localDayEndIso,
  localDayStartIso,
  monthStartDateInputValue,
  movementLabel,
  movementTone,
  paymentLabel,
  paymentTone,
  roleLabel,
  roleTone,
  saleStatusLabel,
  shortId,
  toDateInputValue,
} from './format'

const plain = (value) => String(value).replace(/\u00a0/g, ' ')

describe('formatCurrency e formatNumber', () => {
  it('formata valores em reais no padrão brasileiro', () => {
    expect(plain(formatCurrency(1234.5))).toBe('R$ 1.234,50')
    expect(plain(formatCurrency(0))).toBe('R$ 0,00')
    expect(plain(formatCurrency('32.9'))).toBe('R$ 32,90')
    expect(plain(formatCurrency(null))).toBe('R$ 0,00')
    expect(plain(formatCurrency('valor inválido'))).toBe('R$ 0,00')
  })

  it('formata números inteiros e decimais', () => {
    expect(formatNumber(1234567)).toBe('1.234.567')
    expect(formatNumber(0)).toBe('0')
    expect(formatNumber(null)).toBe('0')
  })

  it('formata valores compactos com símbolo de moeda', () => {
    expect(plain(formatCompactCurrency(1500))).toMatch(/^R\$ 1,5 mil$/)
    expect(plain(formatCompactCurrency(0))).toBe('R$ 0')
  })
})

describe('labels e tonalidades', () => {
  it('traduz perfis, pagamentos, status e movimentações', () => {
    expect(roleLabel('OWNER')).toBe('Proprietário')
    expect(roleLabel('ADMIN')).toBe('Administrador')
    expect(roleLabel('OPERATOR')).toBe('Operador')
    expect(roleLabel('OUTRO')).toBe('OUTRO')
    expect(roleLabel(null)).toBe('—')

    expect(paymentLabel('PIX')).toBe('PIX')
    expect(paymentLabel('CREDIT_CARD')).toBe('Cartão de crédito')
    expect(paymentLabel('DEBIT_CARD')).toBe('Cartão de débito')
    expect(paymentLabel('CASH')).toBe('Dinheiro')

    expect(saleStatusLabel('COMPLETED')).toBe('Concluída')
    expect(saleStatusLabel('CANCELLED')).toBe('Cancelada')

    expect(movementLabel('ENTRY')).toBe('Entrada')
    expect(movementLabel('SALE_CANCELLATION')).toBe('Estorno de venda')
    expect(movementLabel('LOSS')).toBe('Perda')
  })

  it('mapeia tons com fallback para valores desconhecidos', () => {
    expect(roleTone('OWNER')).toBe('badge--indigo')
    expect(roleTone('DESCONHECIDO')).toBe('badge--slate')
    expect(paymentTone('PIX')).toBe('badge--blue')
    expect(paymentTone(null)).toBe('badge--slate')
    expect(movementTone('SALE')).toBe('badge--blue')
    expect(movementTone('QUALQUER')).toBe('badge--slate')
  })
})

describe('documentos, CEP e iniciais', () => {
  it('formata CPF e CNPJ', () => {
    expect(formatDocument('52998224725')).toBe('529.982.247-25')
    expect(formatDocument('11222333000181')).toBe('11.222.333/0001-81')
    expect(formatDocument('123')).toBe('123')
    expect(formatDocument(null)).toBe('—')
  })

  it('formata CEP de oito dígitos', () => {
    expect(formatZipCode('01310100')).toBe('01310-100')
    expect(formatZipCode('123')).toBe('123')
    expect(formatZipCode(null)).toBe('—')
  })

  it('extrai iniciais de nomes com uma ou mais palavras', () => {
    expect(initials('Maria Silva')).toBe('MS')
    expect(initials('Ana')).toBe('AN')
    expect(initials('  João   Pedro   Souza ')).toBe('JS')
    expect(initials('')).toBe('?')
    expect(initials(null)).toBe('?')
  })
})

describe('quantidades, ids e datas', () => {
  it('exibe quantidades com sinal', () => {
    expect(formatSignedQuantity(5)).toBe('+5')
    expect(formatSignedQuantity(0)).toBe('0')
    expect(formatSignedQuantity(-1234)).toBe('-1.234')
  })

  it('encurta e normaliza ids', () => {
    expect(shortId('a1b2c3d4-0000-0000-0000-000000000000')).toBe('A1B2C3D4')
    expect(shortId(null)).toBe('')
  })

  it('formata datas locais válidas e usa travessão em valores inválidos', () => {
    const localDate = new Date(2026, 0, 10, 14, 30, 0)
    expect(formatDate(localDate)).toBe('10/01/2026')
    expect(formatDateTime(localDate)).toContain('10/01/2026')
    expect(formatDateTime(localDate)).toContain('14:30')
    expect(formatTime(new Date(2026, 0, 10, 9, 5, 0))).toBe('09:05')
    expect(formatDate(null)).toBe('—')
    expect(formatDate('data-invalida')).toBe('—')
    expect(formatDateTime(undefined)).toBe('—')
    expect(formatTime('')).toBe('—')
  })

  it('converte datas de input para valores locais e limites UTC do dia', () => {
    const localDate = new Date(2026, 0, 15)
    expect(toDateInputValue(new Date(2026, 0, 5))).toBe('2026-01-05')
    expect(toDateInputValue(localDate)).toBe('2026-01-15')
    expect(localDayStartIso('2026-01-15')).toBe(new Date(2026, 0, 15, 0, 0, 0, 0).toISOString())
    expect(localDayEndIso('2026-01-15')).toBe(new Date(2026, 0, 15, 23, 59, 59, 999).toISOString())
  })

  it('calcula atalhos de data relativos a hoje', () => {
    const today = new Date()
    expect(daysAgoDateInputValue(0)).toBe(toDateInputValue(today))
    const yesterday = new Date(today.getFullYear(), today.getMonth(), today.getDate() - 1)
    expect(daysAgoDateInputValue(1)).toBe(toDateInputValue(yesterday))
    expect(monthStartDateInputValue()).toBe(
      toDateInputValue(new Date(today.getFullYear(), today.getMonth(), 1)),
    )
  })
})

describe('erros da API', () => {
  it('prioriza a mensagem amigável e usa fallback quando necessário', () => {
    expect(extractErrorMessage({ friendlyMessage: 'Sem conexão' })).toBe('Sem conexão')
    expect(extractErrorMessage({ response: { data: { message: 'Regra violada' } } })).toBe('Regra violada')
    expect(extractErrorMessage(new Error('Falha inesperada'))).toBe('Falha inesperada')
    expect(extractErrorMessage({}, 'Padrão')).toBe('Padrão')
    expect(extractErrorMessage(null)).toBe('Não foi possível concluir a operação.')
  })

  it('extrai erros de campo com segurança', () => {
    const fieldErrors = { email: 'E-mail inválido' }
    expect(extractFieldErrors({ response: { data: { fieldErrors } } })).toEqual(fieldErrors)
    expect(extractFieldErrors({})).toEqual({})
    expect(extractFieldErrors(null)).toEqual({})
  })
})
