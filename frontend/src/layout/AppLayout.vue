<script setup>
import { ref, computed, onMounted, onUnmounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useAuthStore } from '../store/auth'
import { listNotifications, getUnreadCount, markNotificationRead, markAllNotificationsRead } from '../api/notification'
import EmptyState from '../components/EmptyState.vue'
import RoleTag from '../components/RoleTag.vue'
import { formatDateTimeShort } from '../utils/datetime'

const route = useRoute()
const router = useRouter()
const authStore = useAuthStore()

const unread = ref(0)
const notifications = ref([])
const notifLoading = ref(false)
const bellVisible = ref(false)
let timer = null

// ---------- 侧栏折叠（状态持久化，刷新后保持） ----------
const COLLAPSE_KEY = 'asideCollapsed'
const collapsed = ref(localStorage.getItem(COLLAPSE_KEY) === '1')

function toggleCollapse() {
  collapsed.value = !collapsed.value
  localStorage.setItem(COLLAPSE_KEY, collapsed.value ? '1' : '0')
}

const isAdmin = computed(() => (authStore.userInfo?.role ?? 0) >= 2)

// 菜单按职责分组：分组标题替代平铺，降低导航的视觉噪音
const menuGroups = computed(() => {
  const groups = [
    { label: '工作台', items: [{ index: '/dashboard', title: '概览', icon: 'DataLine' }] },
    { label: '项目', items: [{ index: '/projects', title: '项目管理', icon: 'Folder' }] },
    { label: '账号', items: [{ index: '/profile', title: '个人中心', icon: 'User' }] },
  ]
  if (isAdmin.value) {
    groups.push({
      label: '管理',
      items: [
        { index: '/admin/users', title: '用户管理', icon: 'UserFilled' },
        { index: '/settings', title: '系统设置', icon: 'Setting' },
        { index: '/stats', title: '实验统计', icon: 'DataAnalysis' },
      ],
    })
  }
  return groups
})

const activeMenu = computed(() => {
  if (route.path.startsWith('/projects')) return '/projects'
  if (route.path.startsWith('/settings')) return '/settings'
  if (route.path.startsWith('/stats')) return '/stats'
  if (route.path.startsWith('/admin/users')) return '/admin/users'
  return route.path
})

// 面包屑只在二级页面出现，一级页面避免与标题重复
const breadcrumbs = computed(() => {
  if (route.name === 'project-detail') {
    return [
      { label: '项目管理', to: '/projects' },
      { label: '项目详情', to: '' },
    ]
  }
  return []
})

const pageTitle = computed(() => route.meta.title || 'APIGenTest')

async function loadUnread() {
  try {
    const res = await getUnreadCount()
    unread.value = res.count || 0
  } catch (e) {
    // ignore
  }
}

async function openBell() {
  bellVisible.value = true
  notifLoading.value = true
  try {
    const page = await listNotifications({ page: 1, size: 20 })
    notifications.value = page.records
    loadUnread()
  } finally {
    notifLoading.value = false
  }
}

async function handleNotifClick(item) {
  if (item.isRead !== 1) {
    await markNotificationRead(item.id)
    item.isRead = 1
    unread.value = Math.max(0, unread.value - 1)
  }
  bellVisible.value = false
  if (item.projectId) {
    // 带上执行记录 ID：执行历史页会直接定位到该记录所在页，省去逐页翻找
    const query = { tab: 'exec' }
    if (item.executionId) query.executionId = String(item.executionId)
    router.push({ path: `/projects/${item.projectId}`, query })
  }
}

async function handleReadAll() {
  await markAllNotificationsRead()
  notifications.value.forEach((n) => (n.isRead = 1))
  unread.value = 0
}

async function handleLogout() {
  await authStore.logout()
  router.push('/login')
}

function handleUserCommand(command) {
  if (command === 'profile') router.push('/profile')
  if (command === 'logout') handleLogout()
}

onMounted(() => {
  loadUnread()
  // 从服务端同步最新用户信息（角色变更后右上角/菜单即时生效）
  authStore.refreshUserInfo().catch(() => {})
  timer = setInterval(loadUnread, 30000)
})
onUnmounted(() => {
  if (timer) clearInterval(timer)
})
</script>

