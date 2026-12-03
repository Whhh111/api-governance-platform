import { ElMessageBox } from 'element-plus'
import { shopApi } from '../api'

export async function requestOrderRefund(orderId: number, orderNo: string) {
  try {
    await ElMessageBox.confirm(`确认后将取消订单 ${orderNo}，并按实付金额全额退款。`, '申请退款', {
      type: 'warning',
      confirmButtonText: '确认申请'
    })
  } catch { return false }
  await shopApi.refundOrder(orderId)
  return true
}
