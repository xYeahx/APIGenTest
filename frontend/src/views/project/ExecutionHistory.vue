<script setup>
import { ref, watch, onMounted, onBeforeUnmount } from 'vue'
import { listExecutions } from '../../api/execution'
import ExecutionResultView from '../../components/ExecutionResultView.vue'
import StatusTag from '../../components/StatusTag.vue'
import EmptyState from '../../components/EmptyState.vue'
import TableSkeleton from '../../components/TableSkeleton.vue'
import ErrorState from '../../components/ErrorState.vue'
import { passRateColor } from '../../utils/metrics'
import { formatDateTime } from '../../utils/datetime'

const props = defineProps({
  projectId: { type: Number, required: true },
  refreshKey: { type: Number, default: 0 },
  readonly: { type: Boolean, default: false },
  // 从通知跳转进来时带上的执行记录 ID：定位到它所在页并高亮该行
  focusExecutionId: { type: Number, default: null },
})

const rows = ref([])
const total = ref(0)
const loading = ref(false)
// 首屏骨架与「有数据时刷新」分开：刷新保留旧表格，不再闪白
const loaded = ref(false)
const loadError = ref(false)
// execType：null 全部 / 1 接口 / 2 UI
const query = ref({ page: 1, size: 10, execType: null })
const viewVisible = ref(false)
const viewExecutionId = ref(null)
// focusId 是"一次性定位"参数，定位完成后立即清空，避免轮询/翻页时被反复拽回
const focusId = ref(props.focusExecutionId)
const highlightId = ref(props.focusExecutionId)
let pollTimer = null

const triggerText = { 1: '手动', 2: '定时', 3: 'CI' }

function fmtDuration(ms) {
  if (ms == null) return '—'
  if (ms < 1000) return `${ms} ms`
  return `${(ms / 1000).toFixed(2)} s`
}

async function load(silent = false) {
  if (!silent) loading.value = true
  try {
    const params = { ...query.value }
    if (focusId.value) params.focusId = focusId.value
    const page = await listExecutions(props.projectId, params)
    rows.value = page.records
    total.value = page.total
    if (page.current) query.value.page = page.current
    loaded.value = true
    loadError.value = false
    focusId.value = null
  } catch (e) {
    loadError.value = true
  } finally {
    loading.value = false
  }
  updatePolling()
}

function rowClassName({ row }) {
  return row.id === highlightId.value ? 'focus-row' : ''
}

/** 存在执行中的记录时轮询刷新，执行全部结束后停止 */
function updatePolling() {
  const hasRunning = rows.value.some((r) => r.status === 0)
  if (hasRunning && !pollTimer) {
    pollTimer = setInterval(() => load(true), 3000)
  } else if (!hasRunning && pollTimer) {
    clearInterval(pollTimer)
    pollTimer = null
  }
}

function onPageChange(p) {
  query.value.page = p
  load()
}

function onTypeChange() {
  query.value.page = 1
  load()
}

function openView(row) {
  viewExecutionId.value = row.id
  viewVisible.value = true
}

watch(() => props.refreshKey, () => load())

// 停留在该页时又点了另一条通知：重新定位到新的执行记录
watch(
  () => props.focusExecutionId,
  (id) => {
    if (!id) return
    focusId.value = id
    highlightId.value = id
    query.value.page = 1
    load()
  },
)

onMounted(() => load())
onBeforeUnmount(() => {
  if (pollTimer) {
    clearInterval(pollTimer)
    pollTimer = null
  }
})
</script>

