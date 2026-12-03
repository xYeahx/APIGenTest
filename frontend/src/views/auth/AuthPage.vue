<script setup>
import { ref, reactive, computed, watch, onMounted, nextTick } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useAuthStore } from '../../store/auth'
import request from '../../api/request'

const props = defineProps({
  mode: { type: String, default: 'login' }, // login | register
})

const route = useRoute()
const router = useRouter()
const authStore = useAuthStore()

const formRef = ref(null)
const usernameRef = ref(null)
const loading = ref(false)
// 进场动效只在首次挂载时跑一遍：切换登录/注册时只有一小段字段被替换，
// 不该整列重放一次入场，所以动画挂在 .is-entering 上，播完就摘掉
const entering = ref(true)
const ENTER_DURATION = 700
// /login 与 /register 复用同一个组件实例，必须跟随 props 响应式变化，
// 否则切换路由后模板仍停留在旧模式，需要刷新页面才会生效
const isLogin = computed(() => props.mode === 'login')

// 卡片下方的一行补充：先说清「这个平台干什么」，再列能力。
// 放在卡片外、字号更小，是因为这一页的焦点必须是表单——这些只该是补充信息。
const FLOW = '导入 OpenAPI / Swagger → AI 生成用例 → 执行与失败归因'
const CAPABILITIES = '内置 Mock 环境 · 定时任务 · CI 触发 · pytest 导出'

const form = reactive({
  username: '',
  password: '',
  nickname: '',
  confirmPassword: '',
  inviteCode: '',
  captchaCode: '',
})

// 图形验证码：id 与图片由后端返回，验证码一次性使用
const captchaId = ref('')
const captchaImage = ref('')
const captchaLoading = ref(false)

const rules = {
  username: [
    { required: true, message: '请输入用户名', trigger: 'blur' },
    { min: 3, max: 50, message: '用户名长度 3-50', trigger: 'blur' },
  ],
  password: [
    { required: true, message: '请输入密码', trigger: 'blur' },
    { min: 6, max: 32, message: '密码长度 6-32', trigger: 'blur' },
  ],
  nickname: [{ max: 50, message: '昵称最长 50 个字符', trigger: 'blur' }],
  inviteCode: [{ max: 64, message: '注册码最长 64 个字符', trigger: 'blur' }],
  captchaCode: [
    { required: true, message: '请输入验证码', trigger: 'blur' },
    { len: 4, message: '验证码为 4 位字符', trigger: 'blur' },
  ],
  confirmPassword: [
    {
      validator: (rule, value, callback) => {
        if (value !== form.password) {
          callback(new Error('两次输入的密码不一致'))
        } else {
          callback()
        }
      },
      trigger: 'blur',
    },
  ],
}

async function loadCaptcha() {
  if (!isLogin.value || captchaLoading.value) return
  captchaLoading.value = true
  try {
    const data = await request.get('/captcha')
    captchaId.value = data.captchaId
    captchaImage.value = data.imageBase64
    form.captchaCode = ''
  } catch (e) {
    // 错误提示已由拦截器统一处理
  } finally {
    captchaLoading.value = false
  }
}

// 光标直接落在第一个输入框：进页面就能开始打字，不用先找一次鼠标
// 两种模式的第一个字段都是用户名，所以这里不需要按模式分支
function focusFirstField() {
  nextTick(() => {
    usernameRef.value?.focus()
  })
}

function resetForm() {
  Object.assign(form, {
    username: '',
    password: '',
    nickname: '',
    confirmPassword: '',
    inviteCode: '',
    captchaCode: '',
  })
  captchaId.value = ''
  captchaImage.value = ''
  formRef.value?.clearValidate()
}

// 注册成功后会带着 username 回到登录页，这里回填，省用户再输一次
function prefillUsername() {
  const name = route.query.username
  if (name) form.username = String(name)
}

// 在登录/注册之间切换时清空表单与校验状态，回到登录页则回填用户名并重新拉取验证码
watch(isLogin, (login) => {
  resetForm()
  if (login) {
    prefillUsername()
    loadCaptcha()
  }
  focusFirstField()
})

onMounted(() => {
  if (isLogin.value) {
    prefillUsername()
    loadCaptcha()
  }
  focusFirstField()
  setTimeout(() => {
    entering.value = false
  }, ENTER_DURATION)
})

