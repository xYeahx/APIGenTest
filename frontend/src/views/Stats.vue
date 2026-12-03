<template>
  <div class="stats-page" v-loading="loading">
    <PageHeader
      title="实验统计"
      description="P2 论文实验数据：生成质量、生成参数埋点与归因准确率，全部取自真实的 AI 生成与执行记录；选择具体项目可只看单项目。"
    >
      <template #actions>
        <el-select
          v-model="projectId"
          placeholder="全部项目（全局统计）"
          clearable
          style="width: 260px"
          @change="loadAll"
        >
          <el-option v-for="p in projects" :key="p.id" :label="p.name" :value="p.id" />
        </el-select>
        <el-button type="primary" plain :loading="loading" @click="loadAll">
          <el-icon style="margin-right: 4px"><Refresh /></el-icon>刷新
        </el-button>
      </template>
    </PageHeader>

    <ErrorState
      v-if="loadError"
      description="统计数据没能加载出来，重试一次即可"
      :retrying="loading"
      @retry="loadAll"
    />
    <el-skeleton v-else-if="!loaded" class="section" animated>
      <template #template>
        <el-skeleton-item variant="rect" class="stats-skeleton" />
      </template>
    </el-skeleton>

    <!-- 生成质量 -->
    <SectionCard
      v-if="loaded && !loadError"
      class="section"
      title="生成质量评估"
      description="AI 生成 → 确认入库 → 执行 → 断言通过，按场景类型拆开的转化情况"
    >
      <el-alert
        v-if="!hasQualityData"
        class="mb-12"
        type="warning"
        :closable="false"
        show-icon
        title="暂无 AI 生成记录：请先在用例管理中通过「AI 生成」生成用例并确认入库，再执行用例，此处才会展示生成质量数据"
      />
      <div class="kpi-grid">
        <div v-for="k in qualityKpis" :key="k.label" class="kpi">
          <div class="kpi-value" :style="{ color: toneColor(k.tone) }">{{ k.value }}</div>
          <div class="kpi-label">{{ k.label }}</div>
        </div>
      </div>
      <div class="chart-box" ref="chartRef"></div>
      <el-table :data="quality?.byScenario || []" size="small" border class="mt-12">
        <el-table-column label="场景类型" min-width="110">
          <template #default="{ row }">{{ scenarioLabel(row.group) }}</template>
        </el-table-column>
        <el-table-column prop="generated" label="生成数" width="80" align="center" />
        <el-table-column prop="confirmed" label="确认数" width="80" align="center" />
        <el-table-column label="有效率" width="90" align="center">
          <template #default="{ row }">{{ fmtPct(row.validRate) }}</template>
        </el-table-column>
        <el-table-column prop="executed" label="执行数" width="80" align="center" />
        <el-table-column prop="passed" label="通过数" width="80" align="center" />
        <el-table-column label="可执行率" width="90" align="center">
          <template #default="{ row }">{{ fmtPct(row.executableRate) }}</template>
        </el-table-column>
        <el-table-column label="断言通过率" width="100" align="center">
          <template #default="{ row }">
            <el-tag :type="passRateTone(row.passRate)" size="small">{{ fmtPct(row.passRate) }}</el-tag>
          </template>
        </el-table-column>
      </el-table>

      <el-row :gutter="16" class="mt-12">
        <el-col :span="12">
          <div class="sub-title">按生成模型</div>
          <el-table :data="quality?.byModel || []" size="small" border>
            <el-table-column prop="group" label="模型" min-width="120" show-overflow-tooltip />
            <el-table-column prop="generated" label="生成" width="70" align="center" />
            <el-table-column prop="confirmed" label="确认" width="70" align="center" />
            <el-table-column label="有效率" width="80" align="center">
              <template #default="{ row }">{{ fmtPct(row.validRate) }}</template>
            </el-table-column>
            <el-table-column label="通过率" width="80" align="center">
              <template #default="{ row }">{{ fmtPct(row.passRate) }}</template>
            </el-table-column>
          </el-table>
        </el-col>
        <el-col :span="12">
          <div class="sub-title">按 Prompt 版本</div>
          <el-table :data="quality?.byPrompt || []" size="small" border>
            <el-table-column prop="group" label="Prompt 版本" min-width="120" show-overflow-tooltip />
            <el-table-column prop="generated" label="生成" width="70" align="center" />
            <el-table-column prop="confirmed" label="确认" width="70" align="center" />
            <el-table-column label="有效率" width="80" align="center">
              <template #default="{ row }">{{ fmtPct(row.validRate) }}</template>
            </el-table-column>
            <el-table-column label="通过率" width="80" align="center">
              <template #default="{ row }">{{ fmtPct(row.passRate) }}</template>
            </el-table-column>
          </el-table>
        </el-col>
      </el-row>
    </SectionCard>

    <!-- 生成参数埋点记录：每次 AI 生成落库的参数快照，用于复现实验条件 -->
    <SectionCard
      v-if="loaded && !loadError"
      class="section"
      title="生成参数埋点记录"
      description="每次 AI 生成落库的参数快照（模型 / 温度 / Prompt 版本 / 重试次数），用于复现实验条件"
    >
      <el-table :data="records" size="small" border>
        <el-table-column prop="id" label="ID" width="70" align="center" />
        <el-table-column prop="projectName" label="项目" min-width="110" show-overflow-tooltip />
        <el-table-column prop="apiName" label="接口" min-width="130" show-overflow-tooltip />
        <el-table-column prop="model" label="模型" min-width="120" show-overflow-tooltip />
        <el-table-column label="温度" width="70" align="center">
          <template #default="{ row }">{{ row.temperature ?? '—' }}</template>
        </el-table-column>
        <el-table-column prop="promptVersion" label="Prompt" width="80" align="center" />
        <el-table-column label="重试" width="80" align="center">
          <template #default="{ row }">{{ row.retryUsed ?? 0 }} / {{ row.maxRetry ?? 0 }}</template>
        </el-table-column>
        <el-table-column label="生成/确认" width="100" align="center">
          <template #default="{ row }">{{ row.generatedCount ?? 0 }} / {{ row.confirmedCount ?? 0 }}</template>
        </el-table-column>
        <el-table-column label="状态" width="100" align="center">
          <template #default="{ row }">
            <el-tag :type="row.status === 'SUCCESS' ? 'success' : 'danger'" size="small">{{ row.status }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="完成时间" width="150">
          <template #default="{ row }">{{ formatDateTime(row.createdAt) }}</template>
        </el-table-column>
      </el-table>
      <el-pagination
        class="mt-12"
        layout="total, prev, pager, next"
        :total="recordTotal"
        :page-size="recordPageSize"
        :current-page="recordPage"
        @current-change="onRecordPage"
      />
    </SectionCard>

    <!-- 归因准确率 -->
    <SectionCard
      v-if="loaded && !loadError"
      class="section"
      title="归因准确率评估"
      description="LLM 失败归因与人工确认结论的比对，用来说明归因结果是否可信"
    >
      <div class="kpi-grid">
        <div v-for="k in attrKpis" :key="k.label" class="kpi">
          <div class="kpi-value" :style="{ color: toneColor(k.tone) }">{{ k.value }}</div>
          <div class="kpi-label">{{ k.label }}</div>
        </div>
      </div>
      <el-table :data="attr?.byCategory || []" size="small" border class="mt-12">
        <el-table-column label="LLM 分类" min-width="120">
          <template #default="{ row }">{{ categoryLabel(row.category) }}</template>
        </el-table-column>
        <el-table-column prop="analyzed" label="分析数" width="90" align="center" />
        <el-table-column prop="confirmed" label="已确认" width="90" align="center" />
        <el-table-column prop="correct" label="确认正确" width="90" align="center" />
        <el-table-column prop="corrected" label="人工修正" width="90" align="center" />
        <el-table-column label="准确率" width="100" align="center">
          <template #default="{ row }">
            <el-tag :type="passRateTone(row.accuracy)" size="small">{{ fmtPct(row.accuracy) }}</el-tag>
          </template>
        </el-table-column>
      </el-table>
      <div class="sub-title mt-12">最近人工确认样本（含修正）</div>
      <el-table :data="attr?.recentSamples || []" size="small" border>
        <el-table-column prop="id" label="ID" width="70" align="center" />
        <el-table-column label="LLM 分类" width="130">
          <template #default="{ row }">{{ categoryLabel(row.category) }}</template>
        </el-table-column>
        <el-table-column label="确认分类" width="130">
          <template #default="{ row }">{{ categoryLabel(row.confirmedCategory) }}</template>
        </el-table-column>
        <el-table-column label="结果" width="110" align="center">
          <template #default="{ row }">
            <el-tag :type="row.corrected ? 'warning' : 'success'" size="small">
              {{ row.corrected ? '已修正' : '确认正确' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="确认时间" width="160">
          <template #default="{ row }">{{ formatDateTime(row.confirmedAt) }}</template>
        </el-table-column>
      </el-table>
    </SectionCard>
  </div>
</template>

<script setup>
import { ref, computed, onMounted, onBeforeUnmount, nextTick } from 'vue'
import * as echarts from 'echarts'
import { listProjects } from '../api/project'
import { getGenerationQuality, getAttributionAccuracy, getGenerationRecords } from '../api/stats'
import ErrorState from '../components/ErrorState.vue'
import PageHeader from '../components/PageHeader.vue'
import SectionCard from '../components/SectionCard.vue'
import { passRateTone } from '../utils/metrics'
import { scenarioLabel } from '../utils/scenario'
import { AXIS_LINE, AXIS_TEXT, SERIES_BRAND, SERIES_SUCCESS, SERIES_WARNING, SPLIT_LINE } from '../utils/chart'
import { formatDateTime } from '../utils/datetime'

const projectId = ref(null)
const projects = ref([])
const loading = ref(false)
// 首屏骨架 / 加载失败：统计页的数据全来自接口，失败了不能装作「暂无数据」
const loaded = ref(false)
const loadError = ref(false)
const quality = ref(null)
const attr = ref(null)
const records = ref([])
const recordPage = ref(1)
const recordPageSize = ref(10)
const recordTotal = ref(0)
const chartRef = ref(null)
let chart = null

// KPI 数值配色：只认四种语义，色值全部来自设计令牌
const TONE_COLOR = {
  neutral: 'var(--text-1)',
  success: 'var(--success)',
  warning: 'var(--warning)',
  danger: 'var(--danger)',
}
const toneColor = (tone) => TONE_COLOR[tone] || TONE_COLOR.neutral

// 只有「数值本身有好坏方向」的比率才染色，且分档与列表里的通过率共用同一套阈值；
// 纯计数字段保持中性，不为了视觉热闹而分色。
const qualityKpis = computed(() => {
  const o = quality.value?.overall || {}
  return [
    { label: '生成 / 确认用例', value: `${o.generated ?? 0} / ${o.confirmed ?? 0}`, tone: 'neutral' },
    { label: '用例有效率', value: fmtPct(o.validRate), tone: passRateTone(o.validRate) },
    { label: '断言通过率', value: fmtPct(o.passRate), tone: passRateTone(o.passRate) },
    { label: '可执行率', value: fmtPct(o.executableRate), tone: passRateTone(o.executableRate) },
  ]
})

const hasQualityData = computed(() => (quality.value?.overall?.generated ?? 0) > 0)

const attrKpis = computed(() => {
  const a = attr.value || {}
  return [
    { label: '归因分析总数', value: a.totalAnalyzed ?? 0, tone: 'neutral' },
    { label: '已人工确认', value: a.totalConfirmed ?? 0, tone: 'neutral' },
    { label: '确认正确', value: a.correct ?? 0, tone: 'success' },
    { label: '人工修正', value: a.corrected ?? 0, tone: 'warning' },
    { label: '归因准确率', value: fmtPct(a.accuracy), tone: passRateTone(a.accuracy) },
  ]
})

function fmtPct(v) {
  if (v == null || isNaN(Number(v))) return '—'
  return `${Number(v).toFixed(1)}%`
}
function categoryLabel(c) {
  return (
    { assert_error: '断言问题', data_error: '数据异常', env_error: '环境问题', real_defect: '真实缺陷' }[c] || c || '—'
  )
}
async function loadAll() {
  loading.value = true
  loadError.value = false
  try {
    const pid = projectId.value || undefined
    const [q, a] = await Promise.all([getGenerationQuality(pid), getAttributionAccuracy(pid)])
    quality.value = q
    attr.value = a
    loaded.value = true
    await loadRecords()
    await nextTick()
    renderChart()
  } catch (e) {
    loadError.value = true
  } finally {
    loading.value = false
  }
}

async function loadRecords() {
  const page = await getGenerationRecords(projectId.value || undefined, recordPage.value, recordPageSize.value)
  records.value = page.records || []
  recordTotal.value = page.total || 0
}

function onRecordPage(p) {
  recordPage.value = p
  loadRecords()
}

function renderChart() {
  if (!chartRef.value) return
  if (!chart) chart = echarts.init(chartRef.value)
  const byScenario = quality.value?.byScenario || []
  chart.setOption({
    textStyle: { fontFamily: 'inherit' },
    tooltip: { trigger: 'axis', valueFormatter: (v) => (v == null ? '—' : `${v}%`) },
    legend: { data: ['有效率', '可执行率', '断言通过率'], top: 0, textStyle: AXIS_TEXT },
    grid: { left: 10, right: 10, top: 42, bottom: 4, containLabel: true },
    xAxis: {
      type: 'category',
      data: byScenario.map((x) => scenarioLabel(x.group)),
      axisLabel: AXIS_TEXT,
      axisLine: { lineStyle: { color: AXIS_LINE } },
      axisTick: { show: false },
    },
    yAxis: {
      type: 'value',
      max: 100,
      name: '百分比 %',
      nameTextStyle: AXIS_TEXT,
      axisLabel: { ...AXIS_TEXT, formatter: '{value}%' },
      splitLine: { lineStyle: { color: SPLIT_LINE } },
    },
    series: [
      { name: '有效率', type: 'bar', barMaxWidth: 36, data: byScenario.map((x) => x.validRate), itemStyle: { color: SERIES_SUCCESS } },
      { name: '可执行率', type: 'bar', barMaxWidth: 36, data: byScenario.map((x) => x.executableRate), itemStyle: { color: SERIES_BRAND } },
      { name: '断言通过率', type: 'bar', barMaxWidth: 36, data: byScenario.map((x) => x.passRate), itemStyle: { color: SERIES_WARNING } },
    ],
  })
}

function onResize() {
  if (chart) chart.resize()
}

onMounted(async () => {
  try {
    projects.value = (await listProjects()) || []
  } catch (e) {
    projects.value = []
  }
  await loadAll()
  window.addEventListener('resize', onResize)
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', onResize)
  if (chart) {
    chart.dispose()
    chart = null
  }
})
</script>

<style scoped>
.stats-page {
  padding: 4px;
}
.section {
  margin-bottom: var(--sp-4);
}

/* 首屏占位：先占住统计区的高度，避免加载时页面塌成空白、数据回来后再跳一下 */
.stats-skeleton {
  width: 100%;
  height: 260px;
}
.sub-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--text-2);
  margin-bottom: var(--sp-2);
}
/* auto-fit 会收掉空轨道：5 个指标也能撑满整行，不像固定栅格那样在右侧留个洞 */
.kpi-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(148px, 1fr));
  gap: var(--sp-3);
}
.kpi {
  padding: 12px 14px;
  border: 1px solid var(--border);
  border-radius: var(--r-ctl);
  background: var(--surface-2);
}
.kpi-value {
  font-size: 22px;
  font-weight: 600;
  line-height: 1.2;
  letter-spacing: -0.01em;
  color: var(--text-1);
  font-variant-numeric: tabular-nums;
}
.kpi-label {
  margin-top: var(--sp-1);
  font-size: 12px;
  color: var(--text-3);
}
.chart-box {
  height: 260px;
  margin-top: var(--sp-4);
}
.mt-12 {
  margin-top: var(--sp-3);
}
</style>
