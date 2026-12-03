<script setup>
import { computed } from 'vue'
import { scenarioLabel, scenarioTone } from '../utils/scenario'

const props = defineProps({
  scenario: { type: String, default: '' },
})

const label = computed(() => scenarioLabel(props.scenario))
const tone = computed(() => scenarioTone(props.scenario))
</script>

<template>
  <span class="scenario-tag" :class="`tone-${tone}`">{{ label }}</span>
</template>

<style scoped>
.scenario-tag {
  display: inline-flex;
  align-items: center;
  padding: 0 8px;
  border: 1px solid transparent;
  border-radius: var(--r-pill);
  font-size: 12px;
  line-height: 20px;
  white-space: nowrap;
}

/* 基线用例不抢注意力：表格里要扫的是那些被特殊标记的行 */
.tone-plain {
  border-color: var(--border);
  background: var(--surface-2);
  color: var(--text-2);
}

.tone-soft {
  border-color: var(--violet-line);
  background: var(--violet-bg);
  color: var(--violet-text);
}

.tone-strong {
  border-color: var(--violet);
  background: var(--violet);
  color: var(--on-solid);
}
</style>
