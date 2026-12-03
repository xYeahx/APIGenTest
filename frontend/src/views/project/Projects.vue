<script setup>
import { ref, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { listProjects, createProject, updateProject, deleteProject } from '../../api/project'
import { confirmAction } from '../../utils/confirm'
import PageHeader from '../../components/PageHeader.vue'
import SectionCard from '../../components/SectionCard.vue'
import TableSkeleton from '../../components/TableSkeleton.vue'
import ErrorState from '../../components/ErrorState.vue'
import EmptyState from '../../components/EmptyState.vue'
import { projectRoleLabel, projectRoleType } from '../../utils/projectRole'
import { formatDateTime } from '../../utils/datetime'

const router = useRouter()
const projects = ref([])
const loading = ref(false)
// loaded 区分「首屏还没拿到数据」和「数据已在、只是正在刷新」：
// 前者给骨架屏，后者保留旧内容，避免每次刷新都闪一下白板
const loaded = ref(false)
const loadError = ref(false)

const dialogVisible = ref(false)
const editingId = ref(null)
const saving = ref(false)
const formRef = ref(null)
const form = ref({ name: '', description: '' })

const rules = {
  name: [
    { required: true, message: '请输入项目名', trigger: 'blur' },
    { max: 100, message: '项目名最长 100 个字符', trigger: 'blur' },
  ],
  description: [{ max: 500, message: '描述最长 500 个字符', trigger: 'blur' }],
}


async function load() {
  loading.value = true
  loadError.value = false
  try {
    projects.value = await listProjects()
    loaded.value = true
  } catch (e) {
    // 接口层已经提示过原因，这里只负责让页面进入可重试的错误态
    loadError.value = true
  } finally {
    loading.value = false
  }
}

onMounted(load)

function openCreate() {
  editingId.value = null
  form.value = { name: '', description: '' }
  dialogVisible.value = true
}

function openEdit(row) {
  if (row.myRole !== 0) {
    ElMessage.warning('仅项目所有者可编辑项目')
    return
  }
  editingId.value = row.id
  form.value = { name: row.name, description: row.description || '' }
  dialogVisible.value = true
}

async function handleSave() {
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return
  saving.value = true
  try {
    if (editingId.value) {
      await updateProject(editingId.value, form.value)
      ElMessage.success('项目已更新')
    } else {
      await createProject(form.value)
      ElMessage.success('项目已创建')
    }
    dialogVisible.value = false
    load()
  } finally {
    saving.value = false
  }
}

async function handleDelete(row) {
  if (row.myRole !== 0) {
    ElMessage.warning('仅项目所有者可删除项目')
    return
  }
  const ok = await confirmAction(
    `确定删除项目「${row.name}」吗？项目下的接口、用例将一并删除。`,
    '删除确认',
    { confirmButtonText: '删除', cancelButtonText: '取消' },
  )
  if (!ok) return
  await deleteProject(row.id)
  ElMessage.success('已删除')
  load()
}

function goDetail(row) {
  router.push(`/projects/${row.id}`)
}
</script>

<template>
  <div class="projects-page">
    <PageHeader title="我的项目" description="接口、用例、执行记录都挂在项目下；点任意一行进入项目详情">
      <template #actions>
        <el-button type="primary" @click="openCreate">
          <el-icon style="margin-right: 4px"><Plus /></el-icon>新建项目
        </el-button>
      </template>
    </PageHeader>

    <SectionCard>
      <ErrorState
        v-if="loadError && !projects.length"
        description="项目列表没能加载出来，重试一次即可"
        :retrying="loading"
        @retry="load"
      />
      <TableSkeleton v-else-if="!loaded" :rows="5" />
      <el-table v-else v-loading="loading" :data="projects" class="clickable-rows" @row-click="goDetail">
        <el-table-column prop="name" label="项目名" min-width="160" />
        <el-table-column prop="description" label="描述" min-width="220" show-overflow-tooltip>
          <template #default="{ row }">{{ row.description || '—' }}</template>
        </el-table-column>
        <el-table-column label="我的角色" width="100">
          <template #default="{ row }">
              <el-tag size="small" effect="plain" :type="projectRoleType(row.myRole)">
                {{ projectRoleLabel(row.myRole) }}
              </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="ownerName" label="所有者" width="120">
          <template #default="{ row }">{{ row.ownerName || '—' }}</template>
        </el-table-column>
        <el-table-column prop="createdAt" label="创建时间" width="180">
          <template #default="{ row }"><span class="tnum">{{ formatDateTime(row.createdAt) }}</span></template>
        </el-table-column>
        <el-table-column label="操作" width="160" fixed="right">
          <template #default="{ row }">
            <template v-if="row.myRole === 0">
              <el-button size="small" @click.stop="openEdit(row)">编辑</el-button>
              <el-button size="small" type="danger" plain @click.stop="handleDelete(row)">删除</el-button>
            </template>
          </template>
        </el-table-column>
        <template #empty>
          <EmptyState
            icon="Folder"
            title="还没有项目"
            description="点击右上角「新建项目」创建第一个项目，接口和用例都挂在项目下"
          />
        </template>
      </el-table>
    </SectionCard>

    <el-dialog v-model="dialogVisible" :title="editingId ? '编辑项目' : '新建项目'" width="480px">
      <el-form ref="formRef" :model="form" :rules="rules" label-width="80px">
        <el-form-item label="项目名" prop="name">
          <el-input v-model="form.name" placeholder="例如：订单服务" maxlength="100" />
        </el-form-item>
        <el-form-item label="描述" prop="description">
          <el-input v-model="form.description" type="textarea" :rows="3" placeholder="项目描述（可选）" maxlength="500" />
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
.projects-page {
  padding: 4px;
}

/* 整行可点进详情：鼠标形态要跟着变，否则用户不知道能点 */
.clickable-rows :deep(.el-table__row) {
  cursor: pointer;
}
</style>
