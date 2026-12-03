/**
 * 角色字典（全站唯一）。
 *
 * 颜色按「谁管谁」的层级给：超级管理员红、管理员蓝、普通用户近黑。
 * 刻意不复用 success / warning 这些执行状态色——角色是身份，不是运行结果，
 * 用橙绿会和「通过 / 失败」混在同一套色感里。
 */
export const ROLES = {
  1: { label: '普通用户', tone: 'member' },
  2: { label: '管理员', tone: 'admin' },
  3: { label: '超级管理员', tone: 'super' },
}

export function roleLabel(role) {
  return ROLES[role]?.label || '未知'
}

export function roleTone(role) {
  return ROLES[role]?.tone || 'member'
}