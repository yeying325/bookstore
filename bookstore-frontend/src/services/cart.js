import axios from 'axios'
import { API_BASE } from './api'

// 后端和项目其它接口一样，用响应体里的 code 表示业务成功或失败
const unwrap = async (request) => {
  const response = await request
  if (response.data.code === 200) {
    return response.data.data
  }
  const error = new Error(response.data.message || '购物车操作失败')
  error.code = response.data.code
  throw error
}

// 页面统一用这个方法拿到可直接展示的中文错误
export const getCartErrorMessage = (error, fallback = '购物车操作失败，请稍后重试') => {
  return error?.response?.data?.message || error?.message || fallback
}

export const getCart = (username) => {
  return unwrap(axios.get(`${API_BASE}/cart`, { params: { username } }))
}

export const addCartItem = (username, bookId, quantity = 1) => {
  return unwrap(axios.post(`${API_BASE}/cart/items`, { username, bookId, quantity }))
}

export const updateCartItem = (username, bookId, quantity) => {
  return unwrap(axios.put(`${API_BASE}/cart/items/${bookId}`, { username, quantity }))
}

export const removeCartItem = (username, bookId) => {
  return unwrap(axios.delete(`${API_BASE}/cart/items/${bookId}`, { params: { username } }))
}

export const clearCart = (username) => {
  return unwrap(axios.delete(`${API_BASE}/cart`, { params: { username } }))
}

export const checkoutCart = (username, bookIds) => {
  return unwrap(axios.post(`${API_BASE}/cart/checkout`, { username, bookIds }))
}
