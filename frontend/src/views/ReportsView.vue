<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import Button from 'primevue/button'
import ToggleSwitch from 'primevue/toggleswitch'
import PeriodFilter from '@/components/PeriodFilter.vue'
import { useAuthStore } from '@/stores/auth'
import { getInventoryReport, getSalesReport } from '@/services/reports'
import {
  daysAgoDateInputValue,
  extractErrorMessage,
  formatCurrency,
  formatNumber,
  formatSignedQuantity,
  localDayStartIso,
  localDayEndIso,
  movementLabel,
  movementTone,
  paymentLabel,
  paymentTone,
  toDateInputValue,
} from '@/utils/format'

const auth = useAuthStore()
const router = useRouter()

const periodFrom = ref(daysAgoDateInputValue(29))
const periodTo = ref(toDateInputValue())
const sales = ref(null)
const inventory = ref(null)
const loading = ref(true)
const loaded = ref(false)
const errorMessage = ref('')
const onlyLowStock = ref(false)

let requestSeq = 0

async function load() {
  const seq = ++requestSeq
  loading.value = true
  errorMessage.value = ''
  try {
    const params = {
      from: localDayStartIso(periodFrom.value),
      to: localDayEndIso(periodTo.value),
    }
    const [salesReport, inventoryReport] = await Promise.all([
      getSalesReport(params),
      getInventoryReport(params),
    ])
    if (seq !== requestSeq) return
    sales.value = salesReport
    inventory.value = inventoryReport
    loaded.value = true
  } catch (error) {
    if (seq === requestSeq) {
      errorMessage.value = extractErrorMessage(error, 'Não foi possível carregar os relatórios.')
    }
  } finally {
    if (seq === requestSeq) loading.value = false
  }
}

function onPeriodApply({ from, to }) {
  periodFrom.value = from
  periodTo.value = to
  load()
}

const positionRows = computed(() => {
  const rows = inventory.value?.position || []
  return onlyLowStock.value ? rows.filter((row) => row.lowStock) : rows
})

const paymentTotal = computed(() =>
  (sales.value?.byPaymentMethod || []).reduce((total, item) => total + Number(item.total), 0),
)

function paymentShare(item) {
  if (!paymentTotal.value) return 0
  return Math.round((Number(item.total) / paymentTotal.value) * 100)
}

function goToInventory() {
  router.push({ name: 'inventory' })
}

onMounted(load)
</script>

