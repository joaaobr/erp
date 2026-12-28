<script setup>
import { computed, reactive, ref, watch } from 'vue'
import Button from 'primevue/button'
import Dialog from 'primevue/dialog'
import InputNumber from 'primevue/inputnumber'
import InputText from 'primevue/inputtext'
import Textarea from 'primevue/textarea'
import ToggleSwitch from 'primevue/toggleswitch'
import { createProduct, updateProduct } from '@/services/products'
import { extractErrorMessage, extractFieldErrors } from '@/utils/format'

const props = defineProps({
  visible: { type: Boolean, default: false },
  product: { type: Object, default: null },
})
const emit = defineEmits(['update:visible', 'saved'])

const isEdit = computed(() => Boolean(props.product?.id))
const saving = ref(false)
const generalError = ref('')

const form = reactive({
  name: '',
  sku: '',
  description: '',
  purchasePrice: null,
  salePrice: null,
  quantity: 0,
  minimumStock: 0,
  active: true,
})

const errors = reactive({
  name: '',
  sku: '',
  description: '',
  purchasePrice: '',
  salePrice: '',
  quantity: '',
  minimumStock: '',
})

const MAX_PRICE = 9999999999999.99
const MAX_STOCK = 999999999

function clearErrors() {
  Object.keys(errors).forEach((key) => {
    errors[key] = ''
  })
  generalError.value = ''
}

function resetForm() {
  const product = props.product
  form.name = product?.name || ''
  form.sku = product?.sku || ''
  form.description = product?.description || ''
  form.purchasePrice = product ? Number(product.purchasePrice) : null
  form.salePrice = product ? Number(product.salePrice) : null
  form.quantity = product ? product.quantity : 0
  form.minimumStock = product ? product.minimumStock : 0
  form.active = product ? Boolean(product.active) : true
  clearErrors()
}

watch(
  () => props.visible,
  (open) => {
    if (open) resetForm()
  },
)

function onVisibleChange(value) {
  if (saving.value) return
  emit('update:visible', value)
}

function hasAtMostTwoDecimals(value) {
  if (value === null || value === undefined) return false
  return Math.abs(value * 100 - Math.round(value * 100)) < 1e-6
}

function validatePrice(value, label, key) {
  if (value === null || value === undefined || value === '') {
    errors[key] = `Informe o ${label}.`
    return false
  }
  if (typeof value !== 'number' || !Number.isFinite(value) || value < 0) {
    errors[key] = `O ${label} não pode ser negativo.`
    return false
  }
  if (value > MAX_PRICE) {
    errors[key] = `O ${label} excede o valor máximo permitido.`
    return false
  }
  if (!hasAtMostTwoDecimals(value)) {
    errors[key] = `O ${label} deve ter no máximo 2 casas decimais.`
    return false
  }
  return true
}

function validate() {
  clearErrors()
  let valid = true

  const name = form.name.trim()
  if (!name) {
    errors.name = 'Informe o nome do produto.'
    valid = false
  } else if (name.length > 150) {
    errors.name = 'Use no máximo 150 caracteres.'
    valid = false
  }

  const sku = form.sku.trim().toUpperCase()
  if (!sku) {
    errors.sku = 'Informe o SKU.'
    valid = false
  } else if (sku.length > 60) {
    errors.sku = 'Use no máximo 60 caracteres.'
    valid = false
  }

  if (form.description && form.description.trim().length > 2000) {
    errors.description = 'Use no máximo 2000 caracteres.'
    valid = false
  }

  if (!validatePrice(form.purchasePrice, 'preço de compra', 'purchasePrice')) valid = false
  if (!validatePrice(form.salePrice, 'preço de venda', 'salePrice')) valid = false

  if (!isEdit.value) {
    if (
      form.quantity === null ||
      form.quantity === undefined ||
      !Number.isInteger(form.quantity) ||
      form.quantity < 0
    ) {
      errors.quantity = 'Informe uma quantidade inteira maior ou igual a 0.'
      valid = false
    } else if (form.quantity > MAX_STOCK) {
      errors.quantity = 'Quantidade acima do limite permitido.'
      valid = false
    }
  }

  if (
    form.minimumStock === null ||
    form.minimumStock === undefined ||
    !Number.isInteger(form.minimumStock) ||
    form.minimumStock < 0
  ) {
    errors.minimumStock = 'Informe um estoque mínimo inteiro maior ou igual a 0.'
    valid = false
  } else if (form.minimumStock > MAX_STOCK) {
    errors.minimumStock = 'Estoque mínimo acima do limite permitido.'
    valid = false
  }

  return valid
}

