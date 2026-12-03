<script setup>
import { ref, onMounted, computed } from 'vue'
import { ElMessage } from 'element-plus'
import { confirmAction } from '../../utils/confirm'
import { listTasks, createTask, updateTask, updateTaskStatus, deleteTask, runTaskNow, previewCron } from '../../api/task'
import { listEnvironments } from '../../api/environment'
import { listCases } from '../../api/case'
import { listUiScenarios } from '../../api/ui'
import TableSkeleton from '../../components/TableSkeleton.vue'
import ErrorState from '../../components/ErrorState.vue'
import EmptyState from '../../components/EmptyState.vue'
import { formatDateTime } from '../../utils/datetime'

const props = defineProps({
  projectId: { type: Number, required: true },
  readonly: { type: Boolean, default: false },
})

const tasks = ref([])
const loading = ref(false)
// 首屏骨架只在第一次加载时出现，后续刷新保留已有列表
const loaded = ref(false)
const loadError = ref(false)
const envs = ref([])
const cases = ref([])
const scenarios = ref([])

const dialogVisible = ref(false)
const editingId = ref(null)
const saving = ref(false)
const formRef = ref(null)
const form = ref({
  name: '',
  cron: '0 2 * * *',
  execType: 1,
  environmentId: null,
  scopeType: 'all',
  caseIds: [],
  scenarioIds: [],
  enabled: true,
})
const cronPreview = ref(null)
const cronError = ref('')

const scopeText = computed(() => {
  if (form.value.execType === 2) {
    if (form.value.scopeType === 'scenarioIds') {
      return `指定 ${form.value.scenarioIds.length} 个 UI 场景`
    }
    return '项目内全部 UI 场景'
  }
  if (form.value.scopeType === 'caseIds') {
    const names = cases.value.filter((c) => form.value.caseIds.includes(c.id)).map((c) => c.name)
    return `指定 ${names.length} 条用例`
  }
  return '项目内全部启用用例'
})

// 切换执行类型时重置范围，避免把「用例 id」当成「场景 id」提交
function onExecTypeChange() {
  form.value.scopeType = 'all'
  form.value.caseIds = []
  form.value.scenarioIds = []
  if (form.value.execType === 2) {
    form.value.environmentId = null
  }
}

async function loadTasks() {
  loading.value = true
  loadError.value = false
  try {
    const page = await listTasks(props.projectId, { page: 1, size: 50 })
    tasks.value = page.records
    loaded.value = true
  } catch (e) {
    loadError.value = true
  } finally {
    loading.value = false
  }
}

async function loadEnvs() {
  // 只为填「执行环境」下拉；失败原因由拦截器提示，任务列表有自己的错误态
  try {
    envs.value = await listEnvironments(props.projectId)
  } catch (e) {
    envs.value = []
  }
}

async function loadCases() {
  // 同上：只为填「指定用例」下拉
  try {
    const page = await listCases(props.projectId, { page: 1, size: 1000, status: 1 })
    cases.value = page.records
  } catch (e) {
    cases.value = []
  }
}

async function loadScenarios() {
  // 同上：只为填 UI 任务的「指定场景」下拉
  try {
    const page = await listUiScenarios(props.projectId, { page: 1, size: 1000 })
    scenarios.value = page.records
  } catch (e) {
    scenarios.value = []
  }
}

function formatScope(row) {
  if (!row.scope) return '—'
  try {
    const s = JSON.parse(row.scope)
    if (s.type === 'caseIds') return `指定 ${(s.caseIds || []).length} 条用例`
    if (s.type === 'scenarioIds') return `指定 ${(s.scenarioIds || []).length} 个 UI 场景`
    return row.execType === 2 ? '全部 UI 场景' : '全部启用用例'
  } catch (e) {
    return row.scope
  }
}

async function handleCronChange() {
  cronPreview.value = null
  cronError.value = ''
  const cron = (form.value.cron || '').trim()
  if (!cron) return
  try {
    const res = await previewCron(cron)
    cronPreview.value = res
  } catch (e) {
    cronError.value = e.message || 'cron 表达式无效'
  }
}

function openCreate() {
  editingId.value = null
  form.value = {
    name: '',
    cron: '0 2 * * *',
    execType: 1,
    environmentId: null,
    scopeType: 'all',
    caseIds: [],
    scenarioIds: [],
    enabled: true,
  }
  cronPreview.value = null
  cronError.value = ''
  dialogVisible.value = true
}

