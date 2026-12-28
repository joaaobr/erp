<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import Button from 'primevue/button'
import InputNumber from 'primevue/inputnumber'
import Select from 'primevue/select'
import { useToast } from 'primevue/usetoast'
import { fetchAllActiveCustomers } from '@/services/customers'
import { fetchAllProducts } from '@/services/products'
import { createSale } from '@/services/sales'
import {
  extractErrorMessage,
  extractFieldErrors,
  formatCurrency,
  formatDocument,
  formatNumber,
  shortId,
} from '@/utils/format'

const router = useRouter()
const toast = useToast()

const paymentOptions = [
  { label: 'PIX', value: 'PIX' },
  { label: 'Dinheiro', value: 'CASH' },
  { label: 'Cartão de crédito', value: 'CREDIT_CARD' },
  { label: 'Cartão de débito', value: 'DEBIT_CARD' },
]

const loadingData = ref(true)
const products = ref([])
const customers = ref([])
const productsError = ref('')
const customersError = ref('')

const selectedProductId = ref(null)
const cart = ref([])
const form = reactive({
  customerId: null,
  paymentMethod: 'PIX',
  discount: 0,
})
const errors = reactive({ cart: '', discount: '' })
const generalError = ref('')
const saving = ref(false)

const availableProducts = computed(() =>
  products.value.filter((product) => product.active && product.quantity > 0),
)

const subtotal = computed(() =>
  cart.value.reduce((total, item) => total + (Number(item.quantity) || 0) * (Number(item.unitPrice) || 0), 0),
)

const discountValue = computed(() => Number(form.discount) || 0)
const total = computed(() => Math.max(0, subtotal.value - discountValue.value))

function addProduct() {
  const product = products.value.find((item) => item.id === selectedProductId.value)
  if (!product) return
  if (!product.active || product.quantity <= 0) {
    toast.add({
      severity: 'warn',
      summary: 'Produto sem estoque',
      detail: `${product.name} não possui saldo disponível para venda.`,
      life: 3500,
    })
    return
  }
  const existing = cart.value.find((item) => item.productId === product.id)
  if (existing) {
    if (existing.quantity >= product.quantity) {
      toast.add({
        severity: 'warn',
        summary: 'Limite de estoque atingido',
        detail: `Disponível em estoque: ${formatNumber(product.quantity)} un. de ${product.name}.`,
        life: 3500,
      })
      return
    }
    existing.quantity += 1
  } else {
    cart.value.push({
      productId: product.id,
      name: product.name,
      sku: product.sku,
      stock: product.quantity,
      quantity: 1,
      unitPrice: Number(product.salePrice),
    })
  }
  selectedProductId.value = null
  errors.cart = ''
}

function removeItem(index) {
  cart.value.splice(index, 1)
  errors.cart = ''
}

function validate() {
  errors.cart = ''
  errors.discount = ''
  generalError.value = ''

  if (cart.value.length === 0) {
    errors.cart = 'Adicione ao menos um produto à venda.'
    return false
  }
  for (const item of cart.value) {
    if (!Number.isInteger(item.quantity) || item.quantity < 1) {
      errors.cart = `Quantidade inválida para ${item.name}.`
      return false
    }
    if (item.quantity > item.stock) {
      errors.cart = `Estoque insuficiente para ${item.name} (disponível: ${formatNumber(item.stock)}).`
      return false
    }
    const price = Number(item.unitPrice)
    if (item.unitPrice === null || item.unitPrice === undefined || !Number.isFinite(price) || price < 0) {
      errors.cart = `Informe um preço unitário válido para ${item.name}.`
      return false
    }
  }
  if (discountValue.value < 0) {
    errors.discount = 'O desconto não pode ser negativo.'
  } else if (discountValue.value > subtotal.value + 0.001) {
    errors.discount = 'O desconto não pode ser maior que o subtotal.'
  }
  return !errors.cart && !errors.discount
}

