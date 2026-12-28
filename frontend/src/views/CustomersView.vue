<script setup>
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import Button from 'primevue/button'
import Dialog from 'primevue/dialog'
import InputText from 'primevue/inputtext'
import Select from 'primevue/select'
import { useConfirm } from 'primevue/useconfirm'
import { useToast } from 'primevue/usetoast'
import CustomerFormDialog from '@/components/CustomerFormDialog.vue'
import PaginationBar from '@/components/PaginationBar.vue'
import { useAuthStore } from '@/stores/auth'
import { deactivateCustomer, getCustomerPurchases, listCustomers, updateCustomer } from '@/services/customers'
import {
  extractErrorMessage,
  formatCurrency,
  formatDate,
  formatDateTime,
  formatDocument,
  formatZipCode,
  initials,
  paymentLabel,
  paymentTone,
  saleStatusLabel,
  shortId,
} from '@/utils/format'

const auth = useAuthStore()
const toast = useToast()
const confirm = useConfirm()

const activeOptions = [
  { label: 'Todos os status', value: 'all' },
  { label: 'Ativos', value: 'true' },
  { label: 'Inativos', value: 'false' },
]

const filters = reactive({ search: '', active: 'all' })
const page = ref(0)
const size = ref(10)
const data = ref({ content: [], page: 0, size: 10, totalElements: 0, totalPages: 0, first: true, last: true })
const loading = ref(false)
const loaded = ref(false)
const errorMessage = ref('')

const dialogVisible = ref(false)
const editingCustomer = ref(null)
const busyId = ref(null)

const historyVisible = ref(false)
const historyCustomer = ref(null)
const historyLoading = ref(false)
const historyError = ref('')
const history = ref(null)

let debounceTimer = null
let requestSeq = 0

const hasFilters = computed(() => filters.search.trim() !== '' || filters.active !== 'all')

async function load() {
  const seq = ++requestSeq
  loading.value = true
  errorMessage.value = ''
  try {
    const params = { page: page.value, size: size.value }
    const term = filters.search.trim()
    if (term) params.search = term
    if (filters.active !== 'all') params.active = filters.active === 'true'
    const result = await listCustomers(params)
    if (seq !== requestSeq) return
    data.value = result
    loaded.value = true
    if (result.totalPages > 0 && page.value > result.totalPages - 1) {
      page.value = result.totalPages - 1
      await load()
    }
  } catch (error) {
    if (seq === requestSeq) {
      errorMessage.value = extractErrorMessage(error, 'Não foi possível carregar os clientes.')
    }
  } finally {
    if (seq === requestSeq) loading.value = false
  }
}

function onSearchInput(value) {
  filters.search = value
  clearTimeout(debounceTimer)
  debounceTimer = setTimeout(() => {
    page.value = 0
    load()
  }, 350)
}

function clearSearch() {
  clearTimeout(debounceTimer)
  filters.search = ''
  page.value = 0
  load()
}

function onActiveChange(value) {
  filters.active = value
  clearTimeout(debounceTimer)
  page.value = 0
  load()
}

