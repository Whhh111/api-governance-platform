<template>
  <el-popover v-model:visible="open" placement="bottom-end" :width="340" trigger="click" @show="refresh">
    <template #reference>
      <el-badge :value="total" :max="99" :hidden="total === 0">
        <el-button :icon="Bell" aria-label="订单通知" :aria-expanded="open">订单通知</el-button>
      </el-badge>
    </template>
    <div class="notification-head"><strong>订单通知</strong><span>{{ total }} 笔待跟进</span></div>
    <p v-if="failed" class="notification-empty" role="status">暂时无法刷新订单通知</p>
    <p v-else-if="!orders.length" class="notification-empty">{{ loading ? '正在加载…' : '暂无待跟进订单' }}</p>
    <ul v-if="orders.length" class="notification-list">
      <li v-for="order in orders" :key="order.order_no">
        <button class="notification-row" type="button" @click="viewOrder(order)">
          <span><strong>{{ order.buyer_name }}</strong><span class="order-number">{{ order.order_no }}</span></span>
          <span class="product-names">{{ order.product_names }}</span>
          <span class="notification-status" :class="{ paid: order.status === 'pending_ship' }">
            {{ order.status === 'pending_ship' ? '已付款 · 待发货' : '已下单 · 待支付' }}
          </span>
        </button>
      </li>
    </ul>
    <div class="notification-foot"><el-button link type="primary" @click="open = false; router.push('/orders')">查看全部订单</el-button></div>
  </el-popover>
</template>

<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElNotification } from 'element-plus'
import { Bell } from '@element-plus/icons-vue'
import { merchantApi, type MerchantOrder } from '../api'

const router = useRouter()
const open = ref(false)
const loading = ref(false)
const failed = ref(false)
const total = ref(0)
const orders = ref<MerchantOrder[]>([])
let initialized = false
let disposed = false
let highestOrderId = 0
let interval: number

function viewOrder(order: MerchantOrder) {
  open.value = false
  void router.push({ path: '/orders', query: { orderNo: order.order_no } })
}

async function refresh() {
  if (loading.value || disposed) return
  loading.value = true
  try {
    const result = await merchantApi.orderNotifications()
    if (disposed) return
    const previous = new Map(orders.value.map(order => [order.order_no, order.status]))
    const changed = result.orders.filter(order => order.id > highestOrderId
      || (previous.get(order.order_no) === 'pending_payment' && order.status === 'pending_ship'))
    if (initialized && changed.length) {
      const first = changed[0]
      ElNotification({
        title: changed.length > 1 ? `${changed.length} 笔订单有新动态` : first.status === 'pending_ship' ? '订单已付款，请准备发货' : '收到新订单',
        message: changed.length > 1 ? '点击查看本店订单' : `${first.buyer_name} · ${first.product_names}`,
        type: 'info',
        onClick: () => changed.length > 1 ? void router.push('/orders') : viewOrder(first)
      })
    }
    highestOrderId = Math.max(highestOrderId, ...result.orders.map(order => order.id))
    initialized = true
    total.value = result.total
    orders.value = result.orders
    failed.value = false
  } catch {
    if (!disposed) failed.value = true
  } finally {
    loading.value = false
  }
}

function refreshWhenVisible() {
  if (!document.hidden) void refresh()
}

onMounted(() => {
  void refresh()
  interval = window.setInterval(refreshWhenVisible, 10000)
  document.addEventListener('visibilitychange', refreshWhenVisible)
})

onBeforeUnmount(() => {
  disposed = true
  window.clearInterval(interval)
  document.removeEventListener('visibilitychange', refreshWhenVisible)
})
</script>

<style scoped>
.notification-head { display: flex; align-items: center; justify-content: space-between; padding: 4px 4px 10px; }
.notification-head span, .order-number, .notification-empty { color: #606875; font-size: 12px; }
.notification-list { list-style: none; margin: 0; padding: 0; max-height: 350px; overflow: auto; }
.notification-row {
  display: grid; gap: 5px; width: 100%; padding: 9px; border: 0; border-top: 1px solid #edf0f4;
  background: #fff; color: #1f2937; text-align: left; font: inherit;
}
.notification-row:hover { background: #f4f7fb; }
.notification-row strong { margin-right: 8px; }
.order-number, .product-names { overflow-wrap: anywhere; }
.product-names { color: #475569; font-size: 13px; }
.notification-status { justify-self: start; padding: 2px 7px; border-radius: 5px; background: #fff3dd; color: #854d0e; font-size: 12px; }
.notification-status.paid { background: #e7f6eb; color: #166534; }
.notification-empty { margin: 0; padding: 12px 4px; }
.notification-foot { padding-top: 8px; border-top: 1px solid #edf0f4; }
</style>
