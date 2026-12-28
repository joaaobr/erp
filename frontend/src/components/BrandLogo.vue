<script setup>
defineProps({
  light: { type: Boolean, default: false },
  compact: { type: Boolean, default: false },
})
</script>

<template>
  <div class="brand" :class="{ 'brand--light': light, 'brand--compact': compact }" aria-label="ComercialHub">
    <span class="brand-mark" aria-hidden="true">
      <svg
        viewBox="0 0 24 24"
        width="18"
        height="18"
        fill="none"
        stroke="currentColor"
        stroke-width="2.4"
        stroke-linecap="round"
      >
        <path d="M6 5v14M18 5v14M6 12h12" />
      </svg>
    </span>
    <span class="brand-name">Comercial<span>Hub</span></span>
  </div>
</template>

<style scoped>
.brand {
  display: inline-flex;
  align-items: center;
  gap: 10px;
  color: var(--hub-blue-900);
  font-weight: 700;
  letter-spacing: -0.02em;
  font-size: 19px;
  line-height: 1;
  white-space: nowrap;
}
.brand-mark {
  width: 34px;
  height: 34px;
  border-radius: 10px;
  display: grid;
  place-items: center;
  background: linear-gradient(135deg, #2563eb 0%, #1e3a8a 100%);
  color: #fff;
  box-shadow: 0 6px 14px -6px rgba(37, 99, 235, 0.65);
  flex: none;
}
.brand-name span {
  color: var(--hub-blue-600);
}
.brand--light {
  color: #fff;
}
.brand--light .brand-mark {
  background: rgba(255, 255, 255, 0.14);
  box-shadow: inset 0 0 0 1px rgba(255, 255, 255, 0.22);
}
.brand--light .brand-name span {
  color: #93c5fd;
}
.brand--compact {
  font-size: 17px;
}
</style>
