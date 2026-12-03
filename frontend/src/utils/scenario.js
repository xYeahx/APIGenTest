/**
 * 场景类型字典（全站唯一）。
 *
 * 场景描述的是用例「覆盖了哪条路径」，不是它跑出来的结果，所以这里刻意不用
 * 红 / 橙 / 绿：一条异常场景用例跑通了是好事，标成红色会让人以为它失败了。
 * 改用同一色相（violet）的三档深浅，表达「离正常路径有多远」这个有序关系：
 * 正常 / 手动 = 中性，边界 = 浅紫，异常 = 实心紫。
 */
export const SCENARIOS = {
  normal: { label: '正常', tone: 'plain' },
  boundary: { label: '边界', tone: 'soft' },
  exception: { label: '异常', tone: 'strong' },
  manual: { label: '手动', tone: 'plain' },
}

/** 表单下拉用的选项，顺序即录入时的推荐顺序 */
export const SCENARIO_OPTIONS = Object.entries(SCENARIOS).map(([value, meta]) => ({
  value,
  label: meta.label,
}))

export function scenarioLabel(value) {
  return SCENARIOS[value]?.label || value || '—'
}

export function scenarioTone(value) {
  return SCENARIOS[value]?.tone || 'plain'
}
