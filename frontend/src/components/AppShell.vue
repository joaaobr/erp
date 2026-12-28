<script setup>
import { ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import AppSidebar from './AppSidebar.vue'
import AppHeader from './AppHeader.vue'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const route = useRoute()
const mobileOpen = ref(false)

watch(
  () => route.fullPath,
  () => {
    mobileOpen.value = false
  },
)
</script>

<template>
  <div class="app-shell">
    <AppSidebar :open="mobileOpen" @close="mobileOpen = false" />
    <div v-if="mobileOpen" class="sidebar-backdrop" @click="mobileOpen = false"></div>

    <div class="app-main">
      <AppHeader @toggle-sidebar="mobileOpen = !mobileOpen" />
      <main class="app-content">
        <RouterView v-slot="{ Component }">
          <component :is="Component" v-if="auth.activeCompany" :key="auth.activeCompany.id" />
        </RouterView>
      </main>
    </div>
  </div>
</template>

<style scoped>
.app-shell {
  min-height: 100vh;
  background: var(--hub-bg);
}
.app-main {
  min-height: 100vh;
  margin-left: var(--hub-sidebar-width);
  display: flex;
  flex-direction: column;
  min-width: 0;
}
.app-content {
  flex: 1;
  width: 100%;
  max-width: 1480px;
  margin: 0 auto;
  padding: 26px 28px 46px;
}
.sidebar-backdrop {
  position: fixed;
  inset: 0;
  z-index: 35;
  background: rgba(15, 23, 42, 0.52);
}

@media (max-width: 1023px) {
  .app-main {
    margin-left: 0;
  }
  .app-content {
    padding: 18px 16px 36px;
  }
}
</style>