<template>
  <el-container class="layout">
    <el-aside :width="collapsed ? 'var(--layout-aside-collapsed)' : 'var(--layout-aside)'" class="aside">
      <div class="brand" :class="{ collapsed }">
        <span class="brand-mark">{ }</span>
        <span v-if="!collapsed" class="brand-name">APIGenTest</span>
      </div>

      <el-scrollbar class="nav-scroll">
        <el-menu
          :default-active="activeMenu"
          router
          :collapse="collapsed"
          :collapse-transition="false"
          class="menu"
        >
          <template v-for="group in menuGroups" :key="group.label">
            <div v-if="!collapsed" class="menu-group-label">{{ group.label }}</div>
            <el-menu-item v-for="item in group.items" :key="item.index" :index="item.index">
              <el-icon><component :is="item.icon" /></el-icon>
              <template #title>{{ item.title }}</template>
            </el-menu-item>
          </template>
        </el-menu>
      </el-scrollbar>

      <div class="aside-foot">
        <el-tooltip :content="collapsed ? '展开侧栏' : '收起侧栏'" placement="right">
          <button class="collapse-btn" type="button" @click="toggleCollapse">
            <el-icon><Expand v-if="collapsed" /><Fold v-else /></el-icon>
          </button>
        </el-tooltip>
      </div>
    </el-aside>

    <el-container>
      <el-header height="var(--layout-header)" class="header">
        <div class="head-left">
          <div v-if="breadcrumbs.length" class="crumb">
            <template v-for="(c, i) in breadcrumbs" :key="c.label">
              <router-link v-if="c.to" class="crumb-link" :to="c.to">{{ c.label }}</router-link>
              <span v-else class="crumb-current">{{ c.label }}</span>
              <span v-if="i < breadcrumbs.length - 1" class="crumb-sep">/</span>
            </template>
          </div>
          <div class="page-title">{{ pageTitle }}</div>
        </div>

        <div class="user-area">
          <el-popover v-model:visible="bellVisible" placement="bottom-end" width="380" trigger="click" @show="openBell">
            <template #reference>
              <el-badge :value="unread" :hidden="unread === 0" :max="99" class="bell-badge">
                <el-icon class="bell-icon" :size="18"><Bell /></el-icon>
              </el-badge>
            </template>
            <div class="notif-panel">
              <div class="notif-head">
                <span class="notif-head-title">通知</span>
                <el-button size="small" link type="primary" :disabled="!unread" @click="handleReadAll">
                  全部已读
                </el-button>
              </div>
              <div v-loading="notifLoading" class="notif-list">
                <template v-if="notifications.length">
                  <div
                    v-for="n in notifications"
                    :key="n.id"
                    class="notif-item"
                    :class="{ unread: n.isRead !== 1 }"
                    @click="handleNotifClick(n)"
                  >
                    <div class="notif-title">
                      <span>{{ n.title }}</span>
                      <span v-if="n.isRead !== 1" class="dot" />
                    </div>
                    <div class="notif-content">{{ n.content }}</div>
                    <div class="notif-time">{{ formatDateTimeShort(n.createdAt) }}</div>
                  </div>
                </template>
                <EmptyState
                  v-else
                  icon="Bell"
                  title="暂无通知"
                  description="执行完成、归因确认等事件会推送到这里"
                />
              </div>
            </div>
          </el-popover>

          <el-dropdown trigger="click" @command="handleUserCommand">
            <div class="user-chip">
              <el-avatar :size="28" :src="authStore.userInfo?.avatarUrl || undefined" class="header-avatar">
                {{ (authStore.nickname || '?').slice(0, 1).toUpperCase() }}
              </el-avatar>
              <span class="user-nick">{{ authStore.nickname }}</span>
              <!-- 角色标签与个人中心、用户管理共用同一套颜色字典（utils/role.js）；
                   普通用户不挂标签，右上角保持干净 -->
              <RoleTag v-if="(authStore.userInfo?.role ?? 0) >= 2" :role="authStore.userInfo?.role" />
              <el-icon class="user-caret"><ArrowDown /></el-icon>
            </div>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item command="profile">个人中心</el-dropdown-item>
                <el-dropdown-item command="logout" divided>退出登录</el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </div>
      </el-header>

      <el-main class="main">
        <div class="main-inner">
          <!-- 详情页按 id 加 key：同一路由下切换项目时强制重建，避免复用旧实例导致数据串台 -->
          <router-view :key="route.params.id ?? route.path" />
        </div>
      </el-main>
    </el-container>
  </el-container>
</template>

<style scoped>
.layout {
  min-height: 100vh;
}

/* ---------------- 侧栏 ---------------- */
.aside {
  display: flex;
  flex-direction: column;
  overflow: hidden;
  background: var(--surface);
  border-right: 1px solid var(--border);
  transition: width var(--dur) var(--ease);
}

.brand {
  flex: 0 0 auto;
  height: var(--layout-header);
  display: flex;
  align-items: center;
  gap: var(--sp-2);
  padding: 0 var(--sp-4);
  border-bottom: 1px solid var(--border);
}

.brand.collapsed {
  justify-content: center;
  padding: 0;
}

.brand-mark {
  flex: 0 0 auto;
  padding: 3px 8px;
  border-radius: var(--r-ctl);
  background: var(--brand-50);
  color: var(--brand-600);
  font-family: var(--font-mono);
  font-size: 14px;
  font-weight: 700;
}

.brand-name {
  font-weight: 600;
  color: var(--text-1);
  white-space: nowrap;
}

