<script setup>
import { ref, computed, onMounted, onBeforeUnmount, nextTick } from 'vue'
import { useRouter } from 'vue-router'
import * as echarts from 'echarts'
import { ElMessage } from 'element-plus'
import request from '../api/request'
import { getDashboardOverview } from '../api/dashboard'
import { createProject } from '../api/project'
import { importApiFile } from '../api/apiInfo'
import { useAuthStore } from '../store/auth'
import PageHeader from '../components/PageHeader.vue'
import SectionCard from '../components/SectionCard.vue'
import StatCard from '../components/StatCard.vue'
import StatusTag from '../components/StatusTag.vue'
import { AXIS_LABEL, AXIS_LINE, SPLIT_LINE, SERIES_BRAND as SERIES_LINE, SERIES_SUCCESS as SERIES_BAR } from '../utils/chart'
import EmptyState from '../components/EmptyState.vue'
import ErrorState from '../components/ErrorState.vue'
import dummySpec from '../assets/dummyjson-openapi.json'
import { projectRoleLabel, projectRoleType } from '../utils/projectRole'
import { formatDateTime } from '../utils/datetime'

const router = useRouter()
const authStore = useAuthStore()

const overview = ref(null)
const health = ref(null)
const loading = ref(false)
// loaded 区分首屏与刷新：首屏给骨架屏，刷新保留旧数据；
// loadError 只在「一块数据都没有」时才接管页面，避免刷新失败把已有内容清空
const loaded = ref(false)
const loadError = ref(false)
const importing = ref(false)

const stats = computed(() => overview.value?.stats || {})
const projects = computed(() => overview.value?.projects || [])
const trend = computed(() => overview.value?.trend || [])
const failTop = computed(() => overview.value?.failTop || [])
const recentExecutions = computed(() => overview.value?.recentExecutions || [])
const activities = computed(() => overview.value?.activities || [])
const hasProjects = computed(() => projects.value.length > 0)

const backendOnline = computed(() => health.value?.status === 'ok')
const dbOk = computed(() => !!health.value?.db)

const triggerText = (t) => ({ 1: '手动', 2: '定时', 3: 'CI' })[t] || '未知'

function fmtDuration(ms) {
  if (ms == null) return '—'
  if (ms < 1000) return `${ms} ms`
  return `${(ms / 1000).toFixed(2)} s`
}
function fmtRate(v) {
  if (v == null) return '—'
  return `${Number(v).toFixed(1)}%`
}

// ---------- 指标卡数据 ----------
// 通过率迷你趋势线：取最近 12 次有记录的通过率
const passRateSpark = computed(() =>
  trend.value
    .filter((p) => p.passRate != null)
    .slice(-12)
    .map((p) => Number(p.passRate))
)

const kpis = computed(() => [
  { key: 'project', label: '项目数', value: stats.value.projectCount ?? 0, icon: 'Folder', tone: 'brand', hint: '我参与的项目' },
  { key: 'api', label: '接口总数', value: stats.value.apiCount ?? 0, icon: 'Document', tone: 'success', hint: '已导入文档的接口' },
  { key: 'case', label: '用例总数', value: stats.value.caseCount ?? 0, icon: 'Tickets', tone: 'warning', hint: 'AI 生成 + 手工用例' },
  { key: 'exec', label: '累计执行', value: stats.value.executionCount ?? 0, icon: 'VideoPlay', tone: 'violet', hint: '含手动 / 定时 / CI' },
  {
    key: 'pass',
    label: '整体通过率',
    value: stats.value.passRate == null ? '—' : Number(stats.value.passRate).toFixed(1),
    unit: stats.value.passRate == null ? '' : '%',
    icon: 'TrendCharts',
    tone:
      stats.value.passRate == null
        ? 'info'
        : stats.value.passRate >= 90
          ? 'success'
          : stats.value.passRate >= 60
            ? 'warning'
            : 'danger',
    spark: passRateSpark.value,
    hint: passRateSpark.value.length ? `近 ${passRateSpark.value.length} 次执行` : '暂无执行记录',
  },
])

// ---------- 项目卡数据 ----------
// 项目最近执行状态（对应 StatusTag 的字典键）
function lastExecStatus(card) {
  if (card.lastStatus == null) return 'never'
  if (card.lastStatus === 0) return 'running'
  return (card.lastPassRate ?? 0) >= 99.9 ? 'allPassed' : 'hasFailed'
}

