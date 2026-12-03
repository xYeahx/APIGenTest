<script setup>
import { ref, computed, onMounted, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { confirmAction } from '../../utils/confirm'
import PageHeader from '../../components/PageHeader.vue'
import DataToolbar from '../../components/DataToolbar.vue'
import MethodTag from '../../components/MethodTag.vue'
import TableSkeleton from '../../components/TableSkeleton.vue'
import ErrorState from '../../components/ErrorState.vue'
import EmptyState from '../../components/EmptyState.vue'
import { projectRoleLabel, projectRoleType } from '../../utils/projectRole'
import { formatDateTime } from '../../utils/datetime'
import { getProject } from '../../api/project'
import { listMembers, addMember, updateMember, removeMember } from '../../api/member'
import {
  listApis,
  importApiFile,
  importApiUrl,
  getApiDetail,
  getApiCoverage,
  batchDeleteApis,
  translateApiSummaries,
} from '../../api/apiInfo'
import {
  listEnvironments,
  createEnvironment,
  updateEnvironment,
  deleteEnvironment,
} from '../../api/environment'
import CaseTab from './CaseTab.vue'
import UiScenarioTab from './UiScenarioTab.vue'
import UiElementTab from './UiElementTab.vue'
import ExecutionHistory from './ExecutionHistory.vue'
import TaskTab from './TaskTab.vue'
import ReportTab from './ReportTab.vue'
import ExecutionDialog from '../../components/ExecutionDialog.vue'
import GenerationDialog from '../../components/GenerationDialog.vue'

const route = useRoute()
const router = useRouter()
const projectId = Number(route.params.id)
const TABS = ['api', 'cases', 'ui', 'exec', 'report', 'tasks', 'ui-elements', 'members', 'env']
const activeTab = ref(TABS.includes(route.query.tab) ? route.query.tab : 'api')

// tab 与 URL 双向同步：刷新、前进后退、以及通知里的 ?tab=exec 都能落到同一个 tab
watch(activeTab, (tab) => {
  if (route.query.tab === tab) return
  router.replace({ query: { ...route.query, tab } })
})

watch(
  () => route.query.tab,
  (tab) => {
    if (tab && TABS.includes(tab) && tab !== activeTab.value) {
      activeTab.value = tab
    }
  },
)

// 从通知跳转时带的执行记录 ID，执行历史页据此定位到该记录所在页
const focusExecutionId = computed(() => {
  const id = Number(route.query.executionId)
  return Number.isInteger(id) && id > 0 ? id : null
})

const projectInfo = ref(null)
const members = ref([])
const memberLoading = ref(false)
const memberLoaded = ref(false)
const memberError = ref(false)
const memberDialogVisible = ref(false)
const editingMember = ref(null)
const memberSaving = ref(false)
const memberForm = ref({ username: '', role: 1 })

const canWrite = computed(() => {
  const role = projectInfo.value?.myRole
  return role === 0 || role === 1
})
const canManage = computed(() => projectInfo.value?.myRole === 0)


async function loadProject() {
  try {
    projectInfo.value = await getProject(projectId)
  } catch (e) {
    // 无权限等情况由拦截器提示
  }
}
loadProject()
const casesRefreshKey = ref(0)
const generationVisible = ref(false)
const execHistoryRefreshKey = ref(0)
const reportRefreshKey = ref(0)
const execVisible = ref(false)
const execScope = ref(null)
const execScopeText = ref('')

// ---------- 团队协作（成员管理） ----------
async function loadMembers() {
  memberLoading.value = true
  memberError.value = false
  try {
    members.value = await listMembers(projectId)
    memberLoaded.value = true
  } catch (e) {
    memberError.value = true
  } finally {
    memberLoading.value = false
  }
}

function openMemberInvite() {
  editingMember.value = null
  memberForm.value = { username: '', role: 1 }
  memberDialogVisible.value = true
}

function openMemberRole(row) {
  editingMember.value = row
  memberForm.value = { username: row.username, role: row.role }
  memberDialogVisible.value = true
}

async function handleMemberSave() {
  if (!editingMember.value && !memberForm.value.username.trim()) {
    ElMessage.warning('请输入要邀请的用户名')
    return
  }
  memberSaving.value = true
  try {
    if (editingMember.value) {
      await updateMember(editingMember.value.id, { username: editingMember.value.username, role: memberForm.value.role })
      ElMessage.success('角色已更新')
    } else {
      await addMember(projectId, memberForm.value)
      ElMessage.success('已邀请成员')
    }
    memberDialogVisible.value = false
    loadMembers()
  } finally {
    memberSaving.value = false
  }
}

async function handleMemberRemove(row) {
  const ok = await confirmAction(`确定移除成员「${row.username}」吗？`, '移除成员', {
    confirmButtonText: '移除',
    cancelButtonText: '取消',
  })
  if (!ok) return
  await removeMember(row.id)
  ElMessage.success('已移除')
  loadMembers()
}
// ---------- 接口管理 ----------
const apis = ref([])
const apiTotal = ref(0)
const apiLoading = ref(false)
// 首屏骨架与刷新分开，三个列表各自记录，互不影响
const apiLoaded = ref(false)
const apiError = ref(false)
const query = ref({ page: 1, size: 10, keyword: '', tag: '' })
const selection = ref([])
const apiTableRef = ref(null)
const selectingAll = ref(false)
// 批量勾选期间忽略 selection-change，避免逐行触发刷新
let bulkSelecting = false
// 每批翻译的接口数：批太大容易触发 LLM 超时，批太小请求次数多
const TRANSLATE_BATCH = 10
const translating = ref(false)
const translateDone = ref(0)
const translateTotal = ref(0)

const importVisible = ref(false)
const importMode = ref('file')
const importFile = ref(null)
const importUrl = ref('')
const importing = ref(false)

const detailVisible = ref(false)
const detail = ref(null)
const detailLoading = ref(false)
const coverage = ref(null)

async function loadCoverage() {
  try {
    coverage.value = await getApiCoverage(projectId)
  } catch {
    // 无权限等情况由拦截器提示
  }
}

async function loadApis() {
  apiLoading.value = true
  apiError.value = false
  try {
    const page = await listApis(projectId, query.value)
    apis.value = page.records
    apiTotal.value = page.total
    apiLoaded.value = true
  } catch (e) {
    apiError.value = true
  } finally {
    apiLoading.value = false
  }
}

function handleApiSelectionChange(rows) {
  if (bulkSelecting) return
  selection.value = rows
}

function clearApiSelection() {
  apiTableRef.value?.clearSelection()
  selection.value = []
}

/** AI 生成中文名称：对勾选的接口分批调 LLM，逐批把结果就地刷到列表上 */
async function translateApiNames() {
  if (!selection.value.length) {
    ElMessage.warning('请先勾选要翻译的接口')
    return
  }
  const ids = selection.value.map((i) => i.id)
  translating.value = true
  translateTotal.value = ids.length
  translateDone.value = 0
  let failed = 0
  try {
    for (let i = 0; i < ids.length; i += TRANSLATE_BATCH) {
      const batch = ids.slice(i, i + TRANSLATE_BATCH)
      try {
        const names = await translateApiSummaries(batch)
        names.forEach(({ id, summary }) => {
          const row = apis.value.find((a) => a.id === id)
          if (row) row.summary = summary
          const picked = selection.value.find((s) => s.id === id)
          if (picked) picked.summary = summary
        })
      } catch (e) {
        // 单批失败不影响其它批次，错误提示由拦截器统一给出
        failed += batch.length
      }
      translateDone.value += batch.length
    }
    if (failed) {
      ElMessage.warning(`完成，其中 ${failed} 个接口翻译失败，可重新勾选重试`)
    } else {
      ElMessage.success(`已生成 ${translateTotal.value} 个接口的中文名称`)
    }
  } finally {
    translating.value = false
  }
}

/** 表头勾选框只作用于当前页；这里一次性勾上当前筛选下的全部接口，且跨页保留 */
async function selectAllApis() {
  if (!apiTotal.value || selection.value.length >= apiTotal.value) return
  selectingAll.value = true
  try {
    const page = await listApis(projectId, {
      page: 1,
      size: apiTotal.value,
      keyword: query.value.keyword,
      tag: query.value.tag,
    })
    const selectedIds = new Set(selection.value.map((i) => i.id))
    bulkSelecting = true
    page.records.forEach((row) => {
      if (!selectedIds.has(row.id)) apiTableRef.value?.toggleRowSelection(row, true)
    })
    selection.value = apiTableRef.value?.getSelectionRows() || []
  } finally {
    bulkSelecting = false
    selectingAll.value = false
  }
}

function handleFileChange(file) {
  importFile.value = file.raw
}

function handleFileRemove() {
  importFile.value = null
}

async function handleImport() {
  if (importMode.value === 'file' && !importFile.value) {
    ElMessage.warning('请先选择文档文件')
    return
  }
  if (importMode.value === 'url' && !importUrl.value.trim()) {
    ElMessage.warning('请输入文档地址')
    return
  }
  importing.value = true
  try {
    const res =
      importMode.value === 'file'
        ? await importApiFile(projectId, importFile.value)
        : await importApiUrl(projectId, importUrl.value.trim())
    ElMessage.success(`导入成功，共 ${res.total} 个接口`)
    importVisible.value = false
    importFile.value = null
    importUrl.value = ''
    query.value.page = 1
    clearApiSelection()
    loadApis()
  } finally {
    importing.value = false
  }
}

async function showDetail(row) {
  detailVisible.value = true
  detailLoading.value = true
  try {
    detail.value = await getApiDetail(row.id)
  } finally {
    detailLoading.value = false
  }
}

async function handleBatchDelete() {
  if (!selection.value.length) {
    ElMessage.warning('请先勾选要删除的接口')
    return
  }
  const ok = await confirmAction(`确定删除选中的 ${selection.value.length} 个接口？`, '批量删除', {
    confirmButtonText: '删除',
    cancelButtonText: '取消',
  })
  if (!ok) return
  await batchDeleteApis(selection.value.map((i) => i.id))
  ElMessage.success('已删除')
  clearApiSelection()
  loadApis()
}

function search() {
  query.value.page = 1
  clearApiSelection()
  loadApis()
}

// ---------- 环境管理 ----------
const envs = ref([])
const envLoading = ref(false)
const envLoaded = ref(false)
const envError = ref(false)
const envDialogVisible = ref(false)
const editingEnvId = ref(null)
const envSaving = ref(false)
const envFormRef = ref(null)
const envForm = ref({ name: '', baseUrl: '', variables: '' })

const envRules = {
  name: [{ required: true, message: '请输入环境名', trigger: 'blur' }],
  baseUrl: [{ max: 255, message: 'Base URL 最长 255 个字符', trigger: 'blur' }],
}

async function loadEnvs() {
  envLoading.value = true
  envError.value = false
  try {
    envs.value = await listEnvironments(projectId)
    envLoaded.value = true
  } catch (e) {
    envError.value = true
  } finally {
    envLoading.value = false
  }
}

function openEnvCreate() {
  editingEnvId.value = null
  envForm.value = { name: '', baseUrl: '', variables: '' }
  envDialogVisible.value = true
}

function openEnvEdit(row) {
  editingEnvId.value = row.id
  envForm.value = {
    name: row.name,
    baseUrl: row.baseUrl || '',
    variables: row.variables || '',
  }
  envDialogVisible.value = true
}

async function handleEnvSave() {
  const valid = await envFormRef.value.validate().catch(() => false)
  if (!valid) return
  envSaving.value = true
  try {
    const payload = {
      name: envForm.value.name,
      baseUrl: envForm.value.baseUrl,
      variables: envForm.value.variables || null,
    }
    if (editingEnvId.value) {
      await updateEnvironment(editingEnvId.value, payload)
      ElMessage.success('环境已更新')
    } else {
      await createEnvironment(projectId, payload)
      ElMessage.success('环境已创建')
    }
    envDialogVisible.value = false
    loadEnvs()
  } finally {
    envSaving.value = false
  }
}

async function handleEnvDelete(row) {
  const ok = await confirmAction(`确定删除环境「${row.name}」？`, '删除确认', {
    confirmButtonText: '删除',
    cancelButtonText: '取消',
  })
  if (!ok) return
  await deleteEnvironment(row.id)
  ElMessage.success('已删除')
  loadEnvs()
}

const mockBaseUrl = computed(() => `http://${window.location.hostname || 'localhost'}:8081/mock/${projectId}`)

async function createMockEnv() {
  const exists = envs.value.some((e) => e.baseUrl && e.baseUrl.includes(`/mock/${projectId}`))
  if (exists) {
    ElMessage.warning('已存在指向内置 Mock 服务的环境，可直接在「执行测试」中选择使用')
    return
  }
  await createEnvironment(projectId, {
    name: '内置 Mock 服务（零配置）',
    baseUrl: mockBaseUrl.value,
    variables: null,
  })
  ElMessage.success('已创建 Mock 环境：' + mockBaseUrl.value)
  loadEnvs()
}

async function handleCopyMock() {
  try {
    await navigator.clipboard.writeText(mockBaseUrl.value)
    ElMessage.success('已复制 Mock Base URL')
  } catch {
    ElMessage.error('复制失败，请手动选择复制')
  }
}

function openGeneration() {
  if (!selection.value.length) {
    ElMessage.warning('请先勾选要生成用例的接口')
    return
  }
  generationVisible.value = true
}

function handleGenerated() {
  casesRefreshKey.value++
  activeTab.value = 'cases'
}

function openExecByApis() {
  if (!selection.value.length) {
    ElMessage.warning('请先勾选要执行的接口')
    return
  }
  execScope.value = { type: 'apiIds', apiIds: selection.value.map((i) => i.id) }
  execScopeText.value = `${selection.value.length} 个选中接口`
  execVisible.value = true
}

function handleExecuted() {
  execHistoryRefreshKey.value++
  reportRefreshKey.value++
}
function prettySpec(spec) {
  if (!spec) return ''
  try {
    return JSON.stringify(JSON.parse(spec), null, 2)
  } catch {
    return spec
  }
}

onMounted(() => {
  loadApis()
  loadCoverage()
  loadEnvs()
  loadMembers()
})
</script>

<template>
  <div>
    <PageHeader
      :title="projectInfo?.name || ('项目 #' + projectId)"
      description="管理该项目的接口文档、测试用例、执行记录与测试报告"
      show-back
      @back="router.push('/projects')"
    >
      <template #meta>
        <el-tag v-if="projectInfo" size="small" type="info" effect="plain">{{ projectInfo.apiCount }} 接口</el-tag>
        <el-tag v-if="projectInfo" size="small" type="info" effect="plain">{{ projectInfo.caseCount }} 用例</el-tag>
        <el-tag v-if="projectInfo" size="small" type="info" effect="plain">{{ projectInfo.envCount }} 环境</el-tag>
                <el-tag v-if="projectInfo" size="small" :type="projectRoleType(projectInfo.myRole)" effect="plain">
                  {{ projectRoleLabel(projectInfo.myRole) }}
        </el-tag>
      </template>
    </PageHeader>

    <!-- 项目详情壳层：Tab 直接作为页面分区，不再套一层卡片 -->
    <div class="tab-shell">
      <el-tabs v-model="activeTab">
        <el-tab-pane name="api">
          <template #label>
            接口管理
            <span v-if="projectInfo" class="tab-count">{{ projectInfo.apiCount }}</span>
          </template>

          <div v-if="coverage" class="coverage-strip">
            <span class="cov-title">接口覆盖率</span>
            <span class="cov-text">
              已生成用例 <b>{{ coverage.coveredApis }}</b> / {{ coverage.totalApis }} 个接口
            </span>
            <el-progress
              class="cov-bar"
              :percentage="coverage.rate"
              :stroke-width="8"
              :show-text="false"
              :color="coverage.rate >= 80 ? 'var(--success)' : coverage.rate >= 50 ? 'var(--warning)' : 'var(--danger)'"
            />
            <span class="cov-rate tnum">{{ coverage.rate }}%</span>
            <div class="cov-spacer" />
            <span v-if="coverage.totalApis === 0" class="cov-tag">未导入接口文档</span>
            <span v-for="t in coverage.byTag || []" :key="t.tag" class="cov-tag">
              {{ t.tag }} <b>{{ t.covered }}/{{ t.total }}</b>
            </span>
          </div>

          <DataToolbar>
            <template #left>
              <el-input
                v-model="query.keyword"
                placeholder="搜索路径 / 名称 / 描述"
                clearable
                class="toolbar-search"
                @keyup.enter="search"
                @clear="search"
              />
              <el-button plain @click="search">搜索</el-button>
            </template>
            <template #right>
              <el-button v-if="canWrite" type="primary" @click="importVisible = true">
                <el-icon style="margin-right: 4px"><Upload /></el-icon>导入 OpenAPI
              </el-button>
            </template>
          </DataToolbar>

          <!-- 选中后才出现的批量操作条：不勾选就不占视觉重量 -->
          <div v-if="selection.length" class="selection-bar">
            <span>已选 <b>{{ selection.length }}</b> / 共 {{ apiTotal }} 条接口</span>
            <span class="selection-bar__hint">表头勾选框仅作用于当前页</span>
            <el-button link type="primary" :loading="selectingAll" @click="selectAllApis">
              全选全部 {{ apiTotal }} 条
            </el-button>
            <el-button link @click="clearApiSelection">清空选择</el-button>
            <div class="selection-bar__spacer" />
            <template v-if="canWrite">
              <el-button size="small" :disabled="translating" @click="translateApiNames">
                <el-icon v-if="!translating" style="margin-right: 4px"><EditPen /></el-icon>
                {{ translating ? `翻译中 ${translateDone}/${translateTotal}` : 'AI 中文名称' }}
              </el-button>
              <el-button size="small" @click="openGeneration">
                <el-icon style="margin-right: 4px"><MagicStick /></el-icon>AI 生成用例
              </el-button>
              <el-button size="small" type="primary" @click="openExecByApis">
                <el-icon style="margin-right: 4px"><VideoPlay /></el-icon>执行接口用例
              </el-button>
              <el-button size="small" type="danger" plain @click="handleBatchDelete">删除</el-button>
            </template>
          </div>

          <ErrorState
            v-if="apiError && !apis.length"
            class="block-gap"
            description="接口列表没能加载出来，重试一次即可"
            :retrying="apiLoading"
            @retry="loadApis"
          />
          <TableSkeleton v-else-if="!apiLoaded" class="block-gap" :rows="6" />
          <el-table
            v-else
            v-loading="apiLoading"
            :data="apis"
            ref="apiTableRef"
            row-key="id"
            @selection-change="handleApiSelectionChange"
            class="block-gap"
          >
            <el-table-column type="selection" width="44" reserve-selection />
            <el-table-column label="方法" width="90">
              <template #default="{ row }"><MethodTag :method="row.method" /></template>
            </el-table-column>
            <el-table-column prop="path" label="路径" min-width="200" />
            <el-table-column prop="summary" label="名称" min-width="150" show-overflow-tooltip>
              <template #default="{ row }">{{ row.summary || '—' }}</template>
            </el-table-column>
            <el-table-column prop="tags" label="分组" width="140">
              <template #default="{ row }">{{ row.tags || '—' }}</template>
            </el-table-column>
            <el-table-column label="用例覆盖" width="100">
              <template #default="{ row }">
                <el-tag v-if="row.caseCount > 0" size="small" type="success">{{ row.caseCount }} 条用例</el-tag>
                <el-tag v-else size="small" type="info">无用例</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="90" fixed="right">
              <template #default="{ row }">
                <el-button size="small" link type="primary" @click="showDetail(row)">详情</el-button>
              </template>
            </el-table-column>
            <template #empty>
              <EmptyState
                v-if="query.keyword || query.tag"
                icon="Search"
                title="没有匹配的接口"
                description="换个关键词或分组，或清空筛选条件再看"
              />
              <EmptyState
                v-else
                icon="Link"
                title="尚未导入接口文档"
                description="用右上角「导入 OpenAPI」导入 Swagger / OpenAPI 文档，接口会自动解析进来"
              />
            </template>
          </el-table>

          <el-pagination
            v-if="apiTotal > 0"
            style="margin-top: 12px; justify-content: flex-end"
            layout="total, prev, pager, next"
            :total="apiTotal"
            :current-page="query.page"
            :page-size="query.size"
            @current-change="(p) => { query.page = p; loadApis() }"
          />
        </el-tab-pane>

        <el-tab-pane name="cases">
          <template #label>
            用例管理
            <span v-if="projectInfo" class="tab-count">{{ projectInfo.caseCount }}</span>
          </template>
          <CaseTab :project-id="projectId" :refresh-key="casesRefreshKey" :readonly="!canWrite" @executed="handleExecuted" />
        </el-tab-pane>

        <el-tab-pane label="UI 场景" name="ui" lazy>
          <UiScenarioTab :project-id="projectId" :readonly="!canWrite" />
        </el-tab-pane>

        <el-tab-pane label="执行历史" name="exec">
          <ExecutionHistory
            :project-id="projectId"
            :refresh-key="execHistoryRefreshKey"
            :readonly="!canWrite"
            :focus-execution-id="focusExecutionId"
          />
        </el-tab-pane>

        <el-tab-pane label="测试报告" name="report" lazy>
          <ReportTab :project-id="projectId" :refresh-key="reportRefreshKey" :readonly="!canWrite" />
        </el-tab-pane>

        <el-tab-pane label="定时任务" name="tasks">
          <TaskTab :project-id="projectId" :readonly="!canWrite" />
        </el-tab-pane>

        <el-tab-pane label="UI 元素库" name="ui-elements" lazy>
          <UiElementTab :project-id="projectId" :readonly="!canWrite" />
        </el-tab-pane>

        <el-tab-pane name="members">
          <template #label>
            项目成员
            <span class="tab-count">{{ members.length }}</span>
          </template>
          <DataToolbar>
            <template #left>
              <span class="toolbar-note">成员可编辑与执行，只读成员仅可查看；仅所有者与管理员可管理成员</span>
            </template>
            <template #right>
              <el-button v-if="canManage" type="primary" @click="openMemberInvite">
                <el-icon style="margin-right: 4px"><Plus /></el-icon>邀请成员
              </el-button>
            </template>
          </DataToolbar>

          <ErrorState
            v-if="memberError && !members.length"
            class="block-gap"
            description="成员列表没能加载出来，重试一次即可"
            :retrying="memberLoading"
            @retry="loadMembers"
          />
          <TableSkeleton v-else-if="!memberLoaded" class="block-gap" :rows="3" />
          <el-table v-else v-loading="memberLoading" :data="members" class="block-gap">
            <el-table-column label="成员" min-width="200">
              <template #default="{ row }">
                <div style="display: flex; align-items: center; gap: 10px">
                  <el-avatar :size="30" :src="row.avatarUrl || undefined" class="member-avatar">
                    {{ (row.nickname || row.username || '?').slice(0, 1).toUpperCase() }}
                  </el-avatar>
                  <div style="min-width: 0">
                    <div class="member-name">{{ row.nickname || row.username }}</div>
                    <div class="muted" style="font-size:12px">@{{ row.username }}</div>
                  </div>
                </div>
              </template>
            </el-table-column>
            <el-table-column prop="email" label="邮箱" min-width="160">
              <template #default="{ row }">{{ row.email || '—' }}</template>
            </el-table-column>
            <el-table-column label="角色" width="110">
              <template #default="{ row }">
                    <el-tag size="small" :type="projectRoleType(row.role)" effect="plain">
                      {{ projectRoleLabel(row.role) }}
                    </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="加入时间" width="180">
              <template #default="{ row }">{{ formatDateTime(row.createdAt) }}</template>
            </el-table-column>
            <el-table-column v-if="canManage" label="操作" width="150" fixed="right">
              <template #default="{ row }">
                <template v-if="row.role !== 0">
                  <el-button size="small" link @click="openMemberRole(row)">改角色</el-button>
                  <el-button size="small" link type="danger" @click="handleMemberRemove(row)">移除</el-button>
                </template>
              </template>
            </el-table-column>
            <template #empty>
              <EmptyState
                icon="User"
                title="还没有其他成员"
                description="点右上角「邀请成员」把同事拉进来，成员可编辑与执行，只读成员仅可查看"
              />
            </template>
          </el-table>
        </el-tab-pane>
        <el-tab-pane name="env">
          <template #label>
            环境管理
            <span class="tab-count">{{ envs.length }}</span>
          </template>
          <DataToolbar>
            <template #left>
              <span class="toolbar-note">配置测试 / 预发环境与变量</span>
            </template>
            <template #right>
              <el-button v-if="canWrite" type="primary" @click="openEnvCreate">
                <el-icon style="margin-right: 4px"><Plus /></el-icon>新建环境
              </el-button>
            </template>
          </DataToolbar>

          <el-alert type="warning" :closable="false" style="margin-bottom: 12px">
            <template #title>
              <b>内置 Mock 服务</b>：无需真实被测系统即可演示执行闭环。点击下方按钮创建环境后，
              执行测试时选择该环境，系统会基于导入的 OpenAPI schema 自动生成模拟响应。
            </template>
            <div style="margin-top: 8px; display: flex; align-items: center; gap: 8px; flex-wrap: wrap">
              <code class="inline-code">{{ mockBaseUrl }}</code>
              <el-button size="small" @click="handleCopyMock">复制地址</el-button>
              <el-button v-if="canWrite" size="small" type="primary" plain @click="createMockEnv">一键创建 Mock 环境</el-button>
              <span class="muted" style="font-size:12px">支持 ?mock_error=500、?mock_delay=2000、?mock_data={...}、?mock_empty=1 参数</span>
            </div>
          </el-alert>

          <ErrorState
            v-if="envError && !envs.length"
            class="block-gap"
            description="环境列表没能加载出来，重试一次即可"
            :retrying="envLoading"
            @retry="loadEnvs"
          />
          <TableSkeleton v-else-if="!envLoaded" class="block-gap" :rows="3" />
          <el-table v-else v-loading="envLoading" :data="envs" class="block-gap">
            <el-table-column prop="name" label="环境名" width="160" />
            <el-table-column prop="baseUrl" label="Base URL" min-width="220">
              <template #default="{ row }">{{ row.baseUrl || '—' }}</template>
            </el-table-column>
            <el-table-column prop="variables" label="变量" min-width="200" show-overflow-tooltip>
              <template #default="{ row }">
                <code v-if="row.variables" style="font-size: 12px">{{ row.variables }}</code>
                <span v-else>—</span>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="140" fixed="right">
              <template #default="{ row }">
                <el-button v-if="canWrite" size="small" @click="openEnvEdit(row)">编辑</el-button>
                <el-button v-if="canWrite" size="small" type="danger" @click="handleEnvDelete(row)">删除</el-button>
              </template>
            </el-table-column>
            <template #empty>
              <EmptyState
                icon="Setting"
                title="还没有环境"
                description="环境决定用例打到哪个 Base URL；没有真实被测系统时可以用上面的一键 Mock 环境"
              />
            </template>
          </el-table>
        </el-tab-pane>
      </el-tabs>
    </div>

    <!-- 导入 OpenAPI 对话框 -->
    <el-dialog v-model="importVisible" title="导入 OpenAPI / Swagger 文档" width="520px">
      <el-radio-group v-model="importMode" style="margin-bottom: 16px">
        <el-radio-button value="file">上传文件</el-radio-button>
        <el-radio-button value="url">填写文档地址</el-radio-button>
      </el-radio-group>

      <el-upload
        v-if="importMode === 'file'"
        drag
        :auto-upload="false"
        :limit="1"
        accept=".json,.yaml,.yml"
        :on-change="handleFileChange"
        :on-remove="handleFileRemove"
        style="width: 100%"
      >
        <el-icon class="el-icon--upload"><UploadFilled /></el-icon>
        <div class="el-upload__text">拖拽文件到此处，或 <em>点击选择</em></div>
        <template #tip>
          <div class="el-upload__tip">支持 OpenAPI 3.x / Swagger 2.0，JSON 或 YAML 格式</div>
        </template>
      </el-upload>

      <el-input
        v-else
        v-model="importUrl"
        placeholder="https://example.com/swagger/v3/api-docs"
        clearable
      />
      <template #footer>
        <el-button @click="importVisible = false">取消</el-button>
        <el-button type="primary" :loading="importing" @click="handleImport">导入</el-button>
      </template>
    </el-dialog>

    <!-- 接口详情对话框 -->
    <el-dialog v-model="detailVisible" title="接口详情" width="680px" top="6vh">
      <div v-loading="detailLoading">
        <template v-if="detail">
          <el-descriptions :column="2" border>
            <el-descriptions-item label="方法">
              <MethodTag :method="detail.method" />
            </el-descriptions-item>
            <el-descriptions-item label="分组">{{ detail.tags || '—' }}</el-descriptions-item>
            <el-descriptions-item label="路径" :span="2">
              <code>{{ detail.path }}</code>
            </el-descriptions-item>
            <el-descriptions-item label="名称" :span="2">{{ detail.summary || '—' }}</el-descriptions-item>
            <el-descriptions-item label="描述" :span="2">{{ detail.description || '—' }}</el-descriptions-item>
          </el-descriptions>
          <h4 style="margin: 16px 0 8px">原始 OpenAPI 定义（供 AI 生成使用）</h4>
          <pre class="spec-pre">{{ prettySpec(detail.spec) }}</pre>
        </template>
      </div>
    </el-dialog>

    <!-- AI 生成对话框 -->
    <GenerationDialog
      v-if="generationVisible"
      :project-id="projectId"
      :api-ids="selection.map((i) => i.id)"
      @close="generationVisible = false"
      @confirmed="handleGenerated"
    />

    <!-- 按接口执行对话框 -->
    <ExecutionDialog
      v-if="execVisible"
      :project-id="projectId"
      :scope="execScope"
      :scope-text="execScopeText"
      @close="execVisible = false"
      @finished="handleExecuted"
    />

    <!-- 成员邀请 / 角色修改对话框 -->
    <el-dialog v-model="memberDialogVisible" :title="editingMember ? '修改成员角色' : '邀请成员'" width="440px">
      <el-form label-width="80px">
        <el-form-item label="用户名">
          <el-input v-if="!editingMember" v-model="memberForm.username" placeholder="被邀请用户的登录名" maxlength="50" />
          <el-input v-else :model-value="editingMember.username" disabled />
        </el-form-item>
        <el-form-item label="角色">
          <el-radio-group v-model="memberForm.role">
            <el-radio-button :value="1">成员</el-radio-button>
            <el-radio-button :value="2">只读成员</el-radio-button>
          </el-radio-group>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="memberDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="memberSaving" @click="handleMemberSave">保存</el-button>
      </template>
    </el-dialog>
    <!-- 环境编辑对话框 -->
    <el-dialog v-model="envDialogVisible" :title="editingEnvId ? '编辑环境' : '新建环境'" width="480px">
      <el-form ref="envFormRef" :model="envForm" :rules="envRules" label-width="90px">
        <el-form-item label="环境名" prop="name">
          <el-input v-model="envForm.name" placeholder="例如：测试环境 / 预发环境" />
        </el-form-item>
        <el-form-item label="Base URL" prop="baseUrl">
          <el-input v-model="envForm.baseUrl" placeholder="https://api.example.com" />
        </el-form-item>
        <el-form-item label="环境变量" prop="variables">
          <el-input
            v-model="envForm.variables"
            type="textarea"
            :rows="4"
            placeholder='JSON 格式，例如 {"username":"admin","password":"123456"}'
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="envDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="envSaving" @click="handleEnvSave">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
/* 接口覆盖率：从「嵌套卡片」降级为一行内联指标条 */
.coverage-strip {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: var(--sp-3);
  margin-bottom: var(--sp-3);
  padding: 10px 12px;
  border: 1px solid var(--border);
  border-radius: var(--r-ctl);
  background: var(--surface-2);
}

.cov-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--text-1);
}

