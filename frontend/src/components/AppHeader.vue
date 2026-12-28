<script setup>
import { ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import Select from 'primevue/select'
import { useToast } from 'primevue/usetoast'
import { useAuthStore } from '@/stores/auth'
import { extractErrorMessage, initials, roleLabel, roleTone } from '@/utils/format'

defineEmits(['toggle-sidebar'])

const auth = useAuthStore()
const route = useRoute()
const router = useRouter()
const toast = useToast()

const menuOpen = ref(false)
const switching = ref(false)

async function onSwitch(companyId) {
  if (!companyId || companyId === auth.activeCompany?.id) return
  switching.value = true
  try {
    await auth.switchCompany(companyId)
    toast.add({
      severity: 'success',
      summary: 'Empresa alterada',
      detail: `Você está operando em ${auth.activeCompany.name}.`,
      life: 3200,
    })
    if (route.meta.roles && !route.meta.roles.includes(auth.role)) {
      router.replace({ name: 'dashboard' })
    }
  } catch (error) {
    toast.add({
      severity: 'error',
      summary: 'Não foi possível trocar de empresa',
      detail: extractErrorMessage(error),
      life: 4500,
    })
  } finally {
    switching.value = false
  }
}

function logout() {
  menuOpen.value = false
  auth.logout()
  router.push({ name: 'login' })
}
</script>

<template>
  <header class="topbar">
    <div class="topbar-left">
      <button
        class="icon-btn menu-btn"
        type="button"
        aria-label="Abrir menu"
        @click="$emit('toggle-sidebar')"
      >
        <i class="pi pi-bars" aria-hidden="true"></i>
      </button>
      <div class="topbar-titles">
        <h1>{{ route.meta.title || 'ComercialHub' }}</h1>
        <p v-if="route.meta.subtitle">{{ route.meta.subtitle }}</p>
      </div>
    </div>

    <div class="topbar-right">
      <div class="company-switch" :title="auth.activeCompany?.name">
        <i class="pi pi-building company-icon" aria-hidden="true"></i>
        <Select
          v-if="auth.companies.length > 1"
          :model-value="auth.activeCompany?.id"
          :options="auth.companies"
          option-label="companyName"
          option-value="companyId"
          :loading="switching"
          :disabled="switching"
          class="company-select"
          aria-label="Trocar empresa"
          @update:model-value="onSwitch"
        >
          <template #option="{ option }">
            <div class="company-option">
              <span>{{ option.companyName }}</span>
              <small>{{ roleLabel(option.role) }}</small>
            </div>
          </template>
        </Select>
        <span v-else class="company-static">{{ auth.activeCompany?.name }}</span>
        <span class="badge company-role" :class="roleTone(auth.role)">{{ roleLabel(auth.role) }}</span>
      </div>

      <div class="user-menu">
        <button
          class="user-trigger"
          type="button"
          aria-haspopup="menu"
          :aria-expanded="menuOpen"
          @click="menuOpen = !menuOpen"
        >
          <span class="avatar avatar--sm" aria-hidden="true">{{ initials(auth.user?.name) }}</span>
          <span class="user-meta">
            <strong>{{ auth.user?.name }}</strong>
            <small>{{ auth.user?.email }}</small>
          </span>
          <i class="pi pi-chevron-down chevron" aria-hidden="true"></i>
        </button>

        <template v-if="menuOpen">
          <div class="menu-overlay" @click="menuOpen = false"></div>
          <div class="user-dropdown" role="menu">
            <div class="dropdown-head">
              <strong>{{ auth.user?.name }}</strong>
              <span>{{ auth.user?.email }}</span>
            </div>
            <div class="dropdown-company">
              <span class="dropdown-label">Empresa ativa</span>
              <strong>{{ auth.activeCompany?.name }}</strong>
              <span class="badge" :class="roleTone(auth.role)">{{ roleLabel(auth.role) }}</span>
            </div>
            <div class="dropdown-sep"></div>
            <RouterLink
              :to="{ name: 'company' }"
              class="dropdown-item"
              role="menuitem"
              @click="menuOpen = false"
            >
              <i class="pi pi-building" aria-hidden="true"></i>
              Dados da empresa
            </RouterLink>
            <button type="button" class="dropdown-item is-danger" role="menuitem" @click="logout">
              <i class="pi pi-sign-out" aria-hidden="true"></i>
              Sair da conta
            </button>
          </div>
        </template>
      </div>
    </div>
  </header>
</template>

<style scoped>
.topbar {
  position: sticky;
  top: 0;
  z-index: 30;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  height: var(--hub-header-height);
  padding: 0 28px;
  background: rgba(255, 255, 255, 0.92);
  backdrop-filter: blur(10px);
  border-bottom: 1px solid var(--hub-border);
}
.topbar-left {
  display: flex;
  align-items: center;
  gap: 12px;
  min-width: 0;
}
.topbar-titles {
  min-width: 0;
}
.topbar-titles h1 {
  margin: 0;
  font-size: 19px;
  font-weight: 700;
  letter-spacing: -0.025em;
  color: var(--hub-text);
  line-height: 1.2;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.topbar-titles p {
  margin: 2px 0 0;
  font-size: 12.5px;
  color: var(--hub-muted);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.icon-btn {
  width: 38px;
  height: 38px;
  display: inline-grid;
  place-items: center;
  border-radius: 10px;
  border: 1px solid var(--hub-border);
  background: #fff;
  color: var(--hub-text);
  cursor: pointer;
  flex: none;
}
.icon-btn:hover {
  background: #f1f5f9;
}
.menu-btn {
  display: none;
}

.topbar-right {
  display: flex;
  align-items: center;
  gap: 12px;
  min-width: 0;
}
.company-switch {
  display: flex;
  align-items: center;
  gap: 8px;
  height: 42px;
  padding: 0 9px 0 12px;
  background: #f8fafc;
  border: 1px solid var(--hub-border);
  border-radius: 12px;
  transition:
    border-color 0.15s ease,
    box-shadow 0.15s ease;
}
.company-switch:focus-within {
  border-color: #93c5fd;
  box-shadow: 0 0 0 3px rgba(37, 99, 235, 0.12);
}
.company-icon {
  font-size: 13px;
  color: var(--hub-muted);
}
.company-static {
  max-width: 220px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-size: 13px;
  font-weight: 600;
  color: var(--hub-text);
  padding-right: 2px;
}
.company-select {
  width: 200px;
}
.company-switch :deep(.p-select) {
  border: none;
  background: transparent;
  box-shadow: none;
  padding: 0;
  height: 30px;
}
.company-switch :deep(.p-select-label) {
  padding: 0 2px 0 0;
  font-size: 13px;
  font-weight: 600;
  color: var(--hub-text);
}
.company-switch :deep(.p-select-dropdown) {
  width: 24px;
  padding: 0;
  color: var(--hub-muted);
}
.company-option {
  display: flex;
  flex-direction: column;
  gap: 1px;
}
.company-option span {
  font-size: 13px;
  font-weight: 600;
  color: var(--hub-text);
}
.company-option small {
  font-size: 11.5px;
  color: var(--hub-muted);
}

.user-menu {
  position: relative;
}
.user-trigger {
  display: flex;
  align-items: center;
  gap: 9px;
  height: 42px;
  padding: 0 8px 0 5px;
  border-radius: 12px;
  border: 1px solid transparent;
  background: transparent;
  cursor: pointer;
  transition:
    background 0.15s ease,
    border-color 0.15s ease;
}
.user-trigger:hover {
  background: #f8fafc;
  border-color: var(--hub-border);
}
.user-meta {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  line-height: 1.25;
  min-width: 0;
}
.user-meta strong {
  max-width: 170px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-size: 13px;
  font-weight: 600;
  color: var(--hub-text);
}
.user-meta small {
  max-width: 170px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-size: 11.5px;
  color: var(--hub-muted);
}
.chevron {
  font-size: 10px;
  color: var(--hub-muted);
}
.menu-overlay {
  position: fixed;
  inset: 0;
  z-index: 40;
}
.user-dropdown {
  position: absolute;
  top: calc(100% + 8px);
  right: 0;
  z-index: 50;
  width: 286px;
  padding: 8px;
  background: #fff;
  border: 1px solid var(--hub-border);
  border-radius: 14px;
  box-shadow: 0 24px 50px -22px rgba(15, 23, 42, 0.32);
}
.dropdown-head {
  display: flex;
  flex-direction: column;
  padding: 8px 10px 10px;
  line-height: 1.35;
}
.dropdown-head strong {
  font-size: 13.5px;
  font-weight: 600;
  color: var(--hub-text);
}
.dropdown-head span {
  font-size: 12px;
  color: var(--hub-muted);
}
.dropdown-company {
  display: flex;
  flex-direction: column;
  gap: 5px;
  align-items: flex-start;
  padding: 10px 11px;
  border-radius: 10px;
  background: #f8fafc;
  border: 1px solid var(--hub-border);
}
.dropdown-label {
  font-size: 10px;
  font-weight: 600;
  text-transform: uppercase;
  letter-spacing: 0.08em;
  color: var(--hub-muted);
}
.dropdown-company strong {
  font-size: 13px;
  font-weight: 600;
  color: var(--hub-text);
}
.dropdown-sep {
  height: 1px;
  margin: 8px 4px;
  background: var(--hub-border);
}
.dropdown-item {
  display: flex;
  align-items: center;
  gap: 9px;
  width: 100%;
  padding: 9px 10px;
  border: none;
  border-radius: 8px;
  background: transparent;
  color: var(--hub-text);
  font-family: inherit;
  font-size: 13px;
  font-weight: 500;
  text-decoration: none;
  cursor: pointer;
  text-align: left;
}
.dropdown-item i {
  font-size: 13px;
  color: var(--hub-muted);
}
.dropdown-item:hover {
  background: #f1f5f9;
}
.dropdown-item.is-danger {
  color: #dc2626;
}
.dropdown-item.is-danger i {
  color: #dc2626;
}
.dropdown-item.is-danger:hover {
  background: #fef2f2;
}

@media (max-width: 1023px) {
  .menu-btn {
    display: inline-grid;
  }
  .topbar {
    padding: 0 16px;
  }
}
@media (max-width: 860px) {
  .company-role {
    display: none;
  }
  .company-select {
    width: 150px;
  }
}
@media (max-width: 720px) {
  .topbar {
    padding: 0 12px;
    gap: 8px;
  }
  .topbar-left {
    gap: 8px;
    flex: 1;
  }
  .topbar-titles h1 {
    font-size: 17px;
  }
  .user-meta,
  .chevron {
    display: none;
  }
  .topbar-titles p {
    display: none;
  }
  .company-role {
    display: none;
  }
  .company-switch {
    padding: 0 4px 0 8px;
    gap: 5px;
    height: 40px;
  }
  .company-select {
    width: 106px;
  }
  .company-switch :deep(.p-select-dropdown) {
    width: 20px;
  }
  .user-trigger {
    padding: 0 5px 0 4px;
    height: 40px;
  }
  .topbar-right {
    gap: 5px;
    flex: none;
  }
}
@media (max-width: 380px) {
  .company-switch .company-icon {
    display: none;
  }
  .company-select {
    width: 94px;
  }
}
</style>
