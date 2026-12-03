import request from './request'

export interface FlashSaleSettings { enabled: boolean }

export const flashSaleAdminApi = {
  get: () => request.get<unknown, FlashSaleSettings>('/commerce/flash-sale'),
  save: (enabled: boolean) => request.put<unknown, FlashSaleSettings>('/commerce/flash-sale', { enabled })
}

export interface CarouselSettings {
  productId: number
  title: string
  subtitle: string
  posterUrl: string
  enabled: boolean
}

export interface ManagedCarouselSlide extends Omit<CarouselSettings, 'enabled'> {
  productName: string | null
  enabled: number | boolean
  sellable: number | boolean
}

export interface CarouselProduct { id: number; name: string; sku: string }

export const homeCarouselAdminApi = {
  list: () => request.get<unknown, ManagedCarouselSlide[]>('/commerce/home-carousel'),
  products: (q: string) =>
    request.get<unknown, CarouselProduct[]>('/commerce/home-carousel/products', { params: { q } }),
  save: (slides: CarouselSettings[]) => request.put('/commerce/home-carousel', { slides })
}

export interface ManagedShop {
  id: number
  merchant_no: string
  shop_name: string
  shop_description: string
  heat: number
  status: 'active' | 'frozen'
  product_count: number
}

export interface ShopSettings { name: string; description: string; heat: number; status: ManagedShop['status'] }

export const shopAdminApi = {
  list: () => request.get<unknown, ManagedShop[]>('/commerce/shops'),
  create: (data: { merchantNo: string; ownerUsername: string; ownerPassword: string; shop: ShopSettings }) =>
    request.post('/commerce/shops', data),
  update: (id: number, data: ShopSettings) => request.put(`/commerce/shops/${id}`, data)
}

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
  offlineImpact: (id: number) => request.get<unknown, OfflineImpact>(`/apis/${id}/offline-impact`),
  offline: (id: number, confirmed = false) => request.post(`/apis/${id}/offline`, null, { params: { confirmed } }),
  restore: (id: number) => request.post(`/apis/${id}/restore`),
  remove: (id: number) => request.delete(`/apis/${id}`)
}

interface OfflineImpact {
  enabledRoutes: number
  enabledTools: number
  calls7d: number
  calls30d: number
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
