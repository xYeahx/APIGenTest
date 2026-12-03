<script setup>
import { ref, computed, onMounted, onBeforeUnmount } from 'vue'
import { getExecution, listExecutionDetails, getExecutionDetail, debugRunCase } from '../api/execution'
import { getCaseDetail } from '../api/case'
import { listEnvironments } from '../api/environment'
import FailureAnalysisDialog from './FailureAnalysisDialog.vue'
import ResultSummary from './ResultSummary.vue'
import UiStepTimeline from './UiStepTimeline.vue'
import StatusTag from './StatusTag.vue'
import MethodTag from './MethodTag.vue'
import DataToolbar from './DataToolbar.vue'
import EmptyState from './EmptyState.vue'
import ErrorState from './ErrorState.vue'
import { formatDateTime } from '../utils/datetime'

const props = defineProps({
  executionId: { type: Number, required: true },
  autoRefresh: { type: Boolean, default: false },
  readonly: { type: Boolean, default: false },
})

const emit = defineEmits(['rerun'])

const summary = ref(null)
// UI 执行（exec_type=2）的明细是「场景」，列名与可用操作都不同
const isUi = computed(() => summary.value?.execType === 2)
const details = ref([])
const detailTotal = ref(0)
const loadError = ref(false)
const retrying = ref(false)
const detailLoading = ref(false)
const detailQuery = ref({ page: 1, size: 10, status: null })
const drawerVisible = ref(false)
const analysisVisible = ref(false)
const analysisDetailId = ref(null)
const currentDetail = ref(null)
let timer = null

// 调试重放
const debugVisible = ref(false)
const debugSaving = ref(false)
const debugEnvs = ref([])
const debugForm = ref({ environmentId: null, headers: '', queryParams: '', body: '', asserts: '' })
const debugResult = ref(null)
const debugCaseDetail = ref(null)

// 抽屉内的分区 Tab
const detailTab = ref('req')

// 步骤时间线：UI 执行的主要问题定位入口
const stepVisible = ref(false)
const stepDetailId = ref(null)

function openSteps(row) {
  stepDetailId.value = row.id
  stepVisible.value = true
}

// 执行状态 → StatusTag 字典键
const detailStatus = (s) => ({ 1: 'passed', 2: 'failed', 3: 'error' })[s] || 'pending'
// 未通过的明细行左侧加一道红条，便于在长列表里扫读
const rowClass = ({ row }) => (row.status === 1 ? '' : 'row-not-passed')

function fmtDuration(ms) {
  if (ms == null) return '—'
  if (ms < 1000) return `${ms} ms`
  return `${(ms / 1000).toFixed(2)} s`
}

async function loadSummary() {
  summary.value = await getExecution(props.executionId)
  return summary.value
}

async function loadDetails() {
  detailLoading.value = true
  try {
    const page = await listExecutionDetails(props.executionId, detailQuery.value)
    details.value = page.records
    detailTotal.value = page.total
  } finally {
    detailLoading.value = false
  }
}

async function refresh() {
  try {
    const s = await loadSummary()
    await loadDetails()
    loadError.value = false
    if (props.autoRefresh && s.status === 0) {
      timer = setTimeout(refresh, 1000)
    }
  } catch (e) {
    // 轮询期间出错就停在这里：让用户看到可重试的错误态，
    // 而不是每秒弹一次提示，也不是永远转圈
    loadError.value = true
  }
}

async function openDetail(row) {
  drawerVisible.value = true
  detailTab.value = 'req'
  currentDetail.value = null
  currentDetail.value = await getExecutionDetail(props.executionId, row.id)
}

function openAnalysis(row) {
  analysisDetailId.value = row.id
  analysisVisible.value = true
}

// 归因后重新执行：向上通知父组件刷新执行历史/报告
function onAnalysisRerun() {
  // 通过自定义事件上抛，父组件可据此刷新
  emit('rerun')
}

function onStatusChange() {
  detailQuery.value.page = 1
  loadDetails()
}

function onPageChange(p) {
  detailQuery.value.page = p
  loadDetails()
}

