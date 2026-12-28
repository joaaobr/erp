<script setup>
import { computed, reactive, ref, watch } from 'vue'
import Button from 'primevue/button'
import Dialog from 'primevue/dialog'
import InputNumber from 'primevue/inputnumber'
import Select from 'primevue/select'
import Textarea from 'primevue/textarea'
import { registerMovement } from '@/services/inventory'
import { extractErrorMessage, extractFieldErrors, formatNumber } from '@/utils/format'

const props = defineProps({
  visible: { type: Boolean, default: false },
  mode: { type: String, default: 'ENTRY' },
  products: { type: Array, default: () => [] },
})
const emit = defineEmits(['update:visible', 'saved'])

const CONFIG = {
  ENTRY: {
    title: 'Entrada de estoque',
    subtitle: 'Adicione unidades ao saldo de um produto.',
    icon: 'pi pi-plus',
    button: 'Registrar entrada',
    quantityLabel: 'Quantidade a adicionar',
    quantityHint: 'Informe quantas unidades estão entrando no estoque.',
    success: 'Entrada registrada',
  },
  EXIT: {
    title: 'Saída de estoque',
    subtitle: 'Retire unidades do saldo de um produto.',
    icon: 'pi pi-arrow-right',
    button: 'Registrar saída',
    quantityLabel: 'Quantidade a retirar',
    quantityHint: 'O saldo não pode ficar negativo.',
    success: 'Saída registrada',
  },
  LOSS: {
    title: 'Perda de estoque',
    subtitle: 'Registre avarias, vencimentos ou extravios.',
    icon: 'pi pi-exclamation-triangle',
    button: 'Registrar perda',
    quantityLabel: 'Quantidade perdida',
    quantityHint: 'O saldo será reduzido na quantidade informada.',
    success: 'Perda registrada',
  },
  ADJUSTMENT: {
    title: 'Ajuste de estoque',
    subtitle: 'Corrija o saldo informando a quantidade contada.',
    icon: 'pi pi-sliders-h',
    button: 'Salvar ajuste',
    quantityLabel: 'Saldo contado (novo saldo)',
    quantityHint: 'A diferença entre o saldo atual e o contado gera um ajuste.',
    success: 'Ajuste registrado',
  },
}

const saving = ref(false)
const generalError = ref('')
const form = reactive({ productId: null, quantity: null, reason: '' })
const errors = reactive({ productId: '', quantity: '', reason: '' })

const config = computed(() => CONFIG[props.mode] || CONFIG.ENTRY)
const isAdjustment = computed(() => props.mode === 'ADJUSTMENT')
const selectedProduct = computed(
  () => props.products.find((product) => product.id === form.productId) || null,
)

const balancePreview = computed(() => {
  const product = selectedProduct.value
  if (!product || form.quantity === null || form.quantity === undefined) return null
  const before = product.quantity
  const after = isAdjustment.value
    ? form.quantity
    : before + (['EXIT', 'LOSS'].includes(props.mode) ? -form.quantity : form.quantity)
  return { before, after, delta: after - before }
})

function clearErrors() {
  errors.productId = ''
  errors.quantity = ''
  errors.reason = ''
  generalError.value = ''
}

watch(
  () => props.visible,
  (open) => {
    if (open) {
      form.productId = null
      form.quantity = null
      form.reason = ''
      clearErrors()
    }
  },
)

function onVisibleChange(value) {
  if (saving.value) return
  emit('update:visible', value)
}

