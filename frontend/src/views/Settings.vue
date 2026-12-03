<script setup>
import { ref, computed, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import { confirmAction } from '../utils/confirm'
import {
  listConfigs,
  updateConfig,
  testLlmConfig,
  testWebhook,
  getCiToken,
  regenerateCiToken,
  listAuditLogs,
} from '../api/admin'
import PageHeader from '../components/PageHeader.vue'
import SectionCard from '../components/SectionCard.vue'
import EmptyState from '../components/EmptyState.vue'
import ErrorState from '../components/ErrorState.vue'
import TableSkeleton from '../components/TableSkeleton.vue'
import { formatDateTime } from '../utils/datetime'

const configs = ref([])
const loading = ref(false)
// 区分「首屏还没拿到」「有数据但在刷新」「加载失败」三种状态：
// 失败时不能装作「没有配置」，否则管理员会以为配置被清空了
const configLoaded = ref(false)
const configLoadError = ref(false)
const savingKey = ref('')
const testing = ref(false)

// CI 集成状态
const ciInfo = ref({ configured: false, tokenMasked: null, operatorName: null, updatedAt: null })
const ciLoading = ref(false)
// 拉不到 Token 状态时不能显示成「未配置」，否则管理员会以为 Token 根本没生成过
const ciError = ref(false)
const newToken = ref(null)
const tokenDialogVisible = ref(false)

// Webhook 配置
const webhookUrl = ref('')
const webhookEnabled = ref(false)
const webhookSaving = ref(false)
const webhookTesting = ref(false)

// 超管注册码
const inviteCode = ref('')
const savingInvite = ref(false)

// 审计日志
const auditRows = ref([])
const auditTotal = ref(0)
const auditPage = ref(1)
const auditSize = ref(20)
const auditLoading = ref(false)
const auditLoaded = ref(false)
const auditLoadError = ref(false)
const auditAction = ref('')
const auditActionLabels = {
  UPDATE_CONFIG: '修改系统配置',
  UPDATE_USER_STATUS: '启用/禁用用户',
  UPDATE_USER_ROLE: '变更用户角色',
  RESET_PASSWORD: '重置密码',
  DELETE_USER: '删除用户',
  REGENERATE_CI_TOKEN: '重新生成CI Token',
}

const keyMeta = {
  llm_api_key: { label: 'LLM API Key', desc: '大模型 API Key（加密存储，仅管理员可见）' },
  llm_model: { label: 'LLM 模型', desc: '例如 qwen-plus / deepseek-chat' },
  llm_base_url: { label: 'LLM Base URL', desc: 'OpenAI 兼容接口地址' },
  llm_temperature: { label: '生成温度', desc: 'AI 生成用例/归因使用的温度参数（0~1，P2 实验对比）' },
  default_timeout: { label: '默认超时(ms)', desc: '执行用例默认超时时间' },
  default_retry: { label: '默认重试次数', desc: '用例失败重试次数' },
}

// 表里只放 LLM 与执行相关配置，且按「先填 Key、再选模型」的使用顺序排列；
// Webhook 和超管注册码各有自己的区块，混进这张表会让人误以为它们也是大模型参数
const LLM_KEYS = ['llm_api_key', 'llm_model', 'llm_base_url', 'llm_temperature', 'default_timeout', 'default_retry']
const llmConfigs = computed(() =>
  LLM_KEYS.map((key) => configs.value.find((c) => c.configKey === key)).filter(Boolean),
)

// 接口对敏感项只返回脱敏值，用它当作占位提示，让管理员知道当前是否已设置
const inviteCodeMasked = computed(
  () => configs.value.find((c) => c.configKey === 'super_admin_invite_code')?.configValue || '',
)

const ciSample = `curl -X POST http://localhost:8081/api/ci/run \\
  -H "Content-Type: application/json" \\
  -H "X-CI-Token: <CI_TOKEN>" \\
  -d '{"projectId":1,"environmentId":2,"scope":{"type":"all"}}'`

// 敏感项的「当前值」是密文脱敏后的串（enc:****XyZ9 这种），摆出来只是噪声，
// 所以只回答「配没配」，真正的判断依据留给是否要覆盖它
function currentHint(row) {
  if (row.isSecret === 1) return row.configValue ? '已配置，输入新值后保存可覆盖' : '未配置'
  return row.configValue ? `当前：${row.configValue}` : '未配置'
}

async function load() {
  loading.value = true
  configLoadError.value = false
  try {
    configs.value = await listConfigs()
    const pick = (key) => configs.value.find((c) => c.configKey === key)?.configValue ?? ''
    webhookUrl.value = pick('webhook_url')
    webhookEnabled.value = pick('webhook_enabled') === '1'
    // 注册码是敏感项，接口只给脱敏值，所以输入框保持空白、把现值放到 placeholder
    inviteCode.value = ''
    configLoaded.value = true
  } catch (e) {
    configLoadError.value = true
  } finally {
    loading.value = false
  }
}

async function loadCi() {
  ciLoading.value = true
  ciError.value = false
  try {
    ciInfo.value = await getCiToken()
  } catch (e) {
    ciError.value = true
  } finally {
    ciLoading.value = false
  }
}

async function loadAuditLogs() {
  auditLoading.value = true
  auditLoadError.value = false
  try {
    const params = { page: auditPage.value, size: auditSize.value }
    if (auditAction.value) params.action = auditAction.value
    const page = await listAuditLogs(params)
    auditRows.value = page.records || []
    auditTotal.value = page.total || 0
    auditLoaded.value = true
  } catch (e) {
    auditLoadError.value = true
  } finally {
    auditLoading.value = false
  }
}

function handleAuditFilter() {
  auditPage.value = 1
  loadAuditLogs()
}

function handleAuditPage(p) {
  auditPage.value = p
  loadAuditLogs()
}

function auditTagType(action) {
  return (
    {
      UPDATE_CONFIG: 'warning',
      UPDATE_USER_STATUS: 'success',
      UPDATE_USER_ROLE: 'primary',
      RESET_PASSWORD: 'warning',
      DELETE_USER: 'danger',
      REGENERATE_CI_TOKEN: 'info',
    }[action] || 'info'
  )
}

onMounted(() => {
  load()
  loadCi()
  loadAuditLogs()
})

async function handleTest() {
  if (testing.value) return
  testing.value = true
  try {
    const res = await testLlmConfig()
    ElMessage.success(`连接成功（${res.model}）模型回复：${res.reply}`)
  } catch (e) {
    // 失败原因已由拦截器弹出
  } finally {
    testing.value = false
  }
}

async function handleSave(row) {
  if (row.configKey === 'llm_api_key' && !row.inputValue) {
    ElMessage.warning('请输入新的 API Key（留空表示不修改）')
    return
  }
  savingKey.value = row.configKey
  try {
    await updateConfig(row.configKey, row.inputValue ?? '')
    ElMessage.success(`${keyMeta[row.configKey]?.label || row.configKey} 已保存`)
    load()
  } finally {
    savingKey.value = ''
  }
}

async function handleSaveInvite() {
  const value = inviteCode.value.trim()
  // 空值等于关掉超管注册入口，属于破坏性操作，先确认一次
  if (!value) {
    const ok = await confirmAction('注册码将被清空，超管注册入口随之关闭，确定继续？', '清空注册码', {
      confirmButtonText: '清空',
      cancelButtonText: '取消',
    })
    if (!ok) return
  }
  savingInvite.value = true
  try {
    await updateConfig('super_admin_invite_code', value)
    ElMessage.success(value ? '超管注册码已更新' : '超管注册码已清空')
    await load()
  } finally {
    savingInvite.value = false
  }
}

async function handleWebhookSave() {
  const url = webhookUrl.value.trim()
  if (webhookEnabled.value && !url) {
    ElMessage.warning('启用推送前请先填写 Webhook URL')
    return
  }
  webhookSaving.value = true
  try {
    await updateConfig('webhook_url', url)
    await updateConfig('webhook_enabled', webhookEnabled.value ? '1' : '0')
    ElMessage.success('Webhook 配置已保存')
    await load()
  } finally {
    webhookSaving.value = false
  }
}

async function handleWebhookTest() {
  webhookTesting.value = true
  try {
    const res = await testWebhook()
    ElMessage.success(res?.message || '测试消息已发送')
  } catch (e) {
    // 失败原因已由拦截器弹出
  } finally {
    webhookTesting.value = false
  }
}

async function handleRegenerate() {
  const ok = await confirmAction(
    '重新生成后旧 Token 立即失效，正在运行的 CI 流水线需要更新配置，确定继续？',
    '重新生成 CI Token',
    { confirmButtonText: '重新生成', cancelButtonText: '取消' },
  )
  if (!ok) return
  const res = await regenerateCiToken()
  newToken.value = res.token
  tokenDialogVisible.value = true
  loadCi()
}

async function handleCopy(text) {
  try {
    await navigator.clipboard.writeText(text)
    ElMessage.success('已复制到剪贴板')
  } catch (e) {
    ElMessage.error('复制失败，请手动选择复制')
  }
}
</script>
<template>
  <div class="settings-page">
    <PageHeader
      title="系统设置"
      description="平台级配置：大模型接入、CI 触发、Webhook 推送与操作审计，均仅管理员可见"
    />

    <!-- LLM 配置 -->
    <SectionCard
      class="section"
      title="LLM 配置"
      description="用于 AI 用例生成与失败归因；API Key 加密存储，保存后可在项目详情用「AI 生成用例」验证"
    >
      <template #actions>
        <el-button plain :loading="testing" @click="handleTest">
          <el-icon style="margin-right: 4px"><Connection /></el-icon>测试 LLM 连接
        </el-button>
      </template>

      <ErrorState
        v-if="configLoadError && !configLoaded"
        description="系统配置没能加载出来，重试一次即可"
        :retrying="loading"
        @retry="load"
      />
      <TableSkeleton v-else-if="!configLoaded" :rows="6" />
      <el-table v-else v-loading="loading" :data="llmConfigs">
        <el-table-column label="配置项" width="180">
          <template #default="{ row }">{{ keyMeta[row.configKey]?.label || row.configKey }}</template>
        </el-table-column>
        <el-table-column label="说明" min-width="240">
          <template #default="{ row }">
            <span class="muted">{{ keyMeta[row.configKey]?.desc || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="当前值" min-width="260">
          <template #default="{ row }">
            <el-input
              v-model="row.inputValue"
              :type="row.isSecret === 1 ? 'password' : 'text'"
              :placeholder="currentHint(row)"
              :show-password="row.isSecret !== 1"
              clearable
            />
          </template>
        </el-table-column>
        <el-table-column label="操作" width="100">
          <template #default="{ row }">
            <el-button size="small" type="primary" plain :loading="savingKey === row.configKey" @click="handleSave(row)">
              保存
            </el-button>
          </template>
        </el-table-column>
      </el-table>
      <p class="section-note">
        API Key 为敏感配置，输入新值后点击保存即覆盖，留空表示不修改。变更会记入下方审计日志（不记录原文）。
      </p>
    </SectionCard>

    <!-- 超管注册码：账号安全配置，和大模型参数无关，单独一块 -->
    <SectionCard
      class="section"
      title="注册与安全"
      description="注册页填写该注册码的账号将直接注册为超级管理员；留空保存即关闭该入口"
    >
      <el-form label-width="110px" class="narrow-form">
        <el-form-item label="超管注册码">
          <el-input
            v-model="inviteCode"
            type="password"
            show-password
            maxlength="64"
            :placeholder="inviteCodeMasked ? '已配置，输入新值后保存可覆盖（留空保存将清空）' : '未设置，超管注册入口当前关闭'"
          />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :loading="savingInvite" @click="handleSaveInvite">保存注册码</el-button>
        </el-form-item>
      </el-form>
    </SectionCard>

    <!-- CI 集成 -->
    <SectionCard
      class="section"
      title="CI 集成"
      description="生成 Token 后，可在 Jenkins / GitLab CI 流水线中通过 HTTP 调用触发用例执行，无需登录态"
    >
      <template #actions>
        <el-button type="primary" plain :loading="ciLoading" @click="handleRegenerate">
          <el-icon style="margin-right: 4px"><Refresh /></el-icon>重新生成 Token
        </el-button>
      </template>

      <div class="ci-row">
        <span class="field-label">CI Token</span>
        <template v-if="ciError">
          <span class="error-text">Token 状态没能加载出来</span>
          <el-button size="small" link type="primary" @click="loadCi">重试</el-button>
        </template>
        <template v-else>
          <el-tag v-if="ciInfo.configured" type="success" size="small" effect="plain">{{ ciInfo.tokenMasked }}</el-tag>
          <el-tag v-else type="info" size="small" effect="plain">未配置</el-tag>
          <span v-if="ciInfo.operatorName" class="muted">
            生成人：{{ ciInfo.operatorName }} · 更新：{{ ciInfo.updatedAt || '—' }}
          </span>
        </template>
      </div>

      <h4 class="sub-title">调用示例（Jenkins / GitLab CI）</h4>
      <pre class="code-block">{{ ciSample }}</pre>
      <el-button size="small" class="code-copy" @click="handleCopy(ciSample)">复制示例命令</el-button>

      <h4 class="sub-title">说明</h4>
      <ul class="ci-notes">
        <li>请求头 <code>X-CI-Token</code> 携带 Token，请求体与页面「执行测试」一致：<code>projectId / environmentId / scope</code>。</li>
        <li>scope.type 支持 <code>all</code>（项目全部启用用例）与 <code>caseIds</code>（指定用例集）。</li>
        <li>触发后返回 <code>executionId</code>，可轮询 <code>GET /api/executions/{id}</code> 获取执行状态；执行记录触发方式显示为「CI」。</li>
        <li>Token 仅管理员可见（脱敏），重新生成后旧 Token 立即失效。</li>
      </ul>
    </SectionCard>

    <!-- Webhook 通知 -->
    <SectionCard
      class="section"
      title="Webhook 通知"
      description="执行完成 / 定时任务失败 / AI 生成完成时，向企业微信、钉钉或任意 HTTP 服务推送结果摘要"
    >
      <el-form label-width="110px" class="narrow-form">
        <el-form-item label="Webhook URL">
          <el-input
            v-model="webhookUrl"
            placeholder="https://qyapi.weixin.qq.com/cgi-bin/webhook/send?key=xxx 或钉钉机器人地址"
          />
        </el-form-item>
        <el-form-item label="启用推送">
          <div class="switch-row">
            <el-switch v-model="webhookEnabled" />
            <span class="muted">{{ webhookEnabled ? '已启用，事件发生时将推送 JSON' : '已停用' }}</span>
          </div>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :loading="webhookSaving" @click="handleWebhookSave">保存配置</el-button>
          <el-button plain :loading="webhookTesting" @click="handleWebhookTest">发送测试消息</el-button>
        </el-form-item>
      </el-form>
      <p class="section-note code-inline">
        推送 JSON 示例：{"event":"execution_finished","executionId":1,"projectId":1,"totalCases":10,"passed":9,"failed":1,"passRate":90.0}
      </p>
    </SectionCard>

    <!-- 操作审计日志 -->
    <SectionCard
      class="section"
      title="操作审计日志"
      description="记录系统配置修改、用户状态/角色变更、重置密码、删除用户、重新生成 CI Token 等管理操作"
    >
      <template #actions>
        <el-select
          v-model="auditAction"
          placeholder="按操作类型筛选"
          clearable
          style="width: 200px"
          @change="handleAuditFilter"
        >
          <el-option v-for="(label, key) in auditActionLabels" :key="key" :label="label" :value="key" />
        </el-select>
        <el-button plain :loading="auditLoading" @click="loadAuditLogs">
          <el-icon style="margin-right: 4px"><Refresh /></el-icon>刷新
        </el-button>
      </template>

      <ErrorState
        v-if="auditLoadError && !auditRows.length"
        description="审计日志没能加载出来，重试一次即可"
        :retrying="auditLoading"
        @retry="loadAuditLogs"
      />
      <TableSkeleton v-else-if="!auditLoaded" :rows="4" />
      <el-table v-else v-loading="auditLoading" :data="auditRows">
        <el-table-column label="时间" width="170">
          <template #default="{ row }"><span class="tnum">{{ formatDateTime(row.createdAt) }}</span></template>
        </el-table-column>
        <el-table-column label="操作人" width="120">
          <template #default="{ row }">{{ row.username || 'system' }}</template>
        </el-table-column>
        <el-table-column label="操作类型" width="160">
          <template #default="{ row }">
            <el-tag size="small" effect="plain" :type="auditTagType(row.action)">
              {{ auditActionLabels[row.action] || row.action }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作对象" min-width="150" show-overflow-tooltip>
          <template #default="{ row }">{{ row.target || '—' }}</template>
        </el-table-column>
        <el-table-column label="补充说明" min-width="220" show-overflow-tooltip>
          <template #default="{ row }">
            <span class="muted">{{ row.detail || '—' }}</span>
          </template>
        </el-table-column>
        <template #empty>
          <EmptyState
            icon="Document"
            :title="auditAction ? '没有该类型的操作记录' : '暂无审计记录'"
            description="管理员做过配置修改或账号操作后，这里会逐条留痕"
          />
        </template>
      </el-table>
      <el-pagination
        v-if="auditTotal > 0"
        class="pager"
        layout="total, prev, pager, next"
        :total="auditTotal"
        :current-page="auditPage"
        :page-size="auditSize"
        @current-change="handleAuditPage"
      />
    </SectionCard>

    <el-dialog v-model="tokenDialogVisible" title="新 CI Token（仅显示一次）" width="560px" top="10vh">
      <el-alert
        type="warning"
        :closable="false"
        show-icon
        title="请立即复制保存，关闭后无法再次查看完整 Token"
        style="margin-bottom: 12px"
      />
      <pre class="code-block">{{ newToken }}</pre>
      <template #footer>
        <el-button @click="handleCopy(newToken)">复制 Token</el-button>
        <el-button type="primary" @click="tokenDialogVisible = false">我已保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.settings-page {
  padding: 4px;
}

.section {
  margin-bottom: var(--sp-4);
}

.section-note {
  margin: var(--sp-3) 0 0;
  font-size: 12px;
  line-height: 1.6;
  color: var(--text-3);
}

.sub-title {
  margin: var(--sp-4) 0 var(--sp-2);
  font-size: 13px;
  font-weight: 600;
  color: var(--text-2);
}

.narrow-form {
  max-width: 680px;
}

.field-label {
  flex-shrink: 0;
  font-size: 13px;
  color: var(--text-2);
}

.switch-row {
  display: flex;
  align-items: center;
  gap: var(--sp-2);
  font-size: 12px;
}

.ci-row {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: var(--sp-2);
}

.code-block {
  margin: 0;
  padding: var(--sp-3);
  border: 1px solid var(--border);
  border-radius: var(--r-ctl);
  background: var(--surface-2);
  color: var(--text-2);
  font-family: var(--font-mono);
  font-size: 12px;
  line-height: 1.7;
  overflow: auto;
  white-space: pre-wrap;
  word-break: break-all;
}

.code-copy {
  margin-top: var(--sp-2);
}

.code-inline {
  font-family: var(--font-mono);
  word-break: break-all;
}

.ci-notes {
  margin: 0;
  padding-left: 20px;
  color: var(--text-2);
  font-size: 13px;
  line-height: 1.9;
}

.ci-notes code {
  padding: 1px 4px;
  border-radius: 4px;
  background: var(--info-bg);
  font-family: var(--font-mono);
  font-size: 12px;
}

.pager {
  margin-top: var(--sp-3);
  justify-content: flex-end;
}
</style>