async function handleSubmit() {
  try {
    await formRef.value.validate()
  } catch (e) {
    return
  }
  loading.value = true
  try {
    if (isLogin.value) {
      await authStore.login({
        username: form.username,
        password: form.password,
        captchaId: captchaId.value,
        captchaCode: form.captchaCode,
      })
      ElMessage.success('登录成功')
      router.push(route.query.redirect || '/')
    } else {
      await authStore.register({
        username: form.username,
        password: form.password,
        nickname: form.nickname,
        inviteCode: form.inviteCode || undefined,
      })
      ElMessage.success('注册成功，请登录')
      // 注册成功后自动回到登录页并回填用户名（组件复用，isLogin 会随之切换并刷新验证码）
      router.replace({ path: '/login', query: { username: form.username } })
    }
  } catch (e) {
    // 错误提示已由拦截器统一处理；验证码已消费，失败后刷新一张
    if (isLogin.value) loadCaptcha()
  } finally {
    loading.value = false
  }
}

function switchMode() {
  if (loading.value) return
  router.push(isLogin.value ? '/register' : '/login')
}
</script>

<template>
  <div class="auth-page" :class="{ 'is-entering': entering }">
    <div class="auth-column">
      <header class="auth-brand">
        <div class="brand-lock">
          <span class="brand-mark" aria-hidden="true">{{ '{ }' }}</span>
          <h1 class="brand-name">APIGenTest</h1>
        </div>
        <p class="brand-sub">基于大模型的接口自动化测试平台</p>
      </header>

      <main class="auth-card">
        <h2 class="card-title">{{ isLogin ? '登录' : '创建账号' }}</h2>
        <p class="card-sub">
          {{ isLogin ? '使用账号密码登录，继续管理你的接口与用例' : '注册后即可创建项目、导入接口，并让 AI 生成测试用例' }}
        </p>

        <el-form
          ref="formRef"
          class="auth-form"
          :model="form"
          :rules="rules"
          label-position="top"
          size="large"
          :hide-required-asterisk="isLogin"
          @submit.prevent="handleSubmit"
        >
          <el-form-item label="用户名" prop="username">
            <el-input
              ref="usernameRef"
              v-model="form.username"
              placeholder="请输入用户名"
              autocomplete="username"
              clearable
            />
          </el-form-item>

          <el-form-item label="密码" prop="password">
            <el-input
              v-model="form.password"
              type="password"
              :placeholder="isLogin ? '请输入密码' : '6-32 位字符'"
              :autocomplete="isLogin ? 'current-password' : 'new-password'"
              show-password
            />
          </el-form-item>
          <!-- 登录：验证码。提示写进 placeholder——它出现在用户正准备输入的位置，
               比在标签旁边再加一行说明更省纵向空间，也让两眼扫视的路径更短。
               登录与注册只有这一小段内容不同，所以单独包一层淡入淡出：
               离场元素会脱离文档流，卡片高度不会先塌一下再长回来 -->
          <Transition name="field-swap">
            <el-form-item v-if="isLogin" key="captcha" label="验证码" prop="captchaCode">
              <div class="captcha-row">
                <el-input
                  v-model="form.captchaCode"
                  maxlength="4"
                  placeholder="4 位字符，不区分大小写"
                  autocomplete="off"
                  @keyup.enter="handleSubmit"
                />
                <button
                  type="button"
                  class="captcha-image"
                  :disabled="captchaLoading"
                  title="看不清？点击换一张"
                  @click="loadCaptcha"
                >
                  <Transition name="captcha-fade">
                    <img v-if="captchaImage" :key="captchaImage" :src="captchaImage" alt="图形验证码" />
                    <span v-else key="loading" class="captcha-placeholder">加载中</span>
                  </Transition>
                </button>
              </div>
            </el-form-item>

            <!-- 注册：先确认密码（密码的复述），再两个选填项，避免必填项被选填项隔开 -->
            <div v-else key="register-extra" class="register-extra">
              <el-form-item label="确认密码" prop="confirmPassword">
                <el-input
                  v-model="form.confirmPassword"
                  type="password"
                  placeholder="请再次输入密码"
                  autocomplete="new-password"
                  show-password
                />
              </el-form-item>
              <!-- 两个选填项并排：必填项一屏看完，选填项也不至于把注册按钮顶到折线以下 -->
              <div class="form-row">
                <el-form-item label="昵称（选填）" prop="nickname">
                  <el-input
                    v-model="form.nickname"
                    placeholder="留空则同用户名"
                    autocomplete="nickname"
                    clearable
                  />
                </el-form-item>
                <el-form-item label="超管注册码（选填）" prop="inviteCode">
                  <el-input
                    v-model="form.inviteCode"
                    placeholder="没有可留空"
                    autocomplete="off"
                    clearable
                  />
                </el-form-item>
              </div>
            </div>
          </Transition>

          <el-button
            class="submit-btn"
            type="primary"
            size="large"
            native-type="submit"
            :loading="loading"
          >
            {{ isLogin ? '登录' : '注册' }}
          </el-button>
        </el-form>

        <p class="switch-line">
          <span>{{ isLogin ? '还没有账号？' : '已经有账号了？' }}</span>
          <el-button link type="primary" class="switch-btn" @click="switchMode">
            {{ isLogin ? '立即注册' : '返回登录' }}
          </el-button>
        </p>
      </main>

      <footer class="auth-foot">
        <p class="foot-flow">{{ FLOW }}</p>
        <p class="foot-cap">{{ CAPABILITIES }}</p>
      </footer>
    </div>
  </div>
