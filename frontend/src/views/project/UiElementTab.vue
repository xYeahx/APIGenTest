<script setup>
import { ref, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import { confirmAction } from '../../utils/confirm'
import { listUiElements, createUiElement, updateUiElement, deleteUiElement } from '../../api/ui'
import DataToolbar from '../../components/DataToolbar.vue'
import TableSkeleton from '../../components/TableSkeleton.vue'
import ErrorState from '../../components/ErrorState.vue'
import EmptyState from '../../components/EmptyState.vue'

// UI 元素库：步骤编排时按名称引用，删改前先看被引用次数
const props = defineProps({
  projectId: { type: Number, required: true },
  readonly: { type: Boolean, default: false },
})

const LOCATOR_TYPES = [
  { value: 'css', label: 'CSS 选择器', hint: '如 #username / .btn-primary' },
  { value: 'xpath', label: 'XPath', hint: '如 //div[@id="result"]' },
  { value: 'text', label: '文本', hint: '如 用户列表（按元素文本精确匹配）' },
]

const rows = ref([])
const total = ref(0)
const loading = ref(false)
const loaded = ref(false)
const loadError = ref(false)
const query = ref({ page: 1, size: 20, keyword: '' })

const drawerVisible = ref(false)
const editingId = ref(null)
const saving = ref(false)
const formRef = ref(null)
const form = ref({ name: '', locatorType: 'css', locatorValue: '', pageUrl: '', description: '', status: 1 })

const rules = {
  name: [{ required: true, message: '请输入元素名称', trigger: 'blur' }],
  locatorType: [{ required: true, message: '请选择定位方式', trigger: 'change' }],
  locatorValue: [{ required: true, message: '请输入定位表达式', trigger: 'blur' }],
}

let searchTimer = null

function locatorLabel(type) {
  return LOCATOR_TYPES.find((t) => t.value === type)?.label || type || '—'
}

async function load() {
  loading.value = true
  loadError.value = false
  try {
    const params = { page: query.value.page, size: query.value.size }
    if (query.value.keyword) params.keyword = query.value.keyword
    const page = await listUiElements(props.projectId, params)
    rows.value = page.records
    total.value = page.total
    loaded.value = true
  } catch (e) {
    loadError.value = true
  } finally {
    loading.value = false
  }
}

function onSearchInput() {
  clearTimeout(searchTimer)
  searchTimer = setTimeout(() => {
    query.value.page = 1
    load()
  }, 300)
}

function onPageChange(p) {
  query.value.page = p
  load()
}

function openCreate() {
  editingId.value = null
  form.value = { name: '', locatorType: 'css', locatorValue: '', pageUrl: '', description: '', status: 1 }
  drawerVisible.value = true
}

function openEdit(row) {
  editingId.value = row.id
  form.value = {
    name: row.name,
    locatorType: row.locatorType,
    locatorValue: row.locatorValue,
    pageUrl: row.pageUrl || '',
    description: row.description || '',
    status: row.status,
  }
  drawerVisible.value = true
}

async function handleSave() {
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid) return
  saving.value = true
  try {
    const payload = {
      projectId: props.projectId,
      name: form.value.name.trim(),
      locatorType: form.value.locatorType,
      locatorValue: form.value.locatorValue.trim(),
      pageUrl: form.value.pageUrl.trim() || null,
      description: form.value.description.trim() || null,
      status: form.value.status,
    }
    if (editingId.value) {
      await updateUiElement(editingId.value, payload)
      ElMessage.success('元素已更新')
    } else {
      await createUiElement(payload)
      ElMessage.success('元素已创建')
    }
    drawerVisible.value = false
    load()
  } catch (e) {
    // 错误提示已由拦截器处理（重名、字段校验等）
  } finally {
    saving.value = false
  }
}

async function handleDelete(row) {
  const extra = row.refCount > 0 ? `\n该元素已被 ${row.refCount} 个步骤引用，删除前需先解除引用。` : ''
  const ok = await confirmAction(`确定删除元素「${row.name}」？${extra}`, '删除元素', {
    confirmButtonText: '删除',
    cancelButtonText: '取消',
  })
  if (!ok) return
  try {
    await deleteUiElement(row.id)
    ElMessage.success('已删除')
    load()
  } catch (e) {
    // 被引用时后端返回明确提示，拦截器已弹出
  }
}