<template>
  <div class="page-stack">
    <section class="toolbar-card" aria-label="Período dos relatórios">
      <div class="toolbar-info">
        <h2 class="card-title">Relatórios gerenciais</h2>
        <p class="card-sub">
          Vendas, produtos, clientes, indicadores financeiros e estoque de {{ auth.activeCompany?.name }}.
        </p>
      </div>
      <PeriodFilter :from="periodFrom" :to="periodTo" :loading="loading" @apply="onPeriodApply" />
    </section>

    <div v-if="errorMessage" class="form-alert form-alert--error" role="alert">
      <i class="pi pi-exclamation-circle" aria-hidden="true"></i>
      <span>{{ errorMessage }}</span>
      <Button label="Tentar novamente" size="small" severity="secondary" text @click="load" />
    </div>

    <div v-if="!loaded && loading" class="report-skeleton" aria-busy="true">
      <div class="kpi-grid">
        <div v-for="index in 4" :key="index" class="card kpi-card kpi-skeleton">
          <div class="skeleton kpi-skel-icon"></div>
          <div class="skeleton kpi-skel-line kpi-skel-line--sm"></div>
          <div class="skeleton kpi-skel-line kpi-skel-line--lg"></div>
        </div>
      </div>
      <div class="card report-skeleton-block"></div>
    </div>

    <template v-else-if="sales && inventory">
      <section class="report-section" aria-label="Relatório de vendas">
        <div class="section-head">
          <div>
            <span class="section-kicker">Vendas e indicadores financeiros</span>
            <h2 class="section-title">Desempenho comercial</h2>
          </div>
        </div>

        <div class="kpi-grid">
          <article class="card kpi-card">
            <div class="kpi-top">
              <span class="kpi-icon tone-green"><i class="pi pi-dollar" aria-hidden="true"></i></span>
            </div>
            <span class="kpi-label">Faturamento líquido</span>
            <strong class="kpi-value">{{ formatCurrency(sales.revenue) }}</strong>
            <span class="kpi-hint">Receita bruta: {{ formatCurrency(sales.grossSubtotal) }}</span>
          </article>

          <article class="card kpi-card">
            <div class="kpi-top">
              <span class="kpi-icon tone-blue"><i class="pi pi-shopping-cart" aria-hidden="true"></i></span>
            </div>
            <span class="kpi-label">Vendas realizadas</span>
            <strong class="kpi-value">{{ formatNumber(sales.salesCount) }}</strong>
            <span class="kpi-hint">Ticket médio: {{ formatCurrency(sales.averageTicket) }}</span>
          </article>

          <article class="card kpi-card">
            <div class="kpi-top">
              <span class="kpi-icon tone-amber"><i class="pi pi-percentage" aria-hidden="true"></i></span>
            </div>
            <span class="kpi-label">Descontos concedidos</span>
            <strong class="kpi-value">{{ formatCurrency(sales.totalDiscount) }}</strong>
            <span class="kpi-hint">
              {{
                sales.grossSubtotal > 0
                  ? ((Number(sales.totalDiscount) / Number(sales.grossSubtotal)) * 100)
                      .toFixed(1)
                      .replace('.', ',')
                  : '0,0'
              }}% sobre a receita bruta
            </span>
          </article>

          <article class="card kpi-card">
            <div class="kpi-top">
              <span class="kpi-icon" :class="sales.cancelledCount > 0 ? 'tone-red' : 'tone-slate'">
                <i class="pi pi-ban" aria-hidden="true"></i>
              </span>
            </div>
            <span class="kpi-label">Vendas canceladas</span>
            <strong class="kpi-value">{{ formatNumber(sales.cancelledCount) }}</strong>
            <span class="kpi-hint">{{ formatCurrency(sales.cancelledTotal) }} em vendas canceladas</span>
          </article>
        </div>

        <div class="report-grid">
          <article class="card table-card">
            <div class="card-head">
              <div>
                <h3 class="card-title">Vendas por produto</h3>
                <p class="card-sub">Produtos mais vendidos por quantidade no período.</p>
              </div>
              <span v-if="sales.byProduct.length" class="count-chip"
                >{{ sales.byProduct.length }} produto{{ sales.byProduct.length === 1 ? '' : 's' }}</span
              >
            </div>
            <div v-if="sales.byProduct.length === 0" class="mini-empty">
              Nenhum produto vendido no período.
            </div>
            <div v-else class="table-wrap">
              <table class="data-table">
                <thead>
                  <tr>
                    <th>Produto</th>
                    <th>SKU</th>
                    <th class="num">Qtd. vendida</th>
                    <th class="num">Faturamento</th>
                  </tr>
                </thead>
                <tbody>
                  <tr v-for="item in sales.byProduct" :key="item.productId">
                    <td>
                      <span class="product-strong">{{ item.name }}</span>
                    </td>
                    <td>
                      <span class="sku-chip">{{ item.sku }}</span>
                    </td>
                    <td class="num">
                      <strong>{{ formatNumber(item.quantitySold) }}</strong>
                    </td>
                    <td class="num total-cell">{{ formatCurrency(item.revenue) }}</td>
                  </tr>
                </tbody>
              </table>
            </div>
          </article>

          <article class="card table-card">
            <div class="card-head">
              <div>
                <h3 class="card-title">Vendas por cliente</h3>
                <p class="card-sub">Quem mais comprou no período (sem contar canceladas).</p>
              </div>
            </div>
            <div v-if="sales.byCustomer.length === 0" class="mini-empty">
              Nenhuma venda concluída no período.
            </div>
            <div v-else class="table-wrap">
              <table class="data-table">
                <thead>
                  <tr>
                    <th>Cliente</th>
                    <th class="num">Compras</th>
                    <th class="num">Total gasto</th>
                  </tr>
                </thead>
                <tbody>
                  <tr v-for="item in sales.byCustomer" :key="item.customerId || 'consumidor-final'">
                    <td>
                      <span class="product-strong">{{ item.name }}</span>
                      <span v-if="!item.customerId" class="cell-sub">Vendas sem cliente vinculado</span>
                    </td>
                    <td class="num">{{ formatNumber(item.salesCount) }}</td>
                    <td class="num total-cell">{{ formatCurrency(item.total) }}</td>
                  </tr>
                </tbody>
              </table>
            </div>
          </article>
        </div>

        <article class="card payments-card">
          <div class="card-head">
            <div>
              <h3 class="card-title">Formas de pagamento</h3>
              <p class="card-sub">Distribuição do faturamento por meio de pagamento.</p>
            </div>
          </div>
          <div v-if="sales.byPaymentMethod.length === 0" class="mini-empty">
            Nenhum pagamento registrado no período.
          </div>
          <div v-else class="payment-grid">
            <div v-for="item in sales.byPaymentMethod" :key="item.paymentMethod" class="payment-card">
              <div class="payment-top">
                <span class="badge" :class="paymentTone(item.paymentMethod)">{{
                  paymentLabel(item.paymentMethod)
                }}</span>
                <strong>{{ paymentShare(item) }}%</strong>
              </div>
              <strong class="payment-total">{{ formatCurrency(item.total) }}</strong>
              <span class="cell-sub"
                >{{ formatNumber(item.salesCount) }} venda{{ item.salesCount === 1 ? '' : 's' }}</span
              >
              <div class="payment-bar" aria-hidden="true">
                <span :style="{ width: `${paymentShare(item)}%` }"></span>
              </div>
            </div>
          </div>
        </article>
      </section>

      <section class="report-section" aria-label="Relatório de estoque">
        <div class="section-head">
          <div>
            <span class="section-kicker">Estoque</span>
            <h2 class="section-title">Posição e movimentações</h2>
          </div>
          <Button
            label="Histórico completo"
            icon="pi pi-arrow-right"
            icon-pos="right"
            severity="secondary"
            outlined
            size="small"
            @click="goToInventory"
          />
        </div>

        <div class="kpi-grid kpi-grid--stock">
          <article class="card kpi-card kpi-card--compact">
            <span class="kpi-label">Produtos cadastrados</span>
            <strong class="kpi-value kpi-value--sm">{{ formatNumber(inventory.totalProducts) }}</strong>
          </article>
          <article class="card kpi-card kpi-card--compact">
            <span class="kpi-label">Unidades em estoque</span>
            <strong class="kpi-value kpi-value--sm">{{ formatNumber(inventory.totalUnits) }}</strong>
          </article>
          <article class="card kpi-card kpi-card--compact">
            <span class="kpi-label">Valor de custo</span>
            <strong class="kpi-value kpi-value--sm">{{ formatCurrency(inventory.stockCostValue) }}</strong>
          </article>
          <article class="card kpi-card kpi-card--compact">
            <span class="kpi-label">Valor de venda estimado</span>
            <strong class="kpi-value kpi-value--sm">{{ formatCurrency(inventory.stockSaleValue) }}</strong>
          </article>
          <article class="card kpi-card kpi-card--compact">
            <span class="kpi-label">Alertas de estoque</span>
            <strong class="kpi-value kpi-value--sm" :class="{ 'text-warning': inventory.lowStockCount > 0 }">
              {{ formatNumber(inventory.lowStockCount) }}
            </strong>
          </article>
        </div>

        <article class="card table-card">
          <div class="card-head">
            <div>
              <h3 class="card-title">Posição de estoque</h3>
              <p class="card-sub">Saldo atual, mínimos e valores por produto.</p>
            </div>
            <label class="low-stock-toggle" for="only-low-stock">
              <ToggleSwitch v-model="onlyLowStock" input-id="only-low-stock" />
              <span>Somente estoque baixo</span>
            </label>
          </div>
          <div v-if="positionRows.length === 0" class="mini-empty">
            {{
              onlyLowStock
                ? 'Nenhum produto em alerta de estoque.'
                : 'Nenhum produto cadastrado nesta empresa.'
            }}
          </div>
          <div v-else class="table-wrap position-scroll">
            <table class="data-table position-table">
              <thead>
                <tr>
                  <th>Produto</th>
                  <th>SKU</th>
                  <th class="num">Saldo</th>
                  <th class="num">Mínimo</th>
                  <th>Situação</th>
                  <th class="num">Custo unit.</th>
                  <th class="num">Valor em custo</th>
                  <th class="num">Valor em venda</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="item in positionRows" :key="item.productId">
                  <td>
                    <span class="product-strong">{{ item.name }}</span>
                    <span v-if="!item.active" class="cell-sub">Produto inativo</span>
                  </td>
                  <td>
                    <span class="sku-chip">{{ item.sku }}</span>
                  </td>
                  <td class="num">
                    <strong>{{ formatNumber(item.quantity) }}</strong>
                  </td>
                  <td class="num">{{ formatNumber(item.minimumStock) }}</td>
                  <td>
                    <span v-if="!item.active" class="badge badge--slate">Inativo</span>
                    <span v-else-if="item.quantity === 0" class="badge badge--red">Sem estoque</span>
                    <span v-else-if="item.lowStock" class="badge badge--amber">Estoque baixo</span>
                    <span v-else class="badge badge--green">Estoque ok</span>
                  </td>
                  <td class="num">{{ formatCurrency(item.purchasePrice) }}</td>
                  <td class="num total-cell">{{ formatCurrency(item.costValue) }}</td>
                  <td class="num">{{ formatCurrency(item.saleValue) }}</td>
                </tr>
              </tbody>
            </table>
          </div>
        </article>

        <article class="card movements-card">
          <div class="card-head">
            <div>
              <h3 class="card-title">Movimentações no período</h3>
              <p class="card-sub">
                Resumo por tipo de movimentação registrada entre
                {{ periodFrom.split('-').reverse().join('/') }} e
                {{ periodTo.split('-').reverse().join('/') }}.
              </p>
            </div>
          </div>
          <div v-if="inventory.movementsByType.length === 0" class="mini-empty">
            Nenhuma movimentação de estoque no período.
          </div>
          <div v-else class="movement-grid">
            <div v-for="item in inventory.movementsByType" :key="item.type" class="movement-card">
              <span class="badge" :class="movementTone(item.type)">{{ movementLabel(item.type) }}</span>
              <strong class="movement-net" :class="item.netQuantity >= 0 ? 'is-in' : 'is-out'">
                {{ formatSignedQuantity(item.netQuantity) }}
              </strong>
              <span class="cell-sub"
                >{{ formatNumber(item.movementCount) }} movimenta{{
                  item.movementCount === 1 ? 'ção' : 'ções'
                }}</span
              >
            </div>
          </div>
        </article>
      </section>
    </template>
  </div>
