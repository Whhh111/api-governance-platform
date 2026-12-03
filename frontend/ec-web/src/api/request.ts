import axios from 'axios'
import { ElMessage } from 'element-plus'
import { auth } from '../store/auth'

function createHttp(baseURL: string) {
  const instance = axios.create({ baseURL, timeout: 10000 })
  instance.interceptors.request.use((config) => {
    if (auth.token) config.headers.Authorization = `Bearer ${auth.token}`
    return config
  })
  instance.interceptors.response.use(
    (res) => {
      const body = res.data
      if (body && typeof body === 'object' && 'code' in body) {
        if (body.code === 401) {
          auth.logout()
          ElMessage.error(body.message || '登录已过期')
          window.location.hash = '#/login'
          return Promise.reject(body)
        }
        if (body.code !== 0) {
          ElMessage.error(body.message || '请求失败')
          return Promise.reject(body)
        }
        return body.data
      }
      return body
    },
    (err) => {
      const status = err.response?.status
      if (status === 401) {
        auth.logout()
        window.location.hash = '#/login'
      }
      ElMessage.error(err.response?.data?.message || '网络异常')
      return Promise.reject(err)
    }
  )
  return instance
}

export const http = createHttp('/test-api')
export const logisticsHttp = createHttp('/logistics-api')

export default http