async function submit() {
  if (saving.value || !validate()) return
  saving.value = true
  generalError.value = ''
  try {
    const payload = {
      name: form.name.trim(),
      sku: form.sku.trim(),
      description: form.description.trim() ? form.description.trim() : null,
      purchasePrice: form.purchasePrice,
      salePrice: form.salePrice,
      minimumStock: form.minimumStock,
      active: form.active,
    }
    let saved
    if (isEdit.value) {
      saved = await updateProduct(props.product.id, payload)
    } else {
      saved = await createProduct({ ...payload, quantity: form.quantity, active: true })
    }
    emit('saved', { product: saved, mode: isEdit.value ? 'edit' : 'create' })
    emit('update:visible', false)
  } catch (error) {
    const fieldErrors = extractFieldErrors(error)
    Object.keys(errors).forEach((key) => {
      if (fieldErrors[key]) errors[key] = fieldErrors[key]
    })
    const hasFieldErrors = Object.values(fieldErrors).length > 0
    if (!hasFieldErrors || Object.keys(fieldErrors).some((key) => !(key in errors))) {
      generalError.value = extractErrorMessage(error, 'Não foi possível salvar o produto.')
    }
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <Dialog
    :visible="visible"
    modal
    :draggable="false"
    :closable="!saving"
    :close-on-escape="!saving"
    class="hub-dialog product-dialog"
    :style="{ width: 'min(680px, calc(100vw - 24px))' }"
    @update:visible="onVisibleChange"
  >
    <template #header>
      <div class="dialog-title">
        <span class="dialog-icon"
          ><i :class="isEdit ? 'pi pi-pencil' : 'pi pi-plus'" aria-hidden="true"></i
        ></span>
        <div>
          <h3>{{ isEdit ? 'Editar produto' : 'Novo produto' }}</h3>
          <p>
            {{
              isEdit
                ? 'Atualize os dados cadastrais e o estoque mínimo.'
                : 'Cadastre um item no catálogo da empresa ativa.'
            }}
          </p>
        </div>
      </div>
    </template>

    <div v-if="generalError" class="form-alert form-alert--error" role="alert">
      <i class="pi pi-exclamation-circle" aria-hidden="true"></i>
      <span>{{ generalError }}</span>
    </div>

    <form class="product-form" novalidate @submit.prevent="submit">
      <div class="field span-2">
        <label class="field-label" for="product-name">Nome do produto <span class="req">*</span></label>
        <InputText
          id="product-name"
          v-model="form.name"
          placeholder="Ex.: Café Torrado 500g"
          maxlength="150"
          class="w-full"
          :invalid="Boolean(errors.name)"
          @update:model-value="errors.name = ''"
        />
        <span v-if="errors.name" class="field-error">{{ errors.name }}</span>
      </div>

      <div class="field">
        <label class="field-label" for="product-sku">SKU <span class="req">*</span></label>
        <InputText
          id="product-sku"
          v-model="form.sku"
          placeholder="Ex.: CAF-001"
          maxlength="60"
          class="w-full"
          :invalid="Boolean(errors.sku)"
          @update:model-value="errors.sku = ''"
        />
        <span v-if="errors.sku" class="field-error">{{ errors.sku }}</span>
        <span v-else class="field-hint">Único por empresa. Será salvo em maiúsculas.</span>
      </div>

      <div class="field">
        <label class="field-label" for="product-min-stock">Estoque mínimo <span class="req">*</span></label>
        <InputNumber
          v-model="form.minimumStock"
          input-id="product-min-stock"
          :min="0"
          :max="999999999"
          :use-grouping="true"
          class="w-full"
          :invalid="Boolean(errors.minimumStock)"
          @update:model-value="errors.minimumStock = ''"
        />
        <span v-if="errors.minimumStock" class="field-error">{{ errors.minimumStock }}</span>
        <span v-else class="field-hint">Gera alerta quando o saldo ficar igual ou abaixo deste valor.</span>
      </div>

      <div class="field">
        <label class="field-label" for="product-purchase-price"
          >Preço de compra <span class="req">*</span></label
        >
        <InputNumber
          v-model="form.purchasePrice"
          input-id="product-purchase-price"
          mode="currency"
          currency="BRL"
          locale="pt-BR"
          :min="0"
          :max="MAX_PRICE"
          :min-fraction-digits="2"
          :max-fraction-digits="2"
          class="w-full"
          :invalid="Boolean(errors.purchasePrice)"
          @update:model-value="errors.purchasePrice = ''"
        />
        <span v-if="errors.purchasePrice" class="field-error">{{ errors.purchasePrice }}</span>
      </div>

      <div class="field">
        <label class="field-label" for="product-sale-price">Preço de venda <span class="req">*</span></label>
        <InputNumber
          v-model="form.salePrice"
          input-id="product-sale-price"
          mode="currency"
          currency="BRL"
          locale="pt-BR"
          :min="0"
          :max="MAX_PRICE"
          :min-fraction-digits="2"
          :max-fraction-digits="2"
          class="w-full"
          :invalid="Boolean(errors.salePrice)"
          @update:model-value="errors.salePrice = ''"
        />
        <span v-if="errors.salePrice" class="field-error">{{ errors.salePrice }}</span>
      </div>

      <div v-if="!isEdit" class="field">
        <label class="field-label" for="product-quantity"
          >Quantidade inicial <span class="req">*</span></label
        >
        <InputNumber
          v-model="form.quantity"
          input-id="product-quantity"
          :min="0"
          :max="999999999"
          :use-grouping="true"
          class="w-full"
          :invalid="Boolean(errors.quantity)"
          @update:model-value="errors.quantity = ''"
        />
        <span v-if="errors.quantity" class="field-error">{{ errors.quantity }}</span>
        <span v-else class="field-hint">Saldo inicial do produto no estoque.</span>
      </div>

      <div v-else class="field">
        <label class="field-label" for="product-quantity-readonly">Saldo em estoque</label>
        <InputNumber
          :model-value="form.quantity"
          input-id="product-quantity-readonly"
          :use-grouping="true"
          disabled
          class="w-full"
        />
        <span class="field-hint">O saldo será alterado apenas por movimentações de estoque.</span>
      </div>

      <div class="field span-2">
        <label class="field-label" for="product-description">Descrição</label>
        <Textarea
          id="product-description"
          v-model="form.description"
          rows="3"
          auto-resize
          maxlength="2000"
          placeholder="Detalhes opcionais sobre o produto (marca, peso, embalagem...)"
          class="w-full"
          :invalid="Boolean(errors.description)"
          @update:model-value="errors.description = ''"
        />
        <span v-if="errors.description" class="field-error">{{ errors.description }}</span>
      </div>

      <div v-if="isEdit" class="toggle-row span-2">
        <div>
          <span class="field-label">Produto ativo</span>
          <span class="field-hint"
            >Produtos inativos ficam ocultos do catálogo ativo, mas mantêm o histórico.</span
          >
        </div>
        <ToggleSwitch v-model="form.active" input-id="product-active" />
      </div>
    </form>

    <template #footer>
      <Button label="Cancelar" severity="secondary" text :disabled="saving" @click="onVisibleChange(false)" />
      <Button
        :label="isEdit ? 'Salvar alterações' : 'Cadastrar produto'"
        :icon="isEdit ? 'pi pi-check' : 'pi pi-plus'"
        :loading="saving"
        @click="submit"
      />
    </template>
  </Dialog>
</template>

<style scoped>
.product-form {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 16px;
  padding-top: 4px;
}
.product-form .span-2 {
  grid-column: 1 / -1;
}
.product-form :deep(.p-inputnumber) {
  width: 100%;
}
.toggle-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  padding: 12px 14px;
  border-radius: 12px;
  border: 1px solid var(--hub-border);
  background: #f8fafc;
}
.toggle-row > div {
  display: flex;
  flex-direction: column;
  gap: 2px;
}
@media (max-width: 640px) {
  .product-form {
    grid-template-columns: 1fr;
  }
}
</style>