async function openDebug() {
  if (!currentDetail.value?.caseId) {
    ElMessage.warning('该明细对应的用例已删除，无法调试')
    return
  }
  debugVisible.value = true
  debugResult.value = null
  debugCaseDetail.value = null
  try {
    const [envs, detail] = await Promise.all([
      listEnvironments(summary.value?.projectId),
      getCaseDetail(currentDetail.value.caseId),
    ])
    debugEnvs.value = envs
    debugCaseDetail.value = detail
    debugForm.value = {
      environmentId: envs[0]?.id || null,
      headers: detail.headers || '',
      queryParams: detail.queryParams || '',
      body: detail.body || '',
      asserts: detail.asserts || '',
    }
  } catch (e) {
    // 拦截器已提示
  }
}

async function handleDebugRun() {
  if (!debugForm.value.environmentId) {
    ElMessage.warning('请选择执行环境')
    return
  }
  debugSaving.value = true
  try {
    debugResult.value = await debugRunCase(currentDetail.value.caseId, {
      environmentId: debugForm.value.environmentId,
      headers: debugForm.value.headers || null,
      queryParams: debugForm.value.queryParams || null,
      body: debugForm.value.body || null,
      asserts: debugForm.value.asserts || null,
    })
  } finally {
    debugSaving.value = false
  }
}

// 错误态上的重试：单独包一层，让按钮能显示「正在重试」
async function retry() {
  retrying.value = true
  try {
    await refresh()
  } finally {
    retrying.value = false
  }
}

onMounted(refresh)
onBeforeUnmount(() => {
  if (timer) clearTimeout(timer)
})
</script>

