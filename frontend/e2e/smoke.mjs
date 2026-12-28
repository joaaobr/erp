import { chromium } from 'playwright-core'
import fs from 'node:fs'
import path from 'node:path'
import { fileURLToPath } from 'node:url'

const __dirname = path.dirname(fileURLToPath(import.meta.url))
const BASE = process.env.E2E_BASE_URL || 'http://localhost:5173'
const API = process.env.E2E_API_URL || 'http://localhost:8080/api/v1'
const SHOTS = path.join(__dirname, 'screenshots')
fs.mkdirSync(SHOTS, { recursive: true })

const suffix = Math.random().toString(36).slice(2, 7)
const password = 'SenhaForte123'
const emailMaria = `e2e.maria.${suffix}@teste.com`
const emailBruno = `e2e.bruno.${suffix}@teste.com`
const companyNameA = `Loja Aurora ${suffix}`
const companyNameB = `Empresa Bruno ${suffix}`
const customerName = 'Cliente E2E'

const browser = await chromium.launch({
  ...(process.env.CHROME_PATH ? { executablePath: process.env.CHROME_PATH } : { channel: 'chrome' }),
  headless: process.env.HEADED !== '1',
})
const context = await browser.newContext({ viewport: { width: 1440, height: 900 }, locale: 'pt-BR' })
const page = await context.newPage()
const consoleErrors = []
page.on('console', (msg) => {
  if (msg.type() === 'error')
    consoleErrors.push(`[console.error][step ${stepNo}] ${msg.text()} @ ${msg.location().url}`)
})
page.on('pageerror', (err) => consoleErrors.push(`[pageerror][step ${stepNo}] ${err.message}`))
page.on('response', (res) => {
  if (res.status() === 401) console.log(`   !! HTTP 401 em ${res.url()} (step ${stepNo})`)
})

let stepNo = 0
const step = (text) => {
  stepNo += 1
  console.log(`\n[${String(stepNo).padStart(2, '0')}] ${text}`)
}
const shot = async (name, opts = {}) => {
  await page.screenshot({ path: path.join(SHOTS, name), ...opts })
}
const sleep = (ms) => new Promise((resolve) => setTimeout(resolve, ms))
const clean = (text) => String(text || '').replace(/\u00a0/g, ' ')

async function waitText(selector, text, timeout = 12000) {
  await page.locator(selector, { hasText: text }).first().waitFor({ state: 'visible', timeout })
}
async function waitToast(text, timeout = 10000) {
  await page.locator('.p-toast-message', { hasText: text }).first().waitFor({ state: 'visible', timeout })
}
async function waitBodyContains(text, timeout = 12000) {
  const start = Date.now()
  while (Date.now() - start < timeout) {
    const body = clean(await page.locator('body').innerText())
    if (body.includes(text)) return body
    await sleep(200)
  }
  throw new Error(`Texto "${text}" não apareceu na página em ${timeout}ms`)
}
async function waitRowHas(rowSelector, name, snippet, timeout = 12000) {
  const start = Date.now()
  let lastText = ''
  while (Date.now() - start < timeout) {
    const row = page.locator(rowSelector, { hasText: name }).first()
    if ((await row.count()) > 0) {
      lastText = clean(await row.innerText())
      if (lastText.includes(snippet)) return lastText
    }
    await sleep(200)
  }
  throw new Error(`Timeout esperando "${snippet}" na linha "${name}" (${rowSelector}). Último: ${lastText}`)
}
async function assertNoHorizontalOverflow(label) {
  const { scrollWidth, clientWidth } = await page.evaluate(() => ({
    scrollWidth: document.documentElement.scrollWidth,
    clientWidth: document.documentElement.clientWidth,
  }))
  if (scrollWidth > clientWidth + 1) {
    throw new Error(`Overflow horizontal em ${label}: scrollWidth=${scrollWidth}, clientWidth=${clientWidth}`)
  }
}
async function selectOption(selectLocator, optionText) {
  await selectLocator.click()
  const overlay = page.locator('.p-select-overlay:visible').last()
  await overlay.waitFor({ state: 'visible' })
  await overlay.locator('.p-select-option', { hasText: optionText }).first().click()
  await overlay.waitFor({ state: 'hidden' }).catch(() => {})
}
async function pickRoleInDialog(label) {
  const dialog = page.locator('.p-dialog:visible')
  await selectOption(dialog.locator('.p-select'), label)
}
async function fillProductForm({ name, sku, purchase, sale, minStock, quantity, description }) {
  const dialog = page.locator('.p-dialog:visible')
  await dialog.waitFor({ state: 'visible' })
  await page.fill('#product-name', name)
  await page.fill('#product-sku', sku)
  await page.fill('#product-purchase-price', purchase)
  await page.locator('#product-purchase-price').press('Tab')
  await page.fill('#product-sale-price', sale)
  await page.locator('#product-sale-price').press('Tab')
  await page.fill('#product-min-stock', String(minStock))
  await page.locator('#product-min-stock').press('Tab')
  if (quantity !== undefined) {
    await page.fill('#product-quantity', String(quantity))
    await page.locator('#product-quantity').press('Tab')
  }
  if (description) await page.fill('#product-description', description)
}
async function createProductViaUi(product) {
  await page.locator('.toolbar-card button', { hasText: 'Novo produto' }).click()
  await page.locator('.p-dialog:visible').waitFor({ state: 'visible' })
  await fillProductForm(product)
  await page.locator('.p-dialog:visible .p-dialog-footer button', { hasText: 'Cadastrar produto' }).click()
  await page.locator('.p-dialog:visible').waitFor({ state: 'hidden', timeout: 10000 })
  await waitToast('Produto cadastrado')
  await waitRowHas('.data-table tbody tr', product.name, product.sku.toUpperCase())
  await sleep(200)
}
async function apiPost(url, body, token) {
  const res = await fetch(url, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', ...(token ? { Authorization: `Bearer ${token}` } : {}) },
    body: JSON.stringify(body),
  })
  const data = await res.json().catch(() => ({}))
  if (!res.ok) throw new Error(`API ${url} falhou: ${res.status} ${JSON.stringify(data)}`)
  return data
}
async function clickSidebar(name) {
  await page.locator('.sidebar a', { hasText: name }).first().click()
}

