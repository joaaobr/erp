<script setup>
import { computed, ref, watch } from 'vue'
import { daysAgoDateInputValue, monthStartDateInputValue, toDateInputValue } from '@/utils/format'

const props = defineProps({
  from: { type: String, required: true },
  to: { type: String, required: true },
  loading: { type: Boolean, default: false },
})
const emit = defineEmits(['apply'])

const localFrom = ref(props.from)
const localTo = ref(props.to)
const error = ref('')

watch(
  () => [props.from, props.to],
  ([from, to]) => {
    localFrom.value = from
    localTo.value = to
    error.value = ''
  },
)

const presets = [
  { key: 'today', label: 'Hoje' },
  { key: '7d', label: '7 dias' },
  { key: '30d', label: '30 dias' },
  { key: 'month', label: 'Este mês' },
]

function presetRange(key) {
  const today = toDateInputValue()
  if (key === 'today') return { from: today, to: today }
  if (key === '7d') return { from: daysAgoDateInputValue(6), to: today }
  if (key === '30d') return { from: daysAgoDateInputValue(29), to: today }
  return { from: monthStartDateInputValue(), to: today }
}

const activePreset = computed(() => {
  const key = presets.find((preset) => {
    const range = presetRange(preset.key)
    return range.from === props.from && range.to === props.to
  })
  return key ? key.key : ''
})

function applyRange(from, to) {
  error.value = ''
  if (!from || !to) {
    error.value = 'Informe as duas datas do período.'
    return
  }
  if (from > to) {
    error.value = 'A data inicial deve ser anterior ou igual à final.'
    return
  }
  emit('apply', { from, to })
}

function applyPreset(key) {
  if (props.loading) return
  const range = presetRange(key)
  localFrom.value = range.from
  localTo.value = range.to
  applyRange(range.from, range.to)
}

function applyCustom() {
  if (props.loading) return
  applyRange(localFrom.value, localTo.value)
}
</script>

<template>
  <div class="period-filter">
    <div class="period-presets" role="group" aria-label="Períodos rápidos">
      <button
        v-for="preset in presets"
        :key="preset.key"
        type="button"
        class="preset-btn"
        :class="{ 'is-active': activePreset === preset.key }"
        :disabled="loading"
        @click="applyPreset(preset.key)"
      >
        {{ preset.label }}
      </button>
    </div>
    <div class="period-dates">
      <label class="period-field">
        <span>De</span>
        <input
          v-model="localFrom"
          type="date"
          class="native-date"
          :max="localTo || undefined"
          :disabled="loading"
          aria-label="Data inicial"
          @change="applyCustom"
        />
      </label>
      <label class="period-field">
        <span>Até</span>
        <input
          v-model="localTo"
          type="date"
          class="native-date"
          :min="localFrom || undefined"
          :disabled="loading"
          aria-label="Data final"
          @change="applyCustom"
        />
      </label>
    </div>
    <span v-if="error" class="field-error period-error" role="alert">{{ error }}</span>
  </div>
</template>

<style scoped>
.period-filter {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
}
.period-presets {
  display: inline-flex;
  padding: 3px;
  gap: 2px;
  background: #f1f5f9;
  border: 1px solid var(--hub-border);
  border-radius: 10px;
}
.preset-btn {
  border: none;
  background: transparent;
  color: var(--hub-muted);
  font-family: inherit;
  font-size: 12px;
  font-weight: 600;
  padding: 6px 10px;
  border-radius: 8px;
  cursor: pointer;
  white-space: nowrap;
  transition:
    background 0.15s ease,
    color 0.15s ease,
    box-shadow 0.15s ease;
}
.preset-btn:hover:not(:disabled):not(.is-active) {
  color: var(--hub-text);
  background: rgba(255, 255, 255, 0.7);
}
.preset-btn.is-active {
  background: #fff;
  color: var(--hub-blue-600);
  box-shadow: 0 1px 2px rgba(15, 23, 42, 0.08);
}
.preset-btn:disabled {
  opacity: 0.6;
  cursor: wait;
}
.period-dates {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}
.period-field {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 12px;
  font-weight: 500;
  color: var(--hub-muted);
}
.period-error {
  flex-basis: 100%;
}
@media (max-width: 640px) {
  .period-filter {
    width: 100%;
  }
  .period-presets {
    width: 100%;
    justify-content: space-between;
  }
  .preset-btn {
    flex: 1;
  }
  .period-dates {
    width: 100%;
  }
  .period-field {
    flex: 1;
  }
  .native-date {
    width: 100%;
  }
}
</style>
