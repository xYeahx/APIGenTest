<script setup>
import { ref, watch, onMounted } from 'vue'
import { listUiStepResults } from '../api/ui'
import StatusTag from './StatusTag.vue'
import TableSkeleton from './TableSkeleton.vue'
import ErrorState from './ErrorState.vue'
import EmptyState from './EmptyState.vue'

// UI 执行的问题定位入口：按 seq 展示每步的动作、耗时、失败信息与截图
const props = defineProps({
  executionId: { type: Number, required: true },
  detailId: { type: Number, required: true },
})

const steps = ref([])
const loading = ref(false)
const loaded = ref(false)
const loadError = ref(false)

const stepTypeText = { navigate: '打开页面', input: '输入', click: '点击', wait: '等待', assert: '断言' }
const stepStatus = (s) => ({ 1: 'passed', 2: 'failed', 3: 'error' })[s] || 'pending'

function fmtDuration(ms) {
  if (ms == null) return '—'
  if (ms < 1000) return `${ms} ms`
  return `${(ms / 1000).toFixed(2)} s`
}

async function load() {
  loading.value = true
  loadError.value = false
  try {
    steps.value = await listUiStepResults(props.executionId, props.detailId)
    loaded.value = true
  } catch (e) {
    loadError.value = true
  } finally {
    loading.value = false
  }
}

onMounted(load)
watch(() => props.detailId, load)
</script>

<template>
  <div class="ui-timeline">
    <ErrorState
      v-if="loadError && !steps.length"
      description="步骤明细没能加载出来，重试一次即可"
      :retrying="loading"
      @retry="load"
    />
    <TableSkeleton v-else-if="!loaded" :rows="4" />
    <EmptyState
      v-else-if="!steps.length"
      icon="List"
      title="没有步骤明细"
      description="浏览器未能启动等异常场景不会产生步骤结果"
    />
    <el-timeline v-else v-loading="loading">
      <el-timeline-item
        v-for="step in steps"
        :key="step.id"
        :type="step.status === 1 ? 'success' : 'danger'"
        :hollow="step.status === 1"
        placement="top"
      >
        <div class="step-head">
          <span class="step-seq">{{ step.seq }}</span>
          <span class="step-name">{{ step.stepName || '未命名步骤' }}</span>
          <span class="step-type">{{ stepTypeText[step.stepType] || step.stepType }}</span>
          <StatusTag :status="stepStatus(step.status)" size="small" />
          <span class="step-duration tnum">{{ fmtDuration(step.durationMs) }}</span>
        </div>
        <div v-if="step.pageUrl" class="step-url">{{ step.pageUrl }}</div>
        <div v-if="step.errorMessage" class="step-error">{{ step.errorMessage }}</div>
        <el-image
          v-if="step.screenshotPath"
          class="step-shot"
          :src="step.screenshotPath"
          :preview-src-list="[step.screenshotPath]"
          :initial-index="0"
          fit="contain"
          preview-teleported
        />
      </el-timeline-item>
    </el-timeline>
  </div>
</template>

<style scoped>
.ui-timeline :deep(.el-timeline-item__content) {
  color: var(--text-2);
}

.step-head {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
}

.step-seq {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-width: 20px;
  height: 20px;
  padding: 0 5px;
  border-radius: var(--r-pill);
  background: var(--surface-2);
  color: var(--text-2);
  font-size: 12px;
  font-variant-numeric: tabular-nums;
}

.step-name {
  font-size: 13px;
  font-weight: 600;
  color: var(--text-1);
}

.step-type {
  padding: 0 8px;
  border: 1px solid var(--border);
  border-radius: var(--r-pill);
  background: var(--surface-2);
  color: var(--text-2);
  font-size: 12px;
  line-height: 20px;
}

.step-duration {
  margin-left: auto;
  font-size: 12px;
  color: var(--text-3);
}

.step-url {
  margin-top: 4px;
  color: var(--text-3);
  font-size: 12px;
  word-break: break-all;
}

.step-error {
  margin-top: 6px;
  padding: 8px 10px;
  border: 1px solid var(--danger-line);
  border-radius: var(--r-ctl);
  background: var(--danger-bg);
  color: var(--danger-text);
  font-size: 12px;
  line-height: 1.6;
  word-break: break-all;
}

.step-shot {
  display: block;
  width: 220px;
  height: 132px;
  margin-top: 8px;
  border: 1px solid var(--border);
  border-radius: var(--r-ctl);
  cursor: zoom-in;
}
</style>
