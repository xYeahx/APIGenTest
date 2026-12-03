<script setup>
import { computed } from 'vue'

// 全站唯一的状态字典：状态只用「色 + 形 + 文案」三重编码，不做例外
const STATUS = {
  passed: { label: '通过', type: 'success' },
  failed: { label: '失败', type: 'danger' },
  error: { label: '异常', type: 'danger' },
  // 进行中用品牌蓝而不是警示橙：它只是「还没跑完」，不是需要处理的问题
  running: { label: '执行中', type: 'primary' },
  // 已完成用中性灰：列表里「跑完了」不需要吸引注意力，好坏由通过率那一列说
  finished: { label: '已完成', type: 'info' },
  pending: { label: '未执行', type: 'info' },
  skipped: { label: '已跳过', type: 'info' },
  never: { label: '从未执行', type: 'info' },
  allPassed: { label: '全部通过', type: 'success' },
  hasFailed: { label: '有失败', type: 'danger' },
}

const props = defineProps({
  status: { type: String, required: true },
  // 覆盖默认文案（例如「有失败」改成「3 个失败」）
  label: { type: String, default: '' },
  dot: { type: Boolean, default: true },
  size: { type: String, default: 'default' },
})

const meta = computed(() => STATUS[props.status] || { label: props.status, type: 'info' })
</script>

<template>
  <el-tag class="status-tag" :type="meta.type" :size="size" effect="plain" disable-transitions>
    <span v-if="dot" class="status-dot" />
    {{ label || meta.label }}
  </el-tag>
</template>

<style scoped>
.status-tag {
  display: inline-flex;
  align-items: center;
  gap: 5px;
}

.status-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: currentColor;
  flex-shrink: 0;
}
</style>
