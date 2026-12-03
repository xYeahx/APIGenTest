import axios from 'axios'
import { ElMessage } from 'element-plus'

// axios 统一实例：baseURL=/api，与 vite 代理及后端统一前缀约定一致
const request = axios.create({
  baseURL: '/api',
  timeout: 15000,
})

request.interceptors.request.use((config) => {
  const token = localStorage.getItem('token')
  if (token) {
    config.headers.Authorization = 'Bearer ' + token
  }
  return config
})

function redirectToLogin() {
  localStorage.removeItem('token')
  localStorage.removeItem('userInfo')
  if (!window.location.pathname.startsWith('/login')) {
    window.location.href = '/login'
  }
}

// 标记「这条失败已经告诉过用户了」，main.js 的全局兜底据此不再把它当成未处理异常。
// 调用方因此不需要为了消噪音而写空 catch，只有真正要针对失败做处理的才写。
function markReported(error) {
  try {
    error.__reported = true
  } catch (e) {
    // 对象不可扩展时忽略：这只是个标记，丢了不影响功能
  }
  return error
}

request.interceptors.response.use(
  (response) => {
    // 文件下载（blob）直接返回原始数据，不走统一解包
    if (response.config.responseType === 'blob') {
      return response.data
    }
    const res = response.data
    if (res.code === 0) {
      return res.data
    }
    if (res.code === 30001) {
      ElMessage.error('登录已过期，请重新登录')
      redirectToLogin()
      return Promise.reject(markReported(new Error(res.message || '未登录')))
    }
    // grouping：同一句话只留一个提示并显示次数。
    // 打开一个项目会并发发起多条请求，失败时不该在屏幕上叠出一摞同样的提示。
    ElMessage.error({ message: res.message || '请求失败', grouping: true })
    return Promise.reject(markReported(new Error(res.message || '请求失败')))
  },
  (error) => {
    ElMessage.error({ message: error.message || '网络异常', grouping: true })
    return Promise.reject(markReported(error))
  },
)

export default request
