<script setup>
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import BrandLogo from './BrandLogo.vue'
import { useAuthStore } from '@/stores/auth'
import { initials, roleLabel } from '@/utils/format'

defineProps({
  open: { type: Boolean, default: false },
})
const emit = defineEmits(['close'])

const auth = useAuthStore()
const route = useRoute()
const router = useRouter()

const isTestEnv = import.meta.env.VITE_APP_ENV === 'test'

const primaryItems = [
  { name: 'dashboard', label: 'Dashboard', icon: 'pi pi-home' },
  { name: 'sales', label: 'Vendas', icon: 'pi pi-shopping-cart' },
  { name: 'inventory', label: 'Estoque', icon: 'pi pi-warehouse' },
  { name: 'customers', label: 'Clientes', icon: 'pi pi-id-card' },
  { name: 'products', label: 'Produtos', icon: 'pi pi-box' },
]

const managementItems = computed(() => {
  const items = [{ name: 'reports', label: 'Relatórios', icon: 'pi pi-chart-bar' }]
  if (auth.isAdmin) {
    items.push({ name: 'members', label: 'Membros', icon: 'pi pi-users' })
  }
  items.push({ name: 'company', label: 'Empresa', icon: 'pi pi-building' })
  return items
})

function isActive(item) {
  if (route.name === item.name) return true
  return item.name === 'sales' && route.name === 'sale-new'
}

function logout() {
  emit('close')
  auth.logout()
  router.push({ name: 'login' })
}
</script>

<template>
  <aside class="sidebar" :class="{ 'is-open': open }" aria-label="Navegação principal">
    <div class="sidebar-top">
      <BrandLogo light />
      <button class="sidebar-close" type="button" aria-label="Fechar menu" @click="emit('close')">
        <i class="pi pi-times" aria-hidden="true"></i>
      </button>
    </div>

    <div v-if="isTestEnv" class="env-banner" role="status">
      <i class="pi pi-exclamation-triangle" aria-hidden="true"></i>
      <span>Ambiente de teste</span>
    </div>

    <nav class="sidebar-nav">
      <div class="nav-section">
        <span class="nav-section-label">Operação</span>
        <RouterLink
          v-for="item in primaryItems"
          :key="item.name"
          :to="{ name: item.name }"
          class="nav-item"
          :class="{ 'is-active': isActive(item) }"
          @click="emit('close')"
        >
          <i :class="item.icon" aria-hidden="true"></i>
          <span>{{ item.label }}</span>
        </RouterLink>
      </div>

      <div class="nav-section">
        <span class="nav-section-label">Gestão</span>
        <RouterLink
          v-for="item in managementItems"
          :key="item.name"
          :to="{ name: item.name }"
          class="nav-item"
          :class="{ 'is-active': route.name === item.name }"
          @click="emit('close')"
        >
          <i :class="item.icon" aria-hidden="true"></i>
          <span>{{ item.label }}</span>
        </RouterLink>
      </div>
    </nav>

    <div class="sidebar-footer">
      <span class="sidebar-avatar" aria-hidden="true">{{ initials(auth.user?.name) }}</span>
      <div class="sidebar-user">
        <strong>{{ auth.user?.name }}</strong>
        <small>{{ roleLabel(auth.role) }}</small>
      </div>
      <button class="sidebar-logout" type="button" aria-label="Sair da conta" title="Sair" @click="logout">
        <i class="pi pi-sign-out" aria-hidden="true"></i>
      </button>
    </div>
  </aside>
</template>

