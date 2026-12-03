import http from './request'

export const merchantApi = {
  login: (data: any): Promise<any> => http.post('/mc/auth/login', data),
  overview: (): Promise<any> => http.get('/mc/overview'),
  discovery: (): Promise<any> => http.get('/mc/discovery'),
  products: (params?: any): Promise<any> => http.get('/mc/products', { params }),
  syncProducts: (): Promise<any> => http.post('/mc/products/sync'),
  updateProduct: (id: number, data: any): Promise<any> => http.put(`/mc/products/${id}`, data),
  orders: (status?: string): Promise<any> => http.get('/mc/orders', { params: { status } }),
  syncOrders: (): Promise<any> => http.post('/mc/orders/sync'),
  carriers: (): Promise<any> => http.get('/mc/carriers'),
  notices: (status?: string): Promise<any> => http.get('/mc/delivery-notices', { params: { status } }),
  createNotice: (data: any): Promise<any> => http.post('/mc/delivery-notices', data),
  shipments: (status?: string): Promise<any> => http.get('/mc/logistics/shipments', { params: { status } }),
  shipment: (id: number): Promise<any> => http.get(`/mc/logistics/shipments/${id}`),
  updateLocation: (id: number, data: any): Promise<any> => http.put(`/mc/logistics/shipments/${id}/location`, data),
  updateEta: (id: number, data: any): Promise<any> => http.put(`/mc/logistics/shipments/${id}/eta`, data),
  advance: (id: number): Promise<any> => http.post(`/mc/logistics/shipments/${id}/advance`),
  exception: (id: number, data: any): Promise<any> => http.post(`/mc/logistics/shipments/${id}/exception`, data),
  pickupNotices: (status?: string): Promise<any> => http.get('/mc/logistics/pickup-notices', { params: { status } }),
  acceptNotice: (id: number): Promise<any> => http.post(`/mc/logistics/pickup-notices/${id}/accept`),
  pickup: (id: number): Promise<any> => http.post(`/mc/logistics/pickup-notices/${id}/pickup`),
  logs: (): Promise<any> => http.get('/mc/logs')
}

export const orderStatusMap: Record<string, string> = {
  pending_ship: '待发货', shipped: '已发货', completed: '已完成', cancelled: '已取消', refunding: '退款中'
}

export const shipmentStatusMap: Record<string, string> = {
  created: '已创建', picked_up: '已揽收', in_transit: '运输中',
  out_for_delivery: '派送中', delivered: '已送达', signed: '已签收',
  exception: '物流异常', returned: '已退回'
}

export function shipmentTagType(s: string): string {
  const map: Record<string, string> = {
    created: 'info', picked_up: 'primary', in_transit: 'primary', out_for_delivery: 'warning',
    delivered: 'success', signed: 'success', exception: 'danger', returned: 'info'
  }
  return map[s] || 'info'
}

export function money(v: any) {
  return Number(v || 0).toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })
}