function openEdit(row) {
  editingId.value = row.id
  const execType = row.execType === 2 ? 2 : 1
  let scopeType = 'all'
  let caseIds = []
  let scenarioIds = []
  try {
    const s = JSON.parse(row.scope || '{"type":"all"}')
    if (execType === 2) {
      scopeType = s.type === 'scenarioIds' ? 'scenarioIds' : 'all'
      scenarioIds = s.scenarioIds || []
    } else {
      scopeType = s.type === 'caseIds' ? 'caseIds' : 'all'
      caseIds = s.caseIds || []
    }
  } catch (e) {
    // ignore
  }
  form.value = {
    name: row.name,
    cron: row.cron,
    execType,
    environmentId: row.environmentId,
    scopeType,
    caseIds,
    scenarioIds,
    enabled: row.enabled === 1,
  }
  cronPreview.value = null
  cronError.value = ''
  dialogVisible.value = true
  handleCronChange()
}

function buildScope() {
  if (form.value.execType === 2) {
    return form.value.scopeType === 'scenarioIds'
      ? { type: 'scenarioIds', scenarioIds: form.value.scenarioIds }
      : { type: 'all' }
  }
  return form.value.scopeType === 'caseIds'
    ? { type: 'caseIds', caseIds: form.value.caseIds }
    : { type: 'all' }
}

async function handleSave() {
  const isUi = form.value.execType === 2
  if (!form.value.name.trim()) {
    ElMessage.warning('请输入任务名')
    return
  }
  if (!isUi && !form.value.environmentId) {
    ElMessage.warning('请选择执行环境')
    return
  }
  if (!isUi && form.value.scopeType === 'caseIds' && !form.value.caseIds.length) {
    ElMessage.warning('请选择要执行的用例')
    return
  }
  if (isUi && form.value.scopeType === 'scenarioIds' && !form.value.scenarioIds.length) {
    ElMessage.warning('请选择要执行的 UI 场景')
    return
  }
  saving.value = true
  try {
    const payload = {
      name: form.value.name.trim(),
      cron: form.value.cron.trim(),
      execType: form.value.execType,
      // UI 任务不绑定执行环境（由场景自带环境与 Base URL），后端允许为空
      environmentId: isUi ? null : form.value.environmentId,
      scope: buildScope(),
      enabled: form.value.enabled ? 1 : 0,
    }
    if (editingId.value) {
      await updateTask(editingId.value, payload)
      ElMessage.success('任务已更新')
    } else {
      await createTask(props.projectId, payload)
      ElMessage.success('任务已创建')
    }
    dialogVisible.value = false
    loadTasks()
  } catch (e) {
    // 错误提示已由拦截器处理
  } finally {
    saving.value = false
  }
}

async function handleStatusChange(row, val) {
  try {
    await updateTaskStatus(row.id, val ? 1 : 0)
    row.enabled = val ? 1 : 0
    ElMessage.success(val ? '任务已启用' : '任务已停用')
  } catch (e) {
    row.enabled = val ? 0 : 1
  }
}

async function handleRun(row) {
  if (row.enabled !== 1) {
    ElMessage.warning('任务已停用，请先启用')
    return
  }
  try {
    const res = await runTaskNow(row.id)
    ElMessage.success(`已触发执行（executionId: ${res.executionId}），可到「执行历史」查看进度`)
    loadTasks()
  } catch (e) {
    // 错误提示已由拦截器处理
  }
}

async function handleDelete(row) {
  const ok = await confirmAction(`确定删除定时任务「${row.name}」？`, '删除任务', {
    confirmButtonText: '删除',
    cancelButtonText: '取消',
  })
  if (!ok) return
  await deleteTask(row.id)
  ElMessage.success('已删除')
  loadTasks()
}

onMounted(() => {
  loadTasks()
  loadEnvs()
  loadCases()
  loadScenarios()
})
</script>

