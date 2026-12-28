<script setup>
import { onBeforeUnmount, onMounted, ref, watch } from 'vue'
import Chart from 'chart.js/auto'

const props = defineProps({
  type: { type: String, default: 'bar' },
  data: { type: Object, required: true },
  options: { type: Object, default: () => ({}) },
  ariaLabel: { type: String, default: '' },
  height: { type: String, default: '260px' },
})

const canvas = ref(null)
let chart = null

function render() {
  if (chart) {
    chart.destroy()
    chart = null
  }
  if (!canvas.value || !props.data) return
  chart = new Chart(canvas.value, {
    type: props.type,
    data: props.data,
    options: {
      responsive: true,
      maintainAspectRatio: false,
      ...props.options,
    },
  })
}

onMounted(render)
watch(() => props.data, render, { deep: true })
onBeforeUnmount(() => {
  if (chart) {
    chart.destroy()
    chart = null
  }
})
</script>

<template>
  <div class="chart-canvas" :style="{ height }">
    <canvas ref="canvas" role="img" :aria-label="ariaLabel"></canvas>
  </div>
</template>

<style scoped>
.chart-canvas {
  position: relative;
  width: 100%;
  min-width: 0;
}
</style>
