<script setup>
// 页面级加载失败：说清是哪一块没加载出来，并给一个重试入口。
// 只用于「这一块整体没数据」，局部失败仍由接口层的消息提示兜底。
defineProps({
  title: { type: String, default: '加载失败' },
  description: { type: String, default: '网络或服务异常，稍后重试即可' },
  retrying: { type: Boolean, default: false },
})

defineEmits(['retry'])
</script>

<template>
  <div class="error-state">
    <div class="error-icon">
      <el-icon :size="20"><WarningFilled /></el-icon>
    </div>
    <div class="error-title">{{ title }}</div>
    <p class="error-desc">{{ description }}</p>
    <el-button class="error-action" size="small" :loading="retrying" @click="$emit('retry')">
      重试
    </el-button>
  </div>
</template>

<style scoped>
.error-state {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  padding: var(--sp-8) var(--sp-4);
  text-align: center;
  /* 同 EmptyState：避免继承容器（如表格单元格）的超大行高 */
  line-height: 1.5;
}

.error-icon {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 44px;
  height: 44px;
  border-radius: var(--r-card);
  background: var(--danger-bg);
  color: var(--danger);
}

.error-title {
  margin-top: var(--sp-3);
  font-size: 13px;
  font-weight: 500;
  color: var(--text-2);
}

.error-desc {
  max-width: 320px;
  margin: 6px 0 0;
  font-size: 12px;
  color: var(--text-3);
}

.error-action {
  margin-top: var(--sp-4);
}
</style>
