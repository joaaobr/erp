<script setup>
import { onMounted, reactive, ref } from 'vue'
import Button from 'primevue/button'
import Dialog from 'primevue/dialog'
import InputText from 'primevue/inputtext'
import { useToast } from 'primevue/usetoast'
import { useAuthStore } from '@/stores/auth'
import { updateCurrentCompany } from '@/services/companies'
import {
  extractErrorMessage,
  extractFieldErrors,
  formatDate,
  initials,
  roleLabel,
  roleTone,
} from '@/utils/format'

const auth = useAuthStore()
const toast = useToast()

const form = reactive({
  name: '',
  legalName: '',
  document: '',
  email: '',
  phone: '',
})
const errors = reactive({
  name: '',
  legalName: '',
  document: '',
  email: '',
  phone: '',
})
const saving = ref(false)
const generalError = ref('')

const switchingId = ref(null)

const newVisible = ref(false)
const newName = ref('')
const newError = ref('')
const creating = ref(false)

function clearErrors() {
  Object.keys(errors).forEach((key) => {
    errors[key] = ''
  })
  generalError.value = ''
}

function fillForm() {
  const company = auth.activeCompany || {}
  form.name = company.name || ''
  form.legalName = company.legalName || ''
  form.document = company.document || ''
  form.email = company.email || ''
  form.phone = company.phone || ''
  clearErrors()
}