async function submit() {
  if (saving.value || !validate()) return
  saving.value = true
  try {
    const sale = await createSale({
      customerId: form.customerId || null,
      items: cart.value.map((item) => ({
        productId: item.productId,
        quantity: item.quantity,
        unitPrice: Number(item.unitPrice),
      })),
      discount: discountValue.value,
      paymentMethod: form.paymentMethod,
    })
    toast.add({
      severity: 'success',
      summary: 'Venda registrada',
      detail: `Venda #${shortId(sale.id)} de ${formatCurrency(sale.total)}. Estoque baixado automaticamente.`,
      life: 4200,
    })
    router.push({ name: 'sales', query: { detalhe: sale.id } })
  } catch (error) {
    const fieldErrors = extractFieldErrors(error)
    generalError.value =
      fieldErrors.items || extractErrorMessage(error, 'Não foi possível registrar a venda.')
  } finally {
    saving.value = false
  }
}

onMounted(async () => {
  loadingData.value = true
  const [productsResult, customersResult] = await Promise.allSettled([
    fetchAllProducts(),
    fetchAllActiveCustomers(),
  ])
  if (productsResult.status === 'fulfilled') {
    products.value = productsResult.value
  } else {
    productsError.value = extractErrorMessage(productsResult.reason, 'Não foi possível carregar os produtos.')
  }
  if (customersResult.status === 'fulfilled') {
    customers.value = customersResult.value
  } else {
    customersError.value = extractErrorMessage(
      customersResult.reason,
      'Não foi possível carregar os clientes.',
    )
  }
  loadingData.value = false
})
</script>

