<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import Button from 'primevue/button'
import ChartCanvas from '@/components/ChartCanvas.vue'
import PeriodFilter from '@/components/PeriodFilter.vue'
import { useAuthStore } from '@/stores/auth'
import { getDashboard } from '@/services/reports'
import {
  daysAgoDateInputValue,
  extractErrorMessage,
  formatCurrency,
  formatCompactCurrency,
  formatNumber,
  formatTime,
  localDayStartIso,
  localDayEndIso,
  paymentLabel,
  toDateInputValue,
} from '@/utils/format'

const auth = useAuthStore()
const router = useRouter()

const FONT_FAMILY = "'Inter Variable', Inter, system-ui, sans-serif"
const PAYMENT_COLORS = {
  PIX: ['#2563EB', '#1D4ED8'],
  CASH: ['#059669', '#047857'],
  CREDIT_CARD: ['#4F46E5', '#4338CA'],
  DEBIT_CARD: ['#F59E0B', '#D97706'],
}

const periodFrom = ref(daysAgoDateInputValue(29))
const periodTo = ref(toDateInputValue())
const dashboard = ref(null)
const loading = ref(true)
const errorMessage = ref('')
const lastUpdated = ref(null)

let requestSeq = 0

async function load() {
  const seq = ++requestSeq
  loading.value = true
  errorMessage.value = ''
  try {
    const result = await getDashboard({
      from: localDayStartIso(periodFrom.value),
      to: localDayEndIso(periodTo.value),
    })
    if (seq !== requestSeq) return
    dashboard.value = result
    lastUpdated.value = new Date()
  } catch (error) {
    if (seq === requestSeq) {
      errorMessage.value = extractErrorMessage(error, 'Não foi possível carregar os indicadores.')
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

const isEmptyCompany = computed(
  () =>
    Boolean(dashboard.value) && dashboard.value.activeProductsCount === 0 && dashboard.value.salesCount === 0,
)

const hasSales = computed(() => Boolean(dashboard.value && dashboard.value.salesCount > 0))

const dailyData = computed(() => {
  const points = dashboard.value?.dailyRevenue || []
  return {
    labels: points.map((point) => `${point.date.slice(8, 10)}/${point.date.slice(5, 7)}`),
    datasets: [
      {
        label: 'Faturamento',
        data: points.map((point) => Number(point.revenue)),
        backgroundColor: '#2563EB',
        hoverBackgroundColor: '#1D4ED8',
        borderRadius: 5,
        borderSkipped: false,
        maxBarThickness: 26,
      },
    ],
  }
})

const dailyOptions = computed(() => ({
  plugins: {
    legend: { display: false },
    tooltip: {
      backgroundColor: '#0F172A',
      padding: 10,
      cornerRadius: 8,
      displayColors: false,
      titleFont: { family: FONT_FAMILY, weight: '600' },
      bodyFont: { family: FONT_FAMILY },
      callbacks: {
        label: (context) => ` ${formatCurrency(context.parsed.y)}`,
      },
    },
  },
  scales: {
    x: {
      grid: { display: false },
      border: { display: false },
      ticks: {
        color: '#64748B',
        font: { size: 11, family: FONT_FAMILY },
        maxRotation: 0,
        autoSkip: true,
        maxTicksLimit: 12,
      },
    },
    y: {
      beginAtZero: true,
      grid: { color: '#E2E8F0' },
      border: { display: false },
      ticks: {
        color: '#64748B',
        font: { size: 11, family: FONT_FAMILY },
        callback: (value) => formatCompactCurrency(value),
      },
    },
  },
}))

const paymentData = computed(() => {
  const methods = dashboard.value?.paymentMethods || []
  return {
    labels: methods.map((item) => paymentLabel(item.paymentMethod)),
    datasets: [
      {
        data: methods.map((item) => Number(item.total)),
        backgroundColor: methods.map((item) => (PAYMENT_COLORS[item.paymentMethod] || ['#64748B'])[0]),
        hoverBackgroundColor: methods.map(
          (item) => (PAYMENT_COLORS[item.paymentMethod] || ['#64748B'])[1] || '#475569',
        ),
        borderColor: '#FFFFFF',
        borderWidth: 3,
        hoverOffset: 5,
      },
    ],
  }
})

const paymentOptions = computed(() => {
  const methods = dashboard.value?.paymentMethods || []
  return {
    cutout: '66%',
    layout: { padding: 4 },
    plugins: {
      legend: {
        position: 'bottom',
        labels: {
          usePointStyle: true,
          pointStyle: 'circle',
          boxWidth: 8,
          boxHeight: 8,
          padding: 14,
          color: '#334155',
          font: { size: 12, family: FONT_FAMILY },
          generateLabels(chart) {
            const dataset = chart.data.datasets[0]
            return chart.data.labels.map((label, index) => ({
              text: `${label} (${methods[index]?.salesCount ?? 0})`,
              fillStyle: dataset.backgroundColor[index],
              strokeStyle: dataset.backgroundColor[index],
              lineWidth: 0,
              pointStyle: 'circle',
              hidden: !chart.getDataVisibility(index),
              index,
            }))
          },
        },
      },
      tooltip: {
        backgroundColor: '#0F172A',
        padding: 10,
        cornerRadius: 8,
        titleFont: { family: FONT_FAMILY, weight: '600' },
        bodyFont: { family: FONT_FAMILY },
        callbacks: {
          label: (context) => ` ${formatCurrency(context.parsed)}`,
        },
      },
    },
  }
})

const topProducts = computed(() => dashboard.value?.topProducts || [])
const lowStock = computed(() => dashboard.value?.lowStockProducts || [])
const visibleLowStock = computed(() => lowStock.value.slice(0, 6))

function goToProducts() {
  router.push({ name: 'products' })
}

function goToNewProduct() {
  router.push({ name: 'products', query: { novo: '1' } })
}

function goToInventory() {
  router.push({ name: 'inventory' })
}

function goToNewSale() {
  router.push({ name: 'sale-new' })
}

onMounted(load)
</script>

<template>
  <div class="page-stack">
    <section class="dash-toolbar" aria-label="Filtro de período">
      <PeriodFilter :from="periodFrom" :to="periodTo" :loading="loading" @apply="onPeriodApply" />
      <div class="dash-actions">
        <span class="dash-updated">
          <i class="pi pi-clock" aria-hidden="true"></i>
          <template v-if="lastUpdated">Atualizado às {{ formatTime(lastUpdated) }}</template>
          <template v-else>Aguardando dados...</template>
        </span>
        <Button
          label="Atualizar"
          icon="pi pi-refresh"
          severity="secondary"
          outlined
          size="small"
          :loading="loading"
          @click="load"
        />
      </div>
    </section>

    <div v-if="errorMessage" class="form-alert form-alert--error" role="alert">
      <i class="pi pi-exclamation-circle" aria-hidden="true"></i>
      <span>{{ errorMessage }}</span>
      <Button label="Tentar novamente" size="small" severity="secondary" text @click="load" />
    </div>

    <template v-if="loading && !dashboard">
      <div class="kpi-grid">
        <div v-for="index in 4" :key="index" class="card kpi-card kpi-skeleton">
          <div class="skeleton kpi-skel-icon"></div>
          <div class="skeleton kpi-skel-line kpi-skel-line--sm"></div>
          <div class="skeleton kpi-skel-line kpi-skel-line--lg"></div>
          <div class="skeleton kpi-skel-line"></div>
        </div>
      </div>
      <div class="charts-grid">
        <div class="card chart-card">
          <div class="skeleton kpi-skel-line kpi-skel-line--sm"></div>
          <div class="skeleton chart-skel"></div>
        </div>
        <div class="card chart-card">
          <div class="skeleton kpi-skel-line kpi-skel-line--sm"></div>
          <div class="skeleton chart-skel"></div>
        </div>
      </div>
    </template>

    <template v-else-if="dashboard">
      <section v-if="isEmptyCompany" class="card empty-state onboarding-card">
        <span class="empty-icon"><i class="pi pi-box" aria-hidden="true"></i></span>
        <strong class="empty-title">Comece cadastrando seus produtos</strong>
        <p class="empty-text">
          {{
            auth.isAdmin
              ? 'Cadastre o catálogo, registre entradas de estoque e realize vendas. Os indicadores e gráficos aparecerão aqui automaticamente.'
              : 'Quando houver produtos cadastrados e vendas registradas, os indicadores da empresa aparecerão aqui.'
          }}
        </p>
        <Button
          v-if="auth.isAdmin"
          label="Cadastrar primeiro produto"
          icon="pi pi-plus"
          @click="goToNewProduct"
        />
      </section>

      <template v-else>
        <section class="kpi-grid" aria-label="Indicadores do período">
          <article class="card kpi-card">
            <div class="kpi-top">
              <span class="kpi-icon tone-green"><i class="pi pi-dollar" aria-hidden="true"></i></span>
            </div>
            <span class="kpi-label">Faturamento</span>
            <strong class="kpi-value kpi-value--money">{{ formatCurrency(dashboard.revenue) }}</strong>
            <span class="kpi-hint"
              >{{ formatCurrency(dashboard.totalDiscount) }} em descontos no período</span
            >
          </article>

          <article class="card kpi-card">
            <div class="kpi-top">
              <span class="kpi-icon tone-blue"><i class="pi pi-shopping-cart" aria-hidden="true"></i></span>
            </div>
            <span class="kpi-label">Vendas realizadas</span>
            <strong class="kpi-value">{{ formatNumber(dashboard.salesCount) }}</strong>
            <span class="kpi-hint"
              >{{ dashboard.cancelledSalesCount }} cancelada{{
                dashboard.cancelledSalesCount === 1 ? '' : 's'
              }}
              no período</span
            >
          </article>

          <article class="card kpi-card">
            <div class="kpi-top">
              <span class="kpi-icon tone-indigo"><i class="pi pi-chart-line" aria-hidden="true"></i></span>
            </div>
            <span class="kpi-label">Ticket médio</span>
            <strong class="kpi-value kpi-value--money">{{ formatCurrency(dashboard.averageTicket) }}</strong>
            <span class="kpi-hint">Faturamento dividido pelas vendas concluídas</span>
          </article>

          <article class="card kpi-card">
            <div class="kpi-top">
              <span class="kpi-icon" :class="dashboard.lowStockCount > 0 ? 'tone-amber' : 'tone-green'">
                <i class="pi pi-exclamation-triangle" aria-hidden="true"></i>
              </span>
            </div>
            <span class="kpi-label">Alertas de estoque</span>
            <strong class="kpi-value">{{ formatNumber(dashboard.lowStockCount) }}</strong>
            <span class="kpi-hint">
              {{ dashboard.activeProductsCount }} ativos · {{ formatCurrency(dashboard.stockCostValue) }} em
              custo
            </span>
          </article>
        </section>

        <section class="charts-grid" aria-label="Gráficos do período">
          <article class="card chart-card">
            <div class="chart-head">
              <div>
                <h2 class="card-title">Faturamento por dia</h2>
                <p class="card-sub">Vendas concluídas no período selecionado.</p>
              </div>
              <Button label="Nova venda" icon="pi pi-plus" size="small" text @click="goToNewSale" />
            </div>
            <ChartCanvas
              v-if="hasSales"
              type="bar"
              :data="dailyData"
              :options="dailyOptions"
              height="272px"
              aria-label="Gráfico de barras do faturamento diário no período"
            />
            <div v-else class="chart-empty">
              <i class="pi pi-chart-bar" aria-hidden="true"></i>
              <span>Nenhuma venda concluída no período. Registre uma venda para ver o faturamento.</span>
            </div>
          </article>

          <article class="card chart-card">
            <div class="chart-head">
              <div>
                <h2 class="card-title">Formas de pagamento</h2>
                <p class="card-sub">Participação no faturamento do período.</p>
              </div>
            </div>
            <ChartCanvas
              v-if="dashboard.paymentMethods.length > 0"
              type="doughnut"
              :data="paymentData"
              :options="paymentOptions"
              height="272px"
              aria-label="Gráfico de rosca das formas de pagamento"
            />
            <div v-else class="chart-empty">
              <i class="pi pi-chart-pie" aria-hidden="true"></i>
              <span>As formas de pagamento aparecerão aqui após a primeira venda.</span>
            </div>
          </article>
        </section>

        <section class="tables-grid">
          <article class="card list-card" aria-label="Produtos mais vendidos">
            <div class="list-head">
              <div>
                <h2 class="card-title">Produtos mais vendidos</h2>
                <p class="card-sub">Ranking por quantidade vendida no período.</p>
              </div>
              <Button
                label="Ver produtos"
                icon="pi pi-arrow-right"
                icon-pos="right"
                size="small"
                severity="secondary"
                text
                @click="goToProducts"
              />
            </div>

            <div v-if="topProducts.length === 0" class="list-empty">
              <span class="empty-icon"><i class="pi pi-box" aria-hidden="true"></i></span>
              <strong class="empty-title">Nenhum produto vendido no período</strong>
              <p class="empty-text">
                Quando houver vendas concluídas, os produtos mais vendidos aparecerão aqui.
              </p>
            </div>

            <div v-else class="table-wrap">
              <table class="data-table">
                <thead>
                  <tr>
                    <th class="rank-col">#</th>
                    <th>Produto</th>
                    <th class="num">Qtd. vendida</th>
                    <th class="num">Faturamento</th>
                  </tr>
                </thead>
                <tbody>
                  <tr v-for="(product, index) in topProducts" :key="product.productId">
                    <td>
                      <span class="rank-badge">{{ index + 1 }}</span>
                    </td>
                    <td>
                      <div class="product-cell">
                        <span class="product-strong">{{ product.name }}</span>
                        <span class="cell-sub">{{ product.sku }}</span>
                      </div>
                    </td>
                    <td class="num">
                      <strong>{{ formatNumber(product.quantitySold) }}</strong>
                    </td>
                    <td class="num total-cell">{{ formatCurrency(product.revenue) }}</td>
                  </tr>
                </tbody>
              </table>
            </div>
          </article>

          <article class="card list-card" aria-label="Alertas de estoque baixo">
            <div class="list-head">
              <div>
                <h2 class="card-title">
                  Estoque baixo
                  <span v-if="lowStock.length" class="count-pill">{{ lowStock.length }}</span>
                </h2>
                <p class="card-sub">Produtos ativos no limite ou abaixo do estoque mínimo.</p>
              </div>
              <Button
                label="Ir ao estoque"
                icon="pi pi-arrow-right"
                icon-pos="right"
                size="small"
                severity="secondary"
                text
                @click="goToInventory"
              />
            </div>

            <div v-if="lowStock.length === 0" class="list-empty">
              <span class="empty-icon empty-icon--success"
                ><i class="pi pi-check-circle" aria-hidden="true"></i
              ></span>
              <strong class="empty-title">Estoque saudável</strong>
              <p class="empty-text">Nenhum produto ativo está no limite ou abaixo do estoque mínimo.</p>
            </div>

            <template v-else>
              <div class="table-wrap">
                <table class="data-table">
                  <thead>
                    <tr>
                      <th>Produto</th>
                      <th class="num">Saldo</th>
                      <th class="num">Mínimo</th>
                      <th>Situação</th>
                    </tr>
                  </thead>
                  <tbody>
                    <tr v-for="item in visibleLowStock" :key="item.id">
                      <td>
                        <div class="product-cell">
                          <span class="product-strong">{{ item.name }}</span>
                          <span class="cell-sub">{{ item.sku }}</span>
                        </div>
                      </td>
                      <td class="num">
                        <strong>{{ formatNumber(item.quantity) }}</strong>
                      </td>
                      <td class="num">{{ formatNumber(item.minimumStock) }}</td>
                      <td>
                        <span v-if="item.quantity === 0" class="badge badge--red">Sem estoque</span>
                        <span v-else class="badge badge--amber">Estoque baixo</span>
                      </td>
                    </tr>
                  </tbody>
                </table>
              </div>
              <p v-if="lowStock.length > visibleLowStock.length" class="list-more">
                + {{ lowStock.length - visibleLowStock.length }} outro{{
                  lowStock.length - visibleLowStock.length === 1 ? '' : 's'
                }}
                produto{{ lowStock.length - visibleLowStock.length === 1 ? '' : 's' }} em alerta.
                <button type="button" class="text-link" @click="goToInventory">Ver todos no estoque</button>
              </p>
            </template>
          </article>
        </section>
      </template>
    </template>
  </div>
</template>

<style scoped>
.dash-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
  padding: 12px 14px;
  background: #fff;
  border: 1px solid var(--hub-border);
  border-radius: 14px;
  box-shadow: var(--hub-shadow-sm);
}
.dash-actions {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}
.dash-updated {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 12.5px;
  color: var(--hub-muted);
}
.dash-updated i {
  font-size: 12px;
}

.kpi-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 16px;
}
.kpi-card {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 18px 20px 17px;
  min-width: 0;
}
.kpi-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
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
  font-size: 12.5px;
  font-weight: 500;
  color: var(--hub-muted);
}
.kpi-value {
  font-size: 27px;
  font-weight: 700;
  letter-spacing: -0.03em;
  line-height: 1.2;
  color: var(--hub-text);
  font-variant-numeric: tabular-nums;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.kpi-value--money {
  font-size: 23px;
  line-height: 1.42;
}
.kpi-hint {
  font-size: 12px;
  color: var(--hub-muted);
  line-height: 1.4;
}

.onboarding-card {
  padding-top: 58px;
  padding-bottom: 62px;
}

.charts-grid {
  display: grid;
  grid-template-columns: minmax(0, 1.45fr) minmax(0, 0.85fr);
  gap: 16px;
}
.chart-card {
  padding: 18px 20px 16px;
  min-width: 0;
}
.chart-head,
.list-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 10px;
  margin-bottom: 10px;
  flex-wrap: wrap;
}
.chart-empty {
  min-height: 272px;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 10px;
  text-align: center;
  color: var(--hub-muted);
  font-size: 13px;
  padding: 20px 28px;
}
.chart-empty i {
  font-size: 26px;
  color: #94a3b8;
}

