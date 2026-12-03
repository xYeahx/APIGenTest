<script setup>
import { ref, computed, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import { getProfile, updateProfile, uploadAvatar } from '../api/user'
import { useAuthStore } from '../store/auth'
import PageHeader from '../components/PageHeader.vue'
import SectionCard from '../components/SectionCard.vue'
import ErrorState from '../components/ErrorState.vue'
import RoleTag from '../components/RoleTag.vue'
import { formatDateTime } from '../utils/datetime'

const authStore = useAuthStore()
const profile = ref(null)
const loading = ref(false)
// 加载失败必须挡住表单：否则表单停在空白状态，一点「保存资料」就把已有资料覆盖成空
const loadError = ref(false)
const saving = ref(false)
const uploading = ref(false)
const formRef = ref(null)

const form = ref({ nickname: '', email: '', phone: '' })
const avatarUrl = ref('')

const rules = {
  nickname: [{ max: 50, message: '昵称最长 50 个字符', trigger: 'blur' }],
  email: [{ type: 'email', message: '邮箱格式不正确', trigger: 'blur' }],
  phone: [{ max: 50, message: '联系方式最长 50 个字符', trigger: 'blur' }],
}

// 这一档角色能做什么：用户发现菜单里没有「用户管理」时能自己看懂原因，不用去问
const roleNote = computed(
  () =>
    ({
      1: '可创建项目、导入接口、生成并执行用例',
      2: '可管理用户与系统设置，不能分配角色',
      3: '可管理用户、系统设置，并可分配用户角色',
    })[profile.value?.role] || ''
)
// 昵称改到一半也要立刻反映到左边的头像与名字上，所以以表单值为准
const displayName = computed(() => form.value.nickname || profile.value?.username || '')
const avatarText = computed(() => (displayName.value || '?').slice(0, 1).toUpperCase())

// 头像校验放脚本里：写在模板里会挡住结构，也不方便复用
function beforeAvatarUpload(file) {
  const okType = ['image/jpeg', 'image/png', 'image/webp', 'image/gif'].includes(file.type)
  const okSize = file.size <= 2 * 1024 * 1024
  if (!okType) ElMessage.warning('仅支持 jpg / png / webp / gif 图片')
  if (!okSize) ElMessage.warning('头像大小不能超过 2MB')
  return okType && okSize
}

async function load() {
  loading.value = true
  loadError.value = false
  try {
    profile.value = await getProfile()
    form.value = {
      nickname: profile.value.nickname || '',
      email: profile.value.email || '',
      phone: profile.value.phone || '',
    }
    avatarUrl.value = profile.value.avatarUrl || ''
  } catch (e) {
    loadError.value = true
  } finally {
    loading.value = false
  }
}

onMounted(load)

async function handleAvatarUpload({ file, onSuccess, onError }) {
  uploading.value = true
  try {
    const url = await uploadAvatar(file)
    avatarUrl.value = url
    authStore.updateUserInfo({ avatarUrl: url })
    ElMessage.success('头像已更新')
    onSuccess()
  } catch (e) {
    onError(e)
  } finally {
    uploading.value = false
  }
}

async function handleSave() {
  // 校验失败时 Element Plus 会 reject，界面已经给了逐项提示，这里直接停下即可
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return
  saving.value = true
  try {
    await updateProfile(form.value)
    authStore.updateUserInfo({ nickname: form.value.nickname })
    ElMessage.success('个人资料已保存')
    await load()
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <div class="profile-page">
    <PageHeader
      title="个人中心"
      description="头像与昵称会展示给项目成员，方便团队协作时互相认识"
    />

    <ErrorState
      v-if="loadError && !profile"
      description="个人资料没能加载出来，重试一次即可；先别保存，避免把已有资料覆盖成空"
      :retrying="loading"
      @retry="load"
    />
    <div v-else v-loading="loading" class="profile-grid">
      <SectionCard title="账号">
        <div class="identity">
          <el-upload
            :show-file-list="false"
            :before-upload="beforeAvatarUpload"
            :http-request="handleAvatarUpload"
            :disabled="uploading"
          >
            <el-avatar :size="84" :src="avatarUrl || undefined" class="avatar">{{ avatarText }}</el-avatar>
          </el-upload>
          <div class="avatar-tip">
            <el-icon v-if="uploading" class="is-loading"><Loading /></el-icon>
            <span>{{ uploading ? '上传中…' : '点击头像更换' }}</span>
          </div>
          <p class="avatar-rule">jpg / png / webp / gif，≤ 2MB</p>
          <div class="identity-name">{{ displayName || '—' }}</div>
          <RoleTag :role="profile?.role" />
          <p v-if="roleNote" class="role-note">{{ roleNote }}</p>
        </div>

        <dl class="meta-list">
          <div class="meta-row">
            <dt>用户名</dt>
            <dd class="mono">{{ profile?.username || '—' }}</dd>
          </div>
          <div class="meta-row">
            <dt>注册时间</dt>
            <dd class="tnum">{{ formatDateTime(profile?.createdAt) }}</dd>
          </div>
          <div class="meta-row">
            <dt>上次更新</dt>
            <dd class="tnum">{{ formatDateTime(profile?.updatedAt) }}</dd>
          </div>
        </dl>
      </SectionCard>

      <SectionCard title="基础资料" description="邮箱与联系方式只在账号管理页对管理员可见">
        <el-form ref="formRef" :model="form" :rules="rules" label-width="90px" class="profile-form">
          <el-form-item label="昵称" prop="nickname">
            <el-input v-model="form.nickname" placeholder="展示给项目成员的名称" maxlength="50" />
          </el-form-item>
          <el-form-item label="邮箱" prop="email">
            <el-input v-model="form.email" placeholder="选填，用于联系与后续邮件通知" maxlength="100" />
          </el-form-item>
          <el-form-item label="联系方式" prop="phone">
            <el-input v-model="form.phone" placeholder="选填，手机号 / 微信等" maxlength="50" />
          </el-form-item>
          <el-form-item>
            <el-button type="primary" :loading="saving" @click="handleSave">保存资料</el-button>
          </el-form-item>
        </el-form>
      </SectionCard>
    </div>
  </div>
</template>

<style scoped>
.profile-page {
  /* 资料页内容量本来就少，宽度不跟着屏幕无限拉长：
     整页收成居中一栏，两侧留白对称，重心落在这两块卡片上 */
  max-width: 920px;
  margin: 0 auto;
  padding: 4px;
}

.profile-grid {
  display: grid;
  /* 320 / 其余：右栏表单宽度落在 580 上下，输入框不会被拉成长条，
     两栏宽度比约 1:1.8，不再是 1:4 的落差 */
  grid-template-columns: 320px minmax(0, 1fr);
  gap: var(--sp-5);
  align-items: start;
}

/* 两栏时右栏要同时放标签（90px）和输入框，窗口一窄就被压成一条细线，
   所以断点抬到 1000px：低于它直接退回单列，表单占满整宽 */
@media (max-width: 1000px) {
  .profile-grid {
    grid-template-columns: minmax(0, 1fr);
  }
}

.identity {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: var(--sp-2);
  padding-bottom: var(--sp-4);
  border-bottom: 1px dashed var(--border);
}

.avatar {
  cursor: pointer;
  font-size: 30px;
  background: var(--brand-50);
  color: var(--brand-600);
  border: 1px solid var(--brand-100);
}

.avatar-tip {
  display: flex;
  align-items: center;
  gap: var(--sp-1);
  font-size: 12px;
  color: var(--text-2);
}

.avatar-rule {
  margin: -4px 0 0;
  font-size: 12px;
  color: var(--text-2);
}

.identity-name {
  margin-top: var(--sp-1);
  font-size: 15px;
  font-weight: 600;
  color: var(--text-1);
  text-align: center;
  word-break: break-all;
}

/* 角色说明跟在角色标签下，居中排两行以内，说明「我能做什么」 */
.role-note {
  margin: 0;
  font-size: 12px;
  line-height: 1.6;
  color: var(--text-2);
  text-align: center;
}

.meta-list {
  margin: var(--sp-4) 0 0;
  font-size: 13px;
}

.meta-row {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: var(--sp-3);
  padding: 5px 0;
}

.meta-row dt {
  flex-shrink: 0;
  color: var(--text-2);
}

.meta-row dd {
  margin: 0;
  min-width: 0;
  /* 数据比标签更该被先看到，所以值用最深的一档 */
  color: var(--text-1);
  text-align: right;
  word-break: break-all;
}

.profile-form :deep(.el-form-item:last-child) {
  /* 按钮行不留底部外边距：卡片下边缘的留白才和其余三边一致 */
  margin-bottom: 0;
}
</style>