// 执行记录状态（对应 StatusTag 的字典键）
function execStatus(row) {
  if (row.status !== 1) return 'running'
  return (row.failed ?? 0) > 0 ? 'hasFailed' : 'allPassed'
}

const coverageColor = (rate) => (rate >= 90 ? 'var(--success)' : 'var(--brand-500)')

async function load() {
  loading.value = true
  loadError.value = false
  try {
    overview.value = await getDashboardOverview()
    loaded.value = true
    await nextTick()
    renderChart()
  } catch (e) {
    loadError.value = true
  } finally {
    loading.value = false
  }
}

async function loadHealth() {
  try {
    health.value = await request.get('/health')
  } catch (e) {
    health.value = null
  }
}

async function importSample() {
  importing.value = true
  try {
    const proj = await createProject({
      name: 'DummyJSON 示例项目',
      description: '一键导入的示例项目：演示 OpenAPI 导入、AI 生成用例与执行报告（基于 DummyJSON 免费公开 API）',
    })
    const file = new File([JSON.stringify(dummySpec)], 'dummyjson-openapi.json', { type: 'application/json' })
    await importApiFile(proj.id, file)
    ElMessage.success('示例项目导入成功，共 7 个接口')
    await load()
  } catch (e) {
    ElMessage.error('导入失败：' + (e?.message || '请稍后重试'))
  } finally {
    importing.value = false
  }
}

function goProject(id) {
  router.push(`/projects/${id}`)
}
function goProjects() {
  router.push('/projects')
}

// ---------- ECharts 趋势图 ----------
const chartEl = ref(null)
let chart = null

function renderChart() {
  if (!chartEl.value) return
  if (!trend.value.length) {
    if (chart) {
      chart.dispose()
      chart = null
    }
    return
  }
  if (!chart) {
    chart = echarts.init(chartEl.value)
  }
  const labels = trend.value.map((p, i) => `#${i + 1}`)
  chart.setOption({
    textStyle: { fontFamily: 'inherit' },
    tooltip: {
      trigger: 'axis',
      formatter(params) {
        const idx = params[0]?.dataIndex ?? 0
        const p = trend.value[idx]
        if (!p) return ''
        const lines = params.map((it) => `${it.marker}${it.seriesName}：${it.value}`).join('<br/>')
        return [
          `<b>${p.projectName || ''}</b>`,
          `时间：${formatDateTime(p.startedAt)}`,
          lines,
          `用例数：${p.totalCases ?? '—'} · 耗时：${fmtDuration(p.durationMs)}`,
        ].join('<br/>')
      },
    },
    legend: { data: ['通过率 %', '耗时 ms'], top: 0, textStyle: { color: AXIS_LABEL, fontSize: 12 } },
    grid: { left: 10, right: 10, top: 42, bottom: 8, containLabel: true },
    xAxis: {
      type: 'category',
      data: labels,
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
        data: trend.value.map((p) => p.passRate),
        areaStyle: { opacity: 0.12 },
        itemStyle: { color: SERIES_LINE },
      },
      {
        name: '耗时 ms',
        type: 'bar',
        yAxisIndex: 1,
        barWidth: '40%',
        data: trend.value.map((p) => p.durationMs ?? 0),
        itemStyle: { color: SERIES_BAR, opacity: 0.5, borderRadius: [3, 3, 0, 0] },
      },
    ],
  })
}

function onResize() {
  chart?.resize()
}

