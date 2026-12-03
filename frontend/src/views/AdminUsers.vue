<script setup>
import { ref, onMounted, computed } from 'vue'
import { ElMessage } from 'element-plus'
import { confirmAction } from '../utils/confirm'
import { useAuthStore } from '../store/auth'
import { listAdminUsers, updateUserStatus, resetUserPassword, deleteAdminUser, updateUserRole } from '../api/admin'
import PageHeader from '../components/PageHeader.vue'
import SectionCard from '../components/SectionCard.vue'
import DataToolbar from '../components/DataToolbar.vue'
import TableSkeleton from '../components/TableSkeleton.vue'
import ErrorState from '../components/ErrorState.vue'
import EmptyState from '../components/EmptyState.vue'
import RoleTag from '../components/RoleTag.vue'
import { formatDateTime } from '../utils/datetime'

const authStore = useAuthStore()
const users = ref([])
const total = ref(0)
const loading = ref(false)
const loaded = ref(false)
const loadError = ref(false)
const query = ref({ page: 1, size: 10, keyword: '', status: null, role: null })
const resetDialogVisible = ref(false)
const resetTarget = ref(null)
const resetForm = ref({ password: '' })
const resetting = ref(false)
const roleChangingId = ref(null)

const myRole = computed(() => authStore.userInfo?.role || 0)
const isSuper = computed(() => myRole.value === 3)
const isSelf = (row) => authStore.userInfo?.id === row.id
// 仅可管理角色严格低于自己的账号
const canManage = (row) => !isSelf(row) && myRole.value > (row.role || 1)


async function load() {
  loading.value = true
  loadError.value = false
  try {
    const page = await listAdminUsers(query.value)
    users.value = page.records
    total.value = page.total
    loaded.value = true
  } catch (e) {
    loadError.value = true
  } finally {
    loading.value = false
  }
}

function search() {
  query.value.page = 1
  load()
}

function onPageChange(p) {
  query.value.page = p
  load()
}

function openReset(row) {
  resetTarget.value = row
  resetForm.value = { password: '' }
  resetDialogVisible.value = true
}

async function handleReset() {
  resetting.value = true
  try {
    const pwd = resetForm.value.password.trim()
    await resetUserPassword(resetTarget.value.id, pwd || '123456')
    ElMessage.success(`已重置「${resetTarget.value.username}」的密码${pwd ? '' : '（默认 123456）'}`)
    resetDialogVisible.value = false
  } finally {
    resetting.value = false
  }
}

async function handleDelete(row) {
  const ok = await confirmAction(`确定删除用户「${row.username}」？删除后不可恢复`, '删除用户', {
    confirmButtonText: '删除',
    cancelButtonText: '取消',
  })
  if (!ok) return
  try {
    await deleteAdminUser(row.id)
    ElMessage.success('已删除用户')
    load()
  } catch (e) {
    // 错误提示由拦截器处理
  }
}

async function handleStatusChange(row, val) {
  const action = val ? '启用' : '禁用'
  const ok = await confirmAction(
    `确定${action}用户「${row.username}」？${val ? '' : '禁用后该用户将无法登录'}`,
    action + '用户',
    { confirmButtonText: action, cancelButtonText: '取消' },
  )
  if (!ok) {
    // 取消时要把开关拨回去，否则界面停在用户并没有确认的状态
    row.status = val ? 0 : 1
    return
  }
  try {
    await updateUserStatus(row.id, val ? 1 : 0)
    row.status = val ? 1 : 0
    ElMessage.success(`用户已${action}`)
  } catch (e) {
    row.status = val ? 0 : 1
  }
}

async function handleRoleChange(row, targetRole) {
  const action = targetRole === 2 ? '设为管理员' : '取消管理员（降为普通用户）'
  const ok = await confirmAction(`确定将「${row.username}」${action}？`, '角色变更', {
    confirmButtonText: '确定',
    cancelButtonText: '取消',
  })
  if (!ok) return
  roleChangingId.value = row.id
  try {
    await updateUserRole(row.id, targetRole)
    ElMessage.success(`已将「${row.username}」${action}`)
    load()
  } catch (e) {
    // 错误提示由拦截器处理
  } finally {
    roleChangingId.value = null
  }
}

onMounted(load)
</script>

