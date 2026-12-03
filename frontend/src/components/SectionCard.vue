<script setup>
defineProps({
  title: { type: String, default: '' },
  description: { type: String, default: '' },
  // 无内边距：内容自带 padding 时使用（例如整块表格、列表）
  flush: { type: Boolean, default: false },
})
</script>

<template>
  <section class="section-card">
    <header v-if="title || $slots.actions" class="section-head">
      <div class="section-head-text">
        <h3 v-if="title" class="section-title">{{ title }}</h3>
        <p v-if="description" class="section-desc">{{ description }}</p>
      </div>
      <div v-if="$slots.actions" class="section-actions">
        <slot name="actions" />
      </div>
    </header>
    <div class="section-body" :class="{ flush }">
      <slot />
    </div>
  </section>
</template>

<style scoped>
.section-card {
  display: flex;
  flex-direction: column;
  border: 1px solid var(--border);
  border-radius: var(--r-card);
  background: var(--surface);
  box-shadow: var(--shadow-sm);
  overflow: hidden;
}

.section-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--sp-3);
  padding: 13px 16px;
  border-bottom: 1px solid var(--border);
}

.section-head-text {
  min-width: 0;
}

.section-title {
  margin: 0;
  font-size: 14px;
  font-weight: 600;
  letter-spacing: -0.005em;
  color: var(--text-1);
}

.section-desc {
  margin: 2px 0 0;
  font-size: 12px;
  color: var(--text-3);
}

.section-actions {
  display: flex;
  flex-shrink: 0;
  align-items: center;
  gap: var(--sp-2);
}

.section-body {
  flex: 1;
  min-height: 0;
  padding: 16px;
}

.section-body.flush {
  padding: 0;
}
</style>
