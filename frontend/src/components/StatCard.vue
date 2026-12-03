<script setup>
import { computed } from 'vue'

const props = defineProps({
  label: { type: String, default: '' },
  value: { type: [String, Number], default: '—' },
  unit: { type: String, default: '' },
  hint: { type: String, default: '' },
  icon: { type: String, default: 'DataLine' },
  // 图标底色语义：brand / success / warning / danger / violet / info
  tone: { type: String, default: 'brand' },
  // 环比：正数向上、负数向下，null 表示无环比数据
  delta: { type: Number, default: null },
  deltaUnit: { type: String, default: '%' },
  // 迷你趋势线数据（可省略）
  spark: { type: Array, default: () => [] },
})

const hasDelta = computed(() => typeof props.delta === 'number' && !Number.isNaN(props.delta))
const deltaText = computed(() => `${Math.abs(props.delta).toFixed(1)}${props.deltaUnit}`)

// 把任意数值序列映射到 72x22 的迷你折线上
const sparkPoints = computed(() => {
  const data = props.spark
  if (!Array.isArray(data) || data.length < 2) return ''
  const width = 72
  const height = 22
  const pad = 3
  const min = Math.min(...data)
  const max = Math.max(...data)
  const span = max - min || 1
  return data
    .map((v, i) => {
      const x = (i / (data.length - 1)) * width
      const y = height - pad - ((v - min) / span) * (height - pad * 2)
      return `${x.toFixed(1)},${y.toFixed(1)}`
    })
    .join(' ')
})
</script>

<template>
  <div class="stat-card">
    <div class="stat-top">
      <span class="stat-label">{{ label }}</span>
      <span class="stat-icon" :class="`tone-${tone}`">
        <el-icon :size="16"><component :is="icon" /></el-icon>
      </span>
    </div>

    <div class="stat-value">
      {{ value }}<small v-if="unit">{{ unit }}</small>
    </div>

    <div class="stat-foot">
      <span v-if="hasDelta" class="stat-chip" :class="delta >= 0 ? 'up' : 'down'">
        {{ delta >= 0 ? '▲' : '▼' }} {{ deltaText }}
      </span>
      <span v-else class="stat-hint">{{ hint }}</span>
      <svg v-if="sparkPoints" class="stat-spark" width="72" height="22" viewBox="0 0 72 22" aria-hidden="true">
        <polyline
          :points="sparkPoints"
          fill="none"
          stroke="currentColor"
          stroke-width="1.6"
          stroke-linejoin="round"
          stroke-linecap="round"
        />
      </svg>
    </div>
  </div>
</template>

<style scoped>
.stat-card {
  padding: 15px 16px;
  border: 1px solid var(--border);
  border-radius: var(--r-card);
  background: var(--surface);
  box-shadow: var(--shadow-sm);
  transition: box-shadow var(--dur) var(--ease), border-color var(--dur) var(--ease);
}

.stat-card:hover {
  border-color: var(--border-strong);
  box-shadow: var(--shadow-md);
}

.stat-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--sp-2);
}

.stat-label {
  font-size: 12px;
  color: var(--text-2);
}

.stat-icon {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 30px;
  height: 30px;
  border-radius: var(--r-ctl);
  flex-shrink: 0;
}

.tone-brand {
  background: var(--brand-50);
  color: var(--brand-600);
}

.tone-success {
  background: var(--success-bg);
  color: var(--success);
}

.tone-warning {
  background: var(--warning-bg);
  color: var(--warning);
}

.tone-danger {
  background: var(--danger-bg);
  color: var(--danger);
}

.tone-violet {
  background: var(--violet-bg);
  color: var(--violet);
}

.tone-info {
  background: var(--info-bg);
  color: var(--info);
}

.stat-value {
  margin-top: 12px;
  font-size: 26px;
  font-weight: 600;
  line-height: 1.1;
  letter-spacing: -0.02em;
  color: var(--text-1);
  font-variant-numeric: tabular-nums;
}

.stat-value small {
  margin-left: 3px;
  font-size: 12px;
  font-weight: 500;
  letter-spacing: 0;
  color: var(--text-3);
}

.stat-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--sp-2);
  margin-top: 10px;
  min-height: 22px;
}

.stat-chip {
  display: inline-flex;
  align-items: center;
  gap: 3px;
  padding: 1px 7px;
  border-radius: var(--r-pill);
  font-size: 12px;
  font-weight: 500;
  font-variant-numeric: tabular-nums;
}

.stat-chip.up {
  background: var(--success-bg);
  color: var(--success-text);
}

.stat-chip.down {
  background: var(--danger-bg);
  color: var(--danger-text);
}

.stat-hint {
  font-size: 12px;
  color: var(--text-3);
}

.stat-spark {
  flex-shrink: 0;
  color: var(--brand-500);
}
</style>
