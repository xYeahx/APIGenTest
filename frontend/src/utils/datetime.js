/**
 * 后端返回的时间是 ISO 串（2026-09-17T23:42:01），直接渲染表格里会露出那个 T，
 * 也和其它页面已经格式化好的时间列对不上。这里收敛成全站唯一的展示格式化。
 *
 * 只负责「展示」，不参与比较、排序、时区换算——需要算时间差的地方请直接用原始值。
 */
const ISO_LENGTH = 19

export function formatDateTime(value, fallback = '—') {
  if (!value) return fallback
  return String(value).replace('T', ' ').substring(0, ISO_LENGTH)
}

/**
 * 通知列表这类窄容器用的短格式（MM-DD HH:mm:ss）：去掉年份换来一行放得下。
 * 只在明确需要省宽度的地方用，别当默认。
 */
export function formatDateTimeShort(value, fallback = '') {
  return formatDateTime(value, fallback).slice(5)
}
