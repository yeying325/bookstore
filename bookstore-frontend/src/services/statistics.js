import axios from 'axios'
import { API_BASE } from './api'

const unwrap = async (request) => {
  const response = await request
  if (response.data.code === 200) {
    return response.data.data
  }
  const error = new Error(response.data.message || '统计数据获取失败')
  error.code = response.data.code
  throw error
}

export const getStatisticsErrorMessage = (error, fallback = '统计数据加载失败，请稍后重试') => {
  return error?.response?.data?.message || error?.message || fallback
}

// 管理员专用接口，必须携带登录时拿到的管理员令牌
export const getStatistics = (adminToken) => {
  return unwrap(axios.get(`${API_BASE}/admin/statistics`, {
    headers: { 'X-Admin-Token': adminToken || '' }
  }))
}
