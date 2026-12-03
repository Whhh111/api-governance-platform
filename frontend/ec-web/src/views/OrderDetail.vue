<template>
  <div v-if="data">
    <el-page-header @back="router.back()" style="margin-bottom:18px">
      <template #content><span style="font-size:17px;font-weight:600">订单详情</span></template>
    </el-page-header>

    <div class="page-box" style="margin-bottom:16px">
      <div class="detail-head">
        <div>
          <div style="font-size:18px;font-weight:700">订单号 {{ o.order_no }}</div>
          <div class="muted" style="font-size:13px;margin-top:6px">下单时间 {{ o.created_at }}</div>
        </div>
        <div class="detail-actions">
          <el-tag :type="orderTagType(o.status)" size="large">{{ refunded ? '已退款' : orderStatusMap[o.status] || '状态未知' }}</el-tag>
          <el-button v-if="o.status === 'pending_payment'" type="danger" size="small" @click="pay">立即支付</el-button>
          <el-button v-if="canRefund" type="danger" plain size="small" :loading="submittingRefund" @click="refund">申请退款</el-button>
        </div>
      </div>
      <div v-if="o.status === 'pending_payment'" class="muted" style="font-size:12px;margin-top:10px">
        ⏳ 订单已锁定库存，请在下单后 15 分钟内完成支付，超时将自动取消并释放库存
      </div>
    </div>

    <div class="page-box" style="margin-bottom:16px">
      <h3 class="box-title">商品明细</h3>
      <el-table :data="data.items || []" size="small">
        <el-table-column prop="product_name" label="商品" min-width="260" />
        <el-table-column prop="sku" label="商品编码" width="140" />
        <el-table-column label="单价" width="120"><template #default="{ row }">¥{{ money(row.price) }}</template></el-table-column>
        <el-table-column prop="quantity" label="数量" width="90" />
        <el-table-column label="小计" width="130"><template #default="{ row }"><span class="price">¥{{ money(row.subtotal) }}</span></template></el-table-column>
        <el-table-column label="客服" width="152">
          <template #default="{ row }">
            <BuyerSupport :key="row.id" queue="commerce" :order-no="o.order_no" :product-id="Number(row.product_id)"
                          :label="needsMerchantSupport ? '联系商家售后' : undefined" />
          </template>
        </el-table-column>
      </el-table>
      <div class="text-right" style="margin-top:16px;font-size:15px">
        实付金额：<span class="price" style="font-size:22px">¥{{ money(o.pay_amount) }}</span>
      </div>
    </div>

    <div class="page-box" style="margin-bottom:16px">
      <div style="display:flex;justify-content:space-between;align-items:center">
        <h3 class="box-title" style="margin:0;border:0;padding:0">物流信息</h3>
        <router-link :to="{ path: '/logistics', query: { orderNo: o.order_no } }" style="color:#e4393c;font-size:13px">查看完整轨迹 →</router-link>
      </div>
      <div v-if="logistics" class="lg-summary">
        <div class="lg-icon">🚚</div>
        <div style="flex:1">
          <div style="font-size:14px;font-weight:600">
            {{ logistics.shipment.carrier_name }} · {{ logistics.shipment.tracking_no }}
            <el-tag :type="shipmentTagType(logistics.shipment.status)" size="small" style="margin-left:8px">{{ shipmentStatusMap[logistics.shipment.status] }}</el-tag>
          </div>
          <div class="muted" style="font-size:12px;margin-top:6px">
            当前位置：{{ logistics.shipment.current_location || '—' }} · 预计送达：{{ logistics.shipment.estimated_delivery || '待更新' }}
          </div>
          <div class="muted" style="font-size:12px;margin-top:4px">{{ logistics.shipment.current_node || '—' }}</div>
        </div>
        <BuyerSupport v-if="logistics.shipment.merchant_id" queue="logistics" :order-no="o.order_no" />
        <el-button v-if="logistics.shipment.status !== 'signed'" type="primary" size="small"
                   :disabled="!['delivered','out_for_delivery'].includes(logistics.shipment.status)"
                   @click="confirmReceipt">确认收货</el-button>
      </div>
      <!-- 物流进度：直接展示最近节点，无需跳转 -->
      <div v-if="logistics && recentTracking.length" class="lg-tracks">
        <div v-for="(t, i) in recentTracking" :key="t.id" class="lg-track-row" :class="{ latest: i === 0 }">
          <span class="lg-dot"></span>
          <span class="lg-track-desc">{{ t.description }}</span>
          <span class="lg-track-time">{{ t.node_time }}</span>
        </div>
      </div>
      <div v-else-if="o.status === 'pending_payment'" class="empty-box" style="padding:26px 0">支付完成后即可发货</div>
      <div v-else class="empty-box" style="padding:26px 0">
        暂无物流信息
        <el-button type="primary" size="small" style="margin-left:12px" @click="router.push({ path: '/logistics', query: { orderNo: o.order_no } })">去发货</el-button>
      </div>
    </div>

    <el-row :gutter="16">
      <el-col :span="12">
        <div class="page-box">
          <h3 class="box-title">收货信息</h3>
          <div class="kv"><span>收货人</span><b>{{ o.receiver || '-' }}</b></div>
          <div class="kv"><span>手机号</span><b>{{ o.receiver_phone || '-' }}</b></div>
          <div class="kv"><span>收货地址</span><b>{{ o.address || '-' }}</b></div>
        </div>
      </el-col>
      <el-col :span="12">
        <div class="page-box">
          <h3 class="box-title">支付信息</h3>
          <template v-if="payment">
            <div class="kv"><span>支付方式</span><b>{{ payMethodMap[payment.method] || '—' }}</b></div>
            <div class="kv"><span>支付金额</span><b class="price">¥{{ money(payment.amount) }}</b></div>
            <div class="kv"><span>支付状态</span><b>{{ payStatusText(payment.status) }}</b></div>
            <div class="kv"><span>流水号</span><b>{{ payment.transaction_no }}</b></div>
            <div class="kv"><span>支付时间</span><b>{{ payment.paid_at }}</b></div>
          </template>
          <div v-else class="muted">暂无支付记录</div>
        </div>
      </el-col>
    </el-row>
  </div>
  <div v-else class="page-box empty-box">加载中...</div>
