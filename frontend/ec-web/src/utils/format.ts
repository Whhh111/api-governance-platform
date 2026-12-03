export const categoryTheme: Record<string, { emoji: string; bg: string }> = {
  '手机数码': { emoji: '📱', bg: 'linear-gradient(135deg,#667eea,#764ba2)' },
  '电脑办公': { emoji: '💻', bg: 'linear-gradient(135deg,#4facfe,#00f2fe)' },
  '家用电器': { emoji: '🔌', bg: 'linear-gradient(135deg,#fa709a,#fee140)' },
  '服饰鞋包': { emoji: '👟', bg: 'linear-gradient(135deg,#f093fb,#f5576c)' },
  '食品生鲜': { emoji: '🍎', bg: 'linear-gradient(135deg,#43e97b,#38f9d7)' },
  '运动户外': { emoji: '🏀', bg: 'linear-gradient(135deg,#ff9a44,#fc6076)' }
}

export function themeOf(categoryName: string) {
  return categoryTheme[categoryName] || { emoji: '📦', bg: 'linear-gradient(135deg,#a1c4fd,#c2e9fb)' }
}

export function money(v: any) {
  const n = Number(v || 0)
  return n.toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })
}

export const orderStatusMap: Record<string, string> = {
  pending: '待支付', pending_payment: '待支付', paid: '已支付', shipped: '已发货',
  completed: '已完成', cancelled: '已取消', refunding: '退款中'
}

export function orderTagType(s: string): string {
  const map: Record<string, string> = {
    pending: 'warning', pending_payment: 'warning', paid: 'primary',
    shipped: 'primary', completed: 'success', cancelled: 'info', refunding: 'danger'
  }
  return map[s] || 'info'
}

export const payMethodMap: Record<string, string> = {
  alipay: '支付宝', wechat: '微信支付', card: '银行卡'
}

export const memberLevelMap: Record<string, string> = {
  normal: '普通会员', silver: '银卡会员', gold: '金卡会员', platinum: '白金会员'
}

export const shipmentStatusMap: Record<string, string> = {
  created: '已创建', picked_up: '已揽收', in_transit: '运输中',
  out_for_delivery: '派送中', delivered: '已送达', signed: '已签收',
  exception: '物流异常', returned: '已退回'
}

export function shipmentTagType(s: string): string {
  const map: Record<string, string> = {
    created: 'info', picked_up: 'primary', in_transit: 'primary',
    out_for_delivery: 'warning', delivered: 'success', signed: 'success',
    exception: 'danger', returned: 'info'
  }
  return map[s] || 'info'
}
