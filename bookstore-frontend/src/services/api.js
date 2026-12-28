// 默认连接本机后端；需要通过其它地址联调时，可在启动前设置 VITE_API_BASE_URL
export const API_BASE = (import.meta.env.VITE_API_BASE_URL || 'http://localhost:8080/api').replace(/\/$/, '')