<template>
  <div class="page-stack">
    <div class="sale-topbar">
      <Button
        label="Voltar para vendas"
        icon="pi pi-arrow-left"
        severity="secondary"
        text
        size="small"
        @click="router.push({ name: 'sales' })"
      />
      <span class="stock-note"
        ><i class="pi pi-info-circle" aria-hidden="true"></i> O estoque é baixado automaticamente ao
        finalizar.</span
      >
    </div>

    <div class="sale-layout">
      <section class="card card-pad cart-card">
        <div class="card-head-row">
          <div>
            <h2 class="card-title">Itens da venda</h2>
            <p class="card-sub">
              Selecione produtos ativos com saldo em estoque e ajuste quantidades e preços.
            </p>
          </div>
        </div>

        <div class="product-picker">
          <Select
            v-model="selectedProductId"
            :options="availableProducts"
            option-label="name"
            option-value="id"
            filter
            :loading="loadingData"
            :disabled="loadingData || !availableProducts.length"
            placeholder="Buscar produto ativo com estoque..."
            aria-label="Selecionar produto"
            class="w-full"
          >
            <template #option="{ option }">
              <div class="picker-option">
                <strong>{{ option.name }}</strong>
                <small
                  >{{ option.sku }} · {{ formatCurrency(option.salePrice) }} · saldo
                  {{ formatNumber(option.quantity) }}</small
                >
              </div>
            </template>
            <template #value="{ value }">
              <span v-if="value" class="picker-value">
                {{ products.find((product) => product.id === value)?.name }}
              </span>
            </template>
          </Select>
          <Button label="Adicionar" icon="pi pi-plus" :disabled="!selectedProductId" @click="addProduct" />
        </div>

        <div v-if="productsError" class="form-alert form-alert--error picker-alert" role="alert">
          <i class="pi pi-exclamation-circle" aria-hidden="true"></i>
          <span>{{ productsError }}</span>
        </div>
        <div
          v-else-if="!loadingData && !availableProducts.length"
          class="form-alert form-alert--info picker-alert"
          role="status"
        >
          <i class="pi pi-info-circle" aria-hidden="true"></i>
          <span
            >Nenhum produto ativo com saldo disponível. Cadastre produtos ou registre uma entrada no
            estoque.</span
          >
        </div>

        <div v-if="cart.length === 0" class="cart-empty">
          <span class="empty-icon"><i class="pi pi-shopping-cart" aria-hidden="true"></i></span>
          <strong class="empty-title">Nenhum item adicionado</strong>
          <p class="empty-text">Busque um produto acima e clique em Adicionar para montar a venda.</p>
        </div>

        <template v-else>
          <div class="table-wrap cart-wrap">
            <table class="data-table cart-table">
              <thead>
                <tr>
                  <th>Produto</th>
                  <th class="qty-col">Quantidade</th>
                  <th class="price-col">Preço unitário</th>
                  <th class="num">Subtotal</th>
                  <th class="num"><span class="sr-only">Remover</span></th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="(item, index) in cart" :key="item.productId">
                  <td>
                    <div class="cart-product">
                      <span class="product-strong">{{ item.name }}</span>
                      <span class="cell-sub"
                        >{{ item.sku }} · disponível {{ formatNumber(item.stock) }} un.</span
                      >
                    </div>
                  </td>
                  <td>
                    <InputNumber
                      v-model="item.quantity"
                      :min="1"
                      :max="item.stock"
                      :use-grouping="false"
                      :aria-label="`Quantidade de ${item.name}`"
                      class="qty-input"
                      @update:model-value="errors.cart = ''"
                    />
                  </td>
                  <td>
                    <InputNumber
                      v-model="item.unitPrice"
                      mode="currency"
                      currency="BRL"
                      locale="pt-BR"
                      :min="0"
                      :max="9999999999999.99"
                      :min-fraction-digits="2"
                      :max-fraction-digits="2"
                      :aria-label="`Preço unitário de ${item.name}`"
                      class="price-input"
                      @update:model-value="errors.cart = ''"
                    />
                  </td>
                  <td class="num line-total">
                    {{ formatCurrency((Number(item.quantity) || 0) * (Number(item.unitPrice) || 0)) }}
                  </td>
                  <td class="num">
                    <Button
                      icon="pi pi-trash"
                      severity="secondary"
                      text
                      rounded
                      size="small"
                      :aria-label="`Remover ${item.name}`"
                      v-tooltip.top="'Remover item'"
                      @click="removeItem(index)"
                    />
                  </td>
                </tr>
              </tbody>
            </table>
          </div>
        </template>

        <span v-if="errors.cart" class="field-error cart-error" role="alert">{{ errors.cart }}</span>
      </section>

      <aside class="sale-side">
        <section class="card card-pad summary-card">
          <h2 class="card-title">Cliente e pagamento</h2>
          <p class="card-sub">
            O cliente é opcional. Escolha a forma de pagamento e aplique um desconto, se necessário.
          </p>

          <div class="field">
            <label class="field-label" for="sale-customer">Cliente</label>
            <Select
              v-model="form.customerId"
              :options="customers"
              option-label="name"
              option-value="id"
              filter
              show-clear
              :loading="loadingData"
              placeholder="Consumidor final (sem cliente)"
              input-id="sale-customer"
              class="w-full"
            >
              <template #option="{ option }">
                <div class="customer-option">
                  <strong>{{ option.name }}</strong>
                  <small>{{ option.document ? formatDocument(option.document) : 'Sem documento' }}</small>
                </div>
              </template>
            </Select>
            <span v-if="customersError" class="field-error">{{ customersError }}</span>
            <span v-else class="field-hint">Deixe em branco para vender como consumidor final.</span>
          </div>

          <div class="field">
            <label class="field-label" for="sale-payment"
              >Forma de pagamento <span class="req">*</span></label
            >
            <Select
              v-model="form.paymentMethod"
              :options="paymentOptions"
              option-label="label"
              option-value="value"
              input-id="sale-payment"
              class="w-full"
            />
          </div>

          <div class="field">
            <label class="field-label" for="sale-discount">Desconto (R$)</label>
            <InputNumber
              v-model="form.discount"
              input-id="sale-discount"
              mode="currency"
              currency="BRL"
              locale="pt-BR"
              :min="0"
              :max="Math.max(subtotal, 0)"
              :min-fraction-digits="2"
              :max-fraction-digits="2"
              class="w-full"
              :invalid="Boolean(errors.discount)"
              @update:model-value="errors.discount = ''"
            />
            <span v-if="errors.discount" class="field-error">{{ errors.discount }}</span>
          </div>

          <div class="totals">
            <div>
              <span>Subtotal</span><span>{{ formatCurrency(subtotal) }}</span>
            </div>
            <div>
              <span>Desconto</span><span class="discount-value">- {{ formatCurrency(discountValue) }}</span>
            </div>
            <div class="total-row">
              <span>Total</span><strong>{{ formatCurrency(total) }}</strong>
            </div>
          </div>

          <div v-if="generalError" class="form-alert form-alert--error" role="alert">
            <i class="pi pi-exclamation-circle" aria-hidden="true"></i>
            <span>{{ generalError }}</span>
          </div>

          <Button
            label="Finalizar venda"
            icon="pi pi-check"
            class="w-full finalize-btn"
            :loading="saving"
            :disabled="loadingData"
            @click="submit"
          />
        </section>
      </aside>
    </div>
  </div>
