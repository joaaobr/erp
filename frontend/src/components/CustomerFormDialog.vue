<script setup>
import { computed, reactive, ref, watch } from 'vue'
import Button from 'primevue/button'
import Dialog from 'primevue/dialog'
import InputText from 'primevue/inputtext'
import ToggleSwitch from 'primevue/toggleswitch'
import { createCustomer, updateCustomer } from '@/services/customers'
import { extractErrorMessage, extractFieldErrors } from '@/utils/format'

const props = defineProps({
  visible: { type: Boolean, default: false },
  customer: { type: Object, default: null },
})
const emit = defineEmits(['update:visible', 'saved'])

const isEdit = computed(() => Boolean(props.customer?.id))
const saving = ref(false)
const generalError = ref('')

const form = reactive({
  name: '',
  document: '',
  phone: '',
  email: '',
  addressLine: '',
  city: '',
  state: '',
  zipCode: '',
  active: true,
})

const errors = reactive({
  name: '',
  document: '',
  phone: '',
  email: '',
  addressLine: '',
  city: '',
  state: '',
  zipCode: '',
})

const EMPTY_ERRORS = {
  name: '',
  document: '',
  phone: '',
  email: '',
  addressLine: '',
  city: '',
  state: '',
  zipCode: '',
  active: true,
}

function clearErrors() {
  Object.keys(errors).forEach((key) => {
    errors[key] = ''
  })
  generalError.value = ''
}