</template>

<style scoped>
.toolbar-card {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 14px;
  flex-wrap: wrap;
  padding: 14px 16px;
  background: #fff;
  border: 1px solid var(--hub-border);
  border-radius: 14px;
  box-shadow: var(--hub-shadow-sm);
}
.toolbar-info .card-sub {
  margin-top: 2px;
}
.report-section {
  display: flex;
  flex-direction: column;
  gap: 16px;
}
.report-section + .report-section {
  margin-top: 14px;
  padding-top: 26px;
  border-top: 1px solid var(--hub-border);
}
.section-head {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
}
.section-kicker {
  display: block;
  margin-bottom: 3px;
  font-size: 10.5px;
  font-weight: 700;
  letter-spacing: 0.09em;
  text-transform: uppercase;
  color: var(--hub-blue-600);
}
.section-title {
  margin: 0;
  font-size: 19px;
  font-weight: 700;
  letter-spacing: -0.025em;
  color: var(--hub-text);
}
.kpi-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 16px;
}
.kpi-grid--stock {
  grid-template-columns: repeat(5, minmax(0, 1fr));
}
.kpi-card {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 18px 20px 17px;
  min-width: 0;
}
.kpi-card--compact {
  gap: 2px;
  padding: 15px 18px 14px;
}
.kpi-top {
  margin-bottom: 10px;
}
.kpi-icon {
  width: 38px;
  height: 38px;
  border-radius: 11px;
  display: inline-grid;
  place-items: center;
  font-size: 16px;
  flex: none;
}
.kpi-label {
  font-size: 12px;
  font-weight: 500;
  color: var(--hub-muted);
}
.kpi-value {
  font-size: 25px;
  font-weight: 700;
  letter-spacing: -0.03em;
  line-height: 1.22;
  color: var(--hub-text);
  font-variant-numeric: tabular-nums;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.kpi-value--sm {
  font-size: 20px;
}
.kpi-hint {
  font-size: 12px;
  color: var(--hub-muted);
  line-height: 1.4;
}
.text-warning {
  color: #b45309;
}
.report-grid {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(0, 1fr);
  gap: 16px;
  align-items: start;
}
.table-card,
.payments-card,
.movements-card {
  overflow: hidden;
  min-width: 0;
}
.card-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
  padding: 18px 20px 12px;
}
.count-chip {
  padding: 3px 9px;
  border-radius: 999px;
  background: #f1f5f9;
  border: 1px solid var(--hub-border);
  color: #475569;
  font-size: 11px;
  font-weight: 600;
}
.mini-empty {
  padding: 22px 20px 28px;
  text-align: center;
  font-size: 13px;
  color: var(--hub-muted);
  border-top: 1px solid var(--hub-border);
  margin-top: 4px;
  padding-top: 26px;
}
.product-strong {
  font-weight: 600;
  color: var(--hub-text);
}
.total-cell {
  font-weight: 600;
}
.payments-card {
  padding-bottom: 18px;
}
.payment-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(190px, 1fr));
  gap: 12px;
  padding: 4px 20px 0;
}
.payment-card {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 13px 14px;
  border: 1px solid var(--hub-border);
  border-radius: 12px;
  background: #f8fafc;
}
.payment-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 4px;
}
.payment-top strong {
  font-size: 11.5px;
  font-weight: 600;
  color: var(--hub-muted);
}
.payment-total {
  font-size: 17px;
  font-weight: 700;
  letter-spacing: -0.02em;
  color: var(--hub-text);
}
.payment-bar {
  margin-top: 6px;
  height: 5px;
  border-radius: 999px;
  background: #e2e8f0;
  overflow: hidden;
}
.payment-bar span {
  display: block;
  height: 100%;
  border-radius: inherit;
  background: var(--hub-blue-600);
}
.low-stock-toggle {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  font-size: 12.5px;
  font-weight: 500;
  color: #475569;
  cursor: pointer;
}
.position-scroll {
  max-height: 470px;
  overflow: auto;
  border-top: 1px solid var(--hub-border);
}
.position-table {
  min-width: 900px;
}
.position-table thead th {
  position: sticky;
  top: 0;
  z-index: 1;
  border-top: none;
}
.movement-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(150px, 1fr));
  gap: 12px;
  padding: 4px 20px 20px;
}
.movement-card {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 4px;
  padding: 12px 14px;
  border: 1px solid var(--hub-border);
  border-radius: 12px;
  background: #f8fafc;
}
.movement-net {
  font-size: 19px;
  font-weight: 700;
  letter-spacing: -0.02em;
}
.movement-net.is-in {
  color: #047857;
}
.movement-net.is-out {
  color: #b91c1c;
}
.kpi-skeleton {
  gap: 10px;
}
.kpi-skel-icon {
  width: 38px;
  height: 38px;
  border-radius: 11px;
  margin-bottom: 6px;
}
.kpi-skel-line {
  height: 12px;
  width: 75%;
}
.kpi-skel-line--sm {
  width: 42%;
}
.kpi-skel-line--lg {
  height: 24px;
  width: 58%;
}
.report-skeleton {
  display: flex;
  flex-direction: column;
  gap: 16px;
}
.report-skeleton-block {
  height: 240px;
  border-radius: 16px;
}
@media (max-width: 1280px) {
  .kpi-grid--stock {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }
}
@media (max-width: 1080px) {
  .kpi-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
  .report-grid {
    grid-template-columns: 1fr;
  }
}
@media (max-width: 640px) {
  .kpi-grid,
  .kpi-grid--stock {
    grid-template-columns: 1fr;
  }
  .toolbar-card {
    align-items: stretch;
  }
  .toolbar-info {
    margin-bottom: 4px;
  }
}
</style>
