import { createApp } from 'vue'
import { createPinia } from 'pinia'
import ElementPlus from 'element-plus'
import * as ElementPlusIconsVue from '@element-plus/icons-vue'
import 'element-plus/dist/index.css'
// 设计令牌：必须放在 element-plus 样式之后，才能覆盖其 CSS 变量
import './styles/tokens.css'
// 页面结构模式：Tab 容器、选中操作条等公共骨架
import './styles/patterns.css'
import App from './App.vue'
import router from './router'
import './style.css'

const app = createApp(App)

// 全局注册 Element Plus 图标
for (const [key, component] of Object.entries(ElementPlusIconsVue)) {
  app.component(key, component)
}

app.use(createPinia())
app.use(router)
app.use(ElementPlus)
app.mount('#app')

/**
 * 未处理拒绝的兜底。
 *
 * 接口层每次失败都已经弹过提示了，调用方再补一层空 catch，只是为了「不产生未处理
 * 异常」，那是纯噪音不是信息。这里只拦两类已知情况：
 *   1) 拦截器已经提示过的接口失败（带 __reported 标记）
 *   2) 用户主动取消对话框（ElMessageBox 以 'cancel' / 'close' 拒绝）
 * 其余异常照旧上报，真正的 bug 不会被这里藏起来。
 */
window.addEventListener('unhandledrejection', (event) => {
  const reason = event.reason
  if (reason?.__reported || reason === 'cancel' || reason === 'close') {
    event.preventDefault()
    // 降到 debug：默认控制台看不到，需要排查时开 Verbose 仍有线索
    console.debug('[已向用户提示，不再上报]', reason?.message || reason)
  }
})