onMounted(async () => {
  await Promise.all([load(), loadHealth()])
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

<template>
  <div v-loading="loading" class="dashboard">
    <PageHeader
      title="概览"
      :description="`你好，${authStore.nickname || ''}，这里是你的接口测试工作台`"
    >
      <template #meta>
        <el-tag :type="backendOnline ? 'success' : 'danger'" size="small" effect="plain" disable-transitions>
          {{ backendOnline ? '后端在线' : '后端离线' }}
        </el-tag>
        <el-tag :type="dbOk ? 'success' : 'danger'" size="small" effect="plain" disable-transitions>
          数据库{{ dbOk ? '正常' : '异常' }}
        </el-tag>
        <span v-if="health?.time" class="head-time">服务器时间 {{ health.time }}</span>
      </template>
    </PageHeader>

    <!-- 加载失败：先说明白是「没读到数据」而不是「没有数据」，再给重试 -->
    <ErrorState
      v-if="loadError && !overview"
      description="工作台数据没能加载出来，重试一次即可"
      :retrying="loading"
      @retry="load"
    />

    <!-- 首屏骨架：先占住 KPI 与两张卡片的形状 -->
    <template v-else-if="!loaded">
      <div class="kpi-grid">
        <el-skeleton v-for="i in 5" :key="i" animated>
          <template #template>
            <el-skeleton-item variant="rect" class="kpi-skeleton" />
          </template>
        </el-skeleton>
      </div>
      <div class="split-grid">
        <el-skeleton v-for="i in 2" :key="i" animated>
          <template #template>
            <el-skeleton-item variant="rect" class="panel-skeleton" />
          </template>
        </el-skeleton>
      </div>
    </template>

    <!-- ============ 空状态：引导 + 一键示例 ============ -->
    <SectionCard v-else-if="!hasProjects" title="欢迎使用 APIGenTest" description="基于大模型的接口自动化测试平台">
      <p class="empty-desc">
        导入 OpenAPI 文档，AI 自动生成可执行测试用例，一键执行并生成报告与失败归因。还没有项目，先花 1 分钟上手：
      </p>
      <el-steps direction="vertical" :active="1" class="empty-steps">
        <el-step title="新建项目" description="在「项目管理」中创建一个测试项目" />
        <el-step title="导入接口文档" description="导入 OpenAPI / Swagger 文档，系统自动解析出接口列表" />
        <el-step title="AI 生成并执行用例" description="大模型自动生成用例，执行后查看报告与失败归因" />
      </el-steps>
      <div class="empty-actions">
        <el-button type="primary" size="large" :loading="importing" @click="importSample">
          <el-icon style="margin-right: 6px"><Download /></el-icon>
          {{ importing ? '正在导入…' : '一键导入示例项目（DummyJSON）' }}
        </el-button>
        <el-button size="large" @click="goProjects">前往项目管理</el-button>
      </div>
    </SectionCard>

    <!-- ============ 有数据：完整工作台 ============ -->
    <template v-else>
      <!-- KPI -->
      <div class="kpi-grid">
        <StatCard
          v-for="k in kpis"
          :key="k.key"
          :label="k.label"
          :value="k.value"
          :unit="k.unit || ''"
          :hint="k.hint || ''"
          :icon="k.icon"
          :tone="k.tone"
          :spark="k.spark || []"
        />
      </div>

      <!-- 趋势 + 动态 -->
      <div class="split-grid">
        <SectionCard title="执行通过率 / 耗时趋势" :description="`最近 ${trend.length} 次执行`">
          <template #actions>
            <el-tag v-if="stats.taskCount > 0" type="warning" effect="plain" size="small" disable-transitions>
              启用定时任务 {{ stats.taskCount }}
            </el-tag>
          </template>
          <div v-if="trend.length" ref="chartEl" class="chart-box" />
          <EmptyState
            v-else
            icon="TrendCharts"
            title="暂无执行记录"
            description="去项目里跑一次用例，这里就会出现通过率与耗时趋势"
          />
        </SectionCard>

        <SectionCard title="最近动态" flush>
          <div class="activity-scroll" :class="{ 'is-empty': !activities.length }">
            <el-timeline v-if="activities.length">
              <el-timeline-item
                v-for="(a, i) in activities"
                :key="i"
                :timestamp="formatDateTime(a.time)"
                :type="a.type === 'execution' ? 'primary' : 'warning'"
              >
                <div class="activity-title">{{ a.title }}</div>
                <div v-if="a.content" class="activity-content">{{ a.content }}</div>
              </el-timeline-item>
            </el-timeline>
            <EmptyState v-else icon="Bell" title="暂无动态" description="项目与执行事件会显示在这里" />
          </div>
        </SectionCard>
      </div>

      <!-- 项目概览 -->
      <SectionCard title="项目概览" description="按最近一次执行情况汇总">
        <template #actions>
          <el-button link type="primary" @click="goProjects">全部项目 →</el-button>
        </template>
        <div v-if="projects.length" class="proj-grid">
          <article
            v-for="card in projects"
            :key="card.projectId"
            class="proj-card"
            @click="goProject(card.projectId)"
          >
            <header class="pj-head">
              <div class="pj-name" :title="card.name">{{ card.name }}</div>
            <el-tag :type="projectRoleType(card.myRole)" size="small" effect="plain" disable-transitions>
              {{ projectRoleLabel(card.myRole) }}
              </el-tag>
            </header>
            <div class="pj-body">
              <div class="pj-ring">
                <el-progress
                  type="dashboard"
                  :width="78"
                  :percentage="Math.min(100, Number(card.coverageRate || 0))"
                  :color="coverageColor(Number(card.coverageRate || 0))"
                  :format="() => `${Number(card.coverageRate || 0).toFixed(0)}%`"
                />
                <span class="pj-ring-label">接口覆盖</span>
              </div>
              <div class="pj-metrics">
                <!-- 这里只放事实：覆盖率已由左侧圆环表达，再画一条同样的进度条是重复；
                     用例数没有分母，画进度条只会让人误以为它代表某种完成度。 -->
                <div class="pj-metric">
                  <span class="pj-label">接口数</span>
                  <b class="tnum">{{ card.apiCount }}</b>
                </div>
                <div class="pj-metric">
                  <span class="pj-label">用例数</span>
                  <b class="tnum">{{ card.caseCount }}</b>
                </div>
                <div class="pj-metric">
                  <span class="pj-label">最近执行</span>
                  <StatusTag :status="lastExecStatus(card)" />
                </div>
              </div>
            </div>
            <footer class="pj-foot">
              <span>{{ card.lastExecutedAt ? formatDateTime(card.lastExecutedAt) : '尚未执行' }}</span>
              <span v-if="card.lastPassRate != null">
                通过率 <b :class="(card.lastPassRate ?? 0) >= 90 ? 'pass' : 'fail'">{{ fmtRate(card.lastPassRate) }}</b>
              </span>
            </footer>
          </article>
        </div>
        <EmptyState v-else title="还没有项目" description="在「项目管理」中创建第一个项目" />
      </SectionCard>

      <!-- 最近执行 + 失败 TOP -->
      <div class="split-grid">
        <SectionCard title="最近执行" flush>
          <el-table v-if="recentExecutions.length" :data="recentExecutions" size="small">
            <el-table-column label="时间" width="138">
              <template #default="{ row }"><span class="tnum">{{ formatDateTime(row.startedAt) }}</span></template>
            </el-table-column>
            <el-table-column label="项目" prop="projectName" min-width="102" show-overflow-tooltip />
            <el-table-column label="触发" width="62">
              <template #default="{ row }">
                <el-tag size="small" effect="plain" disable-transitions>{{ triggerText(row.triggerType) }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="结果" width="88">
              <template #default="{ row }"><StatusTag :status="execStatus(row)" /></template>
            </el-table-column>
            <el-table-column label="通过 / 失败" width="90" align="right">
              <template #default="{ row }">
                <span class="tnum"><b class="pass">{{ row.passed ?? 0 }}</b> / <b :class="(row.failed ?? 0) > 0 ? 'fail' : ''">{{ row.failed ?? 0 }}</b></span>
              </template>
            </el-table-column>
            <el-table-column label="耗时" width="74" align="right">
              <template #default="{ row }"><span class="tnum">{{ fmtDuration(row.durationMs) }}</span></template>
            </el-table-column>
          </el-table>
          <EmptyState v-else icon="VideoPlay" title="暂无执行记录" description="去项目里跑一次用例吧" />
        </SectionCard>

        <SectionCard :title="`失败用例 TOP${failTop.length || ''}`" description="按累计失败次数排序">
          <div v-if="failTop.length" class="fail-top">
            <div v-for="(f, i) in failTop" :key="f.caseId" class="fail-item">
              <div class="fail-rank" :class="i < 3 ? 'hot' : ''">{{ i + 1 }}</div>
              <div class="fail-body">
                <div class="fail-name" :title="f.caseName">{{ f.caseName }}</div>
                <div class="fail-meta">
                  <el-tag size="small" type="danger" effect="plain" disable-transitions>{{ f.failCount }} 次</el-tag>
                  <span class="fail-project">{{ f.projectName }}</span>
                </div>
                <div v-if="f.lastError" class="fail-error" :title="f.lastError">{{ f.lastError }}</div>
              </div>
            </div>
          </div>
          <EmptyState v-else icon="CircleCheck" title="暂无失败用例" description="最近没有失败记录，保持住" />
        </SectionCard>
      </div>
    </template>
  </div>
</template>

<style scoped>
.dashboard {
  display: flex;
  flex-direction: column;
  gap: var(--sp-4);
  min-height: 60vh;
}

.head-time {
  font-size: 12px;
  color: var(--text-3);
}

.kpi-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(190px, 1fr));
  gap: var(--sp-4);
}

/* 首屏骨架的高度贴近真实卡片，数据回来时不会带着整页跳一下 */
.kpi-skeleton {
  width: 100%;
  height: 104px;
}

.panel-skeleton {
  width: 100%;
  height: 320px;
}

.split-grid {
  display: grid;
  grid-template-columns: 1.4fr 1fr;
  align-items: start;
  gap: var(--sp-4);
}

@media (max-width: 1100px) {
  .split-grid {
    grid-template-columns: 1fr;
  }
}

/* ---------------- 趋势图 / 动态 ---------------- */
.chart-box {
  height: 300px;
}

.activity-scroll {
  /* 与左侧趋势图卡等高（图 300 + 内边距 32），避免并排两张卡一高一矮 */
  height: 332px;
  overflow-y: auto;
  padding: 12px 16px 4px;
}

.activity-scroll.is-empty {
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 0;
}

.activity-scroll :deep(.el-timeline) {
  padding-left: 2px;
}

.activity-title {
  font-size: 13px;
  color: var(--text-1);
}

.activity-content {
  margin-top: 2px;
  font-size: 12px;
  color: var(--text-3);
}

/* ---------------- 项目卡 ---------------- */
.proj-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(320px, 1fr));
  gap: var(--sp-4);
}

