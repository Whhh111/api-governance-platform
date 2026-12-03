<template>
  <div>
    <h2 class="section-title">我的订单</h2>
    <div class="filter-bar page-box">
      <span class="muted" style="font-size:13px;margin-right:14px">订单状态</span>
      <span v-for="s in statusTabs" :key="s.value" :class="['chip', { active: activeStatus === s.value }]" @click="setStatus(s.value)">{{ s.label }}</span>
    </div>

    <div v-if="loading" class="empty-box">加载中...</div>
    <div v-else-if="!orders.length" class="page-box empty-box">暂无订单，去首页挑几件商品吧</div>
    <div v-else>
      <div v-for="o in orders" :key="o.id" class="order-card">
        <div class="order-head">
          <span class="muted">订单号 <b style="color:#374151">{{ o.order_no }}</b></span>
          <span class="muted">下单时间 {{ o.created_at }}</span>
          <el-tag :type="statusTag(o.status)" size="small">{{ orderStatusMap[o.status] || o.status }}</el-tag>
        </div>
        <div class="order-body">
          <div class="order-info">
            <div>收货人：{{ o.receiver || '-' }}</div>
            <div class="muted" style="font-size:12px;margin-top:4px">{{ o.address || '-' }}</div>
            <div class="muted" style="font-size:12px;margin-top:4px">支付方式：{{ payMethodMap[o.pay_method] || o.pay_method || '-' }}</div>
          </div>
          <div class="order-amount">
            <div class="muted" style="font-size:12px">实付金额</div>
            <div class="price" style="font-size:20px">¥{{ money(o.pay_amount) }}</div>
          </div>
        </div>
        <div class="order-foot">
          <el-button v-if="o.status === 'pending_payment'" size="small" type="danger" @click="pay(o)">去支付</el-button>
          <el-button size="small" @click="router.push({ path: '/logistics', query: { orderNo: o.order_no } })">查看物流</el-button>
          <el-button size="small" @click="router.push(`/order/${o.id}`)">查看详情</el-button>
          <el-button v-if="['paid','pending','pending_payment'].includes(o.status)" size="small" type="danger" plain @click="cancel(o)">取消订单</el-button>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { shopApi } from '../api'
import { orderStatusMap, payMethodMap, money } from '../utils/format'

const router = useRouter()
const orders = ref<any[]>([])
const activeStatus = ref('')
const loading = ref(true)

const statusTabs = [
  { value: '', label: '全部' }, { value: 'pending_payment', label: '待支付' },
  { value: 'paid', label: '已支付' },
  { value: 'shipped', label: '已发货' }, { value: 'completed', label: '已完成' },
  { value: 'cancelled', label: '已取消' }, { value: 'refunding', label: '退款中' }
]

function statusTag(s: string) {
  const map: Record<string, string> = {
    paid: 'success', shipped: 'primary', completed: 'success',
    cancelled: 'info', refunding: 'warning', pending: 'warning', pending_payment: 'warning'
  }
  return map[s] || 'info'
}

function setStatus(v: string) { activeStatus.value = v; load() }

async function load() {
  loading.value = true
  try { orders.value = (await shopApi.myOrders(activeStatus.value || undefined)) || [] }
  finally { loading.value = false }
}

async function cancel(o: any) {
  await ElMessageBox.confirm(`确定取消订单 ${o.order_no} 吗？库存将回滚、款项原路退回。`, '提示', { type: 'warning' })
  try { await shopApi.cancelOrder(o.id); ElMessage.success('订单已取消'); await load() } catch { /* 已提示 */ }
}

async function pay(o: any) {
  try {
    const r = await shopApi.pay(o.order_no)
    if (r.code === 0) { ElMessage.success(r.message || '支付成功'); await load() }
    else ElMessage.error(r.message || '支付失败')
  } catch { /* 拦截器已提示 */ }
}

onMounted(load)
</script>

<style scoped>
.filter-bar { display: flex; align-items: center; gap: 8px; margin-bottom: 16px; padding: 12px 18px; }
.chip { padding: 5px 13px; border-radius: 16px; font-size: 13px; cursor: pointer; color: #4b5563; background: #f4f5f7; }
.chip.active { background: #e4393c; color: #fff; }
.order-card { background: #fff; border: 1px solid #eef0f4; border-radius: 10px; margin-bottom: 14px; overflow: hidden; }
.order-head { display: flex; align-items: center; gap: 22px; background: #fafbfc; padding: 11px 18px; font-size: 13px; border-bottom: 1px solid #eef0f4; }
.order-head .el-tag { margin-left: auto; }
.order-body { display: flex; justify-content: space-between; padding: 18px; font-size: 13px; }
.order-amount { text-align: right; }
.order-foot { display: flex; justify-content: flex-end; gap: 10px; padding: 10px 18px; border-top: 1px solid #eef0f4; }
</style>