</template>

<style scoped>
.sale-topbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
}
.stock-note {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 12.5px;
  color: var(--hub-muted);
}
.sale-layout {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 372px;
  gap: 18px;
  align-items: start;
}
.cart-card {
  min-width: 0;
}
.card-head-row {
  margin-bottom: 16px;
}
.product-picker {
  display: flex;
  gap: 10px;
  align-items: center;
}
.product-picker .p-select {
  flex: 1;
}
.picker-option,
.customer-option {
  display: flex;
  flex-direction: column;
  gap: 1px;
}
.picker-option strong,
.customer-option strong {
  font-size: 13px;
  font-weight: 600;
  color: var(--hub-text);
}
.picker-option small,
.customer-option small {
  font-size: 11.5px;
  color: var(--hub-muted);
}
.picker-value {
  font-size: 13.5px;
  color: var(--hub-text);
}
.picker-alert {
  margin-top: 12px;
}
.cart-empty {
  display: flex;
  flex-direction: column;
  align-items: center;
  text-align: center;
  gap: 4px;
  padding: 40px 16px 24px;
}
.cart-empty .empty-icon {
  margin-bottom: 8px;
}
.cart-wrap {
  margin-top: 16px;
  border: 1px solid var(--hub-border);
  border-radius: 12px;
}
.cart-wrap .data-table th {
  border-top: none;
}
.cart-table {
  min-width: 640px;
}
.qty-col {
  width: 130px;
}
.price-col {
  width: 170px;
}
.cart-product {
  display: flex;
  flex-direction: column;
  gap: 1px;
  min-width: 180px;
}
.product-strong {
  font-weight: 600;
  color: var(--hub-text);
}
.qty-input {
  width: 110px;
}
.price-input {
  width: 150px;
}
.line-total {
  font-weight: 600;
  white-space: nowrap;
}
.cart-error {
  margin-top: 12px;
}
.summary-card {
  display: flex;
  flex-direction: column;
  gap: 14px;
  position: sticky;
  top: calc(var(--hub-header-height) + 18px);
}
.summary-card .card-sub {
  margin-top: -8px;
}
.totals {
  display: flex;
  flex-direction: column;
  gap: 8px;
  margin-top: 2px;
  padding-top: 14px;
  border-top: 1px solid var(--hub-border);
  font-size: 13px;
  color: var(--hub-muted);
}
.totals > div {
  display: flex;
  justify-content: space-between;
  gap: 12px;
}
.discount-value {
  color: #b45309;
}
.total-row {
  margin-top: 4px;
  padding-top: 10px;
  border-top: 1px solid var(--hub-border);
  color: var(--hub-text);
  font-weight: 600;
  align-items: baseline;
}
.total-row strong {
  font-size: 23px;
  font-weight: 700;
  letter-spacing: -0.03em;
}
.finalize-btn {
  height: 44px;
  font-size: 14px !important;
}
@media (max-width: 1020px) {
  .sale-layout {
    grid-template-columns: 1fr;
  }
  .summary-card {
    position: static;
  }
}
@media (max-width: 640px) {
  .product-picker {
    flex-direction: column;
    align-items: stretch;
  }
}
</style>
