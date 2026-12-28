<script setup>
import BrandLogo from './BrandLogo.vue'

const year = new Date().getFullYear()

const highlights = [
  {
    icon: 'pi pi-building',
    title: 'Multiempresa de verdade',
    text: 'Uma única conta para várias empresas, com dados completamente isolados.',
  },
  {
    icon: 'pi pi-shield',
    title: 'Acesso por perfil',
    text: 'Proprietário, Administrador e Operador com permissões claras e auditadas.',
  },
  {
    icon: 'pi pi-chart-line',
    title: 'Visão clara do negócio',
    text: 'Catálogo, níveis de estoque e indicadores em uma interface simples.',
  },
]
</script>

<template>
  <div class="auth-page">
    <aside class="auth-brand">
      <div class="auth-brand-glow auth-brand-glow--one" aria-hidden="true"></div>
      <div class="auth-brand-glow auth-brand-glow--two" aria-hidden="true"></div>

      <div class="auth-brand-top">
        <BrandLogo light />
      </div>

      <div class="auth-brand-body">
        <span class="auth-eyebrow">ERP comercial para pequenas empresas</span>
        <h1>Gestão simples, segura e pronta para <em>crescer com você.</em></h1>
        <p class="auth-lead">
          Centralize produtos, estoque, clientes e vendas em uma plataforma multiempresa feita para o dia a
          dia do seu negócio.
        </p>

        <ul class="auth-highlights">
          <li v-for="item in highlights" :key="item.title">
            <span class="highlight-icon"><i :class="item.icon" aria-hidden="true"></i></span>
            <div>
              <strong>{{ item.title }}</strong>
              <span>{{ item.text }}</span>
            </div>
          </li>
        </ul>
      </div>

      <footer class="auth-brand-footer">
        <span>© {{ year }} ComercialHub</span>
        <span class="footer-dot">•</span>
        <span>Dados isolados por empresa</span>
      </footer>
    </aside>

    <main class="auth-main">
      <div class="auth-mobile-brand">
        <BrandLogo />
      </div>
      <div class="auth-panel">
        <slot />
      </div>
      <p class="auth-legal">Ambiente seguro · Conexão criptografada · Sessão protegida por JWT</p>
    </main>
  </div>
</template>

<style scoped>
.auth-page {
  min-height: 100vh;
  display: grid;
  grid-template-columns: minmax(0, 0.95fr) minmax(0, 1.05fr);
  background: var(--hub-bg);
}

.auth-brand {
  position: relative;
  overflow: hidden;
  display: flex;
  flex-direction: column;
  padding: 40px 48px 32px;
  color: #fff;
  background:
    radial-gradient(1200px 600px at -10% 110%, rgba(37, 99, 235, 0.55), transparent 60%),
    linear-gradient(155deg, #1e3a8a 0%, #172554 62%, #0f172a 130%);
}
.auth-brand-glow {
  position: absolute;
  border-radius: 999px;
  filter: blur(10px);
  pointer-events: none;
}
.auth-brand-glow--one {
  width: 380px;
  height: 380px;
  right: -160px;
  top: -140px;
  background: radial-gradient(circle, rgba(96, 165, 250, 0.34), transparent 68%);
}
.auth-brand-glow--two {
  width: 460px;
  height: 460px;
  left: -220px;
  bottom: -220px;
  background: radial-gradient(circle, rgba(59, 130, 246, 0.28), transparent 68%);
}
.auth-brand-top,
.auth-brand-body,
.auth-brand-footer {
  position: relative;
  z-index: 1;
}
.auth-brand-body {
  margin: auto 0;
  padding: 42px 0 36px;
  max-width: 500px;
}
.auth-eyebrow {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  font-size: 11.5px;
  font-weight: 600;
  letter-spacing: 0.09em;
  text-transform: uppercase;
  color: #bfdbfe;
  background: rgba(255, 255, 255, 0.08);
  border: 1px solid rgba(255, 255, 255, 0.14);
  border-radius: 999px;
  padding: 6px 12px;
}
.auth-brand-body h1 {
  margin: 22px 0 16px;
  font-size: clamp(30px, 3.2vw, 42px);
  line-height: 1.12;
  font-weight: 700;
  letter-spacing: -0.035em;
}
.auth-brand-body h1 em {
  font-style: normal;
  color: #93c5fd;
}
.auth-lead {
  margin: 0;
  color: rgba(219, 234, 254, 0.86);
  font-size: 15px;
  line-height: 1.65;
  max-width: 440px;
}
.auth-highlights {
  list-style: none;
  margin: 32px 0 0;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 18px;
}
.auth-highlights li {
  display: flex;
  gap: 13px;
  align-items: flex-start;
}
.highlight-icon {
  width: 38px;
  height: 38px;
  border-radius: 11px;
  flex: none;
  display: grid;
  place-items: center;
  background: rgba(255, 255, 255, 0.09);
  border: 1px solid rgba(255, 255, 255, 0.14);
  color: #bfdbfe;
  font-size: 15px;
}
.auth-highlights strong {
  display: block;
  font-size: 13.5px;
  font-weight: 600;
  color: #fff;
  margin-bottom: 2px;
}
.auth-highlights span {
  display: block;
  font-size: 12.5px;
  line-height: 1.5;
  color: rgba(219, 234, 254, 0.72);
}
.auth-brand-footer {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 12px;
  color: rgba(219, 234, 254, 0.6);
}
.footer-dot {
  opacity: 0.6;
}

.auth-main {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  padding: 36px 24px 26px;
  background:
    radial-gradient(900px 420px at 110% -10%, rgba(37, 99, 235, 0.07), transparent 65%), var(--hub-bg);
}
.auth-mobile-brand {
  display: none;
  width: 100%;
  max-width: 440px;
  margin-bottom: 22px;
}
.auth-panel {
  width: 100%;
  max-width: 440px;
}
.auth-legal {
  margin: 26px 0 0;
  font-size: 11.5px;
  color: var(--hub-muted);
  text-align: center;
}

@media (max-width: 1023px) {
  .auth-page {
    grid-template-columns: 1fr;
  }
  .auth-brand {
    display: none;
  }
  .auth-mobile-brand {
    display: block;
  }
  .auth-main {
    justify-content: flex-start;
    padding-top: 30px;
  }
}
</style>
