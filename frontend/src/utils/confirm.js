import { ElMessageBox } from 'element-plus'

/**
 * 破坏性操作的确认框统一入口。
 *
 * ElMessageBox.confirm 在用户点「取消」或右上角关闭时会 reject('cancel' / 'close')。
 * 直接 await 的话，这个拒绝会从事件处理函数里逃出去，Vue 会在控制台记一条
 * "Unhandled error during execution of component event handler"——可「用户点了取消」
 * 根本不算是错误。这里把它收敛成布尔值：确认 true，取消 / 关闭 false。
 */
export async function confirmAction(message, title, options = {}) {
  try {
    await ElMessageBox.confirm(message, title, { type: 'warning', ...options })
    return true
  } catch (e) {
    return false
  }
}
