import axios from 'axios'
import { API_BASE } from './api'

// 历史接口和购物车一样，用响应体里的 code 表示业务成功或失败
const unwrap = async (request) => {
  const response = await request
  if (response.data.code === 200) {
    return response.data.data
  }
  const error = new Error(response.data.message || '历史记录操作失败')
  error.code = response.data.code
  throw error
}

export const getHistoryErrorMessage = (error, fallback = '历史记录加载失败，请稍后重试') => {
  return error?.response?.data?.message || error?.message || fallback
}

// 获取当前账号的浏览记录、购买记录，以及两类记录各自的统计
export const getHistory = (username) => {
  return unwrap(axios.get(`${API_BASE}/history`, { params: { username } }))
}

// 进入书籍详情页后记录一次，点击时间由后端生成
export const recordBrowse = (username, bookId) => {
  return unwrap(axios.post(`${API_BASE}/history/browse`, { username, bookId }))
}
