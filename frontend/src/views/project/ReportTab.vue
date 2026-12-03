<script setup>
import { ref, computed, watch, nextTick, onMounted, onBeforeUnmount } from 'vue'
import * as echarts from 'echarts'
import { getReport, getTrend } from '../../api/report'
import { listExecutions } from '../../api/execution'
import FailureAnalysisDialog from '../../components/FailureAnalysisDialog.vue'
import UiStepTimeline from '../../components/UiStepTimeline.vue'
import SectionCard from '../../components/SectionCard.vue'
import ResultSummary from '../../components/ResultSummary.vue'
import EmptyState from '../../components/EmptyState.vue'
import ErrorState from '../../components/ErrorState.vue'
import { AXIS_LABEL, AXIS_LINE, SPLIT_LINE, SERIES_BRAND as SERIES_LINE, SERIES_SUCCESS as SERIES_BAR } from '../../utils/chart'
import { formatDateTime } from '../../utils/datetime'

const props = defineProps({
  projectId: { type: Number, required: true },
  refreshKey: { type: Number, default: 0 },
  readonly: { type: Boolean, default: false },
})

const trend = ref(null)
const execRows = ref([])
const execTotal = ref(0)
const report = ref(null)
const selectedId = ref(null)
const analysisVisible = ref(false)
const analysisDetailId = ref(null)
// UI 执行（exec_type=2）的报告口径是「场景」与「步骤」，接口执行是「用例」与「报文」
const isUiReport = computed(() => report.value?.execution?.execType === 2)
const stepVisible = ref(false)
const stepExecutionId = ref(null)
const stepDetailId = ref(null)
const loadingTrend = ref(false)
const loadingReport = ref(false)
// 三块内容（趋势 / 执行列表 / 单次报告）各自记录加载情况：
// 首屏没数据时给骨架屏，失败时给可重试的错误态，避免停在空白页
const trendLoaded = ref(false)
const trendError = ref(false)
const execLoaded = ref(false)
const reportLoaded = ref(false)
const reportError = ref(false)
let pollTimer = null
let loadingList = false

const chartEl = ref(null)
let chart = null
let chartObserver = null
let chartObservedEl = null
let chartPending = false

// 趋势卡的统计口径写在标题下方，比塞在标题右侧更容易读，也不会跟标题抢注意力
const trendDesc = computed(() => {
  const t = trend.value
  if (!t) return ''
  return `共 ${t.executionCount} 次执行 · ${t.totalCases} 条用例 · 平均通过率 ${t.avgPassRate}%`
})

function fmtDuration(ms) {
  if (ms == null) return '—'
  if (ms < 1000) return `${ms} ms`
  return `${(ms / 1000).toFixed(2)} s`
}

async function loadTrend() {
  loadingTrend.value = true
  trendError.value = false
  try {
    trend.value = await getTrend(props.projectId, 20)
    trendLoaded.value = true
  } catch (e) {
    trendError.value = true
  } finally {
    loadingTrend.value = false
  }
}

async function loadExecutions() {
  if (loadingList) return
  loadingList = true
  try {
    const page = await listExecutions(props.projectId, { page: 1, size: 10 })
    execRows.value = page.records
    execTotal.value = page.total
    execLoaded.value = true
    if (page.records.length) {
      selectedId.value = page.records[0].id
      await loadReport(selectedId.value)
    } else {
      selectedId.value = null
      report.value = null
      reportLoaded.value = true
    }
    updatePolling()
  } catch (e) {
    execLoaded.value = true
    reportLoaded.value = true
    reportError.value = true
  } finally {
    loadingList = false
  }
}

/** 执行状态轮询：存在执行中任务时，定时刷新趋势与执行列表 */
function updatePolling() {
  const hasRunning = execRows.value.some((r) => r.status === 0)
  if (hasRunning && !pollTimer) {
    pollTimer = setInterval(() => {
      loadTrend()
      loadExecutions()
    }, 3000)
  } else if (!hasRunning && pollTimer) {
    clearInterval(pollTimer)
    pollTimer = null
  }
}

