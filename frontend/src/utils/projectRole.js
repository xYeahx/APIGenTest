/**
 * 项目成员角色字典（全站唯一）。
 *
 * 别和系统角色（普通用户 / 管理员 / 超级管理员）混：系统角色说的是这个人在整个
 * 平台上的身份，项目角色只描述他在某一个项目里能做什么。所以「成员」这个词只
 * 出现在项目语境里（邀请成员、成员列表），系统角色一律叫「普通用户」。
 *
 * 只读那一档统一叫「只读成员」而不是「只读」——和后端 ProjectMember 的注释
 * （1 成员 / 2 只读成员）以及邀请对话框保持同一口径。
 */
export const PROJECT_ROLES = {
  0: { label: '所有者', type: 'primary' },
  1: { label: '成员', type: 'success' },
  2: { label: '只读成员', type: 'info' },
}

export function projectRoleLabel(role) {
  return PROJECT_ROLES[role]?.label || '未知'
}

export function projectRoleType(role) {
  return PROJECT_ROLES[role]?.type || 'info'
}