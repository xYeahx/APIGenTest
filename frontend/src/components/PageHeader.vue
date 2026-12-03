<script setup>
defineProps({
  title: { type: String, default: '' },
  description: { type: String, default: '' },
  showBack: { type: Boolean, default: false },
})

const emit = defineEmits(['back'])
</script>

<template>
  <div class="page-header">
    <div class="ph-main">
      <div class="ph-title-row">
        <button v-if="showBack" class="ph-back" type="button" title="返回" @click="emit('back')">
          <el-icon><ArrowLeft /></el-icon>
        </button>
        <h2 class="ph-title">{{ title }}</h2>
        <slot name="meta" />
      </div>
      <p v-if="description" class="ph-desc">{{ description }}</p>
    </div>
    <div v-if="$slots.actions" class="ph-actions">
      <slot name="actions" />
    </div>
  </div>
</template>

<style scoped>
.page-header {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: var(--sp-4);
  margin-bottom: var(--sp-4);
}

.ph-main {
  min-width: 0;
}

.ph-title-row {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: var(--sp-2);
}

.ph-back {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 26px;
  height: 26px;
  border: 1px solid var(--border);
  border-radius: var(--r-ctl);
  background: var(--surface);
  color: var(--text-2);
  cursor: pointer;
  transition: border-color var(--dur) var(--ease), color var(--dur) var(--ease),
    background var(--dur) var(--ease);
}

.ph-back:hover {
  border-color: var(--brand-500);
  background: var(--brand-50);
  color: var(--brand-600);
}

.ph-title {
  margin: 0;
  font-size: 18px;
  font-weight: 600;
  letter-spacing: -0.01em;
  color: var(--text-1);
}

.ph-desc {
  margin: var(--sp-2) 0 0;
  font-size: 12px;
  color: var(--text-3);
}

.ph-actions {
  display: flex;
  flex-shrink: 0;
  align-items: center;
  gap: var(--sp-2);
}
</style>