async function loadReport(id) {
  if (!id) return
  loadingReport.value = true
  reportError.value = false
  try {
    report.value = await getReport(id)
  } catch (e) {
    reportError.value = true
  } finally {
    loadingReport.value = false
    reportLoaded.value = true
  }
}

// 报告区重试：整张列表都没拿到时重取列表，否则只重取当前选中的那一次
function retryReport() {
  if (!execRows.value.length) loadExecutions()
  else loadReport(selectedId.value)
}

function openAnalysis(row) {
  analysisDetailId.value = row.lastDetailId
  analysisVisible.value = true
}

function openSteps(row) {
  stepExecutionId.value = report.value?.execution?.id || null
  stepDetailId.value = row.lastDetailId
  stepVisible.value = true
}

function onSelect() {
  loadReport(selectedId.value)
}

function observeChartEl() {
  if (!chartEl.value) return
  if (!chartObserver) chartObserver = new ResizeObserver(onChartElResize)
  if (chartObservedEl !== chartEl.value) {
    if (chartObservedEl) chartObserver.unobserve(chartObservedEl)
    chartObserver.observe(chartEl.value)
    chartObservedEl = chartEl.value
  }
}

function onChartElResize() {
  if (!chartEl.value) return
  const { clientWidth, clientHeight } = chartEl.value
  if (clientWidth === 0 || clientHeight === 0) return
  if (chartPending) {
    chartPending = false
    renderTrend()
    return
  }
  chart?.resize()
}

function renderTrend() {
  const el = chartEl.value
  if (!el) return
  const { clientWidth, clientHeight } = el
  if (clientWidth === 0 || clientHeight === 0) {
    // 容器处于隐藏状态（尺寸为 0），先不初始化 ECharts，
    // 等待 ResizeObserver 检测到容器可见并恢复尺寸后再渲染。
    chartPending = true
    observeChartEl()
    return
  }
  if (!chart || chart.getDom() !== el) {
    if (chart) chart.dispose()
    chart = echarts.init(el)
  }
  chartPending = false
  chart.resize()
  const points = trend.value?.points || []
  chart.setOption({
    tooltip: {
      trigger: 'axis',
      formatter: (params) => {
        const point = points[params[0]?.dataIndex]
        if (!point) return ''
        const lines = params.map((it) => `${it.marker}${it.seriesName}：${it.value}`).join('<br/>')
        return [
          `<b>执行 #${point.executionId}</b>`,
          `时间：${formatDateTime(point.startedAt)}`,
          lines,
          `用例数：${point.totalCases ?? '—'}`,
        ].join('<br/>')
      },
    },
    legend: { data: ['通过率 %', '耗时 ms'], top: 0, textStyle: { color: AXIS_LABEL, fontSize: 12 } },
    grid: { left: 10, right: 10, top: 42, bottom: 8, containLabel: true },
    xAxis: {
      type: 'category',
      // X 轴只留执行号，时间交给 tooltip：20 个点挤在一起时时间戳根本读不出来
      data: points.map((p) => `#${p.executionId}`),
      axisLabel: { color: AXIS_LABEL, fontSize: 12 },
      axisLine: { lineStyle: { color: AXIS_LINE } },
      axisTick: { show: false },
    },
    yAxis: [
      {
        type: 'value',
        name: '通过率 %',
        min: 0,
        max: 100,
        nameTextStyle: { color: AXIS_LABEL, fontSize: 12 },
        axisLabel: { color: AXIS_LABEL, fontSize: 12 },
        splitLine: { lineStyle: { color: SPLIT_LINE } },
      },
      {
        type: 'value',
        name: '耗时 ms',
        nameTextStyle: { color: AXIS_LABEL, fontSize: 12 },
        axisLabel: { color: AXIS_LABEL, fontSize: 12 },
        splitLine: { show: false },
      },
    ],
    series: [
      {
        name: '通过率 %',
        type: 'line',
        smooth: true,
        symbolSize: 6,
        data: points.map((p) => (p.passRate == null ? null : Number(p.passRate.toFixed(1)))),
        areaStyle: { opacity: 0.12 },
        itemStyle: { color: SERIES_LINE },
      },
      {
        name: '耗时 ms',
        type: 'bar',
        yAxisIndex: 1,
        barWidth: '40%',
        data: points.map((p) => p.durationMs ?? 0),
        itemStyle: { color: SERIES_BAR, opacity: 0.5, borderRadius: [3, 3, 0, 0] },
      },
    ],
  })
}