<template>
  <div class="admin-users-page">
    <!-- 权限规则是这一页的阅读前提，放在页头说明里比压在表格上方的横幅更省空间 -->
    <PageHeader
      title="用户管理"
      description="三级权限：超级管理员可管理管理员与普通用户；管理员仅可管理普通用户；不能操作同级或更高级别的账号。"
    />

    <SectionCard>
      <DataToolbar>
        <template #left>
          <el-input
            v-model="query.keyword"
            placeholder="搜索用户名 / 昵称"
            clearable
            class="toolbar-search"
            @keyup.enter="search"
            @clear="search"
          />
          <el-select v-model="query.status" placeholder="账号状态" clearable style="width: 140px" @change="search">
            <el-option label="启用" :value="1" />
            <el-option label="禁用" :value="0" />
          </el-select>
          <el-select v-if="isSuper" v-model="query.role" placeholder="角色" clearable style="width: 150px" @change="search">
            <el-option label="普通用户" :value="1" />
            <el-option label="管理员" :value="2" />
            <el-option label="超级管理员" :value="3" />
          </el-select>
          <el-button plain @click="search">搜索</el-button>
        </template>
        <template #right>
          <span class="toolbar-note">共 {{ total }} 个账号</span>
        </template>
      </DataToolbar>

      <ErrorState
        v-if="loadError && !users.length"
        class="block-gap"
        description="账号列表没能加载出来，重试一次即可"
        :retrying="loading"
        @retry="load"
      />
      <TableSkeleton v-else-if="!loaded" class="block-gap" :rows="5" />
      <el-table v-else v-loading="loading" :data="users" class="block-gap">
        <el-table-column prop="id" label="ID" width="70" />
        <el-table-column prop="username" label="用户名" min-width="130" />
        <el-table-column prop="nickname" label="昵称" min-width="130" />
        <el-table-column label="角色" width="110">
          <template #default="{ row }">
                <RoleTag :role="row.role" />
          </template>
        </el-table-column>
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-switch
              :model-value="row.status === 1"
              :disabled="!canManage(row)"
              @change="(val) => handleStatusChange(row, val)"
            />
          </template>
        </el-table-column>
        <el-table-column label="注册时间" width="170">
          <template #default="{ row }">
            <span class="muted tnum">{{ formatDateTime(row.createdAt) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="230" fixed="right">
          <template #default="{ row }">
            <template v-if="canManage(row)">
              <el-button v-if="isSuper && row.role === 1" size="small" link type="success" :loading="roleChangingId === row.id" @click="handleRoleChange(row, 2)">
                设为管理员
              </el-button>
              <el-button v-if="isSuper && row.role === 2" size="small" link type="warning" :loading="roleChangingId === row.id" @click="handleRoleChange(row, 1)">
                取消管理员
              </el-button>
              <el-button size="small" link type="primary" @click="openReset(row)">重置密码</el-button>
              <el-button size="small" link type="danger" @click="handleDelete(row)">删除</el-button>
            </template>
            <span v-else class="muted">—</span>
          </template>
        </el-table-column>
        <template #empty>
          <EmptyState
            v-if="query.keyword || query.status != null || query.role != null"
            icon="Search"
            title="没有匹配的账号"
            description="换个关键词，或清空筛选条件再看"
          />
          <EmptyState v-else icon="User" title="暂无账号" description="系统里还没有其他注册用户" />
        </template>
      </el-table>

      <el-pagination
        v-if="total > 0"
        class="pager"
        layout="total, prev, pager, next"
        :total="total"
        :current-page="query.page"
        :page-size="query.size"
        @current-change="onPageChange"
      />
    </SectionCard>

    <el-dialog v-model="resetDialogVisible" title="重置密码" width="420px">
      <el-form label-width="90px">
        <el-form-item label="目标用户">
          <span>{{ resetTarget?.username }}（{{ resetTarget?.nickname }}）</span>
        </el-form-item>
        <el-form-item label="新密码">
          <el-input
            v-model="resetForm.password"
            type="password"
            show-password
            placeholder="留空则重置为默认密码 123456（6~20 位）"
            maxlength="20"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="resetDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="resetting" @click="handleReset">确认重置</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.admin-users-page {
  padding: 4px;
}

.pager {
  margin-top: var(--sp-3);
  justify-content: flex-end;
}
</style>
