<script setup>
import { ref, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import { getFailure, analyzeFailure, confirmFailure, rerunFailure } from '../api/failure'
import { listEnvironments } from '../api/environment'
import EmptyState from './EmptyState.vue'
import ErrorState from './ErrorState.vue'

const props = defineProps({
  detailId: { type: Number, required: true },
  projectId: { type: Number, default: null },
})
const emit = defineEmits(['close', 'rerun'])

const visible = ref(true)
const loading = ref(false)
const loadError = ref(false)
const analyzing = ref(false)
const confirming = ref(false)
const rerunning = ref(false)
const analysis = ref(null)
const correctedCategory = ref('')
// 重新执行所需环境
const envs = ref([])
const rerunEnvId = ref(null)

const categoryMap = {
  assert_error: { label: '断言问题', type: 'warning' },
  data_error: { label: '数据异常', type: 'danger' },
  env_error: { label: '环境问题', type: 'info' },
  real_defect: { label: '真实缺陷', type: 'danger' },
}

async function load() {
  loading.value = true
  loadError.value = false
  try {
    analysis.value = await getFailure(props.detailId)
    syncCorrected()
    if (props.projectId) {
      loadEnvs()
    }
  } catch (e) {
    // 没有错误态的话，弹窗会永远停在转圈上
    loadError.value = true
  } finally {
    loading.value = false
  }
}

async function loadEnvs() {
  try {
    envs.value = await listEnvironments(props.projectId)
    rerunEnvId.value = envs.value[0]?.id || null
  } catch (e) {
    // 环境加载失败不阻断归因展示，重新执行时再提示
  }
}

async function handleRerun() {
  if (!rerunEnvId.value) {
    ElMessage.warning('请先选择执行环境')
    return
  }
  rerunning.value = true
  try {
    const { executionId } = await rerunFailure(props.detailId, rerunEnvId.value)
    ElMessage.success(`已发起新一轮执行 #${executionId}`)
    emit('rerun', executionId)
    visible.value = false
    emit('close')
  } catch (e) {
    // 错误提示由请求拦截器统一处理
  } finally {
    rerunning.value = false
  }
}

function syncCorrected() {
  if (analysis.value && analysis.value.confirmed !== 1) {
    correctedCategory.value = analysis.value.category || ''
  }
}

async function startAnalyze() {
  analyzing.value = true
  try {
    analysis.value = await analyzeFailure(props.detailId)
    syncCorrected()
    ElMessage.success('归因分析完成')
  } catch (e) {
    // 错误提示由请求拦截器统一处理
  } finally {
    analyzing.value = false
  }
}

async function handleConfirm() {
  confirming.value = true
  try {
    const original = analysis.value.category
    const category = correctedCategory.value || original
    analysis.value = await confirmFailure(analysis.value.id, category)
    ElMessage.success(category === original ? '已确认归因结果' : '已确认并记录修正分类')
  } finally {
    confirming.value = false
  }
}

function handleClose() {
  visible.value = false
  emit('close')
}

onMounted(load)
</script>

<template>
  <el-dialog
    v-model="visible"
    title="失败归因分析"
    width="620px"
    top="6vh"
    :close-on-click-modal="false"
    @close="handleClose"
  >
    <div v-loading="loading" style="min-height: 160px">
      <ErrorState
        v-if="loadError"
        description="这条失败的归因结果没能加载出来，重试一次即可"
        :retrying="loading"
        @retry="load"
      />

      <!-- 未分析 -->
      <template v-else-if="!loading && !analysis && !analyzing">
        <EmptyState
          icon="MagicStick"
          title="这条失败还没做过归因分析"
          description="点下方「开始分析」，大模型会结合实际请求 / 响应 / 断言 / 错误信息给出失败原因与定位建议"
        />
      </template>

      <!-- 分析中 -->
      <div v-else-if="analyzing" class="analyzing">
        <el-icon class="is-loading" :size="28"><Loading /></el-icon>
        <p>大模型正在分析失败原因（约需 10~30 秒）…</p>
      </div>

      <!-- 分析结果 -->
      <template v-else-if="analysis">
        <el-descriptions :column="1" border size="small">
          <el-descriptions-item label="用例">{{ analysis.caseName || '（用例已删除）' }}</el-descriptions-item>
          <el-descriptions-item label="失败类别">
            <el-tag :type="(categoryMap[analysis.category] || {}).type" size="small">
              {{ (categoryMap[analysis.category] || {}).label || analysis.category }}
            </el-tag>
            <el-tag v-if="analysis.confirmed === 1" type="success" size="small" style="margin-left: 8px">已确认</el-tag>
            <el-tag v-else type="info" size="small" style="margin-left: 8px">待确认</el-tag>
            <el-tag
              v-if="analysis.confirmed === 1 && analysis.confirmedCategory && analysis.confirmedCategory !== analysis.category"
              type="warning"
              size="small"
              style="margin-left: 8px"
            >
              已修正为 {{ (categoryMap[analysis.confirmedCategory] || {}).label || analysis.confirmedCategory }}
            </el-tag>
          </el-descriptions-item>
          <el-descriptions-item label="错误信息">
            <span class="error-text">{{ analysis.errorMessage || '—' }}</span>
          </el-descriptions-item>
        </el-descriptions>

        <h4 style="margin: 16px 0 8px">分析结论</h4>
        <div class="analysis-box">
          <p><b>原因：</b>{{ analysis.reason }}</p>
          <p style="margin-top: 8px"><b>建议：</b>{{ analysis.suggestion }}</p>
        </div>
        <p class="muted" style="font-size: 12px; margin-top: 8px">模型：{{ analysis.llmModel || '—' }}</p>

        <!-- 测试闭环：归因后可依据结论对失败用例发起新一轮执行 -->
        <div v-if="projectId" class="rerun-box">
          <div class="rerun-title">依据归因结论发起新一轮测试</div>
          <div class="rerun-row">
            <span class="rerun-label">执行环境</span>
            <el-select v-model="rerunEnvId" size="small" style="flex: 1" placeholder="选择环境">
              <el-option v-for="e in envs" :key="e.id" :label="`${e.name}（${e.baseUrl || '未配置 Base URL'}）`" :value="e.id" />
            </el-select>
            <el-button type="primary" size="small" :loading="rerunning" @click="handleRerun">
              重新执行该用例
            </el-button>
          </div>
          <p class="muted" style="font-size: 12px; margin-top: 6px">
            修复/调整后重新执行，验证归因结论是否成立，形成「执行 → 归因 → 修复 → 回归」闭环
          </p>
        </div>
      </template>
    </div>

    <template #footer>
      <el-button @click="handleClose">关闭</el-button>
      <el-button v-if="!analysis && !analyzing" type="primary" :loading="analyzing" @click="startAnalyze">
        开始分析
      </el-button>
      <template v-else-if="analysis && analysis.confirmed !== 1">
        <span class="correct-select">
          确认分类：
          <el-select v-model="correctedCategory" size="small" style="width: 150px; margin-right: 12px">
            <el-option v-for="(v, k) in categoryMap" :key="k" :label="v.label" :value="k" />
          </el-select>
        </span>
        <el-button type="success" :loading="confirming" @click="handleConfirm">确认归因</el-button>
      </template>
    </template>
  </el-dialog>
</template>

<style scoped>
.correct-select {
  color: var(--text-2);
  font-size: 13px;
}
.analysis-box {
  background: var(--surface-2);
  border: 1px solid var(--border);
  border-radius: var(--r-ctl);
  padding: 12px;
  font-size: 13px;
  line-height: 1.7;
}

.rerun-box {
  margin-top: 14px;
  padding: 12px;
  border: 1px dashed var(--brand-400);
  border-radius: var(--r-ctl);
  background: var(--surface-1);
}
.rerun-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--brand-600);
  margin-bottom: 8px;
}
.rerun-row {
  display: flex;
  align-items: center;
  gap: 8px;
}
.rerun-label {
  font-size: 13px;
  color: var(--text-2);
  flex-shrink: 0;
}

/* 分析中：只有一个诚实的转圈 + 预计耗时，不做假进度条 */
.analyzing {
  padding: 32px 0;
  text-align: center;
  color: var(--brand-500);
}

.analyzing p {
  margin-top: 12px;
  font-size: 13px;
  color: var(--text-3);
}
</style>