function handleResize() {
  chart?.resize()
}

watch(trend, async () => {
  await nextTick()
  renderTrend()
})
watch(() => props.refreshKey, () => {
  loadTrend()
  loadExecutions()
})

onMounted(() => {
  loadTrend()
  loadExecutions()
  window.addEventListener('resize', handleResize)
})
onBeforeUnmount(() => {
  if (pollTimer) {
    clearInterval(pollTimer)
    pollTimer = null
  }
  window.removeEventListener('resize', handleResize)
  if (chartObserver) {
    chartObserver.disconnect()
    chartObserver = null
    chartObservedEl = null
  }
  if (chart) {
    chart.dispose()
    chart = null
  }
})
</script>

<template>
  <div class="report-stack">
    <!-- 项目趋势 -->
    <SectionCard title="项目执行趋势（最近 20 次）" :description="trendDesc">
      <div v-loading="loadingTrend" class="trend-body">
        <el-skeleton v-if="!trendLoaded && !trendError" animated>
          <template #template>
            <el-skeleton-item variant="rect" class="chart-skeleton" />
          </template>
        </el-skeleton>
        <ErrorState
          v-else-if="trendError && !trend"
          description="趋势数据没能加载出来，重试一次即可"
          :retrying="loadingTrend"
          @retry="loadTrend"
        />
        <div v-else-if="trend && trend.points.length" ref="chartEl" class="trend-chart"></div>
        <EmptyState
          v-else
          icon="TrendCharts"
          title="还没有执行记录"
          description="跑一次执行后，这里会画出通过率与耗时的走势"
        />
      </div>
    </SectionCard>

    <!-- 单次执行报告 -->
    <SectionCard title="执行报告">
      <template #actions>
        <el-select
          v-model="selectedId"
          placeholder="选择一次执行"
          class="report-select"
          @change="onSelect"
        >
          <el-option
            v-for="row in execRows"
            :key="row.id"
            :label="`#${row.id}  ${formatDateTime(row.startedAt)}  ${row.passRate ?? 0}%`"
            :value="row.id"
          />
        </el-select>
      </template>

      <div v-loading="loadingReport" class="report-body">
        <el-skeleton v-if="!reportLoaded && !reportError" animated>
          <template #template>
            <el-skeleton-item variant="rect" class="summary-skeleton" />
          </template>
        </el-skeleton>
        <ErrorState
          v-else-if="reportError && !report"
          description="执行报告没能加载出来，重试一次即可"
          :retrying="loadingReport"
          @retry="retryReport"
        />
        <ResultSummary
          v-else-if="report && report.execution"
          :status="report.execution.status"
          :total-cases="report.execution.totalCases"
          :passed="report.execution.passed"
          :failed="report.execution.failed"
          :pass-rate="report.execution.passRate"
          :duration-ms="report.execution.durationMs"
          :started-at="report.execution.startedAt"
          :finished-at="report.execution.finishedAt"
          :trigger-type="report.execution.triggerType"
        />
        <EmptyState
          v-else
          icon="DataLine"
          title="暂无执行数据"
          description="先执行一次接口测试，这里会给出汇总与失败分布"
        />
      </div>
    </SectionCard>
    <!-- 失败分布：两张表各自成卡，比挤在一张卡里共用一个标题更容易扫读 -->
    <div v-if="report && report.execution" class="report-grid">
      <SectionCard
        :title="isUiReport ? '失败场景 TOP' : '失败用例 TOP'"
        :description="isUiReport ? '按失败次数降序，先修影响面最大的场景' : '按失败次数降序，先修影响面最大的用例'"
        flush
      >
        <el-table v-if="report.failedTop.length" :data="report.failedTop" size="small" max-height="300">
          <el-table-column type="index" label="#" width="40" align="center" />
          <el-table-column :label="isUiReport ? '场景名' : '用例名'" prop="caseName" min-width="180" show-overflow-tooltip />
          <el-table-column prop="failedCount" label="失败次数" width="86" align="right" />
          <el-table-column prop="lastError" label="最后错误" min-width="240" show-overflow-tooltip>
            <template #default="{ row }">
              <span v-if="row.lastError" class="error-text">{{ row.lastError }}</span>
              <span v-else class="muted">—</span>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="96">
            <template #default="{ row }">
              <el-button
                v-if="isUiReport && row.lastDetailId"
                size="small"
                link
                type="primary"
                @click="openSteps(row)"
              >
                步骤
              </el-button>
              <el-button
                v-else-if="row.lastDetailId && !readonly"
                size="small"
                link
                type="warning"
                @click="openAnalysis(row)"
              >
                归因分析
              </el-button>
            </template>
          </el-table-column>
        </el-table>
        <EmptyState
          v-else
          icon="CircleCheck"
          title="本次执行没有失败用例"
          description="全部用例都通过了断言"
        />
      </SectionCard>

      <SectionCard title="错误聚合" description="按错误信息归并，便于一次定位共因" flush>
        <el-table v-if="report.errorGroups.length" :data="report.errorGroups" size="small" max-height="300">
          <el-table-column type="index" label="#" width="40" align="center" />
          <el-table-column prop="error" label="错误信息" min-width="180" show-overflow-tooltip>
            <template #default="{ row }">
              <span class="error-text">{{ row.error }}</span>
            </template>
          </el-table-column>
          <el-table-column prop="count" label="次数" width="70" align="right" />
          <el-table-column :label="isUiReport ? '涉及场景' : '涉及用例'" min-width="140" show-overflow-tooltip>
            <template #default="{ row }">{{ row.cases.join('、') }}</template>
          </el-table-column>
        </el-table>
        <EmptyState
          v-else
          icon="CircleCheck"
          title="本次执行没有错误信息"
          :description="isUiReport ? '所有步骤都返回了预期结果' : '所有接口都返回了预期结果'"
        />
      </SectionCard>
    </div>

    <el-dialog v-model="stepVisible" title="步骤时间线" width="min(860px, 94vw)" top="5vh" destroy-on-close>
      <UiStepTimeline
        v-if="stepVisible && stepExecutionId && stepDetailId"
        :execution-id="stepExecutionId"
        :detail-id="stepDetailId"
      />
    </el-dialog>

    <FailureAnalysisDialog
      v-if="analysisVisible"
      :detail-id="analysisDetailId"
      :project-id="projectId"
      @close="analysisVisible = false"
    />
  </div>
</template>
<style scoped>
.report-stack {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.trend-body {
  min-height: 260px;
}

.trend-chart {
  width: 100%;
  height: 280px;
}

.chart-skeleton {
  width: 100%;
  height: 280px;
}

.summary-skeleton {
  width: 100%;
  height: 96px;
}

.report-select {
  width: 300px;
}

.report-body {
  min-height: 96px;
}

/* 默认上下排：半宽放不下 5 列，错误信息会被压到只剩几个字；
   只有超宽屏才并排，那时每张表仍有足够宽度读完错误全文。 */
.report-grid {
  display: grid;
  grid-template-columns: 1fr;
  gap: 16px;
}

@media (min-width: 1560px) {
  .report-grid {
    grid-template-columns: 1fr 1fr;
  }
}
</style>