.tables-grid {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(0, 1fr);
  gap: 16px;
  align-items: start;
}
.list-card {
  overflow: hidden;
  min-width: 0;
}
.list-head {
  padding: 18px 20px 12px;
  margin-bottom: 0;
}
.list-empty {
  display: flex;
  flex-direction: column;
  align-items: center;
  text-align: center;
  gap: 4px;
  padding: 28px 24px 40px;
}
.list-empty .empty-icon {
  width: 48px;
  height: 48px;
  font-size: 19px;
  margin-bottom: 6px;
}
.empty-icon--success {
  background: #ecfdf5;
  border-color: #a7f3d0;
  color: #059669;
}
.rank-col {
  width: 46px;
}
.rank-badge {
  width: 24px;
  height: 24px;
  display: inline-grid;
  place-items: center;
  border-radius: 7px;
  background: #eff6ff;
  color: #1d4ed8;
  font-size: 11.5px;
  font-weight: 700;
}
.product-cell {
  display: flex;
  flex-direction: column;
  gap: 1px;
  min-width: 150px;
}
.product-strong {
  font-weight: 600;
  color: var(--hub-text);
}
.total-cell {
  font-weight: 600;
}
.count-pill {
  display: inline-grid;
  place-items: center;
  min-width: 22px;
  height: 22px;
  padding: 0 7px;
  margin-left: 6px;
  border-radius: 999px;
  background: #fef3c7;
  color: #b45309;
  font-size: 11.5px;
  font-weight: 700;
  vertical-align: middle;
}
.list-more {
  margin: 0;
  padding: 12px 20px 16px;
  font-size: 12.5px;
  color: var(--hub-muted);
  border-top: 1px solid var(--hub-border);
}
.text-link {
  border: none;
  background: transparent;
  color: var(--hub-blue-600);
  font-family: inherit;
  font-size: 12.5px;
  font-weight: 600;
  cursor: pointer;
  padding: 0 2px;
}
.text-link:hover {
  text-decoration: underline;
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
  height: 26px;
  width: 58%;
}
.chart-skel {
  height: 250px;
  margin-top: 14px;
  border-radius: 12px;
}

@media (max-width: 1180px) {
  .kpi-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
@media (max-width: 1020px) {
  .charts-grid,
  .tables-grid {
    grid-template-columns: 1fr;
  }
}
@media (max-width: 620px) {
  .dash-toolbar {
    align-items: stretch;
  }
  .dash-actions {
    width: 100%;
    justify-content: space-between;
  }
  .kpi-grid {
    grid-template-columns: 1fr;
  }
}
</style>