.proj-card {
  padding: 16px;
  border: 1px solid var(--border);
  border-radius: var(--r-card);
  background: var(--surface);
  box-shadow: var(--shadow-sm);
  cursor: pointer;
  transition: box-shadow var(--dur) var(--ease), transform var(--dur) var(--ease),
    border-color var(--dur) var(--ease);
}

.proj-card:hover {
  transform: translateY(-1px);
  border-color: var(--border-strong);
  box-shadow: var(--shadow-md);
}

.pj-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--sp-2);
  margin-bottom: 12px;
}

.pj-name {
  font-size: 14px;
  font-weight: 600;
  color: var(--text-1);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.pj-body {
  display: flex;
  align-items: center;
  gap: 16px;
}

.pj-ring {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 2px;
  flex-shrink: 0;
}

.pj-ring-label {
  font-size: 11px;
  color: var(--text-3);
}

.pj-metrics {
  flex: 1;
  min-width: 0;
  display: grid;
  gap: 9px;
}

.pj-metric {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  font-size: 12px;
}

.pj-label {
  color: var(--text-2);
}

.pj-metric b {
  font-weight: 600;
  color: var(--text-1);
}

.pj-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--sp-2);
  margin-top: 14px;
  padding-top: 12px;
  border-top: 1px solid var(--border);
  font-size: 12px;
  color: var(--text-3);
}

