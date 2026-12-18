import axios from 'axios'
import { ElMessage } from 'element-plus'

const service = axios.create({
  baseURL: `http://${import.meta.env.VITE_APP_Address || '127.0.0.1:8080'}`,
  timeout: 60000
})

// 请求拦截：统一携带 token 与 JSON 请求头
service.interceptors.request.use(
  (config) => {
    const token = localStorage.getItem('token')
    if (token) {
      config.headers['Admin-Token'] = token
    }
    // FormData 交给浏览器/axios 自动生成 multipart boundary，不能强制 JSON
    if (!(config.data instanceof FormData)) {
      config.headers['Content-Type'] = config.headers['Content-Type'] || 'application/json;charset=UTF-8'
    }
    return config
  },
  (error) => Promise.reject(error)
)

// 响应拦截：统一处理 Result 结构
service.interceptors.response.use(
  (response) => {
    if (response.config.responseType === 'blob') {
      return response
    }
    const res = response.data
    if (res && typeof res.code !== 'undefined') {
      if (res.code === 0) {
        return res.data
      }
      if (res.code === 302) {
        localStorage.removeItem('token')
        localStorage.removeItem('user')
        if (location.pathname !== '/login') {
          location.href = '/login'
        }
        return Promise.reject(res)
      }
      ElMessage.error(res.msg || '请求失败')
      return Promise.reject(res)
    }
    return res
  },
  (error) => {
    const msg = error.response?.data?.msg || error.message || '网络异常'
    ElMessage.error(msg)
    return Promise.reject(error)
  }
)

export default service
