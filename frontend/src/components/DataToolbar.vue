<script setup>
defineProps({
  // 自带内边距：贴边使用（内容区无 padding）时开启
  padded: { type: Boolean, default: false },
  // 底部 1px 分隔线：紧贴表格上方时开启
  bordered: { type: Boolean, default: false },
})
</script>

<template>
  <div class="data-toolbar" :class="{ padded, bordered }">
    <div class="toolbar-left">
      <slot name="left" />
      <slot />
    </div>
    <div class="toolbar-right">
      <slot name="right" />
    </div>
  </div>
</template>

<style scoped>
.data-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: var(--sp-2);
}

.data-toolbar.padded {
  padding: 12px 16px;
}

.data-toolbar.bordered {
  border-bottom: 1px solid var(--border);
}

.toolbar-left,
.toolbar-right {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: var(--sp-2);
}

.toolbar-left {
  min-width: 0;
}
</style>