<template>
  <div>
    <div class="history-filter">
      <el-radio-group v-model="query.execType" size="small" @change="onTypeChange">
        <el-radio-button :value="null">全部</el-radio-button>
        <el-radio-button :value="1">接口测试</el-radio-button>
        <el-radio-button :value="2">UI 测试</el-radio-button>
      </el-radio-group>
    </div>
    <ErrorState
      v-if="loadError && !rows.length"
      description="执行记录没能加载出来，重试一次即可"
      :retrying="loading"
      @retry="load()"
    />
    <TableSkeleton v-else-if="!loaded" :rows="5" />
    <el-table
      v-else
      v-loading="loading"
      :data="rows"
      :row-class-name="rowClassName"
    >
      <el-table-column prop="id" label="ID" min-width="70" />
      <!-- 两类执行共用同一张执行记录表，列表里先分清是接口还是 UI -->
      <el-table-column label="类型" min-width="90">
        <template #default="{ row }">
          <span class="muted">{{ row.execType === 2 ? 'UI 测试' : '接口测试' }}</span>
        </template>
      </el-table-column>
      <!-- 触发方式不是状态，不需要用颜色分门别类，用中性文字即可 -->
      <el-table-column label="触发方式" min-width="90">
        <template #default="{ row }">
          <span class="muted">{{ triggerText[row.triggerType] || row.triggerType }}</span>
        </template>
      </el-table-column>
      <el-table-column label="状态" min-width="90">
        <template #default="{ row }">
          <StatusTag :status="row.status === 0 ? 'running' : 'finished'" size="small" />
        </template>
      </el-table-column>
      <el-table-column prop="totalCases" label="总数" min-width="70" align="right" />
      <el-table-column prop="passed" label="通过" min-width="70" align="right">
        <template #default="{ row }">
          <span class="tnum pass-text">{{ row.passed }}</span>
        </template>
      </el-table-column>
      <el-table-column prop="failed" label="失败/异常" min-width="90" align="right">
        <template #default="{ row }">
          <span class="tnum fail-text">{{ row.failed }}</span>
        </template>
      </el-table-column>
      <!-- 通过率是扫这一列列表时唯一要比较的数字，直接按档位染色 -->
      <el-table-column label="通过率" min-width="90" align="right">
        <template #default="{ row }">
          <span class="tnum" :style="{ color: passRateColor(row.passRate) }">
            {{ row.passRate == null ? '—' : row.passRate + '%' }}
          </span>
        </template>
      </el-table-column>
      <el-table-column label="耗时" min-width="100" align="right">
        <template #default="{ row }"><span class="tnum">{{ fmtDuration(row.durationMs) }}</span></template>
      </el-table-column>
      <el-table-column label="开始时间" min-width="170">
        <template #default="{ row }"><span class="tnum">{{ formatDateTime(row.startedAt) }}</span></template>
      </el-table-column>
      <el-table-column label="操作" width="80" fixed="right">
        <template #default="{ row }">
          <el-button size="small" link type="primary" @click="openView(row)">查看</el-button>
        </template>
      </el-table-column>
      <template #empty>
        <EmptyState
          icon="VideoPlay"
          title="还没有执行记录"
          description="去「用例管理」挑几条用例执行一次，结果会记录在这里"
        />
      </template>
    </el-table>

    <el-pagination
      v-if="total > 0"
      style="margin-top: 12px; justify-content: flex-end"
      layout="total, prev, pager, next"
      :total="total"
      :current-page="query.page"
      :page-size="query.size"
      @current-change="onPageChange"
    />

    <el-dialog
      v-model="viewVisible"
      title="执行结果"
      width="min(1040px, 94vw)"
      top="4vh"
      destroy-on-close
    >
      <ExecutionResultView v-if="viewExecutionId" :execution-id="viewExecutionId" :readonly="readonly" />
    </el-dialog>
  </div>
</template>

<style scoped>
.history-filter {
  margin-bottom: 12px;
}

/* 从通知跳转过来时高亮目标执行记录，便于一眼找到 */
:deep(.el-table__row.focus-row) td.el-table__cell {
  background-color: var(--brand-50);
}

.pass-text {
  color: var(--success);
}

.fail-text {
  color: var(--danger);
}
</style>