function validate() {
  clearErrors()
  let valid = true
  if (!form.productId) {
    errors.productId = 'Selecione um produto.'
    valid = false
  }
  const quantity = form.quantity
  if (quantity === null || quantity === undefined) {
    errors.quantity = 'Informe a quantidade.'
    valid = false
  } else if (!Number.isInteger(quantity)) {
    errors.quantity = 'A quantidade deve ser um número inteiro.'
    valid = false
  } else if (isAdjustment.value) {
    if (quantity < 0) {
      errors.quantity = 'O saldo contado não pode ser negativo.'
      valid = false
    } else if (quantity > 1000000000) {
      errors.quantity = 'Saldo acima do limite permitido.'
      valid = false
    } else if (selectedProduct.value && quantity === selectedProduct.value.quantity) {
      errors.quantity = 'O saldo contado é igual ao saldo atual.'
      valid = false
    }
  } else if (quantity < 1) {
    errors.quantity = 'A quantidade deve ser no mínimo 1.'
    valid = false
  } else if (quantity > 1000000) {
    errors.quantity = 'A quantidade máxima é 1.000.000.'
    valid = false
  } else if (
    selectedProduct.value &&
    ['EXIT', 'LOSS'].includes(props.mode) &&
    quantity > selectedProduct.value.quantity
  ) {
    errors.quantity = `Estoque insuficiente. Saldo atual: ${formatNumber(selectedProduct.value.quantity)}.`
    valid = false
  }
  if (form.reason.length > 255) {
    errors.reason = 'O motivo deve ter no máximo 255 caracteres.'
    valid = false
  }
  return valid
}

