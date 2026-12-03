/**
 * 通过率分档阈值：>=90 绿 / >=60 橙 / 其余红。
 * 执行摘要圆环、执行列表、项目卡片都读同一个函数，
 * 避免同一个数字在两个页面呈现成两种颜色。
 */
export function passRateTone(rate) {
  if (rate == null) return 'info'
  if (rate >= 90) return 'success'
  if (rate >= 60) return 'warning'
  return 'danger'
}

const TONE_COLOR = {
  success: 'var(--success)',
  warning: 'var(--warning)',
  danger: 'var(--danger)',
  info: 'var(--text-3)',
}

export function passRateColor(rate) {
  return TONE_COLOR[passRateTone(rate)]
}
