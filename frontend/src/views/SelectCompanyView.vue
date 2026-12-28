<script setup>
import { ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import Button from 'primevue/button'
import { useToast } from 'primevue/usetoast'
import AuthShell from '@/components/AuthShell.vue'
import { useAuthStore } from '@/stores/auth'
import { extractErrorMessage, initials, roleLabel, roleTone } from '@/utils/format'

const auth = useAuthStore()
const route = useRoute()
const router = useRouter()
const toast = useToast()

const choosingId = ref(null)
const errorMessage = ref('')
const selectionExpired = ref(false)

async function choose(company) {
  if (choosingId.value) return
  errorMessage.value = ''
  choosingId.value = company.companyId
  try {
    await auth.selectCompany(company.companyId)
    toast.add({
      severity: 'success',
      summary: `Bem-vindo à ${auth.activeCompany.name}`,
      detail: `Você está conectado como ${roleLabel(auth.role)}.`,
      life: 3200,
    })
    const redirect =
      typeof route.query.redirect === 'string' && route.query.redirect.startsWith('/')
        ? route.query.redirect
        : null
    router.push(redirect || { name: 'dashboard' })
  } catch (error) {
    if (error?.response?.status === 401) {
      auth.clearSelection()
      selectionExpired.value = true
      errorMessage.value = 'Sua seleção expirou. Faça login novamente para continuar.'
    } else {
      errorMessage.value = extractErrorMessage(error, 'Não foi possível acessar esta empresa.')
    }
  } finally {
    choosingId.value = null
  }
}

function backToLogin() {
  auth.clearSelection()
  router.push({ name: 'login' })
}
</script>

<template>
  <AuthShell>
    <div class="auth-card">
      <div class="auth-card-head">
        <span class="auth-card-icon"><i class="pi pi-building" aria-hidden="true"></i></span>
        <h2>Selecione uma empresa</h2>
        <p>Sua conta tem acesso a mais de uma empresa. Escolha em qual deseja trabalhar agora.</p>
      </div>

      <div v-if="errorMessage" class="form-alert form-alert--error" role="alert">
        <i class="pi pi-exclamation-circle" aria-hidden="true"></i>
        <span>{{ errorMessage }}</span>
      </div>

      <ul v-if="!selectionExpired" class="company-list">
        <li v-for="company in auth.selectionCompanies" :key="company.companyId">
          <button type="button" class="company-card" :disabled="Boolean(choosingId)" @click="choose(company)">
            <span class="company-avatar" aria-hidden="true">{{ initials(company.companyName) }}</span>
            <span class="company-info">
              <strong>{{ company.companyName }}</strong>
              <span class="badge" :class="roleTone(company.role)">{{ roleLabel(company.role) }}</span>
            </span>
            <i
              v-if="choosingId === company.companyId"
              class="pi pi-spinner pi-spin company-arrow"
              aria-hidden="true"
            ></i>
            <i v-else class="pi pi-arrow-right company-arrow" aria-hidden="true"></i>
          </button>
        </li>
      </ul>

      <Button
        v-if="selectionExpired"
        label="Voltar para o login"
        icon="pi pi-arrow-left"
        class="w-full"
        @click="backToLogin"
      />
      <button v-else type="button" class="link-button" @click="backToLogin">
        Sair e entrar com outra conta
      </button>
    </div>
  </AuthShell>
</template>

<style scoped>
.company-list {
  list-style: none;
  margin: 0 0 16px;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 10px;
}
.company-card {
  width: 100%;
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 12px 14px;
  border: 1px solid var(--hub-border);
  border-radius: 12px;
  background: #fff;
  cursor: pointer;
  text-align: left;
  font-family: inherit;
  transition:
    border-color 0.15s ease,
    box-shadow 0.15s ease,
    transform 0.15s ease;
}
.company-card:hover:not(:disabled) {
  border-color: #93c5fd;
  box-shadow: 0 10px 26px -18px rgba(37, 99, 235, 0.55);
  transform: translateY(-1px);
}
.company-card:disabled {
  cursor: wait;
  opacity: 0.72;
}
.company-card:focus-visible {
  outline: 2px solid var(--hub-blue-600);
  outline-offset: 2px;
}
.company-avatar {
  width: 40px;
  height: 40px;
  flex: none;
  border-radius: 11px;
  display: grid;
  place-items: center;
  background: var(--hub-blue-50);
  color: var(--hub-blue-900);
  font-size: 13px;
  font-weight: 700;
  border: 1px solid #dbeafe;
}
.company-info {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 4px;
}
.company-info strong {
  font-size: 13.5px;
  font-weight: 600;
  color: var(--hub-text);
  max-width: 100%;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.company-arrow {
  color: var(--hub-muted);
  font-size: 13px;
}
.link-button {
  display: block;
  margin: 0 auto;
  border: none;
  background: transparent;
  color: var(--hub-muted);
  font-family: inherit;
  font-size: 13px;
  font-weight: 500;
  cursor: pointer;
  padding: 6px 8px;
  border-radius: 8px;
}
.link-button:hover {
  color: var(--hub-blue-700);
  background: #f1f5f9;
}
</style>