async function submit() {
  if (saving.value || !validate()) return
  saving.value = true
  try {
    const reason = form.reason.trim()
    const payload = isAdjustment.value
      ? { productId: form.productId, countedQuantity: form.quantity, reason }
      : { productId: form.productId, quantity: form.quantity, reason }
    const movement = await registerMovement(props.mode, payload)
    emit('saved', { movement, mode: props.mode })
    emit('update:visible', false)
  } catch (error) {
    const fieldErrors = extractFieldErrors(error)
    Object.keys(errors).forEach((key) => {
      if (fieldErrors[key]) errors[key] = fieldErrors[key]
    })
    if (!Object.values(fieldErrors).length) {
      generalError.value = extractErrorMessage(error, 'Não foi possível registrar a movimentação.')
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
    class="hub-dialog"
    :style="{ width: 'min(560px, calc(100vw - 24px))' }"
    @update:visible="onVisibleChange"
  >
    <template #header>
      <div class="dialog-title">
        <span class="dialog-icon"><i :class="config.icon" aria-hidden="true"></i></span>
        <div>
          <h3>{{ config.title }}</h3>
          <p>{{ config.subtitle }}</p>
        </div>
      </div>
    </template>

    <div v-if="generalError" class="form-alert form-alert--error" role="alert">
      <i class="pi pi-exclamation-circle" aria-hidden="true"></i>
      <span>{{ generalError }}</span>
    </div>

    <form class="movement-form" novalidate @submit.prevent="submit">
      <div class="field">
        <label class="field-label" for="movement-product">Produto <span class="req">*</span></label>
        <Select
          v-model="form.productId"
          input-id="movement-product"
          :options="products"
          option-label="name"
          option-value="id"
          filter
          placeholder="Buscar produto por nome..."
          class="w-full"
          :invalid="Boolean(errors.productId)"
          @update:model-value="errors.productId = ''"
        >
          <template #option="{ option }">
            <div class="product-option">
              <strong>{{ option.name }}</strong>
              <small>{{ option.sku }} · saldo {{ formatNumber(option.quantity) }}</small>
            </div>
          </template>
          <template #value="{ value }">
            <span v-if="value" class="product-selected">
              {{ products.find((product) => product.id === value)?.name || 'Produto' }}
            </span>
          </template>
        </Select>
        <span v-if="errors.productId" class="field-error">{{ errors.productId }}</span>
        <span v-else-if="selectedProduct" class="field-hint">
          SKU {{ selectedProduct.sku }} · saldo atual {{ formatNumber(selectedProduct.quantity) }} · mínimo
          {{ formatNumber(selectedProduct.minimumStock) }}
        </span>
      </div>

      <div class="field">
        <label class="field-label" for="movement-quantity"
          >{{ config.quantityLabel }} <span class="req">*</span></label
        >
        <InputNumber
          v-model="form.quantity"
          input-id="movement-quantity"
          :min="0"
          :max="isAdjustment ? 1000000000 : 1000000"
          :use-grouping="true"
          class="w-full"
          :invalid="Boolean(errors.quantity)"
          @update:model-value="errors.quantity = ''"
        />
        <span v-if="errors.quantity" class="field-error">{{ errors.quantity }}</span>
        <span v-else class="field-hint">{{ config.quantityHint }}</span>
      </div>

      <div v-if="balancePreview" class="balance-preview" :class="{ 'is-negative': balancePreview.after < 0 }">
        <div>
          <span>Saldo atual</span>
          <strong>{{ formatNumber(balancePreview.before) }}</strong>
        </div>
        <i class="pi pi-arrow-right" aria-hidden="true"></i>
        <div>
          <span>Novo saldo</span>
          <strong>{{ formatNumber(balancePreview.after) }}</strong>
        </div>
        <span class="balance-delta" :class="balancePreview.delta >= 0 ? 'is-in' : 'is-out'">
          {{ balancePreview.delta > 0 ? '+' : '' }}{{ formatNumber(balancePreview.delta) }}
        </span>
      </div>

      <div class="field">
        <label class="field-label" for="movement-reason">Motivo / observação</label>
        <Textarea
          id="movement-reason"
          v-model="form.reason"
          rows="2"
          auto-resize
          maxlength="255"
          :placeholder="
            isAdjustment
              ? 'Ex.: contagem física mensal'
              : mode === 'LOSS'
                ? 'Ex.: produto danificado no transporte'
                : 'Opcional'
          "
          class="w-full"
          :invalid="Boolean(errors.reason)"
          @update:model-value="errors.reason = ''"
        />
        <span v-if="errors.reason" class="field-error">{{ errors.reason }}</span>
      </div>
    </form>

    <template #footer>
      <Button label="Cancelar" severity="secondary" text :disabled="saving" @click="onVisibleChange(false)" />
      <Button
        :label="config.button"
        :icon="config.icon"
        :loading="saving"
        :disabled="!products.length"
        @click="submit"
      />
    </template>
  </Dialog>
</template>

<style scoped>
.movement-form {
  display: flex;
  flex-direction: column;
  gap: 16px;
  padding-top: 4px;
}
.product-option {
  display: flex;
  flex-direction: column;
  gap: 1px;
}
.product-option strong {
  font-size: 13px;
  font-weight: 600;
  color: var(--hub-text);
}
.product-option small {
  font-size: 11.5px;
  color: var(--hub-muted);
}
.product-selected {
  font-size: 13.5px;
  color: var(--hub-text);
}
.balance-preview {
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 11px 14px;
  border-radius: 12px;
  border: 1px solid var(--hub-border);
  background: #f8fafc;
}
.balance-preview > div {
  display: flex;
  flex-direction: column;
  gap: 1px;
}
.balance-preview span {
  font-size: 11px;
  font-weight: 600;
  letter-spacing: 0.04em;
  text-transform: uppercase;
  color: var(--hub-muted);
}
.balance-preview strong {
  font-size: 16px;
  font-weight: 700;
  color: var(--hub-text);
}
.balance-preview > i {
  font-size: 12px;
  color: var(--hub-muted);
}
.balance-preview.is-negative {
  border-color: #fecaca;
  background: #fef2f2;
}
.balance-preview.is-negative strong {
  color: #b91c1c;
}
.balance-delta {
  margin-left: auto;
  padding: 3px 9px;
  border-radius: 999px;
  font-size: 11.5px !important;
  font-weight: 700 !important;
  letter-spacing: 0 !important;
}
.balance-delta.is-in {
  background: #ecfdf5;
  color: #047857 !important;
}
.balance-delta.is-out {
  background: #fef2f2;
  color: #b91c1c !important;
}
</style>