function clearFilters() {
  clearTimeout(debounceTimer)
  filters.search = ''
  filters.active = 'all'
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

function openCreate() {
  editingCustomer.value = null
  dialogVisible.value = true
}

function openEdit(customer) {
  editingCustomer.value = customer
  dialogVisible.value = true
}

async function onSaved({ customer, mode }) {
  toast.add({
    severity: 'success',
    summary: mode === 'edit' ? 'Cliente atualizado' : 'Cliente cadastrado',
    detail: customer.name,
    life: 3200,
  })
  if (mode === 'create' && page.value !== 0) page.value = 0
  await load()
}

function askDeactivate(customer) {
  confirm.require({
    header: 'Desativar cliente',
    icon: 'pi pi-exclamation-triangle',
    message: `Desativar "${customer.name}"? O histórico de compras é preservado e o cliente não poderá ser usado em novas vendas.`,
    rejectProps: { label: 'Cancelar', severity: 'secondary', outlined: true },
    acceptProps: { label: 'Desativar', severity: 'danger' },
    accept: async () => {
      busyId.value = customer.id
      try {
        await deactivateCustomer(customer.id)
        toast.add({
          severity: 'success',
          summary: 'Cliente desativado',
          detail: `${customer.name} foi marcado como inativo.`,
          life: 3200,
        })
        await load()
      } catch (error) {
        toast.add({
          severity: 'error',
          summary: 'Não foi possível desativar',
          detail: extractErrorMessage(error),
          life: 4500,
        })
      } finally {
        busyId.value = null
      }
    },
  })
}

async function reactivate(customer) {
  if (busyId.value) return
  busyId.value = customer.id
  try {
    await updateCustomer(customer.id, {
      name: customer.name,
      document: customer.document,
      phone: customer.phone,
      email: customer.email,
      addressLine: customer.addressLine,
      city: customer.city,
      state: customer.state,
      zipCode: customer.zipCode,
      active: true,
    })
    toast.add({
      severity: 'success',
      summary: 'Cliente reativado',
      detail: `${customer.name} voltou a ficar ativo.`,
      life: 3200,
    })
    await load()
  } catch (error) {
    toast.add({
      severity: 'error',
      summary: 'Não foi possível reativar',
      detail: extractErrorMessage(error),
      life: 4500,
    })
  } finally {
    busyId.value = null
  }
}

async function openHistory(customer) {
  historyCustomer.value = customer
  history.value = null
  historyError.value = ''
  historyVisible.value = true
  historyLoading.value = true
  try {
    history.value = await getCustomerPurchases(customer.id)
  } catch (error) {
    historyError.value = extractErrorMessage(error, 'Não foi possível carregar o histórico.')
  } finally {
    historyLoading.value = false
  }
}

onMounted(load)
onBeforeUnmount(() => clearTimeout(debounceTimer))
</script>

<template>
  <div class="page-stack">
    <section class="toolbar-card" aria-label="Filtros de clientes">
      <div class="toolbar-filters">
        <div class="search-box input-icon">
          <i class="pi pi-search" aria-hidden="true"></i>
          <InputText
            :model-value="filters.search"
            placeholder="Buscar por nome, documento, e-mail ou telefone..."
            aria-label="Buscar clientes"
            class="w-full"
            @update:model-value="onSearchInput"
          />
          <button
            v-if="filters.search"
            type="button"
            class="input-clear"
            aria-label="Limpar busca"
            @click="clearSearch"
          >
            <i class="pi pi-times" aria-hidden="true"></i>
          </button>
        </div>
        <Select
          :model-value="filters.active"
          :options="activeOptions"
          option-label="label"
          option-value="value"
          aria-label="Filtrar por status"
          class="filter-select"
          @update:model-value="onActiveChange"
        />
        <Button
          v-if="hasFilters"
          label="Limpar filtros"
          icon="pi pi-times"
          severity="secondary"
          text
          size="small"
          @click="clearFilters"
        />
      </div>
      <Button label="Novo cliente" icon="pi pi-user-plus" @click="openCreate" />
    </section>

    <div v-if="errorMessage && loaded" class="form-alert form-alert--error" role="alert">
      <i class="pi pi-exclamation-circle" aria-hidden="true"></i>
      <span>{{ errorMessage }}</span>
      <Button label="Tentar novamente" size="small" severity="secondary" text @click="load" />
    </div>

    <section class="card table-card" aria-label="Clientes">
      <div class="table-head">
        <div>
          <h2 class="card-title">Clientes da empresa</h2>
          <p class="card-sub">Cadastro, situação e histórico de compras de {{ auth.activeCompany?.name }}.</p>
        </div>
        <span v-if="loading && loaded" class="loading-note"
          ><i class="pi pi-spinner pi-spin" aria-hidden="true"></i> Atualizando...</span
        >
      </div>

      <div v-if="errorMessage && !loaded && !loading" class="empty-state">
        <span class="empty-icon empty-icon--danger"
          ><i class="pi pi-exclamation-triangle" aria-hidden="true"></i
        ></span>
        <strong class="empty-title">Não foi possível carregar os clientes</strong>
        <p class="empty-text">{{ errorMessage }}</p>
        <Button label="Tentar novamente" icon="pi pi-refresh" size="small" @click="load" />
      </div>

      <div v-else-if="!loaded" class="skeleton-rows" aria-busy="true">
        <div v-for="row in 5" :key="row" class="skeleton-row">
          <span class="skeleton skeleton-cell skeleton-cell--lg"></span>
          <span class="skeleton skeleton-cell"></span>
          <span class="skeleton skeleton-cell"></span>
          <span class="skeleton skeleton-cell skeleton-cell--sm"></span>
        </div>
      </div>

      <div v-else-if="data.content.length === 0" class="empty-state">
        <span class="empty-icon"
          ><i :class="hasFilters ? 'pi pi-search' : 'pi pi-users'" aria-hidden="true"></i
        ></span>
        <template v-if="hasFilters">
          <strong class="empty-title">Nenhum cliente encontrado</strong>
          <p class="empty-text">Ajuste a busca ou o filtro de status para localizar o cliente desejado.</p>
          <Button
            label="Limpar filtros"
            icon="pi pi-times"
            severity="secondary"
            outlined
            size="small"
            @click="clearFilters"
          />
        </template>
        <template v-else>
          <strong class="empty-title">Nenhum cliente cadastrado</strong>
          <p class="empty-text">
            Cadastre clientes para acompanhar o histórico de compras e vinculá-los às vendas.
          </p>
          <Button
            label="Cadastrar primeiro cliente"
            icon="pi pi-user-plus"
            size="small"
            @click="openCreate"
          />
        </template>
      </div>

      <template v-else>
        <div class="table-wrap">
          <table class="data-table customers-table">
            <thead>
              <tr>
                <th>Cliente</th>
                <th>CPF / CNPJ</th>
                <th>Telefone</th>
                <th>Localização</th>
                <th>Status</th>
                <th class="num">Ações</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="item in data.content" :key="item.id">
                <td>
                  <div class="customer-cell">
                    <span class="avatar" aria-hidden="true">{{ initials(item.name) }}</span>
                    <div class="customer-info">
                      <span class="customer-name">{{ item.name }}</span>
                      <span class="cell-sub">{{ item.email || 'Sem e-mail cadastrado' }}</span>
                    </div>
                  </div>
                </td>
                <td>
                  <span v-if="item.document" class="doc-text">{{ formatDocument(item.document) }}</span>
                  <span v-else class="muted-dash">—</span>
                </td>
                <td>{{ item.phone || '—' }}</td>
                <td>
                  <template v-if="item.city || item.state">
                    <span class="city-text"
                      >{{ item.city || '—' }}{{ item.state ? ` / ${item.state}` : '' }}</span
                    >
                    <span v-if="item.zipCode" class="cell-sub">CEP {{ formatZipCode(item.zipCode) }}</span>
                  </template>
                  <span v-else class="muted-dash">—</span>
                </td>
                <td>
                  <span class="badge" :class="item.active ? 'badge--blue' : 'badge--slate'">
                    {{ item.active ? 'Ativo' : 'Inativo' }}
                  </span>
                </td>
                <td class="num">
                  <div class="cell-actions">
                    <Button
                      icon="pi pi-clock"
                      severity="secondary"
                      text
                      rounded
                      size="small"
                      aria-label="Histórico de compras"
                      v-tooltip.top="'Histórico de compras'"
                      @click="openHistory(item)"
                    />
                    <Button
                      icon="pi pi-pencil"
                      severity="secondary"
                      text
                      rounded
                      size="small"
                      aria-label="Editar cliente"
                      v-tooltip.top="'Editar'"
                      @click="openEdit(item)"
                    />
                    <template v-if="auth.isAdmin">
                      <Button
                        v-if="item.active"
                        icon="pi pi-ban"
                        severity="secondary"
                        text
                        rounded
                        size="small"
                        aria-label="Desativar cliente"
                        v-tooltip.top="'Desativar'"
                        :loading="busyId === item.id"
                        @click="askDeactivate(item)"
                      />
                      <Button
                        v-else
                        icon="pi pi-check-circle"
                        severity="secondary"
                        text
                        rounded
                        size="small"
                        aria-label="Reativar cliente"
                        v-tooltip.top="'Reativar'"
                        :loading="busyId === item.id"
                        @click="reactivate(item)"
                      />
                    </template>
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

    <CustomerFormDialog v-model:visible="dialogVisible" :customer="editingCustomer" @saved="onSaved" />

    <Dialog
      :visible="historyVisible"
      modal
      :draggable="false"
      class="hub-dialog history-dialog"
      :style="{ width: 'min(760px, calc(100vw - 24px))' }"
      @update:visible="historyVisible = $event"
    >
      <template #header>
        <div class="dialog-title">
          <span class="dialog-icon"><i class="pi pi-clock" aria-hidden="true"></i></span>
          <div>
            <h3>Histórico de compras</h3>
            <p>{{ historyCustomer?.name }}</p>
          </div>
        </div>
      </template>

      <div v-if="historyLoading" class="history-loading">
        <div class="history-summary">
          <div v-for="index in 3" :key="index" class="summary-box">
            <span class="skeleton skeleton-line skeleton-line--sm"></span>
            <span class="skeleton skeleton-line skeleton-line--lg"></span>
          </div>
        </div>
        <div v-for="row in 3" :key="row" class="skeleton skeleton-history-row"></div>
      </div>

      <div v-else-if="historyError" class="form-alert form-alert--error" role="alert">
        <i class="pi pi-exclamation-circle" aria-hidden="true"></i>
        <span>{{ historyError }}</span>
      </div>

      <template v-else-if="history">
        <div class="history-customer">
          <div>
            <span>Documento</span><strong>{{ formatDocument(historyCustomer?.document) }}</strong>
          </div>
          <div>
            <span>Telefone</span><strong>{{ historyCustomer?.phone || '—' }}</strong>
          </div>
          <div v-if="historyCustomer?.addressLine">
            <span>Endereço</span>
            <strong
              >{{ historyCustomer.addressLine
              }}{{ historyCustomer.city ? ` · ${historyCustomer.city}` : '' }}</strong
            >
          </div>
        </div>

        <div class="history-summary">
          <div class="summary-box">
            <span>Compras concluídas</span>
            <strong>{{ history.purchaseCount }}</strong>
          </div>
          <div class="summary-box">
            <span>Total gasto</span>
            <strong>{{ formatCurrency(history.totalSpent) }}</strong>
          </div>
          <div class="summary-box">
            <span>Última compra</span>
            <strong>{{ history.lastPurchaseAt ? formatDate(history.lastPurchaseAt) : '—' }}</strong>
          </div>
        </div>

        <div v-if="history.purchases.length === 0" class="history-empty">
          <span class="empty-icon"><i class="pi pi-shopping-cart" aria-hidden="true"></i></span>
          <strong class="empty-title">Nenhuma compra registrada</strong>
          <p class="empty-text">As vendas vinculadas a este cliente aparecerão aqui.</p>
        </div>

        <div v-else class="table-wrap history-table-wrap">
          <table class="data-table">
            <thead>
              <tr>
                <th>Venda</th>
                <th>Data</th>
                <th>Pagamento</th>
                <th>Situação</th>
                <th class="num">Total</th>
              </tr>
            </thead>
            <tbody>
              <tr
                v-for="purchase in history.purchases"
                :key="purchase.saleId"
                :class="{ 'row-cancelled': purchase.status === 'CANCELLED' }"
              >
                <td>
                  <span class="sale-code">#{{ shortId(purchase.saleId) }}</span>
                </td>
                <td>{{ formatDateTime(purchase.soldAt) }}</td>
                <td>
                  <span class="badge" :class="paymentTone(purchase.paymentMethod)">{{
                    paymentLabel(purchase.paymentMethod)
                  }}</span>
                </td>
                <td>
                  <span
                    class="badge"
                    :class="purchase.status === 'COMPLETED' ? 'badge--green' : 'badge--red'"
                  >
                    {{ saleStatusLabel(purchase.status) }}
                  </span>
                </td>
                <td class="num total-cell">{{ formatCurrency(purchase.total) }}</td>
              </tr>
            </tbody>
          </table>
        </div>
      </template>

      <template #footer>
        <Button label="Fechar" severity="secondary" @click="historyVisible = false" />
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
.toolbar-filters {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
  flex: 1;
  min-width: 0;
}
.search-box {
  flex: 1 1 300px;
  max-width: 460px;
}
.filter-select {
  width: 176px;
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
.customers-table {
  min-width: 880px;
}
.customer-cell {
  display: flex;
  align-items: center;
  gap: 11px;
  min-width: 220px;
}
.customer-info {
  display: flex;
  flex-direction: column;
  gap: 1px;
  min-width: 0;
}
.customer-name {
  font-weight: 600;
  color: var(--hub-text);
}
.doc-text {
  font-family: var(--hub-mono);
  font-size: 12.5px;
  color: #334155;
  white-space: nowrap;
}
.city-text {
  font-weight: 500;
}
.muted-dash {
  color: #94a3b8;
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
  grid-template-columns: 2.3fr 1.2fr 1fr 0.6fr;
  gap: 18px;
  align-items: center;
}
.skeleton-cell {
  height: 14px;
}
.skeleton-cell--lg {
  height: 34px;
  max-width: 280px;
}
.skeleton-cell--sm {
  max-width: 90px;
}

.history-dialog :deep(.p-dialog-content) {
  padding-top: 14px;
}
.history-customer {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(170px, 1fr));
  gap: 12px;
  padding: 12px 14px;
  margin-bottom: 14px;
  border: 1px solid var(--hub-border);
  border-radius: 12px;
  background: #f8fafc;
}
.history-customer div {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
}
.history-customer span,
.summary-box span {
  font-size: 11px;
  font-weight: 600;
  letter-spacing: 0.05em;
  text-transform: uppercase;
  color: var(--hub-muted);
}
.history-customer strong {
  font-size: 12.5px;
  font-weight: 500;
  color: var(--hub-text);
  overflow-wrap: anywhere;
}
.history-summary {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 12px;
  margin-bottom: 16px;
}
.summary-box {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 12px 14px;
  border: 1px solid var(--hub-border);
  border-radius: 12px;
  background: #fff;
}
.summary-box strong {
  font-size: 18px;
  font-weight: 700;
  letter-spacing: -0.02em;
  color: var(--hub-text);
}
.history-loading .summary-box {
  gap: 10px;
}
.skeleton-line {
  height: 11px;
  width: 70%;
}
.skeleton-line--sm {
  width: 45%;
}
.skeleton-line--lg {
  height: 20px;
  width: 65%;
}
.skeleton-history-row {
  height: 40px;
  margin-bottom: 10px;
}
.history-empty {
  display: flex;
  flex-direction: column;
  align-items: center;
  text-align: center;
  gap: 4px;
  padding: 26px 16px 20px;
}
.history-table-wrap {
  border: 1px solid var(--hub-border);
  border-radius: 12px;
}
.history-table-wrap .data-table th {
  border-top: none;
}
.sale-code {
  font-family: var(--hub-mono);
  font-size: 12px;
  font-weight: 600;
  color: #334155;
}
.total-cell {
  font-weight: 600;
}
.row-cancelled .total-cell {
  text-decoration: line-through;
  color: var(--hub-muted);
}
@media (max-width: 720px) {
  .toolbar-card {
    align-items: stretch;
  }
  .toolbar-filters {
    flex-basis: 100%;
  }
  .toolbar-card > .p-button {
    width: 100%;
  }
  .search-box {
    max-width: none;
    flex-basis: 100%;
  }
  .filter-select {
    flex: 1;
    width: auto;
  }
  .history-summary {
    grid-template-columns: 1fr;
  }
}
</style>
