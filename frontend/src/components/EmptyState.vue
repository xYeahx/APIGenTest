<script setup>
defineProps({
  icon: { type: String, default: 'Files' },
  title: { type: String, default: '暂无数据' },
  description: { type: String, default: '' },
})
</script>

<template>
  <div class="empty-state">
    <div class="empty-icon">
      <el-icon :size="20"><component :is="icon" /></el-icon>
    </div>
    <div class="empty-title">{{ title }}</div>
    <p v-if="description" class="empty-desc">{{ description }}</p>
    <div v-if="$slots.default" class="empty-actions">
      <slot />
    </div>
  </div>
</template>

<style scoped>
.empty-state {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  padding: var(--sp-8) var(--sp-4);
  text-align: center;
  /* 放在 el-table 的 empty 插槽里时会继承表格的 60px 行高，把标题撑成一行半个屏 */
  line-height: 1.5;
}

.empty-icon {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 44px;
  height: 44px;
  border-radius: var(--r-card);
  background: var(--surface-2);
  color: var(--text-3);
}

.empty-title {
  margin-top: var(--sp-3);
  font-size: 13px;
  font-weight: 500;
  color: var(--text-2);
}

.empty-desc {
  max-width: 320px;
  margin: 6px 0 0;
  font-size: 12px;
  color: var(--text-3);
}

.empty-actions {
  display: flex;
  align-items: center;
  gap: var(--sp-2);
  margin-top: var(--sp-4);
}
</style>