</template>

<style scoped>
.auth-page {
  min-height: 100vh;
  /* 让「卡片」而不是整列落在视口中线上：上边距 = 视口中线 - 品牌块高度 - 卡片高度的一半。
     卡片高度按登录态（约 480px）估算，注册态字段更多只会往下长，
     两种模式的卡片顶端始终同高，切换时标题不会上下跳。 */
  padding: max(32px, calc(50vh - 322px)) var(--sp-6) var(--sp-6);
  background: var(--canvas);
  display: grid;
  justify-items: center;
  align-content: start;
}

.auth-column {
  width: 100%;
  max-width: 420px;
  display: flex;
  flex-direction: column;
  gap: var(--sp-5);
}

/* 品牌挪到表单正上方：先品牌、后标题、再字段，视线自上而下自然落到输入框 */
.auth-brand {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: var(--sp-2);
}

.brand-lock {
  display: flex;
  align-items: center;
  gap: var(--sp-3);
}

.brand-mark {
  width: 36px;
  height: 36px;
  border-radius: var(--r-ctl);
  background: var(--brand-500);
  color: var(--on-solid);
  font-family: var(--font-mono);
  font-size: 13px;
  display: grid;
  place-items: center;
}

.brand-name {
  margin: 0;
  font-size: 20px;
  font-weight: 600;
  color: var(--text-1);
  letter-spacing: -0.01em;
}

.brand-sub {
  margin: 0;
  font-size: 13px;
  color: var(--text-2);
}
.auth-card {
  background: var(--surface);
  border: 1px solid var(--border);
  border-radius: var(--r-card);
  box-shadow: var(--shadow-md);
  padding: var(--sp-6) var(--sp-6) var(--sp-5);
}

.card-title {
  margin: 0 0 var(--sp-2);
  font-size: 22px;
  font-weight: 600;
  color: var(--text-1);
}

.card-sub {
  margin: 0 0 var(--sp-5);
  font-size: 13px;
  line-height: 1.6;
  color: var(--text-2);
}

/* 控件放大到 44px：整页留白多，控件太小会让表单显得单薄且不易点中 */
.auth-form {
  --el-component-size-large: 44px;
  /* 切换登录/注册时，离场的那段字段按原位绝对定位淡出。
     定位上下文放在表单上（而不是卡片上），宽度才和相邻字段一致，不会是错位的 */
  position: relative;
}

.auth-form :deep(.el-form-item) {
  /* 18px 是组件库默认间距：错误提示绝对定位挂在输入框下方，留白小于它就会贴住下一个字段的标签 */
  margin-bottom: 18px;
}

.auth-form :deep(.el-form-item__label) {
  padding-bottom: var(--sp-1);
  font-size: 13px;
  line-height: 1.4;
  color: var(--text-2);
}

.captcha-row {
  display: flex;
  align-items: stretch;
  gap: var(--sp-2);
  width: 100%;
}

.form-row {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: var(--sp-4);
}

@media (max-width: 420px) {
  .form-row {
    grid-template-columns: minmax(0, 1fr);
    gap: 0;
  }
}

.captcha-row :deep(.el-input) {
  flex: 1 1 auto;
  min-width: 0;
}

/* 图片即按钮：hover/focus 只改边框色，不做浮起或投影 */
.captcha-image {
  flex: 0 0 auto;
  position: relative;
  /* 后端下发的验证码图就是 128×44，按原尺寸渲染才不会被缩放压扁 */
  width: 128px;
  padding: 0;
  border: 1px solid var(--border-strong);
  border-radius: var(--r-ctl);
  background: var(--surface-2);
  overflow: hidden;
  cursor: pointer;
  transition: border-color var(--dur) var(--ease);
}

.captcha-image:hover:not(:disabled),
.captcha-image:focus-visible {
  border-color: var(--brand-500);
}

.captcha-image:disabled {
  cursor: progress;
}

.captcha-image img {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  object-fit: contain;
}

.captcha-placeholder {
  position: absolute;
  inset: 0;
  display: grid;
  place-items: center;
  font-size: 12px;
  color: var(--text-2);
}