<template>
  <div>
    <!-- 汇总：六张等权卡片压成一条「圆环 + 计数」结果条 -->
    <ResultSummary
      v-if="summary"
      :status="summary.status"
      :total-cases="summary.totalCases"
      :passed="summary.passed"
      :failed="summary.failed"
      :pass-rate="summary.passRate"
      :duration-ms="summary.durationMs"
      :detail-count="summary.detailCount"
      :started-at="summary.startedAt"
      :finished-at="summary.finishedAt"
      :trigger-type="summary.triggerType"
    />
    <ErrorState
      v-else-if="loadError"
      description="执行结果没能加载出来，重试一次即可"
      :retrying="retrying"
      @retry="retry"
    />
    <el-skeleton v-else animated>
      <template #template>
        <el-skeleton-item variant="rect" class="summary-skeleton" />
      </template>
    </el-skeleton>

    <!-- 明细 -->
    <DataToolbar class="detail-toolbar">
      <template #left>
        <el-select
          v-model="detailQuery.status"
          placeholder="全部状态"
          clearable
          style="width: 130px"
          @change="onStatusChange"
        >
          <el-option label="通过" :value="1" />
          <el-option label="失败" :value="2" />
          <el-option label="异常" :value="3" />
        </el-select>
        <span class="toolbar-note">共 {{ detailTotal }} 条{{ isUi ? '场景' : '用例' }}明细</span>
      </template>
    </DataToolbar>

    <el-table
      v-loading="detailLoading"
      :data="details"
      size="small"
      class="detail-table"
      :row-class-name="rowClass"
    >
      <el-table-column :label="isUi ? '场景名' : '用例名'" min-width="150" show-overflow-tooltip>
          <template #default="{ row }">
            {{ isUi ? (row.scenarioName || '场景已删除') : (row.caseName || '用例已删除') }}
          </template>
        </el-table-column>
      <el-table-column v-if="!isUi" label="方法" width="80">
        <template #default="{ row }"><MethodTag :method="row.method" /></template>
      </el-table-column>
      <el-table-column v-if="!isUi" prop="urlTemplate" label="请求地址" min-width="170" show-overflow-tooltip>
        <template #default="{ row }"><code style="font-size: 12px">{{ row.urlTemplate }}</code></template>
      </el-table-column>
      <el-table-column label="状态" width="80">
        <template #default="{ row }"><StatusTag :status="detailStatus(row.status)" /></template>
      </el-table-column>
      <el-table-column v-if="!isUi" prop="retryCount" label="重试" width="60" align="center" />
      <el-table-column label="耗时" width="90">
        <template #default="{ row }">{{ fmtDuration(row.durationMs) }}</template>
      </el-table-column>
      <el-table-column prop="errorMessage" label="错误信息" min-width="160" show-overflow-tooltip>
        <template #default="{ row }">
          <span v-if="row.errorMessage" class="error-text">{{ row.errorMessage }}</span>
          <span v-else class="muted">—</span>
        </template>
      </el-table-column>
      <el-table-column label="操作" min-width="112" fixed="right">
        <template #default="{ row }">
          <el-button size="small" link type="primary" @click="openDetail(row)">详情</el-button>
          <el-button v-if="isUi" size="small" link type="primary" @click="openSteps(row)">步骤</el-button>
          <el-button v-if="row.status !== 1 && !readonly" size="small" link type="warning" @click="openAnalysis(row)">归因</el-button>
        </template>
      </el-table-column>
      <template #empty>
        <EmptyState icon="VideoPlay" title="暂无明细" description="执行开始后明细会实时刷新" />
      </template>
    </el-table>

    <el-pagination
      v-if="detailTotal > 0"
      style="margin-top: 8px; justify-content: flex-end"
      layout="total, prev, pager, next"
      :total="detailTotal"
      :current-page="detailQuery.page"
      :page-size="detailQuery.size"
      @current-change="onPageChange"
    />

    <!-- 明细详情抽屉 -->
    <el-drawer v-model="drawerVisible" title="执行明细" size="48%">
      <div v-if="currentDetail" class="detail-drawer">
        <header class="dd-head">
          <div class="dd-title">
            {{ isUi ? (currentDetail.scenarioName || '场景已删除') : (currentDetail.caseName || '用例已删除') }}
          </div>
          <StatusTag :status="detailStatus(currentDetail.status)" />
        </header>

        <div class="dd-meta">
          <MethodTag v-if="currentDetail.method" :method="currentDetail.method" />
          <span>耗时 <b class="tnum">{{ fmtDuration(currentDetail.durationMs) }}</b></span>
          <span v-if="!isUi">重试 <b class="tnum">{{ currentDetail.retryCount }}</b> 次</span>
        </div>

        <!-- 长报文分栏展示：不必再翻过整段请求才能看到响应 -->
        <el-tabs v-model="detailTab" class="detail-tabs">
          <el-tab-pane label="请求" name="req">
            <pre class="detail-pre">{{ currentDetail.requestText || '（无请求记录）' }}</pre>
          </el-tab-pane>
          <el-tab-pane label="响应" name="res">
            <pre class="detail-pre">{{ currentDetail.responseText || '（无响应）' }}</pre>
          </el-tab-pane>
          <el-tab-pane v-if="currentDetail.errorMessage" label="错误" name="err">
            <pre class="detail-pre error">{{ currentDetail.errorMessage }}</pre>
          </el-tab-pane>
        </el-tabs>

        <div v-if="isUi && currentDetail.scenarioId !== null" class="dd-actions">
          <el-button type="primary" plain @click="openSteps(currentDetail)">
            <el-icon style="margin-right: 4px"><List /></el-icon>查看步骤时间线
          </el-button>
        </div>
        <div v-else-if="currentDetail.caseId && !readonly" class="dd-actions">
          <!-- 中性蓝而不是警示橙：重放只是「再看一次」，不是危险动作 -->
          <el-button type="primary" plain @click="openDebug">
            <el-icon style="margin-right: 4px"><RefreshRight /></el-icon>调试重放（修改参数/断言后重跑）
          </el-button>
        </div>
      </div>
    </el-drawer>

    <!-- UI 步骤时间线 -->
    <el-dialog v-model="stepVisible" title="步骤时间线" width="min(860px, 94vw)" top="5vh" destroy-on-close>
      <UiStepTimeline v-if="stepVisible && stepDetailId" :execution-id="executionId" :detail-id="stepDetailId" />
    </el-dialog>

    <!-- 调试重放对话框 -->
    <el-dialog v-model="debugVisible" title="单条用例调试重放" width="720px" top="5vh" destroy-on-close>
      <el-form label-width="90px">
        <el-form-item label="执行环境">
          <el-select v-model="debugForm.environmentId" placeholder="选择环境" style="width: 100%">
            <el-option v-for="e in debugEnvs" :key="e.id" :label="`${e.name}（${e.baseUrl || '未配置 Base URL'}）`" :value="e.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="请求头">
          <el-input v-model="debugForm.headers" type="textarea" :rows="2" placeholder='JSON，如 {"Content-Type":"application/json"}' />
        </el-form-item>
        <el-form-item label="查询参数">
          <el-input v-model="debugForm.queryParams" type="textarea" :rows="2" placeholder='JSON，如 {"page":1}' />
        </el-form-item>
        <el-form-item label="请求体">
          <el-input v-model="debugForm.body" type="textarea" :rows="3" placeholder='JSON，如 {"username":"admin"}' />
        </el-form-item>
        <el-form-item label="断言">
          <el-input v-model="debugForm.asserts" type="textarea" :rows="3" placeholder='数组，如 [{"type":"statusCode","expect":200}]' />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="debugVisible = false">关闭</el-button>
        <el-button type="primary" :loading="debugSaving" @click="handleDebugRun">立即重跑</el-button>
      </template>

      <div v-if="debugResult" style="margin-top: 4px; border-top: 1px solid var(--border); padding-top: 12px">
        <div style="display: flex; align-items: center; gap: 12px; margin-bottom: 8px">
          <StatusTag :status="detailStatus(debugResult.status)" />
          <span class="dd-hint">耗时 {{ fmtDuration(debugResult.durationMs) }} · 重试 {{ debugResult.retryCount }} 次 · {{ formatDateTime(debugResult.createdAt) }}</span>
        </div>
        <div v-if="debugResult.errorMessage" class="error-text" style="margin-bottom: 8px">{{ debugResult.errorMessage }}</div>
        <h4 class="block-title" style="margin-top: 4px">请求</h4>
        <pre class="detail-pre">{{ debugResult.requestText || '（无请求记录）' }}</pre>
        <h4 class="block-title">响应</h4>
        <pre class="detail-pre">{{ debugResult.responseText || '（无响应）' }}</pre>
      </div>
    </el-dialog>

    <FailureAnalysisDialog
      v-if="analysisVisible"
      :detail-id="analysisDetailId"
      :project-id="summary?.projectId || null"
      @close="analysisVisible = false"
      @rerun="onAnalysisRerun"
    />
  </div>
