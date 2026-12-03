<script setup>
import { computed } from 'vue'
import StatusTag from './StatusTag.vue'
import { passRateColor } from '../utils/metrics'
import { formatDateTime } from '../utils/datetime'

// 一次执行的统一摘要：左边通过率圆环，右边状态与计数
// 执行明细页与测试报告页共用，保证同一份数据在两处的读法完全一致。
const props = defineProps({
  status: { type: Number, default: null },
  totalCases: { type: Number, default: 0 },
  passed: { type: Number, default: 0 },
  failed: { type: Number, default: 0 },
  passRate: { type: Number, default: null },
  durationMs: { type: Number, default: null },
  detailCount: { type: Number, default: null },
  startedAt: { type: String, default: '' },
  finishedAt: { type: String, default: '' },
  triggerType: { type: Number, default: null },
  showMeta: { type: Boolean, default: true },
})

const TRIGGER = { 1: '手动', 2: '定时', 3: 'CI' }

const rate = computed(() => (props.passRate == null ? null : Number(props.passRate)))
const rateText = computed(() => (rate.value == null ? '—' : `${rate.value.toFixed(1)}%`))

const ringColor = computed(() => passRateColor(rate.value))

const ringStyle = computed(() => {
  const pct = rate.value == null ? 0 : Math.max(0, Math.min(100, rate.value))
  return { background: `conic-gradient(${ringColor.value} 0 ${pct}%, var(--surface-2) ${pct}% 100%)` }
})

const statusKey = computed(() => {
  if (props.status === 0) return 'running'
  if (props.status == null) return ''
  return props.failed > 0 ? 'hasFailed' : 'allPassed'
})

function fmtDuration(ms) {
  if (ms == null) return '—'
  if (ms < 1000) return `${ms} ms`
  return `${(ms / 1000).toFixed(2)} s`
}

const metaText = computed(() => {
  if (!props.showMeta) return ''
  const parts = []
  if (props.triggerType != null) parts.push(`触发方式 ${TRIGGER[props.triggerType] || '未知'}`)
  if (props.startedAt) parts.push(`开始于 ${formatDateTime(props.startedAt)}`)
  if (props.finishedAt) parts.push(`结束于 ${formatDateTime(props.finishedAt)}`)
  return parts.join(' · ')
})

const counters = computed(() => {
  const list = [
    { label: '用例总数', value: props.totalCases, tone: '' },
    { label: '通过', value: props.passed, tone: 'pass' },
    { label: '失败 / 异常', value: props.failed, tone: props.failed > 0 ? 'fail' : '' },
    { label: '耗时', value: fmtDuration(props.durationMs), tone: '' },
  ]
  if (props.detailCount != null) {
    list.push({ label: '已完成', value: `${props.detailCount} / ${props.totalCases}`, tone: '' })
  }
  return list
})
</script>

<template>
  <section class="result-summary">
    <div class="rs-ring" :style="ringStyle">
      <span class="rs-rate">{{ rateText }}</span>
      <em class="rs-rate-label">通过率</em>
    </div>

    <div class="rs-body">
      <div class="rs-head">
        <StatusTag v-if="statusKey" :status="statusKey" />
        <span v-if="metaText" class="rs-meta">{{ metaText }}</span>
      </div>
      <div class="rs-counters">
        <div v-for="c in counters" :key="c.label" class="rs-counter">
          <span class="rs-counter-label">{{ c.label }}</span>
          <b class="rs-counter-value tnum" :class="c.tone">{{ c.value }}</b>
        </div>
      </div>
    </div>
  </section>
</template>

<style scoped>
.result-summary {
  display: flex;
  align-items: center;
  gap: var(--sp-5);
  padding: var(--sp-4);
  border: 1px solid var(--border);
  border-radius: var(--r-card);
  background: var(--surface);
  box-shadow: var(--shadow-sm);
}

.rs-ring {
  position: relative;
  flex-shrink: 0;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  width: 92px;
  height: 92px;
  border-radius: 50%;
}

.rs-ring::after {
  content: '';
  position: absolute;
  inset: 9px;
  border-radius: 50%;
  background: var(--surface);
}

.rs-rate {
  position: relative;
  font-size: 19px;
  font-weight: 600;
  letter-spacing: -0.02em;
  color: var(--text-1);
  font-variant-numeric: tabular-nums;
}

.rs-rate-label {
  position: relative;
  margin-top: 1px;
  font-size: 11px;
  font-style: normal;
  color: var(--text-3);
}

.rs-body {
  flex: 1;
  min-width: 0;
}

.rs-head {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: var(--sp-3);
}

.rs-meta {
  font-size: 12px;
  color: var(--text-3);
  font-variant-numeric: tabular-nums;
}

.rs-counters {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(96px, 1fr));
  gap: var(--sp-4);
  margin-top: var(--sp-4);
  padding-top: var(--sp-3);
  border-top: 1px solid var(--border);
}

.rs-counter {
  display: flex;
  flex-direction: column;
  gap: 3px;
  min-width: 0;
}

.rs-counter-label {
  font-size: 12px;
  color: var(--text-2);
}

.rs-counter-value {
  font-size: 20px;
  font-weight: 600;
  letter-spacing: -0.01em;
  color: var(--text-1);
}

.rs-counter-value.pass {
  color: var(--success);
}

.rs-counter-value.fail {
  color: var(--danger);
}
</style>
