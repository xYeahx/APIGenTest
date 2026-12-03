import request from './request'

// ---------- 元素库 ----------
export const listUiElements = (projectId, params) =>
  request.get(`/projects/${projectId}/ui/elements`, { params })
export const createUiElement = (data) => request.post('/ui/elements', data)
export const updateUiElement = (id, data) => request.put(`/ui/elements/${id}`, data)
export const deleteUiElement = (id) => request.delete(`/ui/elements/${id}`)

// ---------- UI 场景与步骤 ----------
export const listUiScenarios = (projectId, params) =>
  request.get(`/projects/${projectId}/ui/scenarios`, { params })
export const createUiScenario = (data) => request.post('/ui/scenarios', data)
export const getUiScenario = (id) => request.get(`/ui/scenarios/${id}`)
export const updateUiScenario = (id, data) => request.put(`/ui/scenarios/${id}`, data)
export const deleteUiScenario = (id) => request.delete(`/ui/scenarios/${id}`)
// 步骤全量保存：前端排序后整体提交
export const saveUiScenarioSteps = (id, steps) => request.put(`/ui/scenarios/${id}/steps`, { steps })

// ---------- UI 执行 ----------
export const runUiScenario = (id) => request.post(`/ui/scenarios/${id}/run`)
export const runUiBatch = (data) => request.post('/ui/executions/run', data)
export const listUiStepResults = (executionId, detailId) =>
  request.get(`/executions/${executionId}/details/${detailId}/steps`)
