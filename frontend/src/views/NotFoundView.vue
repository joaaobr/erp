<script setup>
import { useRouter } from 'vue-router'
import Button from 'primevue/button'
import BrandLogo from '@/components/BrandLogo.vue'

const router = useRouter()
</script>

<template>
  <main class="notfound-page">
    <div class="notfound-card">
      <BrandLogo />
      <span class="notfound-code">404</span>
      <h1>Página não encontrada</h1>
      <p>O endereço que você tentou acessar não existe ou foi movido.</p>
      <Button label="Ir para o início" icon="pi pi-arrow-left" @click="router.push({ name: 'dashboard' })" />
    </div>
  </main>
</template>

<style scoped>
.notfound-page {
  min-height: 100vh;
  display: grid;
  place-items: center;
  padding: 24px;
  background: radial-gradient(700px 360px at 50% 0%, rgba(37, 99, 235, 0.08), transparent 65%), var(--hub-bg);
}
.notfound-card {
  width: 100%;
  max-width: 440px;
  text-align: center;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 8px;
  padding: 40px 32px;
  background: #fff;
  border: 1px solid var(--hub-border);
  border-radius: 20px;
  box-shadow: var(--hub-shadow-md);
}
.notfound-code {
  margin-top: 18px;
  font-size: 56px;
  line-height: 1;
  font-weight: 800;
  letter-spacing: -0.05em;
  color: var(--hub-blue-900);
}
.notfound-card h1 {
  margin: 6px 0 0;
  font-size: 19px;
  font-weight: 700;
  letter-spacing: -0.02em;
  color: var(--hub-text);
}
.notfound-card p {
  margin: 0 0 18px;
  font-size: 13.5px;
  line-height: 1.55;
  color: var(--hub-muted);
}
</style>
