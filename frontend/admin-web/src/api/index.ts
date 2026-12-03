import request from './request'

export const dashboardApi = {
  overview: () => request.get('/dashboard/overview')
}

export const serviceApi = {
  page: (params: any) => request.get('/services/page', { params }),
  get: (id: number) => request.get(`/services/${id}`),
  create: (data: any) => request.post('/services', data),
  update: (data: any) => request.put('/services', data),
  claim: (id: number, data: any) => request.post(`/services/${id}/claim`, data),
  changeStatus: (id: number, status: string) => request.post(`/services/${id}/status`, { status }),
  remove: (id: number) => request.delete(`/services/${id}`)
}

export const apiApi = {
  page: (params: any) => request.get('/apis/page', { params }),
  get: (id: number) => request.get(`/apis/${id}`),
  create: (data: any) => request.post('/apis', data),
  update: (data: any) => request.put('/apis', data),
  publish: (id: number) => request.post(`/apis/${id}/publish`),
  deprecate: (id: number) => request.post(`/apis/${id}/deprecate`),
  offline: (id: number) => request.post(`/apis/${id}/offline`),
  restore: (id: number) => request.post(`/apis/${id}/restore`),
  remove: (id: number) => request.delete(`/apis/${id}`)
}

export const routeApi = {
  page: (params: any) => request.get('/routes/page', { params }),
  create: (data: any) => request.post('/routes', data),
  update: (data: any) => request.put('/routes', data),
  remove: (id: number) => request.delete(`/routes/${id}`)
}

export const toolApi = {
  page: (params: any) => request.get('/tools/page', { params }),
  create: (data: any) => request.post('/tools', data),
  update: (data: any) => request.put('/tools', data),
  toggle: (id: number) => request.post(`/tools/${id}/toggle`),
  remove: (id: number) => request.delete(`/tools/${id}`)
}

export const consumerApi = {
  page: (params: any) => request.get('/consumers/page', { params }),
  create: (data: any) => request.post('/consumers', data),
  update: (data: any) => request.put('/consumers', data),
  remove: (id: number) => request.delete(`/consumers/${id}`)
}

export const auditApi = {
  page: (params: any) => request.get('/audit/page', { params })
}

export const changelogApi = {
  page: (params: any) => request.get('/changelog/page', { params })
}

export const teamApi = {
  list: () => request.get('/teams')
}
