import axios from 'axios'
import { ElMessage } from 'element-plus'
import { mockData } from './mock'

// 后端未启动时用 mock 数据；后端就绪后改为 false。
export const USE_MOCK = false

const request = axios.create({
  baseURL: '/admin-api',
  timeout: 15000
})

function mockResponse(config: any): any {
  const url = (config.url || '').replace(/^\/admin-api/, '')
  const base = url.split('?')[0]
  const fullKey = url

  // 分页查询：返回过滤后的数据（雏形阶段忽略筛选项，返回全量演示数据）
  if (config.method === 'get' && mockData[fullKey]) {
    return Promise.resolve(mockData[fullKey])
  }
  if (config.method === 'get' && mockData[base]) {
    return Promise.resolve(mockData[base])
  }
  // 单条查询
  const match = base.match(/^\/(services|apis|routes|tools|consumers)\/(\d+)$/)
  if (config.method === 'get' && match) {
    const list = mockData[`/${match[1]}/page`]?.records || []
    return Promise.resolve(list.find((r: any) => r.id === Number(match[2])) || null)
  }
  // 写操作：mock 下直接返回成功，提示演示模式
  if (['post', 'put', 'delete'].includes(config.method)) {
    ElMessage.info('演示模式：操作未提交到后端')
    return Promise.resolve(null)
  }
  return Promise.resolve(null)
}

request.interceptors.request.use((config) => {
  if (USE_MOCK) {
    // 用适配器拦截返回 mock 数据
    config.adapter = mockResponse as any
  }
  return config
})

request.interceptors.response.use(
  (res) => {
    const data = res.data
    if (data && typeof data === 'object' && 'code' in data) {
      if (data.code !== 0) {
        ElMessage.error(data.message || '请求失败')
        return Promise.reject(new Error(data.message))
      }
      return data.data
    }
    return data
  },
  (err) => {
    ElMessage.error(err?.response?.data?.message || err?.message || '网络错误')
    return Promise.reject(err)
  }
)

export default request
