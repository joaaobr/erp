import { createApp } from 'vue'
import { createPinia } from 'pinia'
import PrimeVue from 'primevue/config'
import Aura from '@primeuix/themes/aura'
import { definePreset } from '@primeuix/themes'
import ToastService from 'primevue/toastservice'
import ConfirmationService from 'primevue/confirmationservice'
import Tooltip from 'primevue/tooltip'

import 'primeicons/primeicons.css'
import '@fontsource-variable/inter'
import './styles/main.css'

import App from './App.vue'
import router from './router'
import { useAuthStore } from './stores/auth'
import { configureHttp } from './services/http'

const HubPreset = definePreset(Aura, {
  semantic: {
    primary: {
      50: '#EFF6FF',
      100: '#DBEAFE',
      200: '#BFDBFE',
      300: '#93C5FD',
      400: '#60A5FA',
      500: '#2563EB',
      600: '#1D4ED8',
      700: '#1E40AF',
      800: '#1E3A8A',
      900: '#1E3A8A',
      950: '#172554',
    },
    colorScheme: {
      light: {
        primary: {
          color: '#2563EB',
          inverseColor: '#FFFFFF',
          hoverColor: '#1D4ED8',
          activeColor: '#1E40AF',
        },
        surface: {
          0: '#FFFFFF',
          50: '#F8FAFC',
          100: '#F1F5F9',
          200: '#E2E8F0',
          300: '#CBD5E1',
          400: '#94A3B8',
          500: '#64748B',
          600: '#475569',
          700: '#334155',
          800: '#1E293B',
          900: '#0F172A',
          950: '#020617',
        },
      },
    },
  },
})

const app = createApp(App)
const pinia = createPinia()
app.use(pinia)

const auth = useAuthStore(pinia)

configureHttp({
  getToken: () => auth.accessToken,
  onUnauthorized: (reason) => {
    const hadSession = Boolean(auth.accessToken)
    auth.clearSession()
    const current = router.currentRoute.value
    if (hadSession && current.name && current.name !== 'login') {
      router.replace({ name: 'login', query: { motivo: reason } })
    }
  },
})

app.use(PrimeVue, {
  ripple: false,
  theme: {
    preset: HubPreset,
    options: {
      darkModeSelector: false,
      cssLayer: {
        name: 'primevue',
        order: 'theme, base, primevue',
      },
    },
  },
})
app.use(ToastService)
app.use(ConfirmationService)
app.directive('tooltip', Tooltip)

auth.bootstrap().finally(() => {
  app.use(router)
  app.mount('#app')
})
