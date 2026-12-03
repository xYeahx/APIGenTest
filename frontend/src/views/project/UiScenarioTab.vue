<script setup>
import { ref, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { confirmAction } from '../../utils/confirm'
import {
  listUiScenarios,
  createUiScenario,
  getUiScenario,
  updateUiScenario,
  deleteUiScenario,
  saveUiScenarioSteps,
  runUiScenario,
  listUiElements,
} from '../../api/ui'
import { listEnvironments } from '../../api/environment'
import { listCases } from '../../api/case'
import { getExecution, listExecutionDetails, listExecutions } from '../../api/execution'
import StatusTag from '../../components/StatusTag.vue'
import EmptyState from '../../components/EmptyState.vue'
import ErrorState from '../../components/ErrorState.vue'
import TableSkeleton from '../../components/TableSkeleton.vue'
import UiStepTimeline from '../../components/UiStepTimeline.vue'
import ExecutionResultView from '../../components/ExecutionResultView.vue'

// UI 场景编排：左侧场景列表，右侧「配置 + 步骤表格 + 添加步骤」
const props = defineProps({
  projectId: { type: Number, required: true },
  readonly: { type: Boolean, default: false },
})

const STEP_TYPES = [
  { value: 'navigate', label: '打开页面' },
  { value: 'input', label: '输入' },
  { value: 'click', label: '点击' },
  { value: 'wait', label: '等待' },
  { value: 'assert', label: '断言' },
]

const ASSERT_TYPES = [
  { value: 'element_exists', label: '元素存在', needElement: true, needExpected: false },
  { value: 'text_exists', label: '页面包含文本', needElement: false, needExpected: true },
  { value: 'element_text', label: '元素文本', needElement: true, needExpected: true },
  { value: 'element_attr', label: '元素属性', needElement: true, needExpected: true, needAttr: true },
  { value: 'page_url', label: '页面地址', needElement: false, needExpected: true },
  { value: 'page_title', label: '页面标题', needElement: false, needExpected: true },
]

const OPS = [
  { value: 'contains', label: '包含' },
  { value: 'eq', label: '等于' },
  { value: 'not_contains', label: '不包含' },
]

// ---------- 左侧：场景列表 ----------
const scenarios = ref([])
const scenariosLoading = ref(false)
const scenariosLoaded = ref(false)
const scenariosError = ref(false)
const keyword = ref('')
const currentId = ref(null)

// ---------- 右侧：场景详情 ----------
const detail = ref(null)
const detailLoading = ref(false)
const dirty = ref(false)
const saving = ref(false)
const envs = ref([])
const elements = ref([])
const preCases = ref([])

// ---------- 执行 ----------
const running = ref(false)
const lastExecutionId = ref(null)
const lastSummary = ref(null)
const resultVisible = ref(false)
const timelineVisible = ref(false)
const timelineDetailId = ref(null)

// ---------- 添加/编辑步骤 ----------
const editingStepIndex = ref(-1)
const stepForm = ref(emptyStepForm())

const newScenarioVisible = ref(false)
const newScenarioForm = ref({ name: '', description: '', environmentId: null })

function stepTypeLabel(type) {
  return STEP_TYPES.find((t) => t.value === type)?.label || type
}

function elementName(id) {
  if (!id) return null
  return elements.value.find((e) => e.id === id)?.name || `#${id}`
}

function emptyStepForm() {
  return {
    stepType: 'navigate',
    name: '',
    elementId: null,
    url: '',
    value: '',
    clear: true,
    waitMode: 'element',
    ms: 1000,
    timeoutMs: 10000,
    asserts: [],
  }
}

function newAssert() {
  return { type: 'element_exists', elementId: null, attr: '', op: 'contains', expected: '' }
}

// 与后端 UiScenarioServiceImpl.DEFAULT_CONFIG 对齐：后端只存显式配置，
// 前端补齐缺省值，运行配置的复选/数字控件才不会显示成 undefined
const DEFAULT_CONFIG = {
  browser: 'chrome',
  headless: true,
  windowWidth: 1280,
  windowHeight: 720,
  stepTimeoutMs: 15000,
  waitBeforeMs: 0,
  waitAfterMs: 0,
  screenshotOnFail: true,
  screenshotOnEveryStep: false,
  ignoreCertError: true,
}

function normalizeScenario(s) {
  if (!s) return s
  return {
    ...s,
    preCaseIds: s.preCaseIds || [],
    steps: s.steps || [],
    config: { ...DEFAULT_CONFIG, ...(s.config || {}) },
  }
}

function assertTypeMeta(type) {
  return ASSERT_TYPES.find((t) => t.value === type) || { needElement: true, needExpected: true }
}

function assertSummary(assertItem) {
  const meta = assertTypeMeta(assertItem.type)
  const label = ASSERT_TYPES.find((t) => t.value === assertItem.type)?.label || assertItem.type
  const target = meta.needElement ? elementName(assertItem.elementId) || '未指定元素' : ''
  const opLabel = OPS.find((o) => o.value === assertItem.op)?.label || '包含'
  const expected = meta.needExpected ? `${opLabel}「${assertItem.expected || ''}」` : ''
  const attr = meta.needAttr ? `@${assertItem.attr || '?'} ` : ''
  return [label, target, attr + expected].filter(Boolean).join(' ')
}

function stepSummary(row) {
  const params = row.params || {}
  if (row.stepType === 'navigate') return params.url || '—'
  if (row.stepType === 'input') return `输入 ${params.value == null ? '' : params.value}`
  if (row.stepType === 'click') return '点击元素'
  if (row.stepType === 'wait') {
    return params.mode === 'element' ? `等待元素出现（${params.timeoutMs || 10000}ms）` : `等待 ${params.ms || 1000}ms`
  }
  return '执行断言'
}

function stepAssertSummary(row) {
  const asserts = row.asserts || []
  if (!asserts.length) return '—'
  return asserts.map(assertSummary).join('；')
}

// ---------- 数据加载 ----------
async function loadScenarios() {
  scenariosLoading.value = true
  scenariosError.value = false
  try {
    const params = { page: 1, size: 100 }
    if (keyword.value) params.keyword = keyword.value
    const page = await listUiScenarios(props.projectId, params)
    scenarios.value = page.records
    scenariosLoaded.value = true
    if (!scenarios.value.some((s) => s.id === currentId.value)) {
      const first = scenarios.value[0]?.id || null
      if (first) await selectScenario(first)
      else {
        currentId.value = null
        detail.value = null
      }
    }
  } catch (e) {
    scenariosError.value = true
  } finally {
    scenariosLoading.value = false
  }
}

async function loadRefs() {
  // 只为填下拉：失败原因由拦截器提示，主流程不因此中断
  try {
    envs.value = await listEnvironments(props.projectId)
  } catch (e) {
    envs.value = []
  }
  try {
    const page = await listUiElements(props.projectId, { page: 1, size: 500 })
    elements.value = page.records
  } catch (e) {
    elements.value = []
  }
  try {
    const page = await listCases(props.projectId, { page: 1, size: 500, status: 1 })
    preCases.value = page.records
  } catch (e) {
    preCases.value = []
  }
}

async function selectScenario(id) {
  if (dirty.value && currentId.value && !(await confirmDiscard())) return
  currentId.value = id
  detailLoading.value = true
  lastExecutionId.value = null
  lastSummary.value = null
  timelineDetailId.value = null
  resetStepForm()
  try {
    detail.value = normalizeScenario(await getUiScenario(id))
    dirty.value = false
    await findLatestExecution()
  } catch (e) {
    detail.value = null
  } finally {
    detailLoading.value = false
  }
}

async function confirmDiscard() {
  try {
    await ElMessageBox.confirm('当前场景有未保存的修改，切换后会丢失，是否继续？', '未保存的修改', {
      confirmButtonText: '放弃修改',
      cancelButtonText: '返回编辑',
      type: 'warning',
    })
    return true
  } catch (e) {
    return false
  }
}

/** 最近一次执行：从最近的 UI 执行里倒着找本场景的明细，作为「查看最近报告」的入口 */
async function findLatestExecution() {
  try {
    const page = await listExecutions(props.projectId, { page: 1, size: 10, execType: 2 })
    for (const exec of page.records) {
      const detailPage = await listExecutionDetails(exec.id, { page: 1, size: 20 })
      const hit = detailPage.records.find((d) => d.scenarioId === currentId.value)
      if (hit) {
        lastExecutionId.value = exec.id
        timelineDetailId.value = hit.id
        lastSummary.value = exec
        return
      }
    }
  } catch (e) {
    // 只是少了「最近报告」入口，不影响编排
  }
}

// ---------- 保存 ----------
async function saveScenario() {
  if (!detail.value) return false
  if (!detail.value.name?.trim()) {
    ElMessage.warning('请输入场景名')
    return false
  }
  saving.value = true
  try {
    const payload = {
      projectId: props.projectId,
      name: detail.value.name.trim(),
      description: detail.value.description || null,
      environmentId: detail.value.environmentId,
      preCaseIds: detail.value.preCaseIds || [],
      config: detail.value.config,
      status: detail.value.status,
    }
    // 场景元信息保存与步骤保存是两次请求：这里保留本地未保存的步骤，
    // 否则会被后端返回的旧步骤列表覆盖，紧接着的 saveSteps 会把新步骤冲掉
    const localSteps = detail.value.steps || []
    const updated = await updateUiScenario(detail.value.id, payload)
    detail.value = { ...detail.value, ...updated, steps: localSteps }
    return true
  } catch (e) {
    return false
  } finally {
    saving.value = false
  }
}

async function saveSteps() {
  if (!detail.value) return false
  saving.value = true
  try {
    const steps = (detail.value.steps || []).map((s, i) => ({
      seq: i + 1,
      name: s.name || null,
      stepType: s.stepType,
      elementId: s.elementId || null,
      params: s.params || {},
      asserts: s.asserts || [],
    }))
    detail.value.steps = await saveUiScenarioSteps(detail.value.id, steps)
    dirty.value = false
    return true
  } catch (e) {
    return false
  } finally {
    saving.value = false
  }
}

async function saveAll() {
  if (!(await saveScenario())) return false
  if (!(await saveSteps())) return false
  ElMessage.success('场景已保存')
  await loadScenarios()
  return true
}

// ---------- 步骤编辑 ----------
function resetStepForm() {
  editingStepIndex.value = -1
  stepForm.value = emptyStepForm()
}

function addAssert() {
  stepForm.value.asserts.push(newAssert())
}

function removeAssert(index) {
  stepForm.value.asserts.splice(index, 1)
}

function validateStepForm() {
  const f = stepForm.value
  if (f.stepType === 'navigate' && !f.url.trim()) {
    ElMessage.warning('请填写打开的页面地址')
    return false
  }
  if ((f.stepType === 'input' || f.stepType === 'click') && !f.elementId) {
    ElMessage.warning('请选择要操作的元素')
    return false
  }
  if (f.stepType === 'wait' && f.waitMode === 'element' && !f.elementId) {
    ElMessage.warning('按元素等待需要选择元素')
    return false
  }
  if (f.stepType === 'assert' && !f.asserts.length) {
    ElMessage.warning('断言步骤至少配置一条断言')
    return false
  }
  for (const a of f.asserts) {
    const meta = assertTypeMeta(a.type)
    if (meta.needElement && !a.elementId) {
      ElMessage.warning('有断言未选择元素')
      return false
    }
    if (meta.needExpected && !`${a.expected || ''}`.trim()) {
      ElMessage.warning('有断言未填写期望值')
      return false
    }
    if (meta.needAttr && !a.attr.trim()) {
      ElMessage.warning('元素属性断言需要填写属性名')
      return false
    }
  }
  return true
}

function buildStep() {
  const f = stepForm.value
  let params = {}
  if (f.stepType === 'navigate') params = { url: f.url.trim() }
  if (f.stepType === 'input') params = { value: f.value, clear: f.clear }
  if (f.stepType === 'wait') {
    params = f.waitMode === 'element'
      ? { mode: 'element', timeoutMs: Number(f.timeoutMs) || 10000 }
      : { mode: 'time', ms: Number(f.ms) || 1000 }
  }
  const useElement = f.stepType === 'input' || f.stepType === 'click' || f.stepType === 'assert'
    || (f.stepType === 'wait' && f.waitMode === 'element')
  return {
    seq: 1,
    name: f.name.trim() || stepTypeLabel(f.stepType),
    stepType: f.stepType,
    elementId: f.stepType === 'navigate' ? null : (useElement ? f.elementId : null),
    params,
    asserts: f.asserts.map((a) => {
      const meta = assertTypeMeta(a.type)
      return {
        type: a.type,
        elementId: a.elementId || null,
        attr: meta.needAttr ? a.attr.trim() : null,
        op: meta.needExpected ? a.op : null,
        expected: meta.needExpected ? `${a.expected}` : null,
      }
    }),
  }
}

function submitStep() {
  if (!validateStepForm()) return
  const step = buildStep()
  if (editingStepIndex.value >= 0) {
    step.id = detail.value.steps[editingStepIndex.value].id
    detail.value.steps.splice(editingStepIndex.value, 1, step)
  } else {
    detail.value.steps.push(step)
  }
  dirty.value = true
  resetStepForm()
}

function editStep(index) {
  const row = detail.value.steps[index]
  const params = row.params || {}
  const asserts = row.asserts || []
  stepForm.value = {
    stepType: row.stepType,
    name: row.name || '',
    elementId: row.elementId,
    url: params.url || '',
    value: params.value == null ? '' : `${params.value}`,
    clear: params.clear !== false,
    waitMode: params.mode === 'time' ? 'time' : 'element',
    ms: params.ms || 1000,
    timeoutMs: params.timeoutMs || 10000,
    asserts: asserts.length
      ? asserts.map((a) => ({
          type: a.type,
          elementId: a.elementId || null,
          attr: a.attr || '',
          op: a.op || 'contains',
          expected: a.expected == null ? '' : `${a.expected}`,
        }))
      : (row.stepType === 'assert' ? [newAssert()] : []),
  }
  editingStepIndex.value = index
}

function moveStep(index, delta) {
  const target = index + delta
  const list = detail.value.steps
  if (target < 0 || target >= list.length) return
  const [item] = list.splice(index, 1)
  list.splice(target, 0, item)
  dirty.value = true
  resetStepForm()
}

async function removeStep(index) {
  const row = detail.value.steps[index]
  const ok = await confirmAction(`确定删除步骤 ${index + 1}「${row.name || stepTypeLabel(row.stepType)}」？`, '删除步骤', {
    confirmButtonText: '删除',
    cancelButtonText: '取消',
  })
  if (!ok) return
  detail.value.steps.splice(index, 1)
  dirty.value = true
  resetStepForm()
}

// ---------- 场景增删复制 ----------
function openCreate() {
  newScenarioForm.value = { name: '', description: '', environmentId: envs.value[0]?.id || null }
  newScenarioVisible.value = true
}

async function submitCreate() {
  if (!newScenarioForm.value.name.trim()) {
    ElMessage.warning('请输入场景名')
    return
  }
  try {
    const created = await createUiScenario({
      projectId: props.projectId,
      name: newScenarioForm.value.name.trim(),
      description: newScenarioForm.value.description || null,
      environmentId: newScenarioForm.value.environmentId,
    })
    newScenarioVisible.value = false
    dirty.value = false
    await loadScenarios()
    await selectScenario(created.id)
    ElMessage.success('场景已创建，右侧开始编排步骤')
  } catch (e) {
    // 拦截器已提示
  }
}

async function copyScenario() {
  if (!detail.value) return
  try {
    const source = await getUiScenario(detail.value.id)
    const created = await createUiScenario({
      projectId: props.projectId,
      name: `${source.name} 副本`,
      description: source.description,
      environmentId: source.environmentId,
      preCaseIds: source.preCaseIds || [],
      config: source.config,
    })
    const steps = (source.steps || []).map((s, i) => ({
      seq: i + 1,
      name: s.name,
      stepType: s.stepType,
      elementId: s.elementId,
      params: s.params || {},
      asserts: s.asserts || [],
    }))
    if (steps.length) await saveUiScenarioSteps(created.id, steps)
    dirty.value = false
    await loadScenarios()
    await selectScenario(created.id)
    ElMessage.success('场景已复制')
  } catch (e) {
    // 拦截器已提示
  }
}

async function removeScenario() {
  if (!detail.value) return
  const ok = await confirmAction(
    `确定删除场景「${detail.value.name}」？场景步骤会一并清理，历史执行记录与步骤结果保留。`,
    '删除场景',
    { confirmButtonText: '删除', cancelButtonText: '取消' },
  )
  if (!ok) return
  try {
    await deleteUiScenario(detail.value.id)
    ElMessage.success('已删除')
    currentId.value = null
    detail.value = null
    dirty.value = false
    await loadScenarios()
  } catch (e) {
    // 拦截器已提示
  }
}

// ---------- 执行 ----------
async function runScenario() {
  if (!detail.value) return
  // 执行前先落盘未保存的修改，避免跑的是旧配置
  if (dirty.value && !(await saveAll())) return
  running.value = true
  try {
    const res = await runUiScenario(detail.value.id)
    lastExecutionId.value = res.executionId
    lastSummary.value = await waitExecution(res.executionId)
    if (lastSummary.value?.failed > 0) {
      ElMessage.warning(`执行结束：通过 ${lastSummary.value.passed}，失败 ${lastSummary.value.failed}`)
    } else {
      ElMessage.success('执行通过')
    }
    await locateLastDetail()
    await loadScenarios()
  } catch (e) {
    // 拦截器已提示
  } finally {
    running.value = false
  }
}

async function waitExecution(executionId) {
  for (let i = 0; i < 180; i++) {
    const summary = await getExecution(executionId)
    if (summary.status === 1) return summary
    await new Promise((resolve) => setTimeout(resolve, 1000))
  }
  return null
}

async function locateLastDetail() {
  if (!lastExecutionId.value) return
  try {
    const page = await listExecutionDetails(lastExecutionId.value, { page: 1, size: 20 })
    timelineDetailId.value = page.records[0]?.id || null
  } catch (e) {
    timelineDetailId.value = null
  }
}

function openTimeline() {
  if (!lastExecutionId.value || !timelineDetailId.value) return
  timelineVisible.value = true
}

function openResult() {
  if (!lastExecutionId.value) return
  resultVisible.value = true
}

onMounted(async () => {
  await loadRefs()
  await loadScenarios()
})
</script>

<template>
  <div class="ui-split">
    <!-- 左：场景列表 -->
    <aside class="ui-aside">
      <div class="aside-tools">
        <el-input v-model="keyword" placeholder="搜索场景" clearable size="small" @input="loadScenarios" />
        <el-button v-if="!readonly" size="small" type="primary" @click="openCreate">
          <el-icon><Plus /></el-icon>
        </el-button>
      </div>
      <ErrorState
        v-if="scenariosError && !scenarios.length"
        title="场景列表加载失败"
        description="重试一次即可"
        :retrying="scenariosLoading"
        @retry="loadScenarios"
      />
      <TableSkeleton v-else-if="!scenariosLoaded" :rows="4" />
      <EmptyState
        v-else-if="!scenarios.length"
        icon="Film"
        title="还没有 UI 场景"
        description="新建场景后，在右侧把「打开页面 → 输入 → 点击 → 断言」编排成一条链路"
      />
      <ul v-else class="scenario-list">
        <li
          v-for="s in scenarios"
          :key="s.id"
          class="scenario-item"
          :class="{ active: s.id === currentId }"
          @click="selectScenario(s.id)"
        >
          <div class="scenario-name">{{ s.name }}</div>
          <div class="scenario-meta">
            <span class="tnum">{{ s.stepCount || 0 }} 步</span>
            <StatusTag
              v-if="s.lastStatus"
              :status="{ 1: 'passed', 2: 'failed', 3: 'error' }[s.lastStatus]"
              size="small"
            />
            <span v-else class="muted">从未执行</span>
          </div>
        </li>
      </ul>
    </aside>

    <!-- 右：步骤编辑器 -->
    <section class="ui-main">
      <EmptyState
        v-if="!currentId"
        icon="Pointer"
        title="请选择一个场景"
        description="左侧选择或新建场景后，在这里配置环境与步骤"
      />
      <TableSkeleton v-else-if="detailLoading || !detail" :rows="6" />
      <template v-else>
        <div class="editor-head">
          <el-input v-model="detail.name" class="name-input" maxlength="100" :disabled="readonly" @input="dirty = true" />
          <div class="head-actions">
            <el-button v-if="!readonly" size="small" @click="copyScenario">复制</el-button>
            <el-button v-if="!readonly" size="small" type="danger" plain @click="removeScenario">删除</el-button>
            <el-button v-if="!readonly" size="small" type="success" :loading="running" @click="runScenario">
              <el-icon style="margin-right: 4px"><VideoPlay /></el-icon>执行
            </el-button>
            <el-button v-if="!readonly" size="small" type="primary" :loading="saving" @click="saveAll">保存</el-button>
          </div>
        </div>

        <div class="meta-grid">
          <div class="meta-item">
            <label>绑定环境</label>
            <el-select
              v-model="detail.environmentId"
              clearable
              size="small"
              placeholder="不绑定（步骤需写绝对地址）"
              style="width: 220px"
              @change="dirty = true"
            >
              <el-option v-for="e in envs" :key="e.id" :label="e.name" :value="e.id" />
            </el-select>
          </div>
          <div class="meta-item wide">
            <label>前置接口用例</label>
            <el-select
              v-model="detail.preCaseIds"
              multiple
              filterable
              clearable
              size="small"
              placeholder="执行前先跑这些接口用例，并注入其提取变量"
              style="width: 100%"
              @change="dirty = true"
            >
              <el-option v-for="c in preCases" :key="c.id" :label="c.name" :value="c.id" />
            </el-select>
          </div>
          <div class="meta-item wide">
            <label>运行配置</label>
            <div class="config-row">
              <el-checkbox v-model="detail.config.headless" label="无头模式" @change="dirty = true" />
              <el-checkbox v-model="detail.config.screenshotOnFail" label="失败截图" @change="dirty = true" />
              <el-checkbox v-model="detail.config.screenshotOnEveryStep" label="每步截图" @change="dirty = true" />
              <span class="config-timeout">
                单步超时
                <el-input-number
                  v-model="detail.config.stepTimeoutMs"
                  :min="1000"
                  :max="120000"
                  :step="1000"
                  size="small"
                  controls-position="right"
                  style="width: 130px"
                  @change="dirty = true"
                />
                ms
              </span>
            </div>
          </div>
        </div>

        <div class="steps-head">
          <span class="block-title">步骤</span>
          <span class="muted">{{ (detail.steps || []).length }} 步</span>
          <span v-if="dirty" class="dirty-hint">有未保存的修改</span>
          <div class="steps-head-right">
            <el-button v-if="lastExecutionId" size="small" link type="primary" @click="openTimeline">步骤时间线</el-button>
            <el-button v-if="lastExecutionId" size="small" link type="primary" @click="openResult">查看最近报告</el-button>
          </div>
        </div>

        <el-table :data="detail.steps || []" size="small" class="steps-table">
          <el-table-column label="序号" width="60" align="center">
            <template #default="{ $index }">
              <span class="tnum">{{ $index + 1 }}</span>
            </template>
          </el-table-column>
          <el-table-column label="步骤类型" width="100">
            <template #default="{ row }">{{ stepTypeLabel(row.stepType) }}</template>
          </el-table-column>
          <el-table-column label="步骤名" min-width="130" show-overflow-tooltip>
            <template #default="{ row }">{{ row.name || '—' }}</template>
          </el-table-column>
          <el-table-column label="元素" min-width="120" show-overflow-tooltip>
            <template #default="{ row }">
              <span v-if="row.elementId">{{ elementName(row.elementId) }}</span>
              <span v-else class="muted">—</span>
            </template>
          </el-table-column>
          <el-table-column label="参数" min-width="170" show-overflow-tooltip>
            <template #default="{ row }">{{ stepSummary(row) }}</template>
          </el-table-column>
          <el-table-column label="断言摘要" min-width="200" show-overflow-tooltip>
            <template #default="{ row }">{{ stepAssertSummary(row) }}</template>
          </el-table-column>
          <el-table-column v-if="!readonly" label="操作" width="200" fixed="right">
            <template #default="{ $index }">
              <el-button size="small" link :disabled="$index === 0" @click="moveStep($index, -1)">上移</el-button>
              <el-button
                size="small"
                link
                :disabled="$index === detail.steps.length - 1"
                @click="moveStep($index, 1)"
              >下移</el-button>
              <el-button size="small" link type="primary" @click="editStep($index)">编辑</el-button>
              <el-button size="small" link type="danger" @click="removeStep($index)">删除</el-button>
            </template>
          </el-table-column>
          <template #empty>
            <EmptyState
              icon="List"
              title="场景里还没有步骤"
              description="在下方「添加步骤」里按类型逐步搭建：打开页面 → 输入 → 点击 → 断言"
            />
          </template>
        </el-table>

        <div v-if="!readonly" class="step-form">
          <div class="block-title">
            {{ editingStepIndex >= 0 ? `编辑步骤 ${editingStepIndex + 1}` : '添加步骤' }}
          </div>
          <div class="step-form-row">
            <el-select v-model="stepForm.stepType" size="small" style="width: 130px">
              <el-option v-for="t in STEP_TYPES" :key="t.value" :label="t.label" :value="t.value" />
            </el-select>
            <el-input v-model="stepForm.name" size="small" placeholder="步骤名（留空按类型命名）" style="width: 200px" />

            <template v-if="stepForm.stepType === 'navigate'">
              <el-input v-model="stepForm.url" size="small" placeholder="页面地址，如 /login；相对地址会拼接环境的 Base URL" style="width: 340px" />
            </template>

            <template v-if="stepForm.stepType === 'input'">
              <el-select v-model="stepForm.elementId" size="small" filterable placeholder="选择元素" style="width: 180px">
                <el-option
                  v-for="e in elements"
                  :key="e.id"
                  :label="e.status === 0 ? `${e.name}（已禁用）` : e.name"
                  :value="e.id"
                />
              </el-select>
              <el-input v-model="stepForm.value" size="small" placeholder="输入内容，支持变量占位" style="width: 220px" />
              <el-checkbox v-model="stepForm.clear" label="先清空" />
            </template>

            <template v-if="stepForm.stepType === 'click'">
              <el-select v-model="stepForm.elementId" size="small" filterable placeholder="选择元素" style="width: 180px">
                <el-option
                  v-for="e in elements"
                  :key="e.id"
                  :label="e.status === 0 ? `${e.name}（已禁用）` : e.name"
                  :value="e.id"
                />
              </el-select>
            </template>

            <template v-if="stepForm.stepType === 'wait'">
              <el-radio-group v-model="stepForm.waitMode" size="small">
                <el-radio value="element">等元素出现</el-radio>
                <el-radio value="time">等固定时长</el-radio>
              </el-radio-group>
              <el-select
                v-if="stepForm.waitMode === 'element'"
                v-model="stepForm.elementId"
                size="small"
                filterable
                placeholder="选择元素"
                style="width: 180px"
              >
                <el-option v-for="e in elements" :key="e.id" :label="e.name" :value="e.id" />
              </el-select>
              <el-input-number
                v-if="stepForm.waitMode === 'element'"
                v-model="stepForm.timeoutMs"
                :min="500"
                :max="120000"
                :step="500"
                size="small"
                controls-position="right"
                style="width: 140px"
              />
              <el-input-number
                v-else
                v-model="stepForm.ms"
                :min="0"
                :max="120000"
                :step="500"
                size="small"
                controls-position="right"
                style="width: 140px"
              />
              <span class="muted">ms</span>
            </template>

            <el-button v-if="editingStepIndex >= 0" size="small" @click="resetStepForm">取消编辑</el-button>
            <el-button size="small" type="primary" @click="submitStep">
              {{ editingStepIndex >= 0 ? '保存步骤' : '添加步骤' }}
            </el-button>
          </div>

          <div class="assert-editor">
            <div class="assert-head">
              <span class="muted">断言（可挂在任意步骤；断言步骤至少要有一条）</span>
              <el-button size="small" link type="primary" @click="addAssert">+ 添加断言</el-button>
            </div>
            <div v-for="(a, i) in stepForm.asserts" :key="i" class="assert-row">
              <el-select v-model="a.type" size="small" style="width: 140px">
                <el-option v-for="t in ASSERT_TYPES" :key="t.value" :label="t.label" :value="t.value" />
              </el-select>
              <el-select
                v-if="assertTypeMeta(a.type).needElement"
                v-model="a.elementId"
                size="small"
                filterable
                clearable
                placeholder="断言元素（留空用步骤元素）"
                style="width: 200px"
              >
                <el-option v-for="e in elements" :key="e.id" :label="e.name" :value="e.id" />
              </el-select>
              <el-input
                v-if="assertTypeMeta(a.type).needAttr"
                v-model="a.attr"
                size="small"
                placeholder="属性名，如 value"
                style="width: 130px"
              />
              <el-select v-if="assertTypeMeta(a.type).needExpected" v-model="a.op" size="small" style="width: 100px">
                <el-option v-for="o in OPS" :key="o.value" :label="o.label" :value="o.value" />
              </el-select>
              <el-input
                v-if="assertTypeMeta(a.type).needExpected"
                v-model="a.expected"
                size="small"
                placeholder="期望值，支持变量占位"
                style="width: 220px"
              />
              <el-button size="small" link type="danger" @click="removeAssert(i)">移除</el-button>
            </div>
          </div>
        </div>
      </template>
    </section>

    <el-dialog v-model="newScenarioVisible" title="新建 UI 场景" width="460px">
      <el-form label-width="80px">
        <el-form-item label="场景名" required>
          <el-input v-model="newScenarioForm.name" maxlength="100" placeholder="例如：登录并查看列表" />
        </el-form-item>
        <el-form-item label="绑定环境">
          <el-select v-model="newScenarioForm.environmentId" clearable placeholder="选择被测站点环境" style="width: 100%">
            <el-option v-for="e in envs" :key="e.id" :label="`${e.name}（${e.baseUrl || '无 Base URL'}）`" :value="e.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="说明">
          <el-input v-model="newScenarioForm.description" type="textarea" :rows="3" maxlength="500" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="newScenarioVisible = false">取消</el-button>
        <el-button type="primary" @click="submitCreate">创建</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="timelineVisible" title="步骤时间线" width="min(860px, 94vw)" top="5vh" destroy-on-close>
      <UiStepTimeline
        v-if="timelineVisible && lastExecutionId && timelineDetailId"
        :execution-id="lastExecutionId"
        :detail-id="timelineDetailId"
      />
    </el-dialog>

    <el-dialog v-model="resultVisible" title="执行结果" width="min(1040px, 94vw)" top="4vh" destroy-on-close>
      <ExecutionResultView v-if="resultVisible && lastExecutionId" :execution-id="lastExecutionId" :readonly="readonly" />
    </el-dialog>
  </div>
</template>

<style scoped>
.ui-split {
  display: flex;
  gap: var(--sp-4);
  align-items: flex-start;
}

.ui-aside {
  flex: 0 0 260px;
  border-right: 1px solid var(--border);
  padding-right: var(--sp-3);
}

.aside-tools {
  display: flex;
  gap: 8px;
  margin-bottom: var(--sp-3);
}

.scenario-list {
  list-style: none;
  margin: 0;
  padding: 0;
}

.scenario-item {
  padding: 8px 10px;
  border: 1px solid transparent;
  border-radius: var(--r-ctl);
  cursor: pointer;
}

.scenario-item:hover {
  background: var(--surface-2);
}

.scenario-item.active {
  border-color: var(--brand-500);
  background: var(--brand-50);
}

.scenario-name {
  font-size: 13px;
  color: var(--text-1);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.scenario-meta {
  display: flex;
  align-items: center;
  gap: 6px;
  margin-top: 4px;
  font-size: 12px;
  color: var(--text-3);
}

.ui-main {
  flex: 1;
  min-width: 0;
}

.editor-head {
  display: flex;
  align-items: center;
  gap: var(--sp-3);
}

.name-input {
  max-width: 320px;
}

.head-actions {
  margin-left: auto;
  display: flex;
  gap: 8px;
}

.meta-grid {
  display: flex;
  flex-wrap: wrap;
  gap: var(--sp-3);
  margin-top: var(--sp-3);
  padding: var(--sp-3);
  border: 1px solid var(--border);
  border-radius: var(--r-ctl);
  background: var(--surface-2);
}

.meta-item {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.meta-item.wide {
  flex: 1;
  min-width: 280px;
}

.meta-item label {
  font-size: 12px;
  color: var(--text-3);
}

.config-row {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: var(--sp-3);
}

.config-timeout {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 12px;
  color: var(--text-3);
}

.steps-head {
  display: flex;
  align-items: center;
  gap: 8px;
  margin: var(--sp-4) 0 var(--sp-2);
}

.steps-head-right {
  margin-left: auto;
}

.block-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--text-1);
}

.dirty-hint {
  font-size: 12px;
  color: var(--danger-text);
}

.step-form {
  margin-top: var(--sp-4);
  padding: var(--sp-3);
  border: 1px solid var(--border);
  border-radius: var(--r-ctl);
}

.step-form-row {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: var(--sp-2);
}

.assert-editor {
  margin-top: var(--sp-3);
  padding-top: var(--sp-2);
  border-top: 1px dashed var(--border);
}

.assert-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.assert-row {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: 8px;
}
</style>
