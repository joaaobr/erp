<script setup>
import { reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import Button from 'primevue/button'
import InputText from 'primevue/inputtext'
import Password from 'primevue/password'
import { useToast } from 'primevue/usetoast'
import AuthShell from '@/components/AuthShell.vue'
import { useAuthStore } from '@/stores/auth'
import { extractErrorMessage, extractFieldErrors } from '@/utils/format'

const auth = useAuthStore()
const router = useRouter()
const toast = useToast()

const form = reactive({
  companyName: '',
  userName: '',
  email: '',
  password: '',
  confirmPassword: '',
})
const errors = reactive({
  companyName: '',
  userName: '',
  email: '',
  password: '',
  confirmPassword: '',
})
const serverError = ref('')
const submitting = ref(false)

const EMAIL_REGEX = /^[^\s@]+@[^\s@]+\.[^\s@]+$/

function validate() {
  Object.keys(errors).forEach((key) => {
    errors[key] = ''
  })
  let valid = true

  if (!form.companyName.trim()) {
    errors.companyName = 'Informe o nome da empresa.'
    valid = false
  } else if (form.companyName.trim().length < 2 || form.companyName.trim().length > 150) {
    errors.companyName = 'Use entre 2 e 150 caracteres.'
    valid = false
  }
  if (!form.userName.trim()) {
    errors.userName = 'Informe seu nome.'
    valid = false
  } else if (form.userName.trim().length < 2 || form.userName.trim().length > 150) {
    errors.userName = 'Use entre 2 e 150 caracteres.'
    valid = false
  }
  if (!form.email.trim()) {
    errors.email = 'Informe seu e-mail.'
    valid = false
  } else if (!EMAIL_REGEX.test(form.email.trim())) {
    errors.email = 'Informe um e-mail válido.'
    valid = false
  }
  if (!form.password) {
    errors.password = 'Crie uma senha.'
    valid = false
  } else if (form.password.length < 8 || form.password.length > 72) {
    errors.password = 'A senha deve ter entre 8 e 72 caracteres.'
    valid = false
  } else if (!/(?=.*[A-Za-z])(?=.*\d)/.test(form.password)) {
    errors.password = 'A senha deve conter ao menos uma letra e um número.'
    valid = false
  }
  if (!form.confirmPassword) {
    errors.confirmPassword = 'Confirme a senha.'
    valid = false
  } else if (form.confirmPassword !== form.password) {
    errors.confirmPassword = 'As senhas não coincidem.'
    valid = false
  }
  return valid
}

async function submit() {
  serverError.value = ''
  if (submitting.value || !validate()) return
  submitting.value = true
  try {
    await auth.registerCompany({
      companyName: form.companyName.trim(),
      userName: form.userName.trim(),
      email: form.email.trim(),
      password: form.password,
    })
    toast.add({
      severity: 'success',
      summary: 'Empresa criada com sucesso',
      detail: 'Você é o Proprietário desta empresa e já está conectado.',
      life: 3500,
    })
    router.push({ name: 'dashboard' })
  } catch (error) {
    const fieldErrors = extractFieldErrors(error)
    Object.keys(errors).forEach((key) => {
      if (fieldErrors[key]) errors[key] = fieldErrors[key]
    })
    const hasFieldErrors = Object.values(fieldErrors).length > 0
    if (!hasFieldErrors || Object.keys(fieldErrors).some((key) => !(key in errors))) {
      serverError.value = extractErrorMessage(error, 'Não foi possível criar a conta. Tente novamente.')
    }
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <AuthShell>
    <div class="auth-card">
      <div class="auth-card-head">
        <span class="auth-card-icon"><i class="pi pi-building" aria-hidden="true"></i></span>
        <h2>Crie sua conta</h2>
        <p>Cadastre sua empresa e comece a organizar produtos e estoque em poucos minutos.</p>
      </div>

      <div v-if="serverError" class="form-alert form-alert--error" role="alert">
        <i class="pi pi-exclamation-circle" aria-hidden="true"></i>
        <span>{{ serverError }}</span>
      </div>

      <form class="auth-form" novalidate @submit.prevent="submit">
        <div class="field">
          <label class="field-label" for="register-company">Nome da empresa <span class="req">*</span></label>
          <InputText
            id="register-company"
            v-model="form.companyName"
            placeholder="Ex.: Minha Loja LTDA"
            autocomplete="organization"
            class="w-full"
            :invalid="Boolean(errors.companyName)"
            @update:model-value="errors.companyName = ''"
          />
          <span v-if="errors.companyName" class="field-error">{{ errors.companyName }}</span>
        </div>

        <div class="field">
          <label class="field-label" for="register-name">Seu nome <span class="req">*</span></label>
          <InputText
            id="register-name"
            v-model="form.userName"
            placeholder="Ex.: Maria Silva"
            autocomplete="name"
            class="w-full"
            :invalid="Boolean(errors.userName)"
            @update:model-value="errors.userName = ''"
          />
          <span v-if="errors.userName" class="field-error">{{ errors.userName }}</span>
        </div>

        <div class="field">
          <label class="field-label" for="register-email">E-mail <span class="req">*</span></label>
          <InputText
            id="register-email"
            v-model="form.email"
            type="email"
            placeholder="voce@empresa.com"
            autocomplete="email"
            class="w-full"
            :invalid="Boolean(errors.email)"
            @update:model-value="errors.email = ''"
          />
          <span v-if="errors.email" class="field-error">{{ errors.email }}</span>
        </div>

        <div class="form-grid">
          <div class="field">
            <label class="field-label" for="register-password">Senha <span class="req">*</span></label>
            <Password
              v-model="form.password"
              input-id="register-password"
              placeholder="Mínimo de 8 caracteres"
              :feedback="false"
              toggle-mask
              class="w-full"
              :invalid="Boolean(errors.password)"
              @update:model-value="errors.password = ''"
            />
            <span v-if="errors.password" class="field-error">{{ errors.password }}</span>
            <span v-else class="field-hint">Use letras e números.</span>
          </div>

          <div class="field">
            <label class="field-label" for="register-confirm"
              >Confirmar senha <span class="req">*</span></label
            >
            <Password
              v-model="form.confirmPassword"
              input-id="register-confirm"
              placeholder="Repita a senha"
              :feedback="false"
              toggle-mask
              class="w-full"
              :invalid="Boolean(errors.confirmPassword)"
              @update:model-value="errors.confirmPassword = ''"
            />
            <span v-if="errors.confirmPassword" class="field-error">{{ errors.confirmPassword }}</span>
          </div>
        </div>

        <Button
          type="submit"
          label="Criar empresa e conta"
          icon="pi pi-arrow-right"
          icon-pos="right"
          class="w-full auth-submit"
          :loading="submitting"
        />
      </form>

      <p class="auth-switch">
        Já tem uma conta?
        <RouterLink :to="{ name: 'login' }">Entrar</RouterLink>
      </p>

      <p class="auth-note">
        <i class="pi pi-info-circle" aria-hidden="true"></i>
        Você será o Proprietário da empresa e poderá adicionar outros membros depois.
      </p>
    </div>
  </AuthShell>
</template>
