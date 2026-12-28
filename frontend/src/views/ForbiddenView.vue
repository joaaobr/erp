<script setup>
import { useRouter } from 'vue-router'
import Button from 'primevue/button'
import { useAuthStore } from '@/stores/auth'
import { roleLabel } from '@/utils/format'

const auth = useAuthStore()
const router = useRouter()
</script>

<template>
  <div class="forbidden-wrap">
    <section class="card empty-state forbidden-card">
      <span class="empty-icon empty-icon--amber"><i class="pi pi-lock" aria-hidden="true"></i></span>
      <strong class="empty-title">Acesso restrito</strong>
      <p class="empty-text">
        Esta área é exclusiva para Proprietários e Administradores da empresa. Seu perfil atual é
        <strong>{{ roleLabel(auth.role) }}</strong>.
      </p>
      <Button
        label="Voltar ao dashboard"
        icon="pi pi-arrow-left"
        @click="router.push({ name: 'dashboard' })"
      />
    </section>
  </div>
</template>

<style scoped>
.forbidden-wrap {
  display: flex;
  justify-content: center;
  padding-top: 28px;
}
.forbidden-card {
  width: 100%;
  max-width: 520px;
}
.forbidden-card .empty-text strong {
  color: var(--hub-text);
  font-weight: 600;
}
</style>