.submit-btn {
  width: 100%;
  margin-top: 18px;
  font-weight: 500;
}

.switch-line {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: var(--sp-1);
  margin: 14px 0 0;
  font-size: 13px;
  color: var(--text-2);
}

.switch-btn {
  height: auto;
  padding: 0;
}
/* ===== 动效 =====
   只加三处，每处都有功能：进场把视线带到输入框、切模式交代内容换过了、
   换验证码给出「确实刷新了」的反馈。只用 opacity/transform（走合成层不重排），
   时长都压在一次呼吸以内。 */
@keyframes auth-rise-in {
  from {
    opacity: 0;
    transform: translateY(10px);
  }

  to {
    opacity: 1;
    transform: none;
  }
}

@keyframes field-rise-in {
  from {
    opacity: 0;
    transform: translateY(6px);
  }

  to {
    opacity: 1;
    transform: none;
  }
}

/* 进场顺序：品牌 → 卡片 → 页脚 */
.is-entering .auth-brand {
  animation: auth-rise-in var(--dur-slow) var(--ease) both;
}

.is-entering .auth-card {
  animation: auth-rise-in var(--dur-slow) var(--ease) 60ms both;
}

.is-entering .auth-foot {
  animation: auth-rise-in var(--dur-slow) var(--ease) 140ms both;
}

/* 字段之间错开 30ms：眼睛顺着往下走，而不是一次铺开几个输入框 */
.is-entering .auth-form :deep(.el-form-item) {
  animation: field-rise-in 160ms var(--ease) both;
}

.is-entering .auth-form > :deep(.el-form-item:nth-child(1)) {
  animation-delay: 60ms;
}

.is-entering .auth-form > :deep(.el-form-item:nth-child(2)) {
  animation-delay: 90ms;
}

.is-entering .auth-form > :deep(.el-form-item:nth-child(3)) {
  animation-delay: 120ms;
}

.is-entering .register-extra > :deep(.el-form-item) {
  animation-delay: 120ms;
}

.is-entering .register-extra .form-row > :deep(.el-form-item:nth-child(1)) {
  animation-delay: 150ms;
}

.is-entering .register-extra .form-row > :deep(.el-form-item:nth-child(2)) {
  animation-delay: 180ms;
}

/* 登录 ⇄ 注册：新内容从下方 6px 淡入，旧内容原地淡出 */
.field-swap-enter-active {
  transition: opacity 200ms var(--ease), transform 200ms var(--ease);
}

.field-swap-leave-active {
  /* 脱离文档流停在原位淡出：卡片高度立刻按新内容算，不会先塌一下再长回来 */
  position: absolute;
  left: 0;
  right: 0;
  pointer-events: none;
  transition: opacity 140ms var(--ease);
}

.field-swap-enter-from {
  opacity: 0;
  transform: translateY(6px);
}

.field-swap-leave-to {
  opacity: 0;
}

/* 验证码换图：淡一下，确认图确实换了 */
.captcha-fade-enter-active,
.captcha-fade-leave-active {
  transition: opacity var(--dur) var(--ease);
}

.captcha-fade-enter-from,
.captcha-fade-leave-to {
  opacity: 0;
}

/* 系统开了「减少动态效果」就全部关掉：瞬变比动效更可读 */
@media (prefers-reduced-motion: reduce) {
  .is-entering .auth-brand,
  .is-entering .auth-card,
  .is-entering .auth-foot,
  .is-entering .auth-form :deep(.el-form-item) {
    animation: none;
  }

  .field-swap-enter-active,
  .field-swap-leave-active,
  .captcha-fade-enter-active,
  .captcha-fade-leave-active {
    transition: none;
  }
}

/* 卡片下方只留两行说明，用小字号 + 分隔线降级为补充信息 */
.auth-foot {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: var(--sp-1);
  padding-top: var(--sp-4);
  border-top: 1px solid var(--border);
  text-align: center;
}

.foot-flow {
  margin: 0;
  font-size: 13px;
  color: var(--text-2);
}

.foot-cap {
  margin: 0;
  font-size: 12px;
  color: var(--text-2);
}

@media (max-width: 480px) {
  .auth-page {
    padding: var(--sp-5) var(--sp-4) var(--sp-6);
  }

  .auth-card {
    padding: var(--sp-5);
  }
}

/* 窗口不高时退回固定上边距：先保证表单和主按钮落在首屏，卡片下方的说明让位 */
@media (max-height: 900px) {
  .auth-page {
    padding-top: clamp(40px, 7vh, 64px);
  }

  .auth-foot {
    display: none;
  }
}
</style>
