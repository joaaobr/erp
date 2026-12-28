<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import Button from 'primevue/button'
import Select from 'primevue/select'
import { useToast } from 'primevue/usetoast'
import InventoryMovementDialog from '@/components/InventoryMovementDialog.vue'
import PaginationBar from '@/components/PaginationBar.vue'
import { useAuthStore } from '@/stores/auth'
import { listLowStockAlerts, listMovements } from '@/services/inventory'
import { fetchAllProducts } from '@/services/products'
import {
  extractErrorMessage,
  formatDateTime,
  formatNumber,
  formatSignedQuantity,
  MOVEMENT_LABELS,
  movementLabel,
  movementTone,
  shortId,
} from '@/utils/format'

const MODE_SUMMARY = {
  ENTRY: { summary: 'Entrada registrada', detail: (m) => `+${formatNumber(m.quantity)} em ${m.productName}` },
  EXIT: { summary: 'Saída registrada', detail: (m) => `${formatNumber(m.quantity)} de ${m.productName}` },
  LOSS: { summary: 'Perda registrada', detail: (m) => `${formatNumber(-m.quantity)} de ${m.productName}` },
  ADJUSTMENT: {
    summary: 'Ajuste registrado',
    detail: (m) =>
      `${m.productName}: saldo ${formatNumber(m.balanceBefore)} → ${formatNumber(m.balanceAfter)}`,
  },
}

const auth = useAuthStore()
const toast = useToast()

const products = ref([])
const alerts = ref([])
const alertsLoading = ref(true)
const alertsError = ref('')

const filters = reactive({ productId: 'all', type: 'all' })
const page = ref(0)
const size = ref(10)
const data = ref({ content: [], page: 0, size: 10, totalElements: 0, totalPages: 0, first: true, last: true })
const loading = ref(false)
const loaded = ref(false)
const errorMessage = ref('')

const dialogVisible = ref(false)
const movementMode = ref('ENTRY')

let requestSeq = 0

const typeOptions = [
  { label: 'Todos os tipos', value: 'all' },
  ...Object.entries(MOVEMENT_LABELS).map(([value, label]) => ({ label, value })),
]

const productOptions = computed(() => [
  { label: 'Todos os produtos', value: 'all' },
  ...products.value.map((product) => ({ label: `${product.name} · ${product.sku}`, value: product.id })),
])

const hasFilters = computed(() => filters.productId !== 'all' || filters.type !== 'all')

async function loadMovements() {
  const seq = ++requestSeq
  loading.value = true
  errorMessage.value = ''
  try {
    const params = { page: page.value, size: size.value }
    if (filters.productId !== 'all') params.productId = filters.productId
    if (filters.type !== 'all') params.type = filters.type
    const result = await listMovements(params)
    if (seq !== requestSeq) return
    data.value = result
    loaded.value = true
    if (result.totalPages > 0 && page.value > result.totalPages - 1) {
      page.value = result.totalPages - 1
      await loadMovements()
    }
  } catch (error) {
    if (seq === requestSeq) {
      errorMessage.value = extractErrorMessage(error, 'Não foi possível carregar as movimentações.')
    }
  } finally {
    if (seq === requestSeq) loading.value = false
  }
}

async function loadAlerts() {
  alertsLoading.value = true
  alertsError.value = ''
  try {
    alerts.value = await listLowStockAlerts()
  } catch (error) {
    alertsError.value = extractErrorMessage(error, 'Não foi possível carregar os alertas de estoque.')
  } finally {
    alertsLoading.value = false
  }
}

async function loadProducts() {
  try {
    products.value = await fetchAllProducts()
  } catch (error) {
    toast.add({
      severity: 'error',
      summary: 'Não foi possível carregar os produtos',
      detail: extractErrorMessage(error),
      life: 4000,
    })
  }
}

function onProductFilter(value) {
  filters.productId = value
  page.value = 0
  loadMovements()
}

function onTypeFilter(value) {
  filters.type = value
  page.value = 0
  loadMovements()
}

function clearFilters() {
  filters.productId = 'all'
  filters.type = 'all'
  page.value = 0
  loadMovements()
}

function onPageChange(value) {
  page.value = value
  loadMovements()
}