function resetForm() {
  const customer = props.customer
  form.name = customer?.name || ''
  form.document = customer?.document || ''
  form.phone = customer?.phone || ''
  form.email = customer?.email || ''
  form.addressLine = customer?.addressLine || ''
  form.city = customer?.city || ''
  form.state = customer?.state || ''
  form.zipCode = customer?.zipCode || ''
  form.active = customer ? Boolean(customer.active) : true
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

function validate() {
  Object.assign(errors, EMPTY_ERRORS)
  generalError.value = ''
  let valid = true

  const name = form.name.trim()
  if (!name) {
    errors.name = 'Informe o nome do cliente.'
    valid = false
  } else if (name.length > 150) {
    errors.name = 'Use no máximo 150 caracteres.'
    valid = false
  }

  const documentDigits = form.document.replace(/\D/g, '')
  if (form.document.trim() && ![11, 14].includes(documentDigits.length)) {
    errors.document = 'CPF/CNPJ deve ter 11 ou 14 dígitos.'
    valid = false
  }
  if (form.phone.trim().length > 30) {
    errors.phone = 'Use no máximo 30 caracteres.'
    valid = false
  }

  const email = form.email.trim()
  if (email && !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) {
    errors.email = 'Informe um e-mail válido.'
    valid = false
  } else if (email.length > 180) {
    errors.email = 'Use no máximo 180 caracteres.'
    valid = false
  }

  if (form.addressLine.trim().length > 200) {
    errors.addressLine = 'Use no máximo 200 caracteres.'
    valid = false
  }
  if (form.city.trim().length > 100) {
    errors.city = 'Use no máximo 100 caracteres.'
    valid = false
  }
  const state = form.state.trim().toUpperCase()
  if (state && !/^[A-Z]{2}$/.test(state)) {
    errors.state = 'Informe a UF com 2 letras.'
    valid = false
  }
  const zipDigits = form.zipCode.replace(/\D/g, '')
  if (form.zipCode.trim() && zipDigits.length !== 8) {
    errors.zipCode = 'CEP deve ter 8 dígitos.'
    valid = false
  }
  return valid
}

async function submit() {
  if (saving.value || !validate()) return
  saving.value = true
  try {
    const payload = {
      name: form.name.trim(),
      document: form.document.trim(),
      phone: form.phone.trim(),
      email: form.email.trim(),
      addressLine: form.addressLine.trim(),
      city: form.city.trim(),
      state: form.state.trim().toUpperCase(),
      zipCode: form.zipCode.trim(),
      active: form.active,
    }
    const saved = isEdit.value
      ? await updateCustomer(props.customer.id, payload)
      : await createCustomer(payload)
    emit('saved', { customer: saved, mode: isEdit.value ? 'edit' : 'create' })
    emit('update:visible', false)
  } catch (error) {
    const fieldErrors = extractFieldErrors(error)
    Object.keys(errors).forEach((key) => {
      if (fieldErrors[key]) errors[key] = fieldErrors[key]
    })
    const hasFieldErrors = Object.values(fieldErrors).length > 0
    if (!hasFieldErrors || Object.keys(fieldErrors).some((key) => !(key in errors))) {
      generalError.value = extractErrorMessage(error, 'Não foi possível salvar o cliente.')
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
    :style="{ width: 'min(660px, calc(100vw - 24px))' }"
    @update:visible="onVisibleChange"
  >
    <template #header>
      <div class="dialog-title">
        <span class="dialog-icon"
          ><i :class="isEdit ? 'pi pi-pencil' : 'pi pi-user-plus'" aria-hidden="true"></i
        ></span>
        <div>
          <h3>{{ isEdit ? 'Editar cliente' : 'Novo cliente' }}</h3>
          <p>
            {{
              isEdit
                ? 'Atualize os dados cadastrais do cliente.'
                : 'Cadastre um cliente para vincular às vendas.'
            }}
          </p>
        </div>
      </div>
    </template>

    <div v-if="generalError" class="form-alert form-alert--error" role="alert">
      <i class="pi pi-exclamation-circle" aria-hidden="true"></i>
      <span>{{ generalError }}</span>
    </div>

    <form class="customer-form" novalidate @submit.prevent="submit">
      <div class="field span-2">
        <label class="field-label" for="customer-name">Nome completo <span class="req">*</span></label>
        <InputText
          id="customer-name"
          v-model="form.name"
          placeholder="Ex.: João da Silva"
          maxlength="150"
          class="w-full"
          :invalid="Boolean(errors.name)"
          @update:model-value="errors.name = ''"
        />
        <span v-if="errors.name" class="field-error">{{ errors.name }}</span>
      </div>

      <div class="field">
        <label class="field-label" for="customer-document">CPF ou CNPJ</label>
        <InputText
          id="customer-document"
          v-model="form.document"
          placeholder="000.000.000-00"
          maxlength="20"
          class="w-full"
          :invalid="Boolean(errors.document)"
          @update:model-value="errors.document = ''"
        />
        <span v-if="errors.document" class="field-error">{{ errors.document }}</span>
        <span v-else class="field-hint">Opcional. Validado no cadastro.</span>
      </div>

      <div class="field">
        <label class="field-label" for="customer-phone">Telefone</label>
        <InputText
          id="customer-phone"
          v-model="form.phone"
          placeholder="(11) 99999-0000"
          maxlength="30"
          class="w-full"
          :invalid="Boolean(errors.phone)"
          @update:model-value="errors.phone = ''"
        />
        <span v-if="errors.phone" class="field-error">{{ errors.phone }}</span>
      </div>

      <div class="field span-2">
        <label class="field-label" for="customer-email">E-mail</label>
        <InputText
          id="customer-email"
          v-model="form.email"
          type="email"
          placeholder="cliente@email.com"
          maxlength="180"
          class="w-full"
          :invalid="Boolean(errors.email)"
          @update:model-value="errors.email = ''"
        />
        <span v-if="errors.email" class="field-error">{{ errors.email }}</span>
      </div>

      <div class="field span-2">
        <label class="field-label" for="customer-address">Endereço</label>
        <InputText
          id="customer-address"
          v-model="form.addressLine"
          placeholder="Rua, número, complemento e bairro"
          maxlength="200"
          class="w-full"
          :invalid="Boolean(errors.addressLine)"
          @update:model-value="errors.addressLine = ''"
        />
        <span v-if="errors.addressLine" class="field-error">{{ errors.addressLine }}</span>
      </div>

      <div class="field">
        <label class="field-label" for="customer-city">Cidade</label>
        <InputText
          id="customer-city"
          v-model="form.city"
          placeholder="Ex.: São Paulo"
          maxlength="100"
          class="w-full"
          :invalid="Boolean(errors.city)"
          @update:model-value="errors.city = ''"
        />
        <span v-if="errors.city" class="field-error">{{ errors.city }}</span>
      </div>

      <div class="field-row">
        <div class="field field-state">
          <label class="field-label" for="customer-state">UF</label>
          <InputText
            id="customer-state"
            v-model="form.state"
            placeholder="SP"
            maxlength="2"
            class="w-full"
            :invalid="Boolean(errors.state)"
            @update:model-value="errors.state = ''"
          />
          <span v-if="errors.state" class="field-error">{{ errors.state }}</span>
        </div>
        <div class="field field-zip">
          <label class="field-label" for="customer-zip">CEP</label>
          <InputText
            id="customer-zip"
            v-model="form.zipCode"
            placeholder="00000-000"
            maxlength="10"
            class="w-full"
            :invalid="Boolean(errors.zipCode)"
            @update:model-value="errors.zipCode = ''"
          />
          <span v-if="errors.zipCode" class="field-error">{{ errors.zipCode }}</span>
        </div>
      </div>

      <div v-if="isEdit" class="toggle-row span-2">
        <div>
          <span class="field-label">Cliente ativo</span>
          <span class="field-hint"
            >Clientes inativos permanecem no histórico, mas não podem ser usados em novas vendas.</span
          >
        </div>
        <ToggleSwitch v-model="form.active" input-id="customer-active" />
      </div>
    </form>

    <template #footer>
      <Button label="Cancelar" severity="secondary" text :disabled="saving" @click="onVisibleChange(false)" />
      <Button
        :label="isEdit ? 'Salvar alterações' : 'Cadastrar cliente'"
        :icon="isEdit ? 'pi pi-check' : 'pi pi-user-plus'"
        :loading="saving"
        @click="submit"
      />
    </template>
  </Dialog>
</template>

<style scoped>
.customer-form {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 16px;
  padding-top: 4px;
}
.customer-form .span-2 {
  grid-column: 1 / -1;
}
.field-row {
  display: flex;
  gap: 12px;
  min-width: 0;
}
.field-state {
  flex: 0 0 84px;
}
.field-zip {
  flex: 1;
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
  .customer-form {
    grid-template-columns: 1fr;
  }
}
</style>
