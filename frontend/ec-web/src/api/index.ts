import http, { backgroundHttp, logisticsHttp } from './request'

export interface HomeCarouselSlide {
  id: number
  sku: string
  name: string
  category_name: string
  brand?: string
  price: number
  sales: number
  title?: string
  subtitle?: string
  posterUrl?: string
}

export const homeCarouselApi = {
  get: (): Promise<{ mode: 'configured' | 'sales'; slides: HomeCarouselSlide[] }> =>
    backgroundHttp.get('/ec/home-carousel')
}

export interface FlashOffer {
  id: number
  product_id: number
  name: string
  sku: string
  category_name: string
  shop_name: string
  price: number
  regular_price: number
  available: number
}

export interface FlashActivity {
  saleDate: string
  enabled: boolean
  serverTime: number
  startsAt: number
  endsAt: number
  items: FlashOffer[]
}

export const flashApi = {
  activity: (): Promise<FlashActivity> => http.get('/ec/flash-sale'),
  buy: (data: { offerId: number; receiver: string; receiverPhone: string; address: string; payMethod: string }):
    Promise<{ orderId: number; orderNo: string; status: string; replayed: boolean }> =>
    http.post('/ec/flash-sale/orders', data)
}

function queryTool(name: string, args: Record<string, unknown> = {}): Promise<any> {
  const argumentsWithoutNulls = Object.fromEntries(Object.entries(args).filter(([, value]) => value != null))
  return http.post(`/ec/mcp/tools/${name}`, argumentsWithoutNulls)
}

export type KnowledgeSource = { number: number; title: string; excerpt: string; method: 'vector' | 'keyword' }
export type AssistantTurn = { id: string; question: string; answer?: string; error?: string; sources?: KnowledgeSource[] }
export type ProductSuggestion = { id: number; sku: string; name: string; category_name: string; price: number }

export const shoppingAssistantApi = {
  ask: (question: string, requestId: string): Promise<{ answer: string; sources?: KnowledgeSource[] }> =>
    backgroundHttp.post('/ec/mcp/assistant', { question, requestId }, { timeout: 100000 }),
  history: (): Promise<AssistantTurn[]> => backgroundHttp.get('/ec/mcp/assistant/history'),
  reset: () => backgroundHttp.delete('/ec/mcp/assistant/history')
}

export const shopApi = {
  login: (data: any): Promise<any> => http.post('/ec/shop/login', data),
  register: (data: any): Promise<any> => http.post('/ec/shop/register', data),
  me: (): Promise<any> => queryTool('buyer_profile'),
  interests: (): Promise<{ categoryIds: number[] }> => http.get('/ec/shop/interests'),
  saveInterests: (categoryIds: number[]): Promise<{ categoryIds: number[] }> =>
    http.put('/ec/shop/interests', { categoryIds }),
  async recommendedProducts(limit: number, offset: number): Promise<any> {
    const page: any = await http.get('/ec/shop/recommended-products', {
      params: { limit, offset },
      validateStatus: status => (status >= 200 && status < 300) || status === 404
    })
    return page.status === 404 ? catalogApi.products({ limit, offset }) : page
  },
  cart: (): Promise<any> => queryTool('buyer_cart'),
  addCart: (data: any): Promise<any> => http.post('/ec/shop/cart', data),
  updateCart: (id: number, quantity: number): Promise<any> => http.put(`/ec/shop/cart/${id}`, { quantity }),
  deleteCart: (id: number): Promise<any> => http.delete(`/ec/shop/cart/${id}`),
  clearCart: (): Promise<any> => http.delete('/ec/shop/cart'),
  checkout: (data: any): Promise<any> => http.post('/ec/shop/checkout', data),
  pay: (orderNo: string): Promise<any> => http.post('/ec/shop/orders/pay', { orderNo }),
  myOrders: (status?: string): Promise<any> => queryTool('buyer_orders', { status }),
  myOrder: (id: number): Promise<any> => queryTool('buyer_order_detail', { id }),
  refundOrder: (id: number) => http.post(`/ec/shop/orders/${id}/refund`),
  cancelOrder: (id: number): Promise<any> => http.post(`/ec/shop/orders/${id}/cancel`)
}

export const logisticsApi = {
  carriers: (): Promise<any> => queryTool('buyer_carriers'),
  stats: (): Promise<any> => queryTool('buyer_logistics_stats'),
  myShipments: (status?: string): Promise<any> => queryTool('buyer_shipments', { status }),
  byOrder: (orderNo: string): Promise<any> => queryTool('buyer_shipment_by_order', { orderNo }),
  shipment: (id: number): Promise<any> => queryTool('buyer_shipment_detail', { id }),
  tracking: (trackingNo: string): Promise<any> => queryTool('buyer_tracking', { trackingNo }),
  ship: (data: any): Promise<any> => logisticsHttp.post('/lg/shipments', data),
  confirmReceipt: (id: number, signer?: string): Promise<any> => logisticsHttp.post(`/lg/shipments/${id}/confirm`, { signer }),
  discovery: (): Promise<any> => logisticsHttp.get('/lg/discovery')
}

export const catalogApi = {
  categories: (): Promise<any> => queryTool('buyer_categories'),
  shops: (): Promise<any> => queryTool('buyer_shops'),
  shop: (id: number): Promise<any> => queryTool('buyer_shop_detail', { id }),
  products: (params: Record<string, unknown>): Promise<any> => queryTool('buyer_products', params),
  async suggestions(keyword: string, categoryId: number | null | undefined, signal: AbortSignal): Promise<ProductSuggestion[]> {
    const page: { rows: ProductSuggestion[] } = await backgroundHttp.post('/ec/mcp/tools/buyer_products',
      { keyword, categoryId: categoryId ?? undefined, sortBy: 'suggest', limit: 6 }, { signal, timeout: 4500 })
    return page.rows
  },
  product: (id: number): Promise<any> => queryTool('buyer_product_detail', { id }),
  salesRanking: (limit = 6): Promise<any> => queryTool('buyer_product_sales_ranking', { limit }),
  stats: (): Promise<any> => queryTool('buyer_catalog_stats'),
  topProducts: (limit = 6): Promise<any> => queryTool('buyer_top_products', { limit }),
  categorySales: (): Promise<any> => queryTool('buyer_category_sales'),
  dailyTrend: (): Promise<any> => queryTool('buyer_daily_trend')
}
