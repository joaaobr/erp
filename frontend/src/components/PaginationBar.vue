<script setup>
import { computed } from 'vue'
import Select from 'primevue/select'
import { formatNumber } from '@/utils/format'

const props = defineProps({
  page: { type: Number, default: 0 },
  size: { type: Number, default: 20 },
  totalElements: { type: Number, default: 0 },
  totalPages: { type: Number, default: 0 },
  first: { type: Boolean, default: true },
  last: { type: Boolean, default: true },
  loading: { type: Boolean, default: false },
  sizeOptions: {
    type: Array,
    default: () => [
      { label: '10 por página', value: 10 },
      { label: '20 por página', value: 20 },
      { label: '50 por página', value: 50 },
    ],
  },
})
const emit = defineEmits(['update:page', 'update:size'])

const pageNumbers = computed(() => {
  const total = props.totalPages || 0
  if (total <= 1) return []
  const start = Math.max(0, Math.min(props.page - 2, total - 5))
  const end = Math.min(total - 1, start + 4)
  const numbers = []
  for (let index = start; index <= end; index += 1) numbers.push(index)
  return numbers
})

const rangeLabel = computed(() => {
  if (!props.totalElements) return 'Nenhum registro'
  const from = props.page * props.size + 1
  const to = Math.min(props.totalElements, from + props.size - 1)
  return `Mostrando ${formatNumber(from)}–${formatNumber(to)} de ${formatNumber(props.totalElements)}`
})

function goTo(target) {
  if (props.loading || target < 0 || target >= props.totalPages || target === props.page) return
  emit('update:page', target)
}
</script>

<template>
  <div v-if="totalElements > 0" class="pagination">
    <span class="pagination-info">{{ rangeLabel }}</span>
    <div class="pagination-controls">
      <Select
        :model-value="size"
        :options="sizeOptions"
        option-label="label"
        option-value="value"
        :disabled="loading"
        aria-label="Itens por página"
        class="size-select"
        @update:model-value="emit('update:size', $event)"
      />
      <nav class="pager" aria-label="Paginação">
        <button
          type="button"
          class="pager-btn"
          :disabled="first || loading"
          aria-label="Página anterior"
          @click="goTo(page - 1)"
        >
          <i class="pi pi-angle-left" aria-hidden="true"></i>
        </button>
        <button
          v-for="number in pageNumbers"
          :key="number"
          type="button"
          class="pager-btn"
          :class="{ 'is-active': number === page }"
          :aria-current="number === page ? 'page' : undefined"
          @click="goTo(number)"
        >
          {{ number + 1 }}
        </button>
        <button
          type="button"
          class="pager-btn"
          :disabled="last || loading"
          aria-label="Próxima página"
          @click="goTo(page + 1)"
        >
          <i class="pi pi-angle-right" aria-hidden="true"></i>
        </button>
      </nav>
    </div>
  </div>
</template>