function onSizeChange(value) {
  size.value = value
  page.value = 0
  loadMovements()
}

function openMovement(mode) {
  if (!products.value.length) {
    toast.add({
      severity: 'warn',
      summary: 'Nenhum produto cadastrado',
      detail: 'Cadastre um produto antes de registrar movimentações de estoque.',
      life: 3500,
    })
    return
  }
  movementMode.value = mode
  dialogVisible.value = true
}

async function onSaved({ movement, mode }) {
  const feedback = MODE_SUMMARY[mode] || { summary: 'Movimentação registrada', detail: movement.productName }
  toast.add({
    severity: 'success',
    summary: feedback.summary,
    detail: feedback.detail(movement),
    life: 3400,
  })
  await Promise.all([loadProducts(), loadAlerts(), loadMovements()])
}

onMounted(() => {
  loadProducts()
  loadAlerts()
  loadMovements()
})
</script>

<template>
  <div class="page-stack">
    <section class="toolbar-card">
      <div class="toolbar-info">
        <h2 class="card-title">Controle de estoque</h2>
        <p class="card-sub">
          Entradas, saídas, ajustes, perdas e histórico de {{ auth.activeCompany?.name }}.
        </p>
      </div>
      <div v-if="auth.isAdmin" class="movement-actions">
        <Button label="Entrada" icon="pi pi-plus" size="small" @click="openMovement('ENTRY')" />
        <Button
          label="Saída"
          icon="pi pi-arrow-right"
          size="small"
          severity="secondary"
          outlined
          @click="openMovement('EXIT')"
        />
        <Button
          label="Ajuste"
          icon="pi pi-sliders-h"
          size="small"
          severity="secondary"
          outlined
          @click="openMovement('ADJUSTMENT')"
        />
        <Button
          label="Perda"
          icon="pi pi-exclamation-triangle"
          size="small"
          severity="danger"
          outlined
          @click="openMovement('LOSS')"
        />
      </div>
      <span v-else class="readonly-chip" title="Seu perfil permite apenas consultar o estoque">
        <i class="pi pi-lock" aria-hidden="true"></i>
        Perfil Operador · movimentações somente leitura
      </span>
    </section>

    <section class="card alerts-card" aria-label="Alertas de estoque baixo">
      <div class="alerts-head">
        <div class="alerts-title">
          <span class="kpi-icon tone-amber"
            ><i class="pi pi-exclamation-triangle" aria-hidden="true"></i
          ></span>
          <div>
            <h2 class="card-title">
              Alertas de estoque baixo
              <span v-if="alerts.length" class="count-pill">{{ alerts.length }}</span>
            </h2>
            <p class="card-sub">Produtos ativos com saldo igual ou abaixo do estoque mínimo.</p>
          </div>
        </div>
      </div>

      <div v-if="alertsLoading" class="alerts-skeleton">
        <span v-for="row in 2" :key="row" class="skeleton skeleton-alert-row"></span>
      </div>
      <div v-else-if="alertsError" class="alerts-body">
        <div class="form-alert form-alert--error" role="alert">
          <i class="pi pi-exclamation-circle" aria-hidden="true"></i>
          <span>{{ alertsError }}</span>
          <Button label="Tentar novamente" size="small" severity="secondary" text @click="loadAlerts" />
        </div>
      </div>
      <div v-else-if="alerts.length === 0" class="alert-empty">
        <span class="alert-empty-icon"><i class="pi pi-check-circle" aria-hidden="true"></i></span>
        <div>
          <strong>Tudo certo com o seu estoque</strong>
          <span>Nenhum produto ativo está no limite ou abaixo do estoque mínimo.</span>
        </div>
      </div>
      <div v-else class="table-wrap">
        <table class="data-table alerts-table">
          <thead>
            <tr>
              <th>Produto</th>
              <th>SKU</th>
              <th class="num">Saldo atual</th>
              <th class="num">Estoque mínimo</th>
              <th>Situação</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="item in alerts" :key="item.id">
              <td>
                <div class="alert-product">
                  <span
                    class="alert-dot"
                    :class="item.quantity === 0 ? 'is-danger' : 'is-warning'"
                    aria-hidden="true"
                  ></span>
                  <span class="product-strong">{{ item.name }}</span>
                </div>
              </td>
              <td>
                <span class="sku-chip">{{ item.sku }}</span>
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
    </section>

    <section class="card table-card" aria-label="Histórico de movimentações">
      <div class="table-head">
        <div>
          <h2 class="card-title">Histórico de movimentações</h2>
          <p class="card-sub">
            Toda alteração de saldo gera um registro imutável, incluindo vendas e estornos.
          </p>
        </div>
        <div class="table-filters">
          <Select
            :model-value="filters.productId"
            :options="productOptions"
            option-label="label"
            option-value="value"
            filter
            aria-label="Filtrar por produto"
            class="product-filter"
            @update:model-value="onProductFilter"
          />
          <Select
            :model-value="filters.type"
            :options="typeOptions"
            option-label="label"
            option-value="value"
            aria-label="Filtrar por tipo"
            class="type-filter"
            @update:model-value="onTypeFilter"
          />
          <Button
            v-if="hasFilters"
            label="Limpar"
            icon="pi pi-times"
            severity="secondary"
            text
            size="small"
            @click="clearFilters"
          />
        </div>
      </div>

      <div v-if="errorMessage" class="movement-error">
        <div class="form-alert form-alert--error" role="alert">
          <i class="pi pi-exclamation-circle" aria-hidden="true"></i>
          <span>{{ errorMessage }}</span>
          <Button label="Tentar novamente" size="small" severity="secondary" text @click="loadMovements" />
        </div>
      </div>

      <div v-if="!loaded && !errorMessage" class="skeleton-rows" aria-busy="true">
        <div v-for="row in 5" :key="row" class="skeleton-row">
          <span class="skeleton skeleton-cell skeleton-cell--lg"></span>
          <span class="skeleton skeleton-cell"></span>
          <span class="skeleton skeleton-cell skeleton-cell--sm"></span>
          <span class="skeleton skeleton-cell skeleton-cell--sm"></span>
        </div>
      </div>

      <div v-else-if="loaded && data.content.length === 0" class="empty-state">
        <span class="empty-icon"><i class="pi pi-warehouse" aria-hidden="true"></i></span>
        <strong class="empty-title">Nenhuma movimentação encontrada</strong>
        <p class="empty-text">
          {{
            hasFilters
              ? 'Ajuste os filtros para visualizar outras movimentações.'
              : 'Entradas, saídas, ajustes, perdas e vendas aparecerão aqui conforme forem registrados.'
          }}
        </p>
        <Button
          v-if="hasFilters"
          label="Limpar filtros"
          icon="pi pi-times"
          severity="secondary"
          outlined
          size="small"
          @click="clearFilters"
        />
      </div>

      <template v-else-if="loaded">
        <div class="table-wrap">
          <table class="data-table movements-table">
            <thead>
              <tr>
                <th>Data / hora</th>
                <th>Produto</th>
                <th>Tipo</th>
                <th class="num">Quantidade</th>
                <th class="num">Saldo após</th>
                <th>Motivo / referência</th>
                <th>Usuário</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="movement in data.content" :key="movement.id">
                <td class="nowrap">{{ formatDateTime(movement.createdAt) }}</td>
                <td>
                  <div class="movement-product">
                    <span class="product-strong">{{ movement.productName || 'Produto removido' }}</span>
                    <span class="cell-sub">{{ movement.productSku || '—' }}</span>
                  </div>
                </td>
                <td>
                  <span class="badge" :class="movementTone(movement.type)">{{
                    movementLabel(movement.type)
                  }}</span>
                </td>
                <td class="num">
                  <span class="movement-qty" :class="movement.quantity > 0 ? 'is-in' : 'is-out'">
                    {{ formatSignedQuantity(movement.quantity) }}
                  </span>
                </td>
                <td class="num">
                  <strong>{{ formatNumber(movement.balanceAfter) }}</strong>
                </td>
                <td>
                  <span v-if="movement.reason" class="reason-text">{{ movement.reason }}</span>
                  <span v-else-if="movement.saleId" class="reason-text"
                    >Venda #{{ shortId(movement.saleId) }}</span
                  >
                  <span v-else class="muted-dash">—</span>
                </td>
                <td>{{ movement.actorName || 'Sistema' }}</td>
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

    <InventoryMovementDialog
      v-model:visible="dialogVisible"
      :mode="movementMode"
      :products="products"
      @saved="onSaved"
    />
  </div>
