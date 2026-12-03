import axios from 'axios'
import { ElMessage } from 'element-plus'
import { auth } from '../store/auth'

function createHttp(showErrors: boolean) {
  const http = axios.create({ baseURL: '/merchant-api', timeout: 15000 })

http.interceptors.request.use((config) => {
  if (auth.token) config.headers.Authorization = `Bearer ${auth.token}`
  return config
})

http.interceptors.response.use(
  (res) => {
    const body = res.data
    if (body && typeof body === 'object' && 'code' in body) {
      if (body.code === 401) { auth.logout(); window.location.hash = '#/login'; return Promise.reject(body) }
      if (body.code !== 0) {
        if (showErrors) ElMessage.error(body.message || '请求失败')
        return Promise.reject(body)
      }
      return body.data
    }
    return body
  },
  (err) => {
    if (err.response?.status === 401) { auth.logout(); window.location.hash = '#/login' }
    if (showErrors) ElMessage.error(err.response?.data?.message || '网络异常')
    return Promise.reject(err)
  }
)

  return http
}

export const backgroundHttp = createHttp(false)
export default createHttp(true)
