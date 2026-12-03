import axios from 'axios'
import { ElMessage } from 'element-plus'

/** commerce-api 独立实例：响应结构 {success, message, data}，代理 /commerce-api → 8085 */
const req = axios.create({ timeout: 15000 })

req.interceptors.response.use(
  (res) => {
    const data = res.data
    if (data && typeof data === 'object' && 'success' in data) {
      if (!data.success) {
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

export const commerceApi = {
  products: () => req.get('/commerce-api/cm/products'),
  checkout: (data: any) => req.post('/commerce-api/cm/checkout', data),
  pay: (data: any) => req.post('/commerce-api/cm/pay', data),
  payFail: (data: any) => req.post('/commerce-api/cm/pay/fail', data),
  orders: (params: any) => req.get('/commerce-api/cm/orders', { params }),
  orderDetail: (orderNo: string) => req.get(`/commerce-api/cm/orders/${orderNo}`),
  cancelOrder: (orderNo: string, reason: string) => req.post(`/commerce-api/cm/orders/${orderNo}/cancel`, { reason }),
  confirmOrder: (orderNo: string) => req.post(`/commerce-api/cm/orders/${orderNo}/confirm`),
  afterSales: (params: any) => req.get('/commerce-api/cm/after-sales', { params }),
  auditAfterSale: (no: string, pass: boolean) => req.post(`/commerce-api/cm/after-sales/${no}/audit`, { pass }),
  receiveReturn: (no: string, waybillNo: string) => req.post(`/commerce-api/cm/after-sales/${no}/return/receive`, { waybillNo }),
  inspectAfterSale: (no: string, qualifiedQty: number, unqualifiedQty: number) => req.post(`/commerce-api/cm/after-sales/${no}/inspect`, { qualifiedQty, unqualifiedQty }),
  inventory: () => req.get('/commerce-api/cm/inventory'),
  inventoryFlows: (params: any) => req.get('/commerce-api/cm/inventory/flows', { params }),
  fulfillments: (params: any) => req.get('/commerce-api/cm/fulfillments', { params }),
  waybills: (params: any) => req.get('/commerce-api/cm/waybills', { params }),
  waybillDetail: (no: string) => req.get(`/commerce-api/cm/waybills/${no}`),
  payments: () => req.get('/commerce-api/cm/payments'),
  carrierLogs: () => req.get('/commerce-api/cm/carrier-logs'),
  reconcileRun: () => req.post('/commerce-api/cm/reconcile/run'),
  reconcileSummary: () => req.get('/commerce-api/cm/reconcile/summary'),
  reconcileDiffs: (params: any) => req.get('/commerce-api/cm/reconcile/diffs', { params }),
  resolveDiff: (id: number, remark: string) => req.post(`/commerce-api/cm/reconcile/diffs/${id}/resolve`, { remark }),
  reconcileAutoHeal: () => req.post('/commerce-api/cm/reconcile/auto-heal'),
  events: (params: any) => req.get('/commerce-api/cm/events', { params }),
  retryEvent: (id: number) => req.post(`/commerce-api/cm/events/${id}/retry`),
  ignoreEvent: (id: number) => req.post(`/commerce-api/cm/events/${id}/ignore`)
}

/** 订单状态字典：TINYINT → 业务文案 + 语义色（与设计规范五色一致） */
export const orderStatusMap: Record<number, { text: string; type: string }> = {
  0: { text: '待支付', type: 'warning' },
  10: { text: '已支付', type: 'info' },
  20: { text: '待分配', type: 'warning' },
  30: { text: '已分配', type: 'info' },
  40: { text: '拣货中', type: 'info' },
  50: { text: '已出库', type: 'info' },
  60: { text: '运输中', type: 'info' },
  70: { text: '已签收', type: 'success' },
  80: { text: '已完成', type: 'success' },
  90: { text: '已取消', type: 'neutral' }
}

export const payStatusMap: Record<number, { text: string; type: string }> = {
  0: { text: '未支付', type: 'neutral' },
  10: { text: '支付中', type: 'info' },
  20: { text: '已支付', type: 'success' },
  30: { text: '已退款', type: 'danger' },
  40: { text: '部分退款', type: 'warning' }
}

export const shipStatusMap: Record<number, { text: string; type: string }> = {
  0: { text: '未发货', type: 'neutral' },
  10: { text: '部分发货', type: 'info' },
  20: { text: '已发货', type: 'info' },
  30: { text: '已签收', type: 'success' }
}

export const fulfillStatusMap: Record<number, { text: string; type: string }> = {
  0: { text: '待分配', type: 'warning' },
  10: { text: '已分配', type: 'info' },
  20: { text: '拣货中', type: 'info' },
  30: { text: '已出库', type: 'info' },
  40: { text: '运输中', type: 'info' },
  50: { text: '已签收', type: 'success' },
  60: { text: '已取消', type: 'neutral' }
}

export const waybillStatusMap: Record<number, { text: string; type: string }> = {
  0: { text: '已创建', type: 'neutral' },
  10: { text: '已揽收', type: 'info' },
  20: { text: '运输中', type: 'info' },
  30: { text: '派送中', type: 'info' },
  40: { text: '已签收', type: 'success' },
  50: { text: '异常', type: 'danger' },
  60: { text: '退回', type: 'warning' }
}

/** 分 → 元（千分位），负数红色由 .amount--negative 处理 */
export function fen2yuan(fen: number | string | null | undefined): string {
  if (fen === null || fen === undefined || fen === '') return '0.00'
  const v = Number(fen) / 100
  return v.toFixed(2).replace(/\B(?=(\d{3})+(?!\d))/g, ',')
}
