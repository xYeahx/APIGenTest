<script setup>
import { computed } from 'vue'
import { roleLabel, roleTone } from '../utils/role'

const props = defineProps({
  role: { type: Number, default: 0 },
  size: { type: String, default: 'small' },
})

const tone = computed(() => roleTone(props.role))
</script>

<template>
  <el-tag
    class="role-tag"
    :class="`role-tag--${tone}`"
    :size="size"
    effect="plain"
    disable-transitions
  >
    {{ roleLabel(role) }}
  </el-tag>
</template>

<style scoped>
/* 覆盖的是组件库自己的标签变量，不动 type，避免和「状态」标签的 type 语义打架。
   前面带上 .el-tag 是为了压过组件库默认 type（primary）那条规则，
   不依赖样式注入的先后顺序 */
.el-tag.role-tag--super {
  --el-tag-text-color: var(--danger-text);
  --el-tag-border-color: var(--danger-line);
}

.el-tag.role-tag--admin {
  --el-tag-text-color: var(--brand-600);
  --el-tag-border-color: var(--brand-200);
}

.el-tag.role-tag--member {
  --el-tag-text-color: var(--text-1);
  --el-tag-border-color: var(--border-strong);
}
</style>
