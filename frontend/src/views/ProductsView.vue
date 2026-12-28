<script setup>
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import Button from 'primevue/button'
import InputText from 'primevue/inputtext'
import Select from 'primevue/select'
import { useConfirm } from 'primevue/useconfirm'
import { useToast } from 'primevue/usetoast'
import ProductFormDialog from '@/components/ProductFormDialog.vue'
import { useAuthStore } from '@/stores/auth'
import { deactivateProduct, listProducts, updateProduct } from '@/services/products'
import { extractErrorMessage, formatCurrency, formatNumber } from '@/utils/format'

const auth = useAuthStore()
const route = useRoute()
const router = useRouter()
const toast = useToast()
const confirm = useConfirm()

const activeOptions = [
  { label: 'Todos os status', value: 'all' },
  { label: 'Ativos', value: 'true' },
  { label: 'Inativos', value: 'false' },
]
const sizeOptions = [
  { label: '10 por página', value: 10 },
  { label: '20 por página', value: 20 },
  { label: '50 por página', value: 50 },
]

const filters = reactive({ search: '', active: 'all' })
const page = ref(0)
const size = ref(10)
const data = ref({
  content: [],
  page: 0,
  size: 10,
  totalElements: 0,
  totalPages: 0,
  first: true,
  last: true,
})
const loading = ref(false)
const loaded = ref(false)
const errorMessage = ref('')
const dialogVisible = ref(false)
const editingProduct = ref(null)
const busyId = ref(null)

let debounceTimer = null
let requestSeq = 0

const hasFilters = computed(() => filters.search.trim() !== '' || filters.active !== 'all')

const pageNumbers = computed(() => {
  const total = data.value.totalPages || 0
  if (total <= 1) return []
  const current = data.value.page ?? page.value
  const start = Math.max(0, Math.min(current - 2, total - 5))
  const end = Math.min(total - 1, start + 4)
  const numbers = []
  for (let index = start; index <= end; index += 1) numbers.push(index)
  return numbers
})

const rangeLabel = computed(() => {
  const total = data.value.totalElements || 0
  if (!total) return 'Nenhum produto'
  const from = data.value.page * data.value.size + 1
  const to = Math.min(total, from + data.value.content.length - 1)
  return `Mostrando ${from}–${to} de ${total} ${total === 1 ? 'produto' : 'produtos'}`
})