.cov-text {
  font-size: 12px;
  color: var(--text-2);
}

.cov-text b {
  color: var(--brand-600);
  font-variant-numeric: tabular-nums;
}

.cov-bar {
  width: 160px;
}

.cov-rate {
  font-size: 12px;
  font-weight: 600;
  color: var(--text-1);
}

.cov-spacer {
  flex: 1;
}

.cov-tag {
  padding: 1px 8px;
  border: 1px solid var(--border-strong);
  border-radius: var(--r-pill);
  background: var(--surface);
  font-size: 12px;
  color: var(--text-2);
}

.cov-tag b {
  color: var(--text-1);
  font-variant-numeric: tabular-nums;
}

.spec-pre {
  max-height: 300px;
  overflow: auto;
  background: var(--surface-2);
  border: 1px solid var(--border);
  border-radius: var(--r-ctl);
  padding: 12px;
  font-size: 12px;
  line-height: 1.6;
}

/* 成员单元格：头像 + 昵称 / 账号两行，昵称过长时省略而不是把整列撑开 */
.member-avatar {
  flex-shrink: 0;
  font-size: 13px;
  background: var(--brand-50);
  color: var(--brand-500);
}

.member-name {
  font-size: 13px;
  color: var(--text-1);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

/* 参数示例等行内代码：不用等宽块，只求与正文区分开 */
.inline-code {
  padding: 2px 8px;
  border-radius: var(--r-pill);
  background: var(--surface-2);
  font-family: var(--font-mono);
  font-size: 12px;
}
</style>
