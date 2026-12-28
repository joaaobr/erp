<script setup>
import { computed, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import Button from 'primevue/button'
import InputText from 'primevue/inputtext'
import Password from 'primevue/password'
import AuthShell from '@/components/AuthShell.vue'
import { useAuthStore } from '@/stores/auth'
import { extractErrorMessage } from '@/utils/format'

const auth = useAuthStore()
const route = useRoute()
const router = useRouter()

const form = reactive({ email: '', password: '' })
const errors = reactive({ email: '', password: '' })
const serverError = ref('')
const submitting = ref(false)

const notice = computed(() => {
  if (route.query.motivo === 'expired') {
    return 'Sua sessão expirou. Entre novamente para continuar.'
  }
  if (route.query.motivo === 'tenant') {
    return 'Seu acesso à empresa ativa foi alterado ou revogado. Entre novamente.'
  }
  return ''
})

function validate() {
  errors.email = ''
  errors.password = ''
  const email = form.email.trim()
  if (!email) {
    errors.email = 'Informe seu e-mail.'
  } else if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) {
    errors.email = 'Informe um e-mail válido.'
  }
  if (!form.password) {
    errors.password = 'Informe sua senha.'
  }
  return !errors.email && !errors.password
}

async function submit() {
  serverError.value = ''
  if (submitting.value || !validate()) return
  submitting.value = true
  try {
    const result = await auth.login({ email: form.email.trim(), password: form.password })
    const redirect =
      typeof route.query.redirect === 'string' && route.query.redirect.startsWith('/')
        ? route.query.redirect
        : null
    if (result.requiresSelection) {
      router.push({ name: 'select-company', query: redirect ? { redirect } : {} })
    } else {
      router.push(redirect || { name: 'dashboard' })
    }
  } catch (error) {
    serverError.value = extractErrorMessage(error, 'Não foi possível entrar. Verifique suas credenciais.')
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <AuthShell>
    <div class="auth-card">
      <div class="auth-card-head">
        <span class="auth-card-icon"><i class="pi pi-lock" aria-hidden="true"></i></span>
        <h2>Bem-vindo de volta</h2>
        <p>Entre com suas credenciais para acessar o painel da sua empresa.</p>
      </div>

      <div v-if="notice && !serverError" class="form-alert form-alert--info" role="status">
        <i class="pi pi-info-circle" aria-hidden="true"></i>
        <span>{{ notice }}</span>
      </div>

      <div v-if="serverError" class="form-alert form-alert--error" role="alert">
        <i class="pi pi-exclamation-circle" aria-hidden="true"></i>
        <span>{{ serverError }}</span>
      </div>

      <form class="auth-form" novalidate @submit.prevent="submit">
        <div class="field">
          <label class="field-label" for="login-email">E-mail</label>
          <InputText
            id="login-email"
            v-model="form.email"
            type="email"
            autocomplete="email"
            placeholder="voce@empresa.com"
            class="w-full"
            :invalid="Boolean(errors.email)"
            @update:model-value="errors.email = ''"
          />
          <span v-if="errors.email" class="field-error">{{ errors.email }}</span>
        </div>

        <div class="field">
          <label class="field-label" for="login-password">Senha</label>
          <Password
            v-model="form.password"
            input-id="login-password"
            placeholder="Digite sua senha"
            :feedback="false"
            toggle-mask
            class="w-full"
            :invalid="Boolean(errors.password)"
            @update:model-value="errors.password = ''"
          />
          <span v-if="errors.password" class="field-error">{{ errors.password }}</span>
        </div>

        <Button
          type="submit"
          label="Entrar"
          icon="pi pi-arrow-right"
          icon-pos="right"
          class="w-full auth-submit"
          :loading="submitting"
        />
      </form>

      <p class="auth-switch">
        Ainda não tem uma conta?
        <RouterLink :to="{ name: 'register' }">Cadastre sua empresa</RouterLink>
      </p>

      <p class="auth-note">
        <i class="pi pi-shield" aria-hidden="true"></i>
        Se você participa de várias empresas, poderá escolher qual acessar após o login.
      </p>
    </div>
  </AuthShell>
</template>