<template>
  <div>
    <div class="toolbar">
      <span class="toolbar-note">按 cron 定时执行接口用例集或 UI 场景，完成后站内信通知执行结果</span>
      <div style="flex: 1"></div>
      <el-button v-if="!readonly" type="primary" @click="openCreate">
        <el-icon style="margin-right: 4px"><Plus /></el-icon>新建任务
      </el-button>
    </div>

    <ErrorState
      v-if="loadError && !tasks.length"
      class="block-gap"
      description="定时任务列表没能加载出来，重试一次即可"
      :retrying="loading"
      @retry="loadTasks"
    />
    <TableSkeleton v-else-if="!loaded" class="block-gap" :rows="4" />
    <el-table v-else v-loading="loading" :data="tasks" class="block-gap">
      <el-table-column prop="name" label="任务名" min-width="150" show-overflow-tooltip />
      <el-table-column label="类型" width="100">
        <template #default="{ row }">
          <el-tag :type="row.execType === 2 ? 'warning' : 'info'" size="small" effect="plain">
            {{ row.execType === 2 ? 'UI 测试' : '接口测试' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="cron 表达式" width="150">
        <template #default="{ row }">
          <code style="font-size: 12px">{{ row.cron }}</code>
        </template>
      </el-table-column>
      <el-table-column label="下次执行" width="160">
        <template #default="{ row }">
          <span>{{ formatDateTime(row.nextRunAt) }}</span>
        </template>
      </el-table-column>
      <el-table-column label="执行环境" width="150">
        <template #default="{ row }">
          <span>{{ row.execType === 2 ? '—' : row.envName || '—' }}</span>
        </template>
      </el-table-column>
      <el-table-column label="执行范围" min-width="130">
        <template #default="{ row }">{{ formatScope(row) }}</template>
      </el-table-column>
      <el-table-column label="上次执行" width="160">
        <template #default="{ row }">
          <span class="muted tnum">{{ formatDateTime(row.lastRunAt) }}</span>
        </template>
      </el-table-column>
      <el-table-column prop="creatorName" label="创建人" width="100" />
      <el-table-column label="状态" width="80">
        <template #default="{ row }">
          <el-switch
            :model-value="row.enabled === 1"
            @change="(val) => handleStatusChange(row, val)"
          />
        </template>
      </el-table-column>
      <el-table-column label="操作" width="200" fixed="right">
        <template #default="{ row }">
          <el-button v-if="!readonly" size="small" link type="primary" @click="handleRun(row)">立即执行</el-button>
          <el-button v-if="!readonly" size="small" link @click="openEdit(row)">编辑</el-button>
          <el-button v-if="!readonly" size="small" link type="danger" @click="handleDelete(row)">删除</el-button>
        </template>
      </el-table-column>
      <template #empty>
        <EmptyState
          icon="Timer"
          title="还没有定时任务"
          description="点击右上角「新建任务」，用 cron 表达式固定时间跑一批用例"
        />
      </template>
    </el-table>

    <el-dialog v-model="dialogVisible" :title="editingId ? '编辑定时任务' : '新建定时任务'" width="600px" top="6vh">
      <el-form ref="formRef" :model="form" label-width="100px">
        <el-form-item label="任务名" required>
          <el-input v-model="form.name" placeholder="例如：每晚 2 点回归测试" maxlength="100" />
        </el-form-item>
        <el-form-item label="执行类型">
          <el-radio-group v-model="form.execType" @change="onExecTypeChange">
            <el-radio :value="1">接口测试</el-radio>
            <el-radio :value="2">UI 测试</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="cron 表达式" required>
          <el-input v-model="form.cron" placeholder="0 2 * * * 或 0 0 2 * * *" @change="handleCronChange" />
          <div style="width: 100%">
            <span v-if="cronPreview" style="font-size: 12px; color: var(--success)">
              下次执行：{{ formatDateTime(cronPreview.nextRunAt) }}
            </span>
            <span v-else-if="cronError" style="font-size: 12px; color: var(--danger)">{{ cronError }}</span>
          </div>
        </el-form-item>
        <el-form-item v-if="form.execType === 1" label="执行环境" required>
          <el-select v-model="form.environmentId" placeholder="请选择执行环境" style="width: 100%">
            <el-option v-for="e in envs" :key="e.id" :label="`${e.name}（${e.baseUrl || '无 Base URL'}）`" :value="e.id" />
          </el-select>
        </el-form-item>
        <el-form-item v-else label="执行环境">
          <span style="font-size: 12px; color: var(--text-3)">UI 任务无需绑定执行环境，场景自带环境与 Base URL</span>
        </el-form-item>
        <el-form-item label="执行范围" required>
          <el-radio-group v-if="form.execType === 2" v-model="form.scopeType">
            <el-radio value="all">全部 UI 场景</el-radio>
            <el-radio value="scenarioIds">指定 UI 场景</el-radio>
          </el-radio-group>
          <el-radio-group v-else v-model="form.scopeType">
            <el-radio value="all">全部启用用例</el-radio>
            <el-radio value="caseIds">指定用例</el-radio>
          </el-radio-group>
          <el-select
            v-if="form.execType === 2 && form.scopeType === 'scenarioIds'"
            v-model="form.scenarioIds"
            multiple
            filterable
            placeholder="选择要执行的 UI 场景"
            style="width: 100%; margin-top: 8px"
          >
            <el-option
              v-for="s in scenarios"
              :key="s.id"
              :label="`${s.name}（${s.stepCount || 0} 步）`"
              :value="s.id"
            />
          </el-select>
          <el-select
            v-else-if="form.scopeType === 'caseIds'"
            v-model="form.caseIds"
            multiple
            filterable
            placeholder="选择要执行的用例"
            style="width: 100%; margin-top: 8px"
          >
            <el-option v-for="c in cases" :key="c.id" :label="c.name" :value="c.id" />
          </el-select>
          <div style="width: 100%; font-size: 12px; color: var(--text-3)">{{ scopeText }}</div>
        </el-form-item>
        <el-form-item label="启用">
          <el-switch v-model="form.enabled" />
          <span style="margin-left: 8px; font-size: 12px; color: var(--text-3)">停用后不再自动触发</span>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="handleSave">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.toolbar {
  display: flex;
  align-items: center;
  gap: 8px;
}
</style>