<style scoped>
.sidebar {
  position: fixed;
  inset: 0 auto 0 0;
  width: var(--hub-sidebar-width);
  z-index: 40;
  display: flex;
  flex-direction: column;
  padding: 22px 14px 16px;
  color: #e0ecff;
  background:
    radial-gradient(420px 260px at 0% 0%, rgba(37, 99, 235, 0.35), transparent 65%),
    linear-gradient(180deg, #1e3a8a 0%, #172554 70%, #111c44 100%);
  border-right: 1px solid rgba(255, 255, 255, 0.06);
  overflow-y: auto;
}
.sidebar-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 2px 8px 16px;
}
.sidebar-close {
  display: none;
  width: 34px;
  height: 34px;
  border-radius: 9px;
  border: 1px solid rgba(255, 255, 255, 0.14);
  background: rgba(255, 255, 255, 0.08);
  color: #fff;
  cursor: pointer;
  align-items: center;
  justify-content: center;
}
.env-banner {
  display: flex;
  align-items: center;
  gap: 7px;
  margin: 0 4px 16px;
  padding: 7px 10px;
  border-radius: 9px;
  background: rgba(245, 158, 11, 0.16);
  border: 1px solid rgba(251, 191, 36, 0.36);
  color: #fde68a;
  font-size: 11px;
  font-weight: 700;
  letter-spacing: 0.05em;
  text-transform: uppercase;
}
.env-banner i {
  font-size: 12px;
}
.sidebar-nav {
  flex: 1;
}
.nav-section + .nav-section {
  margin-top: 22px;
}
.nav-section-label {
  display: block;
  padding: 0 12px 8px;
  font-size: 10.5px;
  font-weight: 600;
  letter-spacing: 0.1em;
  text-transform: uppercase;
  color: rgba(191, 219, 254, 0.56);
}
.nav-item {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 9px 12px;
  margin-bottom: 2px;
  border-radius: 10px;
  border: 1px solid transparent;
  color: rgba(219, 234, 254, 0.82);
  font-size: 13.5px;
  font-weight: 500;
  line-height: 1.2;
  text-decoration: none;
  transition:
    background 0.15s ease,
    color 0.15s ease,
    border-color 0.15s ease;
}
.nav-item i {
  width: 18px;
  text-align: center;
  font-size: 15px;
  color: rgba(147, 197, 253, 0.86);
}
a.nav-item:hover {
  background: rgba(255, 255, 255, 0.07);
  color: #fff;
}
.nav-item.is-active {
  background: rgba(255, 255, 255, 0.13);
  border-color: rgba(255, 255, 255, 0.1);
  color: #fff;
  font-weight: 600;
  box-shadow: 0 10px 24px -16px rgba(0, 0, 0, 0.5);
}
.nav-item.is-active i {
  color: #bfdbfe;
}
.sidebar-footer {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-top: 20px;
  padding: 10px;
  border-radius: 12px;
  background: rgba(255, 255, 255, 0.06);
  border: 1px solid rgba(255, 255, 255, 0.08);
}
.sidebar-avatar {
  width: 34px;
  height: 34px;
  flex: none;
  border-radius: 50%;
  display: grid;
  place-items: center;
  background: rgba(255, 255, 255, 0.14);
  color: #fff;
  font-size: 11.5px;
  font-weight: 700;
  letter-spacing: 0.02em;
}
.sidebar-user {
  min-width: 0;
  flex: 1;
  display: flex;
  flex-direction: column;
  line-height: 1.3;
}
.sidebar-user strong {
  font-size: 12.5px;
  font-weight: 600;
  color: #fff;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.sidebar-user small {
  font-size: 11px;
  color: rgba(191, 219, 254, 0.7);
}
.sidebar-logout {
  width: 32px;
  height: 32px;
  flex: none;
  border-radius: 9px;
  border: none;
  background: transparent;
  color: rgba(219, 234, 254, 0.75);
  cursor: pointer;
  transition:
    background 0.15s ease,
    color 0.15s ease;
}
.sidebar-logout:hover {
  background: rgba(255, 255, 255, 0.12);
  color: #fff;
}

@media (max-width: 1023px) {
  .sidebar {
    width: min(286px, 84vw);
    transform: translateX(-102%);
    transition: transform 0.22s ease;
    box-shadow: 24px 0 60px -30px rgba(2, 6, 23, 0.7);
  }
  .sidebar.is-open {
    transform: translateX(0);
  }
  .sidebar-close {
    display: inline-flex;
  }
}
</style>
