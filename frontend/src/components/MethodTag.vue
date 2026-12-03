<script setup>
import { computed } from 'vue'

// 方法色在全系统统一复用：GET 绿 / POST 蓝 / PUT 橙 / PATCH 紫 / DELETE 红
const METHOD_TONE = {
  GET: 'get',
  POST: 'post',
  PUT: 'put',
  PATCH: 'patch',
  DELETE: 'delete',
  HEAD: 'other',
  OPTIONS: 'other',
}

const props = defineProps({
  method: { type: String, default: '' },
})

const tone = computed(() => METHOD_TONE[String(props.method).toUpperCase()] || 'other')
</script>

<template>
  <span class="method-tag" :class="`method-${tone}`">{{ String(method).toUpperCase() }}</span>
</template>

<style scoped>
.method-tag {
  display: inline-block;
  padding: 2px 7px;
  border: 1px solid transparent;
  border-radius: 6px;
  font-family: var(--font-mono);
  font-size: 11px;
  font-weight: 700;
  letter-spacing: 0.03em;
  line-height: 1.4;
}

.method-get {
  border-color: var(--success-line);
  background: var(--success-bg);
  color: var(--success-text);
}

.method-post {
  border-color: var(--brand-100);
  background: var(--brand-50);
  color: var(--brand-700);
}

.method-put {
  border-color: var(--warning-line);
  background: var(--warning-bg);
  color: var(--warning-text);
}

.method-patch {
  border-color: var(--violet-line);
  background: var(--violet-bg);
  color: var(--violet-text);
}

.method-delete {
  border-color: var(--danger-line);
  background: var(--danger-bg);
  color: var(--danger-text);
}

.method-other {
  border-color: var(--info-line);
  background: var(--info-bg);
  color: var(--info-text);
}
</style>
