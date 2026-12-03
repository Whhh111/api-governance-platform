import http, { logisticsHttp } from './request'
import type { AxiosRequestConfig } from 'axios'

export const shopApi = {
  login: (data: any): Promise<any> => http.post('/ec/shop/login', data),
  register: (data: any): Promise<any> => http.post('/ec/shop/register', data),
  me: (): Promise<any> => http.get('/ec/shop/me'),
  cart: (): Promise<any> => http.get('/ec/shop/cart'),
  addCart: (data: any): Promise<any> => http.post('/ec/shop/cart', data),
  updateCart: (id: number, quantity: number): Promise<any> => http.put(`/ec/shop/cart/${id}`, { quantity }),
  deleteCart: (id: number): Promise<any> => http.delete(`/ec/shop/cart/${id}`),
  clearCart: (): Promise<any> => http.delete('/ec/shop/cart'),
  checkout: (data: any): Promise<any> => http.post('/ec/shop/checkout', data),
  pay: (orderNo: string): Promise<any> => http.post('/ec/shop/orders/pay', { orderNo }),
  myOrders: (status?: string): Promise<any> => http.get('/ec/shop/orders', { params: { status } } as AxiosRequestConfig),
  myOrder: (id: number): Promise<any> => http.get(`/ec/shop/orders/${id}`),
  cancelOrder: (id: number): Promise<any> => http.post(`/ec/shop/orders/${id}/cancel`)
}

export const logisticsApi = {
  carriers: (): Promise<any> => logisticsHttp.get('/lg/carriers'),
  stats: (): Promise<any> => logisticsHttp.get('/lg/stats'),
  myShipments: (status?: string): Promise<any> => logisticsHttp.get('/lg/my/shipments', { params: { status } }),
  byOrder: (orderNo: string): Promise<any> => logisticsHttp.get(`/lg/shipments/by-order/${orderNo}`),
  shipment: (id: number): Promise<any> => logisticsHttp.get(`/lg/shipments/${id}`),
  tracking: (trackingNo: string): Promise<any> => logisticsHttp.get(`/lg/tracking/${trackingNo}`),
  ship: (data: any): Promise<any> => logisticsHttp.post('/lg/shipments', data),
  confirmReceipt: (id: number, signer?: string): Promise<any> => logisticsHttp.post(`/lg/shipments/${id}/confirm`, { signer }),
  discovery: (): Promise<any> => logisticsHttp.get('/lg/discovery')
}

export const catalogApi = {
  categories: (): Promise<any> => http.get('/ec/categories'),
  products: (params: any): Promise<any> => http.get('/ec/products', { params }),
  product: (id: number): Promise<any> => http.get(`/ec/products/${id}`),
  stats: (): Promise<any> => http.get('/ec/stats'),
  topProducts: (limit = 6): Promise<any> => http.get('/ec/stats/top-products', { params: { limit } }),
  categorySales: (): Promise<any> => http.get('/ec/stats/category-sales'),
  dailyTrend: (): Promise<any> => http.get('/ec/stats/daily-trend')
}
