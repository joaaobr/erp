<script setup>
import { onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import Button from 'primevue/button'
import Dialog from 'primevue/dialog'
import Select from 'primevue/select'
import { useConfirm } from 'primevue/useconfirm'
import { useToast } from 'primevue/usetoast'
import PaginationBar from '@/components/PaginationBar.vue'
import PeriodFilter from '@/components/PeriodFilter.vue'
import { useAuthStore } from '@/stores/auth'
import { cancelSale, getSale, listSales } from '@/services/sales'
import {
  daysAgoDateInputValue,
  extractErrorMessage,
  formatCurrency,
  formatDateTime,
  localDayEndIso,
  localDayStartIso,
  paymentLabel,
  paymentTone,
  saleStatusLabel,
  shortId,
  toDateInputValue,
} from '@/utils/format'

const auth = useAuthStore()
const route = useRoute()
const router = useRouter()
const toast = useToast()
const confirm = useConfirm()

const periodFrom = ref(daysAgoDateInputValue(29))
const periodTo = ref(toDateInputValue())
const status = ref('all')
const statusOptions = [
  { label: 'Todos os status', value: 'all' },
  { label: 'Concluídas', value: 'COMPLETED' },
  { label: 'Canceladas', value: 'CANCELLED' },
]

const page = ref(0)
const size = ref(10)
const data = ref({ content: [], page: 0, size: 10, totalElements: 0, totalPages: 0, first: true, last: true })
const loading = ref(false)
const loaded = ref(false)
const errorMessage = ref('')
const cancellingId = ref(null)

const detailVisible = ref(false)
const detail = ref(null)
const detailLoading = ref(false)
const detailError = ref('')

let requestSeq = 0

async function load() {
  const seq = ++requestSeq
  loading.value = true
  errorMessage.value = ''
  try {
    const params = {
      page: page.value,
      size: size.value,
      from: localDayStartIso(periodFrom.value),
      to: localDayEndIso(periodTo.value),
    }
    if (status.value !== 'all') params.status = status.value
    const result = await listSales(params)
    if (seq !== requestSeq) return
    data.value = result
    loaded.value = true
    if (result.totalPages > 0 && page.value > result.totalPages - 1) {
      page.value = result.totalPages - 1
      await load()
    }
  } catch (error) {
    if (seq === requestSeq) {
      errorMessage.value = extractErrorMessage(error, 'Não foi possível carregar as vendas.')
    }
  } finally {
    if (seq === requestSeq) loading.value = false
  }
}

function onPeriodApply({ from, to }) {
  periodFrom.value = from
  periodTo.value = to
  page.value = 0
  load()
}

function onStatusChange(value) {
  status.value = value
  page.value = 0
  load()
}

function onPageChange(value) {
  page.value = value
  load()
}

function onSizeChange(value) {
  size.value = value
  page.value = 0
  load()
}

async function openDetail(id) {
  detailVisible.value = true
  detail.value = null
  detailError.value = ''
  detailLoading.value = true
  try {
    detail.value = await getSale(id)
  } catch (error) {
    detailError.value = extractErrorMessage(error, 'Não foi possível carregar a venda.')
  } finally {
    detailLoading.value = false
  }
}

function askCancel(sale) {
  confirm.require({
    header: 'Cancelar venda',
    icon: 'pi pi-exclamation-triangle',
    message: `Cancelar a venda #${shortId(sale.id)} de ${formatCurrency(sale.total)}? Os itens voltam ao estoque e a venda fica marcada como cancelada.`,
    rejectProps: { label: 'Manter venda', severity: 'secondary', outlined: true },
    acceptProps: { label: 'Cancelar venda', severity: 'danger' },
    accept: async () => {
      cancellingId.value = sale.id
      try {
        const updated = await cancelSale(sale.id)
        toast.add({
          severity: 'success',
          summary: 'Venda cancelada',
          detail: `Venda #${shortId(updated.id)} cancelada e estoque estornado.`,
          life: 4000,
        })
        if (detailVisible.value && detail.value?.id === updated.id) {
          detail.value = updated
        }
        await load()
      } catch (error) {
        toast.add({
          severity: 'error',
          summary: 'Não foi possível cancelar',
          detail: extractErrorMessage(error),
          life: 4500,
        })
      } finally {
        cancellingId.value = null
      }
    },
  })
}

onMounted(async () => {
  await load()
  if (typeof route.query.detalhe === 'string' && route.query.detalhe) {
    openDetail(route.query.detalhe)
    router.replace({ name: 'sales' })
  }
})
</script>

<template>
  <div class="page-stack">
    <section class="toolbar-card" aria-label="Filtros de vendas">
      <PeriodFilter :from="periodFrom" :to="periodTo" :loading="loading" @apply="onPeriodApply" />
      <div class="toolbar-right">
        <Select
          :model-value="status"
          :options="statusOptions"
          option-label="label"
          option-value="value"
          aria-label="Filtrar por status"
          class="status-filter"
          @update:model-value="onStatusChange"
        />
        <Button label="Nova venda" icon="pi pi-plus" @click="router.push({ name: 'sale-new' })" />
      </div>
    </section>

    <div v-if="errorMessage && loaded" class="form-alert form-alert--error" role="alert">
      <i class="pi pi-exclamation-circle" aria-hidden="true"></i>
      <span>{{ errorMessage }}</span>
      <Button label="Tentar novamente" size="small" severity="secondary" text @click="load" />
    </div>

    <section class="card table-card" aria-label="Histórico de vendas">
      <div class="table-head">
        <div>
          <h2 class="card-title">Histórico de vendas</h2>
          <p class="card-sub">Vendas da empresa {{ auth.activeCompany?.name }} no período selecionado.</p>
        </div>
        <span v-if="loading && loaded" class="loading-note"
          ><i class="pi pi-spinner pi-spin" aria-hidden="true"></i> Atualizando...</span
        >
      </div>

      <div v-if="errorMessage && !loaded && !loading" class="empty-state">
        <span class="empty-icon empty-icon--danger"
          ><i class="pi pi-exclamation-triangle" aria-hidden="true"></i
        ></span>
        <strong class="empty-title">Não foi possível carregar as vendas</strong>
        <p class="empty-text">{{ errorMessage }}</p>
        <Button label="Tentar novamente" icon="pi pi-refresh" size="small" @click="load" />
      </div>

      <div v-else-if="!loaded" class="skeleton-rows" aria-busy="true">
        <div v-for="row in 5" :key="row" class="skeleton-row">
          <span class="skeleton skeleton-cell skeleton-cell--sm"></span>
          <span class="skeleton skeleton-cell skeleton-cell--lg"></span>
          <span class="skeleton skeleton-cell"></span>
          <span class="skeleton skeleton-cell skeleton-cell--sm"></span>
        </div>
      </div>

      <div v-else-if="data.content.length === 0" class="empty-state">
        <span class="empty-icon"><i class="pi pi-shopping-cart" aria-hidden="true"></i></span>
        <strong class="empty-title">Nenhuma venda encontrada</strong>
        <p class="empty-text">
          Não há vendas para os filtros selecionados. Altere o período/status ou registre uma nova venda.
        </p>
        <Button
          label="Nova venda"
          icon="pi pi-plus"
          size="small"
          @click="router.push({ name: 'sale-new' })"
        />
      </div>

      <template v-else>
        <div class="table-wrap">
          <table class="data-table sales-table">
            <thead>
              <tr>
                <th>Venda</th>
                <th>Data / hora</th>
                <th>Cliente</th>
                <th class="num">Itens</th>
                <th>Pagamento</th>
                <th class="num">Total</th>
                <th>Status</th>
                <th class="num">Ações</th>
              </tr>
            </thead>
            <tbody>
              <tr
                v-for="sale in data.content"
                :key="sale.id"
                :class="{ 'row-cancelled': sale.status === 'CANCELLED' }"
              >
                <td>
                  <span class="sale-code">#{{ shortId(sale.id) }}</span>
                </td>
                <td class="nowrap">{{ formatDateTime(sale.soldAt) }}</td>
                <td>{{ sale.customerName || 'Consumidor final' }}</td>
                <td class="num">{{ sale.itemCount }}</td>
                <td>
                  <span class="badge" :class="paymentTone(sale.paymentMethod)">{{
                    paymentLabel(sale.paymentMethod)
                  }}</span>
                </td>
                <td class="num total-cell">{{ formatCurrency(sale.total) }}</td>
                <td>
                  <span class="badge" :class="sale.status === 'COMPLETED' ? 'badge--green' : 'badge--red'">
                    {{ saleStatusLabel(sale.status) }}
                  </span>
                </td>
                <td class="num">
                  <div class="cell-actions">
                    <Button
                      icon="pi pi-eye"
                      severity="secondary"
                      text
                      rounded
                      size="small"
                      aria-label="Ver detalhes da venda"
                      v-tooltip.top="'Ver detalhes'"
                      @click="openDetail(sale.id)"
                    />
                    <Button
                      v-if="auth.isAdmin && sale.status === 'COMPLETED'"
                      icon="pi pi-ban"
                      severity="secondary"
                      text
                      rounded
                      size="small"
                      aria-label="Cancelar venda"
                      v-tooltip.top="'Cancelar venda'"
                      :loading="cancellingId === sale.id"
                      @click="askCancel(sale)"
                    />
                  </div>
                </td>
              </tr>
            </tbody>
          </table>
        </div>

        <PaginationBar
          :page="data.page"
          :size="data.size"
          :total-elements="data.totalElements"
          :total-pages="data.totalPages"
          :first="data.first"
          :last="data.last"
          :loading="loading"
          @update:page="onPageChange"
          @update:size="onSizeChange"
        />
      </template>
    </section>

    <Dialog
      :visible="detailVisible"
      modal
      :draggable="false"
      class="hub-dialog sale-detail-dialog"
      :style="{ width: 'min(760px, calc(100vw - 24px))' }"
      @update:visible="detailVisible = $event"
    >
      <template #header>
        <div class="dialog-title">
          <span class="dialog-icon"><i class="pi pi-shopping-cart" aria-hidden="true"></i></span>
          <div>
            <h3>Venda {{ detail ? `#${shortId(detail.id)}` : '' }}</h3>
            <p>Detalhes dos itens, pagamento e situação da venda.</p>
          </div>
        </div>
      </template>

      <div v-if="detailLoading" class="detail-loading">
        <div class="skeleton detail-block"></div>
        <div class="skeleton detail-block detail-block--sm"></div>
        <div v-for="row in 3" :key="row" class="skeleton detail-row"></div>
      </div>

      <div v-else-if="detailError" class="form-alert form-alert--error" role="alert">
        <i class="pi pi-exclamation-circle" aria-hidden="true"></i>
        <span>{{ detailError }}</span>
      </div>

      <template v-else-if="detail">
        <div class="detail-top">
          <div class="detail-info">
            <div>
              <span>Cliente</span><strong>{{ detail.customerName || 'Consumidor final' }}</strong>
            </div>
            <div>
              <span>Data / hora</span><strong>{{ formatDateTime(detail.soldAt) }}</strong>
            </div>
            <div>
              <span>Pagamento</span><strong>{{ paymentLabel(detail.paymentMethod) }}</strong>
            </div>
            <div>
              <span>Status</span>
              <strong>
                <span class="badge" :class="detail.status === 'COMPLETED' ? 'badge--green' : 'badge--red'">
                  {{ saleStatusLabel(detail.status) }}
                </span>
              </strong>
            </div>
          </div>
        </div>

        <div v-if="detail.status === 'CANCELLED'" class="form-alert form-alert--warning cancelled-info">
          <i class="pi pi-exclamation-triangle" aria-hidden="true"></i>
          <span>
            Venda cancelada em {{ formatDateTime(detail.cancelledAt) }}. O estoque dos itens foi estornado.
            <template v-if="detail.cancellationReason"> Motivo: {{ detail.cancellationReason }}</template>
          </span>
        </div>

        <div class="table-wrap detail-table-wrap">
          <table class="data-table">
            <thead>
              <tr>
                <th>Produto</th>
                <th>SKU</th>
                <th class="num">Qtd.</th>
                <th class="num">Preço unit.</th>
                <th class="num">Subtotal</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="item in detail.items" :key="item.id">
                <td>
                  <span class="product-strong">{{ item.productName }}</span>
                </td>
                <td>
                  <span class="sku-chip">{{ item.productSku }}</span>
                </td>
                <td class="num">{{ item.quantity }}</td>
                <td class="num">{{ formatCurrency(item.unitPrice) }}</td>
                <td class="num total-cell">{{ formatCurrency(item.lineTotal) }}</td>
              </tr>
            </tbody>
          </table>
        </div>

        <div class="detail-totals">
          <div>
            <span>Subtotal</span><span>{{ formatCurrency(detail.subtotal) }}</span>
          </div>
          <div>
            <span>Desconto</span><span>- {{ formatCurrency(detail.discount) }}</span>
          </div>
          <div class="detail-total">
            <span>Total</span><strong>{{ formatCurrency(detail.total) }}</strong>
          </div>
        </div>
      </template>

      <template #footer>
        <Button
          v-if="detail && auth.isAdmin && detail.status === 'COMPLETED'"
          label="Cancelar venda"
          icon="pi pi-ban"
          severity="danger"
          outlined
          :loading="cancellingId === detail.id"
          @click="askCancel(detail)"
        />
        <Button label="Fechar" severity="secondary" @click="detailVisible = false" />
      </template>
    </Dialog>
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
.toolbar-right {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}
.status-filter {
  width: 168px;
}
.table-card {
  overflow: hidden;
}
.table-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 18px 20px;
  flex-wrap: wrap;
}
.sales-table {
  min-width: 980px;
}
.sale-code {
  font-family: var(--hub-mono);
  font-size: 12px;
  font-weight: 600;
  color: #334155;
  white-space: nowrap;
}
.nowrap {
  white-space: nowrap;
}
.total-cell {
  font-weight: 600;
}
.row-cancelled .total-cell {
  text-decoration: line-through;
  color: var(--hub-muted);
}
.row-cancelled td {
  color: #64748b;
}
.cell-actions {
  display: inline-flex;
  gap: 2px;
  justify-content: flex-end;
}
.skeleton-rows {
  padding: 10px 20px 22px;
  display: flex;
  flex-direction: column;
  gap: 20px;
}
.skeleton-row {
  display: grid;
  grid-template-columns: 0.7fr 2fr 1.3fr 0.8fr;
  gap: 18px;
  align-items: center;
}
.skeleton-cell {
  height: 14px;
}
.skeleton-cell--lg {
  height: 32px;
  max-width: 260px;
}
.skeleton-cell--sm {
  max-width: 90px;
}
.sale-detail-dialog :deep(.p-dialog-content) {
  padding-top: 14px;
}
.detail-info {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(140px, 1fr));
  gap: 12px;
  padding: 13px 14px;
  border: 1px solid var(--hub-border);
  border-radius: 12px;
  background: #f8fafc;
  margin-bottom: 14px;
}
.detail-info > div {
  display: flex;
  flex-direction: column;
  gap: 3px;
  min-width: 0;
}
.detail-info span:not(.badge) {
  font-size: 10.5px;
  font-weight: 600;
  letter-spacing: 0.06em;
  text-transform: uppercase;
  color: var(--hub-muted);
}
.detail-info strong {
  font-size: 13px;
  font-weight: 600;
  color: var(--hub-text);
}
.cancelled-info {
  margin-bottom: 14px;
}
.detail-table-wrap {
  border: 1px solid var(--hub-border);
  border-radius: 12px;
  margin-bottom: 14px;
}
.detail-table-wrap .data-table th {
  border-top: none;
}
.product-strong {
  font-weight: 600;
  color: var(--hub-text);
}
.detail-totals {
  margin-left: auto;
  width: min(300px, 100%);
  display: flex;
  flex-direction: column;
  gap: 7px;
  font-size: 13px;
  color: var(--hub-muted);
}
.detail-totals > div {
  display: flex;
  justify-content: space-between;
  gap: 16px;
}
.detail-totals .detail-total {
  margin-top: 4px;
  padding-top: 10px;
  border-top: 1px solid var(--hub-border);
  color: var(--hub-text);
  font-weight: 600;
}
.detail-total strong {
  font-size: 19px;
  font-weight: 700;
  letter-spacing: -0.02em;
}
.detail-loading {
  display: flex;
  flex-direction: column;
  gap: 12px;
}
.detail-block {
  height: 68px;
  border-radius: 12px;
}
.detail-block--sm {
  height: 32px;
}
.detail-row {
  height: 34px;
}
@media (max-width: 720px) {
  .toolbar-card {
    align-items: stretch;
  }
  .toolbar-right {
    width: 100%;
  }
  .status-filter {
    flex: 1;
    width: auto;
  }
  .toolbar-right .p-button {
    flex: 1;
  }
}
</style>