let bruno = null
try {
  step('Abrir a raiz sem sessão: redireciona para /login (desktop e mobile sem overflow)')
  await page.goto(BASE + '/', { waitUntil: 'networkidle' })
  if (!page.url().endsWith('/login')) throw new Error(`Esperado /login, veio ${page.url()}`)
  await waitText('h2', 'Bem-vindo de volta')
  await shot('01-login.png')
  await assertNoHorizontalOverflow('login desktop')
  await page.setViewportSize({ width: 390, height: 844 })
  await assertNoHorizontalOverflow('login mobile')
  await shot('01b-login-mobile.png')
  await page.setViewportSize({ width: 1440, height: 900 })

  step('Cadastrar empresa + proprietária; dashboard em onboarding e selo de ambiente de teste')
  await page.locator('a', { hasText: 'Cadastre sua empresa' }).click()
  await page.waitForURL('**/cadastro')
  await waitText('h2', 'Crie sua conta')
  await page.fill('#register-company', companyNameA)
  await page.fill('#register-name', 'Maria E2E')
  await page.fill('#register-email', emailMaria)
  await page.fill('#register-password', password)
  await page.fill('#register-confirm', password)
  await page.locator('button', { hasText: 'Criar empresa e conta' }).click()
  await page.waitForURL((url) => url.pathname === '/', { timeout: 15000 })
  await waitToast('Empresa criada com sucesso')
  await waitText('.empty-title', 'Comece cadastrando seus produtos')
  await waitText('.env-banner', 'Ambiente de teste')
  const title = await page.title()
  if (!title.includes('AMBIENTE DE TESTE'))
    throw new Error(`Título sem sufixo de ambiente de teste: ${title}`)
  await shot('02-dashboard-empty-test-env.png')

  step('Produtos: CTA do dashboard abre /produtos com modal; cadastrar 4 produtos')
  await page.locator('button', { hasText: 'Cadastrar primeiro produto' }).click()
  await page.waitForURL('**/produtos**')
  await page.locator('.p-dialog:visible').waitFor({ state: 'visible', timeout: 10000 })
  await fillProductForm({
    name: 'Café Torrado 500g',
    sku: 'caf-001',
    purchase: '18,50',
    sale: '32,90',
    minStock: 3,
    quantity: 10,
    description: 'Grãos selecionados, torra média.',
  })
  await page.locator('.p-dialog:visible .p-dialog-footer button', { hasText: 'Cadastrar produto' }).click()
  await page.locator('.p-dialog:visible').waitFor({ state: 'hidden', timeout: 10000 })
  await waitToast('Produto cadastrado')
  await waitRowHas('.data-table tbody tr', 'Café Torrado 500g', 'CAF-001')

  await createProductViaUi({
    name: 'Arroz Integral 1kg',
    sku: 'arr-001',
    purchase: '12,00',
    sale: '19,90',
    minStock: 5,
    quantity: 4,
  })
  await createProductViaUi({
    name: 'Feijão Carioca 1kg',
    sku: 'fei-001',
    purchase: '7,50',
    sale: '11,90',
    minStock: 2,
    quantity: 0,
  })
  await createProductViaUi({
    name: 'Açúcar Refinado 1kg',
    sku: 'acu-001',
    purchase: '4,20',
    sale: '7,40',
    minStock: 4,
    quantity: 20,
  })
  if ((await page.locator('.data-table tbody tr').count()) !== 4) throw new Error('Esperados 4 produtos')

  step('Produtos: busca, filtro, edição de preço e exclusão lógica com confirmação')
  await page.locator('.search-box input').fill('arroz')
  await sleep(850)
  if ((await page.locator('.data-table tbody tr').count()) !== 1)
    throw new Error('Busca "arroz" deveria retornar 1 produto')
  await page.locator('.empty-state button', { hasText: 'Limpar filtros' }).count()
  await page.locator('.search-box input').fill('')
  await sleep(850)
  await page.locator('.data-table tbody tr').nth(3).waitFor({ state: 'visible' })

  const cafeRow = page.locator('.data-table tbody tr', { hasText: 'Café Torrado 500g' }).first()
  await cafeRow.locator('button[aria-label="Editar produto"]').click()
  await page.locator('.p-dialog:visible').waitFor({ state: 'visible' })
  await page.fill('#product-sale-price', '39,90')
  await page.locator('#product-sale-price').press('Tab')
  await page.locator('.p-dialog:visible .p-dialog-footer button', { hasText: 'Salvar alterações' }).click()
  await page.locator('.p-dialog:visible').waitFor({ state: 'hidden', timeout: 10000 })
  await waitToast('Produto atualizado')
  await waitRowHas('.data-table tbody tr', 'Café Torrado 500g', '39,90')

  const acucarRow = page.locator('.data-table tbody tr', { hasText: 'Açúcar Refinado 1kg' }).first()
  await acucarRow.locator('button[aria-label="Desativar produto"]').click()
  const confirmBox = page.locator('.p-confirmdialog')
  await confirmBox.waitFor({ state: 'visible' })
  await confirmBox.locator('.p-dialog-footer button', { hasText: 'Desativar' }).click()
  await waitToast('Produto desativado')
  await waitRowHas('.data-table tbody tr', 'Açúcar Refinado 1kg', 'Inativo')
  await page
    .locator('.data-table tbody tr', { hasText: 'Açúcar Refinado 1kg' })
    .first()
    .locator('button[aria-label="Reativar produto"]')
    .click()
  await waitToast('Produto reativado')
  await waitRowHas('.data-table tbody tr', 'Açúcar Refinado 1kg', 'Ativo')
  await sleep(300)

  step('Clientes: cadastrar com CPF válido, ver na lista e abrir histórico vazio')
  await clickSidebar('Clientes')
  await page.waitForURL('**/clientes')
  await waitText('.empty-title', 'Nenhum cliente cadastrado')
  await page.locator('button', { hasText: 'Cadastrar primeiro cliente' }).click()
  await page.locator('.p-dialog:visible').waitFor({ state: 'visible' })
  await page.fill('#customer-name', customerName)
  await page.fill('#customer-document', '529.982.247-25')
  await page.fill('#customer-phone', '(11) 98888-7777')
  await page.fill('#customer-email', 'cliente.e2e@exemplo.com')
  await page.fill('#customer-address', 'Rua das Flores, 100')
  await page.fill('#customer-city', 'São Paulo')
  await page.fill('#customer-state', 'SP')
  await page.fill('#customer-zip', '01310-100')
  await page.locator('.p-dialog:visible .p-dialog-footer button', { hasText: 'Cadastrar cliente' }).click()
  await page.locator('.p-dialog:visible').waitFor({ state: 'hidden', timeout: 10000 })
  await waitToast('Cliente cadastrado')
  await waitRowHas('.data-table tbody tr', customerName, '529.982.247-25')
  await page
    .locator('.data-table tbody tr', { hasText: customerName })
    .first()
    .locator('button[aria-label="Histórico de compras"]')
    .click()
  await waitText('.p-dialog:visible', 'Nenhuma compra registrada')
  await shot('03-customer-history-empty.png')
  await page.locator('.p-dialog:visible .p-dialog-footer button', { hasText: 'Fechar' }).click()
  await page.locator('.p-dialog:visible').waitFor({ state: 'hidden' })
  await shot('04-customers.png', { fullPage: true })

  step('Estoque: alertas e entrada manual de +5 no Café')
  await clickSidebar('Estoque')
  await page.waitForURL('**/estoque')
  await waitText('.alerts-card', 'Feijão Carioca 1kg')
  await waitText('.alerts-card', 'Arroz Integral 1kg')
  await page.locator('.movement-actions button', { hasText: 'Entrada' }).click()
  const movementDialog = page.locator('.p-dialog:visible')
  await movementDialog.waitFor({ state: 'visible' })
  await selectOption(movementDialog.locator('.field .p-select').first(), 'Café Torrado 500g')
  await page.fill('#movement-quantity', '5')
  await page.locator('#movement-quantity').press('Tab')
  await page.fill('#movement-reason', 'Compra fornecedor E2E')
  await movementDialog.locator('.p-dialog-footer button', { hasText: 'Registrar entrada' }).click()
  await movementDialog.waitFor({ state: 'hidden', timeout: 10000 })
  await waitToast('Entrada registrada')
  await waitRowHas('.movements-table tbody tr', 'Café Torrado 500g', 'Entrada')
  await waitRowHas('.movements-table tbody tr', 'Café Torrado 500g', '+5')
  await waitText('.alerts-card', 'Feijão Carioca 1kg')
  await shot('05-inventory.png', { fullPage: true })

  step('Nova venda: montar carrinho com 2 produtos, cliente, desconto e PIX; finalizar')
  await clickSidebar('Vendas')
  await page.waitForURL('**/vendas')
  await waitText('.empty-title', 'Nenhuma venda encontrada')
  await page.locator('.toolbar-card button', { hasText: 'Nova venda' }).click()
  await page.waitForURL('**/vendas/nova')
  await page.locator('.product-picker .p-select').waitFor({ state: 'visible', timeout: 12000 })

  await selectOption(page.locator('.product-picker .p-select'), 'Café Torrado 500g')
  await page.locator('.product-picker button', { hasText: 'Adicionar' }).click()
  await page.locator('.cart-table tbody tr', { hasText: 'Café Torrado 500g' }).waitFor({ state: 'visible' })
  await selectOption(page.locator('.product-picker .p-select'), 'Arroz Integral 1kg')
  await page.locator('.product-picker button', { hasText: 'Adicionar' }).click()
  await page.locator('.cart-table tbody tr', { hasText: 'Arroz Integral 1kg' }).waitFor({ state: 'visible' })

  const cartCafe = page.locator('.cart-table tbody tr', { hasText: 'Café Torrado 500g' }).first()
  await cartCafe.locator('input').nth(0).fill('2')
  await cartCafe.locator('input').nth(0).press('Tab')
  await sleep(200)

  await selectOption(
    page.locator('.summary-card .field:has(label[for="sale-customer"]) .p-select'),
    customerName,
  )
  await page.fill('#sale-discount', '5,00')
  await page.locator('#sale-discount').press('Tab')
  await sleep(300)
  const summaryText = clean(await page.locator('.summary-card .totals').innerText())
  if (!summaryText.includes('99,70') || !summaryText.includes('94,70')) {
    throw new Error(`Totais inesperados no carrinho: ${summaryText}`)
  }
  await shot('06-sale-create.png', { fullPage: true })
  await page.locator('.summary-card button', { hasText: 'Finalizar venda' }).click()
  await page.waitForURL('**/vendas?detalhe=**', { timeout: 15000 })
  await waitToast('Venda registrada')

  step('Detalhes da venda: itens, cliente, pagamento, desconto e total')
  const detailDialog = page.locator('.p-dialog:visible')
  await detailDialog.waitFor({ state: 'visible', timeout: 10000 })
  await waitText('.p-dialog:visible', customerName)
  await waitText('.p-dialog:visible', '94,70')
  await sleep(200)
  const detailText = clean(await detailDialog.innerText())
  for (const expected of [
    customerName,
    'PIX',
    'Café Torrado 500g',
    'Arroz Integral 1kg',
    '99,70',
    '94,70',
    'Concluída',
  ]) {
    if (!detailText.includes(expected)) throw new Error(`Detalhe da venda sem "${expected}": ${detailText}`)
  }
  await shot('07-sale-detail.png')
  await detailDialog.locator('.p-dialog-footer button', { hasText: 'Fechar' }).click()
  await detailDialog.waitFor({ state: 'hidden' })
  await waitRowHas('.data-table tbody tr', '94,70', 'Concluída')

  step('Estoque após a venda: baixa automática registrada no histórico')
  await clickSidebar('Estoque')
  await page.waitForURL('**/estoque')
  await waitRowHas('.movements-table tbody tr', 'Café Torrado 500g', 'Venda')
  await waitRowHas('.movements-table tbody tr', 'Café Torrado 500g', '-2')
  await waitRowHas('.movements-table tbody tr', 'Arroz Integral 1kg', '-1')
  await shot('08-inventory-after-sale.png', { fullPage: true })

  step('Dashboard real: faturamento, vendas, ticket médio, gráficos, top produtos e estoque baixo')
  await clickSidebar('Dashboard')
  await page.waitForURL((url) => url.pathname === '/')
  await page.locator('.chart-canvas canvas').first().waitFor({ state: 'visible', timeout: 12000 })
  await sleep(700)
  if ((await page.locator('.chart-canvas canvas').count()) !== 2)
    throw new Error('Esperados 2 gráficos no dashboard')
  const kpis = (await page.locator('.kpi-card').allInnerTexts()).map(clean)
  if (!/Faturamento\s+R\$\s*94,70/.test(kpis[0])) throw new Error(`KPI faturamento inesperado: ${kpis[0]}`)
  if (!/Vendas realizadas\s+1\b/.test(kpis[1])) throw new Error(`KPI vendas inesperado: ${kpis[1]}`)
  if (!/Ticket médio\s+R\$\s*94,70/.test(kpis[2])) throw new Error(`KPI ticket inesperado: ${kpis[2]}`)
  if (!/Alertas de estoque\s+2\b/.test(kpis[3])) throw new Error(`KPI alertas inesperado: ${kpis[3]}`)
  await waitText('.list-card', 'Café Torrado 500g')
  await waitText('.list-card', 'Feijão Carioca 1kg')
  await shot('09-dashboard.png', { fullPage: true })
  await assertNoHorizontalOverflow('dashboard desktop')

  step('Filtro de período "Hoje" mantém os indicadores do dia')
  await page.locator('.dash-toolbar .preset-btn', { hasText: 'Hoje' }).click()
  await sleep(700)
  const afterToday = clean(await page.locator('.kpi-card').first().innerText())
  if (!afterToday.includes('94,70')) throw new Error(`Faturamento de hoje inesperado: ${afterToday}`)

  step('Relatórios: indicadores financeiros, por produto, por cliente, pagamentos, posição e movimentações')
  await clickSidebar('Relatórios')
  await page.waitForURL('**/relatorios')
  await page.locator('.report-section').first().waitFor({ state: 'visible', timeout: 12000 })
  await waitText('.kpi-card', '94,70')
  await waitBodyContains('Cliente E2E')
  await waitText('.movement-grid', 'Entrada')
  await waitRowHas('.position-table tbody tr', 'Café Torrado 500g', '13')
  await shot('10-reports.png', { fullPage: true })

  const lowToggle = page.locator('label[for="only-low-stock"]')
  await lowToggle.click()
  await sleep(300)
  const lowRows = await page.locator('.position-table tbody tr').count()
  if (lowRows !== 2)
    throw new Error(`Filtro "somente estoque baixo" deveria retornar 2 linhas, retornou ${lowRows}`)
  await lowToggle.click()
  await sleep(200)
  await assertNoHorizontalOverflow('reports desktop')

  step('Multiempresa: Bruno é adicionado como ADMIN e promovido a Proprietário pela UI')
  bruno = await apiPost(`${API}/auth/register-company`, {
    companyName: companyNameB,
    userName: 'Bruno E2E',
    email: emailBruno,
    password,
  })
  await clickSidebar('Membros')
  await page.waitForURL('**/membros')
  await page.locator('.data-table tbody tr').first().waitFor({ state: 'visible' })
  await page.locator('.toolbar-card button', { hasText: 'Adicionar membro' }).click()
  const addDialog = page.locator('.p-dialog:visible')
  await addDialog.waitFor({ state: 'visible' })
  await page.fill('#member-email', emailBruno)
  await pickRoleInDialog('Administrador')
  await addDialog.locator('.p-dialog-footer button', { hasText: 'Adicionar membro' }).click()
  await addDialog.waitFor({ state: 'hidden', timeout: 10000 })
  await waitToast('Membro adicionado')
  await waitRowHas('.data-table tbody tr', 'Bruno E2E', 'Administrador')

  const brunoRow = page.locator('.data-table tbody tr', { hasText: 'Bruno E2E' }).first()
  await brunoRow.locator('button[aria-label="Alterar perfil"]').click()
  const roleDialog = page.locator('.p-dialog:visible')
  await roleDialog.waitFor({ state: 'visible' })
  await pickRoleInDialog('Proprietário')
  await roleDialog.locator('.p-dialog-footer button', { hasText: 'Salvar perfil' }).click()
  await roleDialog.waitFor({ state: 'hidden', timeout: 10000 })
  await waitToast('Perfil atualizado')
  await waitRowHas('.data-table tbody tr', 'Bruno E2E', 'Proprietário')

  step('Bruno vincula Maria como OPERATOR na empresa dele; troca de empresa vira Operadora')
  await apiPost(`${API}/members`, { email: emailMaria, role: 'OPERATOR' }, bruno.accessToken)
  await page.goto(BASE + '/', { waitUntil: 'networkidle' })
  await page.locator('.company-select').waitFor({ state: 'visible', timeout: 12000 })
  await selectOption(page.locator('.company-select'), companyNameB)
  await waitToast('Empresa alterada')
  await waitText('.company-switch .badge', 'Operador')
  await waitText('.empty-title', 'Comece cadastrando seus produtos')
  if ((await page.locator('.sidebar a', { hasText: 'Membros' }).count()) !== 0)
    throw new Error('OPERATOR não deveria ver Membros')
  for (const label of ['Vendas', 'Estoque', 'Clientes', 'Relatórios']) {
    if ((await page.locator('.sidebar a', { hasText: label }).count()) === 0)
      throw new Error(`OPERATOR deveria ver ${label}`)
  }

  await page.goto(BASE + '/membros', { waitUntil: 'networkidle' })
  await page.waitForURL('**/sem-permissao')
  await waitText('.empty-title', 'Acesso restrito')
  await shot('11-forbidden.png')

  await clickSidebar('Estoque')
  await page.waitForURL('**/estoque')
  await waitText('.readonly-chip', 'somente leitura')
  if ((await page.locator('.movement-actions button', { hasText: 'Entrada' }).count()) !== 0) {
    throw new Error('OPERATOR não deveria ver ações de movimentação')
  }
  await clickSidebar('Clientes')
  await page.waitForURL('**/clientes')
  if ((await page.locator('button', { hasText: 'Novo cliente' }).count()) === 0)
    throw new Error('OPERATOR deveria cadastrar clientes')
  await waitText('.empty-title', 'Nenhum cliente cadastrado')

  step('Voltar para a empresa própria pelo header e cancelar a venda (estorno automático)')
  await selectOption(page.locator('.company-select'), companyNameA)
  await waitToast('Empresa alterada')
  await waitText('.company-switch .badge', 'Proprietário')
  await clickSidebar('Vendas')
  await page.waitForURL('**/vendas')
  await waitRowHas('.data-table tbody tr', '94,70', 'Concluída')
  const saleRow = page.locator('.data-table tbody tr', { hasText: '94,70' }).first()
  await saleRow.locator('button[aria-label="Cancelar venda"]').click()
  const cancelConfirm = page.locator('.p-confirmdialog')
  await cancelConfirm.waitFor({ state: 'visible' })
  await cancelConfirm.locator('.p-dialog-footer button', { hasText: 'Cancelar venda' }).click()
  await waitToast('Venda cancelada')
  await waitRowHas('.data-table tbody tr', '94,70', 'Cancelada')

  await clickSidebar('Estoque')
  await page.waitForURL('**/estoque')
  await waitRowHas('.movements-table tbody tr', 'Café Torrado 500g', 'Estorno de venda')
  await waitRowHas('.movements-table tbody tr', 'Café Torrado 500g', '+2')

  await clickSidebar('Dashboard')
  await page.waitForURL((url) => url.pathname === '/')
  await page.locator('.preset-btn', { hasText: '30 dias' }).click()
  await sleep(900)
  const cancelledKpis = (await page.locator('.kpi-card').allInnerTexts()).map(clean)
  if (!/Faturamento\s+R\$\s*0,00/.test(cancelledKpis[0]))
    throw new Error(`Faturamento após cancelar deveria ser 0,00: ${cancelledKpis[0]}`)
  if (!/Vendas realizadas\s+0\b/.test(cancelledKpis[1]))
    throw new Error(`Vendas após cancelar deveria ser 0: ${cancelledKpis[1]}`)
  await waitText('.kpi-card', '1 cancelada no período')
  await shot('12-dashboard-after-cancel.png', { fullPage: true })

  step('Mobile 390x844: dashboard, drawer com menu completo e vendas sem overflow')
  await page.setViewportSize({ width: 390, height: 844 })
  await page.goto(BASE + '/', { waitUntil: 'networkidle' })
  await waitText('.kpi-card', 'Alertas de estoque')
  await assertNoHorizontalOverflow('dashboard mobile')
  await page.locator('button[aria-label="Abrir menu"]').click()
  await page.locator('.sidebar.is-open').waitFor({ state: 'visible' })
  await sleep(350)
  await shot('13-mobile-sidebar.png')
  await page.locator('.sidebar a', { hasText: 'Vendas' }).click()
  await page.waitForURL('**/vendas')
  await sleep(450)
  if ((await page.locator('.sidebar.is-open').count()) !== 0)
    throw new Error('Sidebar deveria fechar ao navegar')
  await page.locator('.sales-table tbody tr').first().waitFor({ state: 'visible', timeout: 12000 })
  await assertNoHorizontalOverflow('vendas mobile')
  await shot('14-mobile-sales.png')
  await page.setViewportSize({ width: 1440, height: 900 })

  step('Logout limpa a sessão; login de usuária com 2 empresas exige seleção; sessão persiste no reload')
  await page.locator('.user-trigger').click()
  await page.locator('.dropdown-item', { hasText: 'Sair da conta' }).click()
  await page.waitForURL('**/login')
  if ((await page.evaluate(() => localStorage.getItem('comercialhub.session.v1'))) !== null) {
    throw new Error('Sessão deveria ser removida no logout')
  }
  await page.fill('#login-email', emailMaria)
  await page.fill('#login-password', password)
  await page.locator('button[type="submit"]', { hasText: 'Entrar' }).click()
  await page.waitForURL('**/selecionar-empresa', { timeout: 15000 })
  await waitText('h2', 'Selecione uma empresa')
  if ((await page.locator('.company-card').count()) !== 2) throw new Error('Esperados 2 cartões de empresa')
  await shot('15-select-company.png')
  await page.locator('.company-card', { hasText: companyNameA }).click()
  await page.waitForURL((url) => url.pathname === '/', { timeout: 15000 })
  await waitText('.company-switch .badge', 'Proprietário')
  await waitText('.kpi-card', 'Faturamento')
  await page.reload({ waitUntil: 'networkidle' })
  await waitText('.kpi-card', 'Faturamento')
  if (page.url().includes('/login')) throw new Error('Sessão deveria persistir após reload')

  console.log('\n========== RESULTADO E2E ==========')
  console.log('Fluxos concluídos com sucesso.')
  console.log(`Screenshots: ${SHOTS}`)
  console.log(`Erros de console/página: ${consoleErrors.length}`)
  if (consoleErrors.length) {
    console.log(consoleErrors.join('\n'))
    process.exitCode = 1
  }
} catch (error) {
  console.error('\n========== FALHA E2E ==========')
  console.error(error.message)
  console.error(`Erros de console/página até aqui (${consoleErrors.length}):`)
  console.error(consoleErrors.join('\n'))
  await page.screenshot({ path: path.join(SHOTS, 'FAILURE.png'), fullPage: true }).catch(() => {})
  console.error('URL no momento da falha:', page.url())
  process.exitCode = 1
} finally {
  await browser.close()
}
