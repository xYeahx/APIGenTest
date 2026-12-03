/**
 * ECharts 通用配色与坐标轴样式。
 * ECharts 读不到 CSS 变量，只能吃字面量，所以这里手动与 tokens.css 对齐：
 * 改动主题色时，这份常量要跟着一起改，否则图表会和页面其他部分脱节。
 */

export const AXIS_LABEL = '#94a3b8'
export const AXIS_LINE = '#e6ebf2'
export const SPLIT_LINE = '#e6ebf2'

/* 序列色：主序列用品牌蓝，其余按语义分，不用彩虹色堆叠 */
export const SERIES_BRAND = '#2f6fed'
export const SERIES_SUCCESS = '#16a34a'
export const SERIES_WARNING = '#d97706'

/* 坐标轴文字样式，避免每个图表各写一遍 */
export const AXIS_TEXT = { color: AXIS_LABEL, fontSize: 12 }