onMounted(load)
</script>

<template>
  <div>
    <DataToolbar bordered>
      <el-input
        v-model="query.keyword"
        placeholder="搜索元素名称"
        clearable
        style="width: 220px"
        @input="onSearchInput"
        @clear="onSearchInput"
      >
        <template #prefix><el-icon><Search /></el-icon></template>
      </el-input>
      <template #right>
        <el-button v-if="!readonly" type="primary" @click="openCreate">
          <el-icon style="margin-right: 4px"><Plus /></el-icon>新建元素
        </el-button>
      </template>
    </DataToolbar>

    <ErrorState
      v-if="loadError && !rows.length"
      description="元素库没能加载出来，重试一次即可"
      :retrying="loading"
      @retry="load"
    />
    <TableSkeleton v-else-if="!loaded" :rows="4" />
    <el-table v-else v-loading="loading" :data="rows">
      <el-table-column prop="name" label="元素名称" min-width="150" show-overflow-tooltip />
      <el-table-column label="定位方式" width="110">
        <template #default="{ row }">
          <span class="muted">{{ locatorLabel(row.locatorType) }}</span>
        </template>
      </el-table-column>
      <el-table-column label="定位表达式" min-width="200" show-overflow-tooltip>
        <template #default="{ row }"><code class="locator-code">{{ row.locatorValue }}</code></template>
      </el-table-column>
      <el-table-column prop="pageUrl" label="所属页面" min-width="140" show-overflow-tooltip>
        <template #default="{ row }">{{ row.pageUrl || '—' }}</template>
      </el-table-column>
      <el-table-column prop="description" label="说明" min-width="160" show-overflow-tooltip>
        <template #default="{ row }">{{ row.description || '—' }}</template>
      </el-table-column>
      <!-- 引用次数是删除前的判断依据，为 0 时保持中性，别抢注意力 -->
      <el-table-column label="引用" width="80" align="right">
        <template #default="{ row }">
          <span class="tnum" :class="{ 'ref-active': row.refCount > 0 }">{{ row.refCount || 0 }}</span>
        </template>
      </el-table-column>
      <el-table-column v-if="!readonly" label="操作" width="120" fixed="right">
        <template #default="{ row }">
          <el-button size="small" link type="primary" @click="openEdit(row)">编辑</el-button>
          <el-button size="small" link type="danger" @click="handleDelete(row)">删除</el-button>
        </template>
      </el-table-column>
      <template #empty>
        <EmptyState
          icon="Pointer"
          title="还没有 UI 元素"
          description="把登录框、按钮、列表等页面元素登记进来，编排场景步骤时直接引用"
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

    <el-drawer v-model="drawerVisible" :title="editingId ? '编辑元素' : '新建元素'" size="480px">
      <el-form ref="formRef" :model="form" :rules="rules" label-width="90px">
        <el-form-item label="元素名称" prop="name">
          <el-input v-model="form.name" placeholder="例如：用户名输入框" maxlength="100" />
        </el-form-item>
        <el-form-item label="定位方式" prop="locatorType">
          <el-radio-group v-model="form.locatorType">
            <el-radio-button v-for="t in LOCATOR_TYPES" :key="t.value" :value="t.value">{{ t.label }}</el-radio-button>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="定位表达式" prop="locatorValue">
          <el-input
            v-model="form.locatorValue"
            :placeholder="LOCATOR_TYPES.find((t) => t.value === form.locatorType)?.hint"
            maxlength="500"
          />
        </el-form-item>
        <el-form-item label="所属页面">
          <el-input v-model="form.pageUrl" placeholder="例如：/login（仅作说明，不参与定位）" maxlength="500" />
        </el-form-item>
        <el-form-item label="说明">
          <el-input v-model="form.description" type="textarea" :rows="3" maxlength="255" />
        </el-form-item>
        <el-form-item label="启用">
          <el-switch v-model="form.status" :active-value="1" :inactive-value="0" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="drawerVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="handleSave">保存</el-button>
      </template>
    </el-drawer>
  </div>
</template>

<style scoped>
.locator-code {
  font-family: var(--font-mono);
  font-size: 12px;
  color: var(--text-2);
}

.ref-active {
  color: var(--brand-600);
  font-weight: 600;
}
</style>