function validate() {
  clearErrors()
  let valid = true

  const name = form.name.trim()
  if (!name) {
    errors.name = 'Informe o nome da empresa.'
    valid = false
  } else if (name.length < 2 || name.length > 150) {
    errors.name = 'Use entre 2 e 150 caracteres.'
    valid = false
  }

  if (form.legalName.trim().length > 180) {
    errors.legalName = 'Use no máximo 180 caracteres.'
    valid = false
  }
  if (form.document.trim().length > 20) {
    errors.document = 'Use no máximo 20 caracteres.'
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
  if (form.phone.trim().length > 30) {
    errors.phone = 'Use no máximo 30 caracteres.'
    valid = false
  }
  return valid
}

async function save() {
  if (!auth.isAdmin || saving.value || !validate()) return
  saving.value = true
  try {
    await updateCurrentCompany({
      name: form.name.trim(),
      legalName: form.legalName.trim(),
      document: form.document.trim(),
      email: form.email.trim(),
      phone: form.phone.trim(),
    })
    await auth.fetchSession()
    fillForm()
    toast.add({
      severity: 'success',
      summary: 'Dados atualizados',
      detail: 'As informações da empresa foram salvas com sucesso.',
      life: 3200,
    })
  } catch (error) {
    const fieldErrors = extractFieldErrors(error)
    Object.keys(errors).forEach((key) => {
      if (fieldErrors[key]) errors[key] = fieldErrors[key]
    })
    const hasFieldErrors = Object.values(fieldErrors).length > 0
    if (!hasFieldErrors || Object.keys(fieldErrors).some((key) => !(key in errors))) {
      generalError.value = extractErrorMessage(error, 'Não foi possível salvar os dados da empresa.')
    }
  } finally {
    saving.value = false
  }
}

async function accessCompany(company) {
  if (switchingId.value) return
  switchingId.value = company.companyId
  try {
    await auth.switchCompany(company.companyId)
    toast.add({
      severity: 'success',
      summary: 'Empresa alterada',
      detail: `Você está operando em ${auth.activeCompany.name}.`,
      life: 3200,
    })
  } catch (error) {
    toast.add({
      severity: 'error',
      summary: 'Não foi possível acessar a empresa',
      detail: extractErrorMessage(error),
      life: 4500,
    })
  } finally {
    switchingId.value = null
  }
}

function openNew() {
  newName.value = ''
  newError.value = ''
  newVisible.value = true
}

function closeNew() {
  if (!creating.value) newVisible.value = false
}

async function submitNew() {
  if (creating.value) return
  newError.value = ''
  const name = newName.value.trim()
  if (name.length < 2) {
    newError.value = 'Informe o nome da empresa (mínimo de 2 caracteres).'
    return
  }
  if (name.length > 150) {
    newError.value = 'Use no máximo 150 caracteres.'
    return
  }
  creating.value = true
  try {
    const created = await auth.createCompany(name)
    newVisible.value = false
    toast.add({
      severity: 'success',
      summary: 'Empresa criada e ativada',
      detail: `Você agora está operando em ${created.name}.`,
      life: 3500,
    })
  } catch (error) {
    const fieldErrors = extractFieldErrors(error)
    newError.value = fieldErrors.name || extractErrorMessage(error, 'Não foi possível criar a empresa.')
  } finally {
    creating.value = false
  }
}

onMounted(fillForm)
</script>

<template>
  <div class="page-stack">
    <div class="company-grid">
      <section class="card card-pad">
        <div class="card-head-row">
          <div>
            <h2 class="card-title">Dados da empresa</h2>
            <p class="card-sub">Informações cadastrais da empresa ativa na sua sessão.</p>
          </div>
          <span class="badge badge--green">Ativa</span>
        </div>

        <div v-if="!auth.isAdmin" class="form-alert form-alert--info" role="status">
          <i class="pi pi-info-circle" aria-hidden="true"></i>
          <span>Somente Proprietários e Administradores podem editar os dados da empresa.</span>
        </div>

        <div v-if="generalError" class="form-alert form-alert--error" role="alert">
          <i class="pi pi-exclamation-circle" aria-hidden="true"></i>
          <span>{{ generalError }}</span>
        </div>

        <form class="company-form" novalidate @submit.prevent="save">
          <div class="field span-2">
            <label class="field-label" for="company-name">Nome da empresa <span class="req">*</span></label>
            <InputText
              id="company-name"
              v-model="form.name"
              placeholder="Nome fantasia"
              maxlength="150"
              class="w-full"
              :disabled="!auth.isAdmin"
              :invalid="Boolean(errors.name)"
              @update:model-value="errors.name = ''"
            />
            <span v-if="errors.name" class="field-error">{{ errors.name }}</span>
          </div>

          <div class="field span-2">
            <label class="field-label" for="company-legal-name">Razão social</label>
            <InputText
              id="company-legal-name"
              v-model="form.legalName"
              placeholder="Ex.: Minha Loja Comércio LTDA"
              maxlength="180"
              class="w-full"
              :disabled="!auth.isAdmin"
              :invalid="Boolean(errors.legalName)"
              @update:model-value="errors.legalName = ''"
            />
            <span v-if="errors.legalName" class="field-error">{{ errors.legalName }}</span>
          </div>

          <div class="field">
            <label class="field-label" for="company-document">CPF ou CNPJ</label>
            <InputText
              id="company-document"
              v-model="form.document"
              placeholder="00.000.000/0000-00"
              maxlength="20"
              class="w-full"
              :disabled="!auth.isAdmin"
              :invalid="Boolean(errors.document)"
              @update:model-value="errors.document = ''"
            />
            <span v-if="errors.document" class="field-error">{{ errors.document }}</span>
          </div>

          <div class="field">
            <label class="field-label" for="company-phone">Telefone</label>
            <InputText
              id="company-phone"
              v-model="form.phone"
              placeholder="(11) 99999-0000"
              maxlength="30"
              class="w-full"
              :disabled="!auth.isAdmin"
              :invalid="Boolean(errors.phone)"
              @update:model-value="errors.phone = ''"
            />
            <span v-if="errors.phone" class="field-error">{{ errors.phone }}</span>
          </div>

          <div class="field span-2">
            <label class="field-label" for="company-email">E-mail de contato</label>
            <InputText
              id="company-email"
              v-model="form.email"
              type="email"
              placeholder="contato@empresa.com"
              maxlength="180"
              class="w-full"
              :disabled="!auth.isAdmin"
              :invalid="Boolean(errors.email)"
              @update:model-value="errors.email = ''"
            />
            <span v-if="errors.email" class="field-error">{{ errors.email }}</span>
          </div>

          <div v-if="auth.isAdmin" class="form-actions span-2">
            <Button type="submit" label="Salvar alterações" icon="pi pi-check" :loading="saving" />
          </div>
        </form>
      </section>

      <div class="company-side">
        <section class="card card-pad">
          <div class="card-head-row">
            <div>
              <h2 class="card-title">Sessão atual</h2>
              <p class="card-sub">Contexto da empresa ativa.</p>
            </div>
          </div>

          <div class="active-company">
            <span class="company-avatar" aria-hidden="true">{{ initials(auth.activeCompany?.name) }}</span>
            <div class="active-company-info">
              <strong>{{ auth.activeCompany?.name }}</strong>
              <span class="badge" :class="roleTone(auth.role)">{{ roleLabel(auth.role) }}</span>
            </div>
          </div>

          <dl class="fact-list">
            <div>
              <dt>Status</dt>
              <dd><span class="badge badge--green">Ativa</span></dd>
            </div>
            <div>
              <dt>Seu perfil</dt>
              <dd>
                <span class="badge" :class="roleTone(auth.role)">{{ roleLabel(auth.role) }}</span>
              </dd>
            </div>
            <div>
              <dt>Cadastro</dt>
              <dd>{{ formatDate(auth.activeCompany?.createdAt) }}</dd>
            </div>
            <div>
              <dt>Identificador</dt>
              <dd class="mono-id" :title="auth.activeCompany?.id">{{ auth.activeCompany?.id }}</dd>
            </div>
          </dl>
        </section>

        <section class="card card-pad">
          <div class="card-head-row">
            <div>
              <h2 class="card-title">Minhas empresas</h2>
              <p class="card-sub">Empresas às quais sua conta tem acesso.</p>
            </div>
            <Button
              label="Nova empresa"
              icon="pi pi-plus"
              size="small"
              severity="secondary"
              outlined
              @click="openNew"
            />
          </div>

          <ul class="companies-list">
            <li
              v-for="company in auth.companies"
              :key="company.companyId"
              :class="{ 'is-current': company.companyId === auth.activeCompany?.id }"
            >
              <span class="company-mini-avatar" aria-hidden="true">{{ initials(company.companyName) }}</span>
              <div class="company-mini-info">
                <strong>{{ company.companyName }}</strong>
                <span class="badge" :class="roleTone(company.role)">{{ roleLabel(company.role) }}</span>
              </div>
              <span v-if="company.companyId === auth.activeCompany?.id" class="current-tag">
                <i class="pi pi-check-circle" aria-hidden="true"></i>
                Ativa
              </span>
              <Button
                v-else
                label="Acessar"
                size="small"
                severity="secondary"
                text
                :loading="switchingId === company.companyId"
                @click="accessCompany(company)"
              />
            </li>
          </ul>
        </section>
      </div>
    </div>

    <Dialog
      :visible="newVisible"
      modal
      :draggable="false"
      :closable="!creating"
      :close-on-escape="!creating"
      class="hub-dialog"
      :style="{ width: 'min(480px, calc(100vw - 24px))' }"
      @update:visible="
        (value) => {
          if (!value) closeNew()
        }
      "
    >
      <template #header>
        <div class="dialog-title">
          <span class="dialog-icon"><i class="pi pi-building" aria-hidden="true"></i></span>
          <div>
            <h3>Nova empresa</h3>
            <p>Crie uma nova empresa e torne-se Proprietário dela.</p>
          </div>
        </div>
      </template>

      <div v-if="newError" class="form-alert form-alert--error" role="alert">
        <i class="pi pi-exclamation-circle" aria-hidden="true"></i>
        <span>{{ newError }}</span>
      </div>

      <form class="dialog-form" novalidate @submit.prevent="submitNew">
        <div class="field">
          <label class="field-label" for="new-company-name">Nome da empresa <span class="req">*</span></label>
          <InputText
            id="new-company-name"
            v-model="newName"
            placeholder="Ex.: Minha Segunda Loja"
            maxlength="150"
            class="w-full"
            :invalid="Boolean(newError)"
            @update:model-value="newError = ''"
          />
          <span class="field-hint"
            >Você poderá completar os demais dados depois. A nova empresa será ativada automaticamente.</span
          >
        </div>
      </form>

      <template #footer>
        <Button label="Cancelar" severity="secondary" text :disabled="creating" @click="closeNew" />
        <Button label="Criar empresa" icon="pi pi-plus" :loading="creating" @click="submitNew" />
      </template>
    </Dialog>
  </div>
</template>

<style scoped>
.company-grid {
  display: grid;
  grid-template-columns: minmax(0, 1.35fr) minmax(320px, 0.85fr);
  gap: 18px;
  align-items: start;
}
.card-head-row {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 18px;
  flex-wrap: wrap;
}
.company-form {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 16px;
}
.company-form .span-2 {
  grid-column: 1 / -1;
}
.form-actions {
  display: flex;
  justify-content: flex-end;
  padding-top: 4px;
}
.company-side {
  display: flex;
  flex-direction: column;
  gap: 18px;
  min-width: 0;
}
.active-company {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 12px;
  border-radius: 12px;
  background: #f8fafc;
  border: 1px solid var(--hub-border);
  margin-bottom: 14px;
}
.company-avatar {
  width: 42px;
  height: 42px;
  flex: none;
  border-radius: 12px;
  display: grid;
  place-items: center;
  background: var(--hub-blue-50);
  border: 1px solid #dbeafe;
  color: var(--hub-blue-900);
  font-size: 13px;
  font-weight: 700;
}
.active-company-info {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 4px;
  min-width: 0;
}
.active-company-info strong {
  font-size: 13.5px;
  font-weight: 600;
  color: var(--hub-text);
  overflow-wrap: anywhere;
}
.fact-list {
  margin: 0;
  display: flex;
  flex-direction: column;
}
.fact-list div {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 14px;
  padding: 9px 2px;
  border-top: 1px solid var(--hub-border);
  font-size: 13px;
}
.fact-list dt {
  color: var(--hub-muted);
  flex: none;
}
.fact-list dd {
  margin: 0;
  color: var(--hub-text);
  font-weight: 500;
  text-align: right;
  min-width: 0;
}
.mono-id {
  font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
  font-size: 11px !important;
  font-weight: 500;
  color: var(--hub-muted) !important;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  max-width: 190px;
}
.companies-list {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.companies-list li {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 10px;
  border-radius: 12px;
  border: 1px solid var(--hub-border);
  background: #fff;
  min-width: 0;
}
.companies-list li.is-current {
  background: #f8fbff;
  border-color: #bfdbfe;
}
.company-mini-avatar {
  width: 34px;
  height: 34px;
  flex: none;
  border-radius: 10px;
  display: grid;
  place-items: center;
  background: #f1f5f9;
  color: #334155;
  font-size: 11.5px;
  font-weight: 700;
}
.is-current .company-mini-avatar {
  background: var(--hub-blue-50);
  color: var(--hub-blue-900);
}
.company-mini-info {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 3px;
}
.company-mini-info strong {
  max-width: 100%;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-size: 13px;
  font-weight: 600;
  color: var(--hub-text);
}
.current-tag {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  flex: none;
  font-size: 11.5px;
  font-weight: 600;
  color: var(--hub-blue-600);
}
.current-tag i {
  font-size: 12px;
}
.dialog-form {
  display: flex;
  flex-direction: column;
  gap: 16px;
  padding-top: 4px;
}

@media (max-width: 1080px) {
  .company-grid {
    grid-template-columns: 1fr;
  }
}
@media (max-width: 600px) {
  .company-form {
    grid-template-columns: 1fr;
  }
}
</style>
