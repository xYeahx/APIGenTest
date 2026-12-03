import request from './request'

export const getFailure = (detailId) => request.get(`/failures/${detailId}`)
export const analyzeFailure = (detailId) => request.post(`/failures/${detailId}/analyze`, null, { timeout: 90000 })
export const confirmFailure = (id, category) =>
  request.put(`/failures/${id}/confirm`, { category: category || '' })
// 归因后重新执行失败用例（测试闭环），environmentId 可选
export const rerunFailure = (detailId, environmentId) =>
  request.post(`/failures/${detailId}/rerun`, null, { params: { environmentId } })