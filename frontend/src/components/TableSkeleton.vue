<script setup>
// 表格首屏骨架：先占住「这里是一张表」的形状，
// 避免加载时页面塌成一片空白、数据回来后再整体跳一下。
defineProps({
  rows: { type: Number, default: 6 },
})
</script>

<template>
  <el-skeleton class="table-skeleton" animated>
    <template #template>
      <div class="ts-row ts-row--head">
        <el-skeleton-item variant="text" class="ts-cell ts-cell--sm" />
        <el-skeleton-item variant="text" class="ts-cell ts-cell--lg" />
        <el-skeleton-item variant="text" class="ts-cell ts-cell--md" />
        <el-skeleton-item variant="text" class="ts-cell ts-cell--sm" />
      </div>
      <div v-for="r in rows" :key="r" class="ts-row">
        <el-skeleton-item variant="text" class="ts-cell ts-cell--sm" />
        <el-skeleton-item variant="text" class="ts-cell ts-cell--lg" />
        <el-skeleton-item variant="text" class="ts-cell ts-cell--md" />
        <el-skeleton-item variant="text" class="ts-cell ts-cell--sm" />
      </div>
    </template>
  </el-skeleton>
</template>

<style scoped>
.table-skeleton {
  padding: var(--sp-2) 0;
}

.ts-row {
  display: flex;
  align-items: center;
  gap: var(--sp-4);
  height: 44px;
  padding: 0 var(--sp-2);
  border-bottom: 1px solid var(--border);
}

.ts-row--head {
  height: 40px;
  background: var(--surface-2);
}

.ts-cell {
  height: 12px;
}

.ts-cell--lg {
  flex: 1 1 auto;
}

.ts-cell--md {
  flex: 0 0 18%;
}

.ts-cell--sm {
  flex: 0 0 9%;
}
</style>