</template>

<style scoped>
.detail-toolbar {
  margin-top: var(--sp-4);
}

/* 汇总条的首屏占位，高度与 ResultSummary 接近，数据回来时不跳版 */
.summary-skeleton {
  width: 100%;
  height: 92px;
}

.detail-table {
  margin-top: var(--sp-3);
}

/* 未通过的明细行：左侧 3px 红条，不整行染色 */
.detail-table :deep(.el-table__row.row-not-passed) td:first-child {
  box-shadow: inset 3px 0 0 var(--danger);
}

.dd-hint {
  font-size: 12px;
  color: var(--text-3);
  font-variant-numeric: tabular-nums;
}

/* ---------------- 明细抽屉 ---------------- */
.dd-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: var(--sp-3);
}

.dd-title {
  font-size: 15px;
  font-weight: 600;
  color: var(--text-1);
  word-break: break-all;
}

.dd-meta {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: var(--sp-3);
  margin-top: var(--sp-2);
  padding-bottom: var(--sp-3);
  border-bottom: 1px solid var(--border);
  font-size: 12px;
  color: var(--text-3);
}

.dd-meta b {
  color: var(--text-1);
}

.detail-tabs {
  margin-top: var(--sp-3);
}

.detail-tabs :deep(.el-tabs__header) {
  margin-bottom: var(--sp-3);
}

.dd-actions {
  margin-top: var(--sp-4);
  padding-top: var(--sp-4);
  border-top: 1px solid var(--border);
}

.block-title {
  margin: var(--sp-4) 0 var(--sp-2);
  font-size: 13px;
  font-weight: 600;
  color: var(--text-1);
}

/* 报文统一等宽展示 */
.detail-pre {
  max-height: 320px;
  overflow: auto;
  margin: 0;
  padding: 10px 12px;
  border: 1px solid var(--border);
  border-radius: var(--r-ctl);
  background: var(--surface-2);
  color: var(--text-2);
  font-family: var(--font-mono);
  font-size: 12px;
  line-height: 1.6;
  white-space: pre-wrap;
  word-break: break-all;
}

.detail-pre.error {
  border-color: var(--danger-line);
  background: var(--danger-bg);
  color: var(--danger-text);
}
</style>