.nav-scroll {
  flex: 1;
  min-height: 0;
}

.menu {
  padding: var(--sp-2) var(--sp-2) var(--sp-4);
  border-right: none;
}

.menu-group-label {
  padding: var(--sp-3) var(--sp-3) var(--sp-1);
  font-size: 11px;
  font-weight: 600;
  letter-spacing: 0.08em;
  color: var(--text-3);
}

.menu :deep(.el-menu-item) {
  position: relative;
  height: 40px;
  margin-bottom: 2px;
  border-radius: var(--r-ctl);
  color: var(--text-2);
  font-size: 13px;
}

.menu :deep(.el-menu-item:hover) {
  background: var(--surface-2);
  color: var(--text-1);
}

.menu :deep(.el-menu-item.is-active) {
  background: var(--brand-50);
  color: var(--brand-700);
  font-weight: 600;
}

/* 选中项左侧 3px 指示条：不靠换底色也能一眼定位 */
.menu :deep(.el-menu-item.is-active)::before {
  content: '';
  position: absolute;
  left: 0;
  top: 9px;
  bottom: 9px;
  width: 3px;
  border-radius: 0 2px 2px 0;
  background: var(--brand-500);
}

.aside-foot {
  flex: 0 0 auto;
  padding: var(--sp-2);
  border-top: 1px solid var(--border);
}

.collapse-btn {
  width: 100%;
  height: 32px;
  display: flex;
  align-items: center;
  justify-content: center;
  border: none;
  border-radius: var(--r-ctl);
  background: transparent;
  color: var(--text-3);
  cursor: pointer;
  transition: background var(--dur) var(--ease), color var(--dur) var(--ease);
}

.collapse-btn:hover {
  background: var(--surface-2);
  color: var(--brand-600);
}

/* ---------------- 页头 ---------------- */
.header {
  position: sticky;
  top: 0;
  z-index: 10;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--sp-4);
  padding: 0 var(--sp-6);
  background: var(--surface);
  border-bottom: 1px solid var(--border);
}

.head-left {
  min-width: 0;
  display: flex;
  flex-direction: column;
  justify-content: center;
  gap: 1px;
}

.crumb {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 12px;
  color: var(--text-3);
}

.crumb-link {
  color: var(--text-3);
  text-decoration: none;
}

.crumb-link:hover {
  color: var(--brand-600);
}

.crumb-sep {
  color: var(--border-strong);
}

.crumb-current {
  color: var(--text-2);
}

.page-title {
  font-size: 16px;
  font-weight: 600;
  line-height: 1.3;
  color: var(--text-1);
}

.user-area {
  display: flex;
  align-items: center;
  gap: var(--sp-3);
}

.user-chip {
  display: flex;
  align-items: center;
  gap: var(--sp-2);
  padding: 3px 8px 3px 3px;
  border-radius: var(--r-pill);
  cursor: pointer;
  outline: none;
  transition: background var(--dur) var(--ease);
}

.user-chip:hover {
  background: var(--surface-2);
}

.header-avatar {
  background: var(--brand-50);
  color: var(--brand-600);
  font-size: 13px;
}

.user-nick {
  font-size: 13px;
  color: var(--text-2);
}

.user-caret {
  font-size: 12px;
  color: var(--text-3);
}

/* ---------------- 主区域 ---------------- */
.main {
  padding: var(--sp-5);
  background: var(--canvas);
}

/* 限宽并居中：宽屏下内容不再横向铺满整个窗口，表格列不会被拉散，右侧也不会留一长条空白 */
.main-inner {
  max-width: var(--layout-content-max);
  margin: 0 auto;
}

/* ---------------- 通知面板 ---------------- */
.bell-badge {
  cursor: pointer;
  line-height: 1;
  display: flex;
  align-items: center;
}

.bell-icon {
  color: var(--text-2);
  transition: color var(--dur) var(--ease);
}

.bell-icon:hover {
  color: var(--brand-600);
}

.notif-panel {
  display: flex;
  flex-direction: column;
}

.notif-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 4px 8px;
  border-bottom: 1px solid var(--border);
}

.notif-head-title {
  font-weight: 600;
}

.notif-list {
  max-height: 360px;
  overflow: auto;
}

.notif-item {
  padding: 10px 6px;
  border-bottom: 1px solid var(--border);
  cursor: pointer;
  transition: background var(--dur) var(--ease);
}

.notif-item:hover {
  background: var(--surface-2);
}

.notif-item.unread {
  background: var(--brand-50);
}

.notif-title {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 13px;
  font-weight: 600;
  color: var(--text-1);
}

.notif-content {
  margin-top: 4px;
  font-size: 12px;
  color: var(--text-2);
}

.notif-time {
  margin-top: 4px;
  font-size: 12px;
  color: var(--text-3);
}

.dot {
  flex: 0 0 auto;
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--danger);
}
</style>