</template>

<script setup lang="ts">
import { ref, computed, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { shopApi, logisticsApi } from '../api'
import BuyerSupport from './BuyerSupport.vue'
import { orderStatusMap, orderTagType, payMethodMap, shipmentStatusMap, shipmentTagType, money } from '../utils/format'
import { requestOrderRefund } from '../utils/orderRefund'

const payStatusText = (s: string) => ({ success: '支付成功', refunded: '已退款', pending: '待支付', failed: '支付失败' } as any)[s] || '状态未知'
const route = useRoute()
const router = useRouter()
const orderId = computed(() => Number(route.params.id))
const data = ref<any>(null)
const logistics = ref<any>(null)
const submittingRefund = ref(false)
const o = computed(() => data.value?.order || {})
const payments = computed<any[]>(() => data.value?.payment || [])
const payment = computed(() => payments.value.find(p => p.status === 'success')
  || payments.value.find(p => p.status === 'refunded') || payments.value[0] || null)
const canRefund = computed(() => o.value.status === 'paid' && payment.value?.status === 'success')
const refunded = computed(() => o.value.status === 'cancelled' && payment.value?.status === 'refunded')
const needsMerchantSupport = computed(() => ['shipped', 'completed'].includes(o.value.status))
const recentTracking = computed(() => (logistics.value?.tracking || []).slice(0, 3))

async function loadLogistics() {
  const orderNo = o.value.order_no
  if (!orderNo) return
  try {
    const next = await logisticsApi.byOrder(orderNo)
    if (o.value.order_no === orderNo) logistics.value = next
  } catch { /* 已提示 */ }
}

async function refreshOrder(id: number) {
  const next = await shopApi.myOrder(id)
  if (orderId.value === id) data.value = next
}

async function confirmReceipt() {
  await ElMessageBox.confirm('确认已收到商品？确认后订单将完成。', '确认收货', { type: 'warning' })
  try {
    await logisticsApi.confirmReceipt(logistics.value.shipment.id)
    ElMessage.success('确认收货成功')
    await loadLogistics()
  } catch { /* 已提示 */ }
}

async function pay() {
  const id = orderId.value
  try {
    await shopApi.pay(o.value.order_no)
    ElMessage.success('支付成功')
    if (orderId.value === id) await refreshOrder(id)
  } catch { /* 拦截器已提示 */ }
}

async function refund() {
  if (submittingRefund.value) return
  const id = o.value.id
  submittingRefund.value = true
  try {
    if (!await requestOrderRefund(id, o.value.order_no)) return
    ElMessage.success('退款已处理')
    if (orderId.value === id) await refreshOrder(id)
  } catch { /* 拦截器已提示 */ }
  finally { submittingRefund.value = false }
}

watch(orderId, async id => {
  data.value = null
  logistics.value = null
  try {
    await refreshOrder(id)
    if (orderId.value === id) await loadLogistics()
  } catch { /* 拦截器已提示 */ }
}, { immediate: true })
</script>

<style scoped>
.box-title { font-size: 16px; margin: 0 0 16px; padding-bottom: 12px; border-bottom: 1px solid #eef0f4; }
.detail-head { display: flex; flex-wrap: wrap; justify-content: space-between; align-items: center; gap: 12px; }
.detail-actions { display: flex; flex-wrap: wrap; align-items: center; gap: 10px; }
.kv { display: flex; padding: 7px 0; font-size: 13px; }
.kv span { width: 90px; color: #909399; flex-shrink: 0; }
.kv b { font-weight: 500; }
.lg-summary { display: flex; align-items: center; gap: 14px; margin-top: 14px; background: #f8fafc; border-radius: 9px; padding: 14px; }
.lg-icon { width: 46px; height: 46px; border-radius: 10px; background: linear-gradient(135deg,#ff9a44,#fc6076); color: #fff; font-size: 22px; display: flex; align-items: center; justify-content: center; flex-shrink: 0; }
.lg-tracks { margin-top: 12px; border-top: 1px dashed #e8ecf2; padding-top: 12px; }
.lg-track-row { display: flex; align-items: center; gap: 8px; padding: 5px 0; font-size: 12.5px; color: #606266; }
.lg-track-row.latest { color: #e4393c; font-weight: 600; }
.lg-dot { width: 7px; height: 7px; border-radius: 50%; background: #dcdfe6; flex-shrink: 0; }
.lg-track-row.latest .lg-dot { background: #e4393c; box-shadow: 0 0 0 3px rgba(228,57,60,.15); }
.lg-track-desc { flex: 1; }
.lg-track-time { color: #a8abb2; font-size: 11.5px; white-space: nowrap; }
</style>