</template>

<style scoped>
.toolbar-card {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 14px;
  flex-wrap: wrap;
  padding: 16px 20px;
  background: #fff;
  border: 1px solid var(--hub-border);
  border-radius: 14px;
  box-shadow: var(--hub-shadow-sm);
}
.toolbar-info .card-sub {
  margin-top: 2px;
}
.movement-actions {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
}
.readonly-chip {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  padding: 7px 12px;
  border-radius: 10px;
  background: #f8fafc;
  border: 1px solid var(--hub-border);
  color: var(--hub-muted);
  font-size: 12.5px;
  font-weight: 500;
}
.readonly-chip i {
  font-size: 11px;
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
.alerts-card,
.table-card {
  overflow: hidden;
}
.alerts-head {
  padding: 18px 20px;
}
.alerts-title {
  display: flex;
  align-items: flex-start;
  gap: 12px;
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
.alert-empty {
  display: flex;
  align-items: center;
  gap: 12px;
  margin: 0 20px 20px;
  padding: 14px 16px;
  border-radius: 12px;
  background: #f0fdf4;
  border: 1px solid #bbf7d0;
  color: #166534;
}
.alert-empty-icon {
  width: 36px;
  height: 36px;
  flex: none;
  display: grid;
  place-items: center;
  border-radius: 10px;
  background: #dcfce7;
  font-size: 16px;
}
.alert-empty div {
  display: flex;
  flex-direction: column;
  gap: 1px;
}
.alert-empty strong {
  font-size: 13.5px;
  font-weight: 600;
}
.alert-empty span {
  font-size: 12.5px;
  color: #15803d;
}
.alerts-skeleton {
  display: flex;
  flex-direction: column;
  gap: 10px;
  padding: 0 20px 20px;
}
.skeleton-alert-row {
  height: 34px;
}
.alerts-body {
  padding: 0 20px 20px;
}
.alerts-table,
.movements-table {
  min-width: 760px;
}
.alert-product {
  display: flex;
  align-items: center;
  gap: 9px;
  font-weight: 500;
}
.alert-dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  flex: none;
}
.alert-dot.is-danger {
  background: #ef4444;
  box-shadow: 0 0 0 3px #fee2e2;
}
.alert-dot.is-warning {
  background: #f59e0b;
  box-shadow: 0 0 0 3px #fef3c7;
}
.product-strong {
  font-weight: 600;
  color: var(--hub-text);
}
.table-head {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
  padding: 18px 20px;
}
.table-filters {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}
.product-filter {
  width: 230px;
}
.type-filter {
  width: 170px;
}
.movement-error {
  padding: 0 20px 16px;
}
.movement-product {
  display: flex;
  flex-direction: column;
  gap: 1px;
}
.nowrap {
  white-space: nowrap;
}
.movement-qty {
  font-weight: 700;
  font-variant-numeric: tabular-nums;
}
.movement-qty.is-in {
  color: #047857;
}
.movement-qty.is-out {
  color: #b91c1c;
}
.reason-text {
  font-size: 12.5px;
  color: #475569;
}
.muted-dash {
  color: #94a3b8;
}
.skeleton-rows {
  padding: 10px 20px 22px;
  display: flex;
  flex-direction: column;
  gap: 20px;
}
.skeleton-row {
  display: grid;
  grid-template-columns: 1.4fr 1.8fr 0.9fr 0.7fr;
  gap: 18px;
  align-items: center;
}
.skeleton-cell {
  height: 14px;
}
.skeleton-cell--lg {
  height: 32px;
  max-width: 240px;
}
.skeleton-cell--sm {
  max-width: 90px;
}
@media (max-width: 720px) {
  .movement-actions {
    width: 100%;
  }
  .movement-actions .p-button {
    flex: 1 1 calc(50% - 8px);
  }
  .table-filters {
    width: 100%;
  }
  .product-filter {
    flex: 1 1 100%;
    width: 100%;
  }
  .type-filter {
    flex: 1;
    width: auto;
  }
}
</style>
