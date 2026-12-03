import http, { backgroundHttp } from './request'

type OrderFilters = { status?: string; orderNo?: string }
type ShipmentFilters = OrderFilters & { trackingNo?: string; shipmentNo?: string }
export type NewProduct = {
  name: string
  sku: string
  categoryId?: number
  brand: string
  price?: number
  stock?: number
  status: 'on_sale' | 'off_sale'
}

export const merchantApi = {
  login: (data: any): Promise<any> => http.post('/mc/auth/login', data),
  enterShop: (merchantId: string): Promise<any> => http.post('/mc/auth/shop-scope', { merchantId }),
  shopSettings: (): Promise<any> => http.get('/mc/shop'),
  updateShop: (data: { name: string; description: string }): Promise<any> => http.put('/mc/shop', data),
  createAgent: (data: { username: string; name: string; password: string }): Promise<any> => http.post('/mc/shop/agents', data),
  overview: (): Promise<any> => http.get('/mc/overview'),
  discovery: (): Promise<any> => http.get('/mc/discovery'),
  products: (params?: any): Promise<any> => http.get('/mc/products', { params }),
  productCategories: (): Promise<{ id: number; name: string }[]> => http.get('/mc/products/categories'),
  createProduct: (data: NewProduct): Promise<{ productId: number }> => http.post('/mc/products', data),
  syncProducts: (): Promise<any> => http.post('/mc/products/sync'),
  flashProducts: (): Promise<MerchantFlashProduct[]> => http.get('/mc/flash-sale'),
  saveFlashProduct: (id: number, settings: { price: number; quantity: number; enabled: boolean }): Promise<void> =>
    http.put(`/mc/flash-sale/${id}`, settings),
  updateProduct: (id: number, data: any): Promise<any> => http.put(`/mc/products/${id}`, data),
  orders: (params?: OrderFilters): Promise<MerchantOrder[]> => http.get('/mc/orders', { params }),
  orderNotifications: (): Promise<{ total: number; orders: MerchantOrder[] }> => backgroundHttp.get('/mc/orders/notifications'),
  carriers: (): Promise<any> => http.get('/mc/carriers'),
  notices: (status?: string): Promise<any> => http.get('/mc/delivery-notices', { params: { status } }),
  createNotice: (data: any): Promise<any> => http.post('/mc/delivery-notices', data),
  shipments: (params?: ShipmentFilters): Promise<any> => http.get('/mc/logistics/shipments', { params }),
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

export interface MerchantFlashProduct {
  product_id: number
  sku: string
  name: string
  regular_price: number
  available: number
  status: string
  flash_price: number | null
  quantity: number | null
  enabled: boolean | number
}

export interface MerchantOrder {
  id: number
  order_no: string
  buyer_name: string
  total_amount: number | string
  status: string
  product_names: string
  receiver?: string
  address?: string
  order_time: string
  mixed_shop: number
  pickup_requested: number
}

export const orderStatusMap: Record<string, string> = {
  pending_payment: '待支付', pending_ship: '待发货', shipped: '已发货', completed: '已完成', cancelled: '已取消', refunding: '退款中'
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