.pj-foot b {
  font-variant-numeric: tabular-nums;
}

/* ---------------- 失败 TOP ---------------- */
.fail-top {
  max-height: 330px;
  overflow-y: auto;
}

.fail-item {
  display: flex;
  gap: 10px;
  padding: 9px 0;
  border-bottom: 1px dashed var(--border);
}

.fail-item:last-child {
  border-bottom: none;
}

.fail-rank {
  flex-shrink: 0;
  width: 22px;
  height: 22px;
  border-radius: var(--r-pill);
  background: var(--surface-2);
  color: var(--text-3);
  font-size: 12px;
  line-height: 22px;
  text-align: center;
  font-variant-numeric: tabular-nums;
}

.fail-rank.hot {
  background: var(--danger-bg);
  color: var(--danger-text);
  font-weight: 600;
}

.fail-body {
  flex: 1;
  min-width: 0;
}

.fail-name {
  font-size: 13px;
  color: var(--text-1);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.fail-meta {
  display: flex;
  align-items: center;
  gap: var(--sp-2);
  margin: 3px 0;
}

.fail-project {
  font-size: 12px;
  color: var(--text-3);
}

.fail-error {
  font-family: var(--font-mono);
  font-size: 12px;
  color: var(--danger-text);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

/* ---------------- 数值色彩 ---------------- */
.pass {
  color: var(--success);
  font-weight: 600;
}

.fail {
  color: var(--danger);
  font-weight: 600;
}

/* ---------------- 空状态引导 ---------------- */
.empty-desc {
  margin: 0 0 var(--sp-4);
  font-size: 13px;
  color: var(--text-2);
  line-height: 1.7;
}

.empty-steps {
  max-width: 520px;
  margin-bottom: var(--sp-5);
}

.empty-actions {
  display: flex;
  align-items: center;
  gap: var(--sp-3);
  flex-wrap: wrap;
}
</style>
