import { createRouter, createWebHistory } from 'vue-router'
import { useAuthStore } from '@/stores/auth'

const ENV_SUFFIX = import.meta.env.VITE_APP_ENV === 'test' ? ' · AMBIENTE DE TESTE' : ''

const routes = [
  {
    path: '/login',
    name: 'login',
    component: () => import('@/views/LoginView.vue'),
    meta: { guest: true, title: 'Entrar' },
  },
  {
    path: '/cadastro',
    name: 'register',
    component: () => import('@/views/RegisterView.vue'),
    meta: { guest: true, title: 'Criar conta' },
  },
  {
    path: '/selecionar-empresa',
    name: 'select-company',
    component: () => import('@/views/SelectCompanyView.vue'),
    meta: { selection: true, title: 'Selecionar empresa' },
  },
  {
    path: '/',
    component: () => import('@/components/AppShell.vue'),
    meta: { requiresAuth: true },
    children: [
      {
        path: '',
        name: 'dashboard',
        component: () => import('@/views/DashboardView.vue'),
        meta: {
          requiresAuth: true,
          title: 'Dashboard',
          subtitle: 'Visão geral da operação da sua empresa',
        },
      },
      {
        path: 'vendas',
        name: 'sales',
        component: () => import('@/views/SalesView.vue'),
        meta: {
          requiresAuth: true,
          title: 'Vendas',
          subtitle: 'Histórico, detalhes e cancelamento de vendas',
        },
      },
      {
        path: 'vendas/nova',
        name: 'sale-new',
        component: () => import('@/views/SaleCreateView.vue'),
        meta: {
          requiresAuth: true,
          title: 'Nova venda',
          subtitle: 'Monte os itens, escolha o pagamento e baixe o estoque automaticamente',
        },
      },
      {
        path: 'estoque',
        name: 'inventory',
        component: () => import('@/views/InventoryView.vue'),
        meta: {
          requiresAuth: true,
          title: 'Estoque',
          subtitle: 'Movimentações, alertas e saldo dos produtos',
        },
      },
      {
        path: 'clientes',
        name: 'customers',
        component: () => import('@/views/CustomersView.vue'),
        meta: {
          requiresAuth: true,
          title: 'Clientes',
          subtitle: 'Cadastro, situação e histórico de compras',
        },
      },
      {
        path: 'produtos',
        name: 'products',
        component: () => import('@/views/ProductsView.vue'),
        meta: {
          requiresAuth: true,
          title: 'Produtos',
          subtitle: 'Catálogo, preços e níveis de estoque',
        },
      },
      {
        path: 'relatorios',
        name: 'reports',
        component: () => import('@/views/ReportsView.vue'),
        meta: {
          requiresAuth: true,
          title: 'Relatórios',
          subtitle: 'Vendas, produtos, clientes, estoque e indicadores financeiros',
        },
      },
      {
        path: 'membros',
        name: 'members',
        component: () => import('@/views/MembersView.vue'),
        meta: {
          requiresAuth: true,
          roles: ['OWNER', 'ADMIN'],
          title: 'Membros',
          subtitle: 'Equipe e permissões de acesso à empresa',
        },
      },
      {
        path: 'empresa',
        name: 'company',
        component: () => import('@/views/CompanyView.vue'),
        meta: {
          requiresAuth: true,
          title: 'Empresa',
          subtitle: 'Dados cadastrais e empresas vinculadas à sua conta',
        },
      },
      {
        path: 'sem-permissao',
        name: 'forbidden',
        component: () => import('@/views/ForbiddenView.vue'),
        meta: {
          requiresAuth: true,
          title: 'Acesso restrito',
          subtitle: 'Seu perfil não permite acessar esta área',
        },
      },
    ],
  },
  {
    path: '/:pathMatch(.*)*',
    name: 'not-found',
    component: () => import('@/views/NotFoundView.vue'),
    meta: { title: 'Página não encontrada' },
  },
]

const router = createRouter({
  history: createWebHistory(),
  routes,
  scrollBehavior() {
    return { top: 0 }
  },
})

router.beforeEach((to) => {
  const auth = useAuthStore()

  if (to.meta.guest && auth.isAuthenticated) {
    return { name: 'dashboard' }
  }

  if (to.matched.some((record) => record.meta.requiresAuth)) {
    if (!auth.isAuthenticated) {
      const redirect = to.fullPath && to.fullPath !== '/' ? to.fullPath : undefined
      return { name: 'login', query: redirect ? { redirect } : {} }
    }
    if (to.meta.roles && !to.meta.roles.includes(auth.role)) {
      return { name: 'forbidden' }
    }
  }

  if (to.meta.selection && !auth.hasPendingSelection) {
    return { name: 'login' }
  }

  return true
})

router.afterEach((to) => {
  document.title = `${to.meta.title ? `${to.meta.title} · ` : ''}ComercialHub${ENV_SUFFIX}`
})

export default router