async function load() {
  const seq = ++requestSeq
  loading.value = true
  errorMessage.value = ''
  try {
    const params = { page: page.value, size: size.value }
    const term = filters.search.trim()
    if (term) params.search = term
    if (filters.active !== 'all') params.active = filters.active === 'true'
    const result = await listProducts(params)
    if (seq !== requestSeq) return
    data.value = result
    loaded.value = true

    if (result.totalPages > 0 && page.value > result.totalPages - 1) {
      page.value = result.totalPages - 1
      await load()
    }
  } catch (error) {
    if (seq === requestSeq) {
      errorMessage.value = extractErrorMessage(error, 'Não foi possível carregar os produtos.')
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

function onSizeChange(value) {
  size.value = value
  page.value = 0
  load()
}

function goToPage(target) {
  if (loading.value || target < 0 || target >= data.value.totalPages || target === page.value) return
  page.value = target
  load()
}

function openCreate() {
  editingProduct.value = null
  dialogVisible.value = true
}

function openEdit(product) {
  editingProduct.value = product
  dialogVisible.value = true
}

async function onSaved({ product, mode }) {
  toast.add({
    severity: 'success',
    summary: mode === 'edit' ? 'Produto atualizado' : 'Produto cadastrado',
    detail: `${product.name} · SKU ${product.sku}`,
    life: 3200,
  })

  if (mode === 'create' && page.value !== 0) page.value = 0
  await load()
}

function askDeactivate(product) {
  confirm.require({
    header: 'Desativar produto',
    icon: 'pi pi-exclamation-triangle',
    message: `Desativar "${product.name}"? O produto deixa de ficar ativo, mas o histórico é preservado e ele pode ser reativado depois.`,
    rejectProps: { label: 'Cancelar', severity: 'secondary', outlined: true },
    acceptProps: { label: 'Desativar', severity: 'danger' },
    accept: async () => {
      busyId.value = product.id
      try {
        await deactivateProduct(product.id)
        toast.add({
          severity: 'success',
          summary: 'Produto desativado',
          detail: `${product.name} foi marcado como inativo.`,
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

async function reactivate(product) {
  if (busyId.value) return
  busyId.value = product.id
  try {
    await updateProduct(product.id, {
      name: product.name,
      sku: product.sku,
      description: product.description,
      purchasePrice: Number(product.purchasePrice),
      salePrice: Number(product.salePrice),
      minimumStock: product.minimumStock,
      active: true,
    })
    toast.add({
      severity: 'success',
      summary: 'Produto reativado',
      detail: `${product.name} voltou a ficar ativo.`,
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

onMounted(async () => {
  await load()
  if (route.query.novo === '1' && auth.isAdmin) {
    openCreate()
    const query = { ...route.query }
    delete query.novo
    router.replace({ name: 'products', query })
  }
})

onBeforeUnmount(() => {
  clearTimeout(debounceTimer)
})
</script>

<template>
  <div class="page-stack">
    <section class="toolbar-card" aria-label="Filtros de produtos">
      <div class="toolbar-filters">
        <div class="search-box input-icon">
          <i class="pi pi-search" aria-hidden="true"></i>
          <InputText
            :model-value="filters.search"
            placeholder="Buscar por nome ou SKU..."
            aria-label="Buscar produtos"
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

      <Button v-if="auth.isAdmin" label="Novo produto" icon="pi pi-plus" @click="openCreate" />
      <span v-else class="readonly-chip" title="Seu perfil permite apenas consultar o catálogo">
        <i class="pi pi-lock" aria-hidden="true"></i>
        Perfil Operador · somente leitura
      </span>
    </section>

    <div v-if="errorMessage && loaded" class="form-alert form-alert--error" role="alert">
      <i class="pi pi-exclamation-circle" aria-hidden="true"></i>
      <span>{{ errorMessage }}</span>
      <Button label="Tentar novamente" size="small" severity="secondary" text @click="load" />
    </div>

    <section class="card table-card" aria-label="Catálogo de produtos">
      <div class="table-head">
        <div>
          <h2 class="card-title">Catálogo de produtos</h2>
          <p class="card-sub">Produtos da empresa {{ auth.activeCompany?.name }}.</p>
        </div>
        <span v-if="loading && loaded" class="loading-note"
          ><i class="pi pi-spinner pi-spin" aria-hidden="true"></i> Atualizando...</span
        >
      </div>

      <div v-if="errorMessage && !loaded && !loading" class="empty-state">
        <span class="empty-icon empty-icon--danger"
          ><i class="pi pi-exclamation-triangle" aria-hidden="true"></i
        ></span>
        <strong class="empty-title">Não foi possível carregar os produtos</strong>
        <p class="empty-text">{{ errorMessage }}</p>
        <Button label="Tentar novamente" icon="pi pi-refresh" size="small" @click="load" />
      </div>

      <div v-else-if="!loaded" class="table-wrap" aria-busy="true" aria-live="polite">
        <div class="skeleton-rows">
          <div v-for="row in 6" :key="row" class="skeleton-row">
            <span class="skeleton skeleton-cell skeleton-cell--lg"></span>
            <span class="skeleton skeleton-cell"></span>
            <span class="skeleton skeleton-cell"></span>
            <span class="skeleton skeleton-cell"></span>
            <span class="skeleton skeleton-cell skeleton-cell--sm"></span>
          </div>
        </div>
      </div>

      <div v-else-if="data.content.length === 0" class="empty-state">
        <span class="empty-icon"
          ><i :class="hasFilters ? 'pi pi-search' : 'pi pi-box'" aria-hidden="true"></i
        ></span>
        <template v-if="hasFilters">
          <strong class="empty-title">Nenhum produto encontrado</strong>
          <p class="empty-text">Tente ajustar a busca ou o filtro de status para encontrar o que procura.</p>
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
          <strong class="empty-title">Seu catálogo está vazio</strong>
          <p class="empty-text">
            {{
              auth.isAdmin
                ? 'Cadastre o primeiro produto para começar a acompanhar preços, saldo e alertas de estoque.'
                : 'Assim que um Proprietário ou Administrador cadastrar produtos, eles aparecerão aqui.'
            }}
          </p>
          <Button
            v-if="auth.isAdmin"
            label="Cadastrar primeiro produto"
            icon="pi pi-plus"
            size="small"
            @click="openCreate"
          />
        </template>
      </div>

      <template v-else>
        <div class="table-wrap">
          <table class="data-table">
            <thead>
              <tr>
                <th>Produto</th>
                <th>SKU</th>
                <th class="num">Preço de compra</th>
                <th class="num">Preço de venda</th>
                <th>Estoque</th>
                <th>Status</th>
                <th v-if="auth.isAdmin" class="num">Ações</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="item in data.content" :key="item.id">
                <td>
                  <div class="product-cell">
                    <span class="product-name">{{ item.name }}</span>
                    <span v-if="item.description" class="cell-sub product-desc">{{ item.description }}</span>
                  </div>
                </td>
                <td>
                  <span class="sku-chip">{{ item.sku }}</span>
                </td>
                <td class="num">{{ formatCurrency(item.purchasePrice) }}</td>
                <td class="num price-sale">{{ formatCurrency(item.salePrice) }}</td>
                <td>
                  <div class="stock-cell">
                    <div class="stock-numbers">
                      <strong>{{ formatNumber(item.quantity) }}</strong>
                      <span class="cell-sub">mín. {{ formatNumber(item.minimumStock) }}</span>
                    </div>
                    <span v-if="item.active && item.quantity === 0" class="badge badge--red"
                      >Sem estoque</span
                    >
                    <span
                      v-else-if="item.active && item.quantity <= item.minimumStock"
                      class="badge badge--amber"
                      >Estoque baixo</span
                    >
                    <span v-else-if="item.active" class="badge badge--green">Estoque ok</span>
                  </div>
                </td>
                <td>
                  <span class="badge" :class="item.active ? 'badge--blue' : 'badge--slate'">
                    {{ item.active ? 'Ativo' : 'Inativo' }}
                  </span>
                </td>
                <td v-if="auth.isAdmin" class="num">
                  <div class="cell-actions">
                    <Button
                      icon="pi pi-pencil"
                      severity="secondary"
                      text
                      rounded
                      size="small"
                      aria-label="Editar produto"
                      v-tooltip.top="'Editar'"
                      @click="openEdit(item)"
                    />
                    <Button
                      v-if="item.active"
                      icon="pi pi-ban"
                      severity="secondary"
                      text
                      rounded
                      size="small"
                      aria-label="Desativar produto"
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
                      aria-label="Reativar produto"
                      v-tooltip.top="'Reativar'"
                      :loading="busyId === item.id"
                      @click="reactivate(item)"
                    />
                  </div>
                </td>
              </tr>
            </tbody>
          </table>
        </div>

        <div class="pagination">
          <span class="pagination-info">{{ rangeLabel }}</span>
          <div class="pagination-controls">
            <Select
              :model-value="size"
              :options="sizeOptions"
              option-label="label"
              option-value="value"
              aria-label="Itens por página"
              class="size-select"
              @update:model-value="onSizeChange"
            />
            <nav class="pager" aria-label="Paginação">
              <button
                type="button"
                class="pager-btn"
                :disabled="data.first || loading"
                aria-label="Página anterior"
                @click="goToPage(data.page - 1)"
              >
                <i class="pi pi-angle-left" aria-hidden="true"></i>
              </button>
              <button
                v-for="number in pageNumbers"
                :key="number"
                type="button"
                class="pager-btn"
                :class="{ 'is-active': number === data.page }"
                :aria-current="number === data.page ? 'page' : undefined"
                @click="goToPage(number)"
              >
                {{ number + 1 }}
              </button>
              <button
                type="button"
                class="pager-btn"
                :disabled="data.last || loading"
                aria-label="Próxima página"
                @click="goToPage(data.page + 1)"
              >
                <i class="pi pi-angle-right" aria-hidden="true"></i>
              </button>
            </nav>
          </div>
        </div>
      </template>
    </section>

    <ProductFormDialog v-model:visible="dialogVisible" :product="editingProduct" @saved="onSaved" />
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
  flex: 1 1 280px;
  max-width: 420px;
}
.filter-select {
  width: 176px;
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
.loading-note {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 12px;
  color: var(--hub-muted);
}
.product-cell {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 190px;
  max-width: 360px;
}
.product-name {
  font-weight: 600;
  color: var(--hub-text);
}
.product-desc {
  display: -webkit-box;
  -webkit-line-clamp: 1;
  -webkit-box-orient: vertical;
  overflow: hidden;
}
.price-sale {
  font-weight: 600;
  color: var(--hub-text);
}
.stock-cell {
  display: flex;
  flex-direction: column;
  gap: 5px;
  align-items: flex-start;
}
.stock-numbers {
  display: flex;
  align-items: baseline;
  gap: 6px;
}
.stock-numbers strong {
  font-size: 14px;
  font-weight: 700;
  font-variant-numeric: tabular-nums;
}
.cell-actions {
  display: inline-flex;
  gap: 2px;
  justify-content: flex-end;
}

.skeleton-rows {
  padding: 8px 20px 18px;
  display: flex;
  flex-direction: column;
  gap: 16px;
}
.skeleton-row {
  display: grid;
  grid-template-columns: 2.4fr 1fr 1fr 1fr 0.7fr;
  gap: 18px;
  align-items: center;
}
.skeleton-cell {
  height: 14px;
}
.skeleton-cell--lg {
  height: 30px;
  max-width: 240px;
}
.skeleton-cell--sm {
  max-width: 72px;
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
  .readonly-chip {
    justify-content: center;
  }
  .search-box {
    max-width: none;
    flex-basis: 100%;
  }
  .filter-select {
    flex: 1;
    width: auto;
    min-width: 150px;
  }
  .skeleton-row {
    grid-template-columns: 1fr 1fr;
  }
  .skeleton-row > :nth-child(n + 3) {
    display: none;
  }
}
</style>
