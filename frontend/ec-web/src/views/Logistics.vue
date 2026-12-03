<template>
  <div class="tracking-page">
    <div class="tracking-heading">
      <div>
        <router-link class="back-link" :to="orderNo ? '/logistics' : '/orders'">
          {{ orderNo ? '← 返回物流订单' : '← 我的订单' }}
        </router-link>
        <h1>物流跟踪</h1>
      </div>
      <form class="tracking-search" @submit.prevent="search">
        <el-input v-model="orderInput" aria-label="订单号" placeholder="请输入订单号" maxlength="64" clearable />
        <el-button type="primary" native-type="submit" :disabled="!orderInput.trim()">查询</el-button>
      </form>
    </div>

    <section v-if="!orderNo" class="page-box tracking-orders" aria-labelledby="tracking-orders-title">
      <h2 id="tracking-orders-title">我的订单</h2>
      <div v-if="ordersLoading" class="empty-box" role="status">正在加载订单…</div>
      <div v-else-if="ordersFailed" class="empty-box" role="status">
        <p>订单暂时无法加载。</p>
        <el-button @click="loadOrders">重试</el-button>
      </div>
      <div v-else-if="!orders.length" class="empty-box">暂无订单。</div>
      <el-table v-else :data="orders" row-key="id">
        <el-table-column prop="order_no" label="订单号" min-width="265">
          <template #default="{ row }"><span class="tracking-order-number">{{ row.order_no }}</span></template>
        </el-table-column>
        <el-table-column label="下单时间" min-width="156">
          <template #default="{ row }">{{ trackingTime(row.created_at) || '—' }}</template>
        </el-table-column>
        <el-table-column label="订单状态" width="118">
          <template #default="{ row }">
            <el-tag :type="orderTagType(row.status)" size="small">{{ orderStatusMap[row.status] || '状态待更新' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="订单金额" width="134" align="right">
          <template #default="{ row }">¥{{ money(row.pay_amount ?? row.total_amount) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="112" align="right">
          <template #default="{ row }">
            <router-link class="tracking-order-link"
                         :to="{ path: '/logistics', query: { orderNo: row.order_no } }">查看物流</router-link>
          </template>
        </el-table-column>
      </el-table>
    </section>

    <template v-else-if="shipment">
      <section class="page-box shipment-summary" aria-labelledby="shipment-title">
        <div class="summary-header">
          <div>
            <div class="shipment-state">
              <h2 id="shipment-title">{{ shipmentStatusMap[shipment.status] || '状态待更新' }}</h2>
              <el-tag v-if="progressIndex < 0" :type="shipmentTagType(shipment.status)" size="small">请关注最新轨迹</el-tag>
            </div>
            <p v-if="shipment.current_node" class="current-node">{{ shipment.current_node }}</p>
          </div>
          <div class="summary-actions">
            <el-button :loading="loading" @click="load">刷新轨迹</el-button>
            <el-button v-if="canConfirm" type="primary" :loading="confirming" @click="confirm">确认收货</el-button>
          </div>
        </div>

        <ol v-if="progressIndex >= 0" class="progress-steps" aria-label="物流进度">
          <li v-for="(step, index) in steps" :key="step"
            :class="{ completed: index <= progressIndex }"
            :aria-current="index === progressIndex ? 'step' : undefined">
            <span class="step-dot" aria-hidden="true">{{ index < progressIndex ? '✓' : '' }}</span>{{ step }}
          </li>
        </ol>

        <dl class="shipment-details">
          <div><dt>预计送达</dt><dd class="delivery-time">{{ trackingTime(shipment.estimated_delivery) || '待更新' }}</dd></div>
          <div><dt>当前位置</dt><dd>{{ shipment.current_location || '待更新' }}</dd></div>
          <div>
            <dt>{{ shipment.carrier_name || '承运商待更新' }} · 物流单号</dt>
            <dd class="tracking-number">{{ shipment.tracking_no || '待更新' }}
              <el-button v-if="shipment.tracking_no" link type="primary" @click="copyTracking">复制</el-button>
            </dd>
          </div>
          <div><dt>订单号</dt><dd>{{ shipment.order_no }}</dd></div>
          <div><dt>运单号</dt><dd>{{ shipment.shipment_no }}</dd></div>
        </dl>
      </section>

      <div class="tracking-content">
        <ShipmentMap :key="shipment.id" :shipment="shipment" :tracking="tracking" />
        <section class="page-box tracking-timeline" aria-labelledby="timeline-title">
          <h2 id="timeline-title">物流轨迹</h2>
          <p v-if="loadFailed" class="timeline-empty" role="status">刷新失败，显示上次查询结果。</p>
          <el-timeline v-if="tracking.length">
            <el-timeline-item v-for="(event, index) in tracking" :key="event.id"
              :timestamp="trackingTime(event.node_time)" placement="top"
              :type="index === 0 ? 'primary' : 'info'" :hollow="index !== 0">
              <div class="track-item" :class="{ 'latest-track': index === 0 }">
                <p>{{ event.description || '物流状态更新' }}</p>
                <span v-if="event.location || event.operator" class="track-location">
                  {{ [event.location, event.operator].filter(Boolean).join(' · ') }}
                </span>
              </div>
            </el-timeline-item>
          </el-timeline>
          <p v-else class="timeline-empty">承运商暂未更新轨迹。</p>
        </section>
      </div>
    </template>

    <div v-else class="page-box empty-box" role="status">
      <p v-if="loading">正在查询物流信息…</p>
      <template v-else-if="loadFailed">
        <p>物流信息暂时无法加载。</p>
        <el-button @click="load">重试</el-button>
      </template>
      <template v-else>
        <p>该订单暂未生成运单。</p>
        <el-button type="primary" :loading="loadingCarriers" @click="openShip">申请发货</el-button>
      </template>
    </div>

    <el-dialog v-model="shipVisible" title="选择快递商并发货" width="min(440px, 94vw)">
      <el-form label-width="90px">
        <el-form-item label="订单号"><el-input :model-value="orderNo" disabled /></el-form-item>
        <el-form-item label="快递公司">
          <el-select v-model="carrierCode" placeholder="请选择" style="width:100%">
            <el-option v-for="c in carriers" :key="c.code" :label="c.name + '（' + c.hotline + '）'" :value="c.code" />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="shipVisible = false">取消</el-button>
        <el-button type="primary" :loading="shipping" :disabled="!carrierCode" @click="doShip">确认发货</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { logisticsApi, shopApi } from '../api'
import { money, orderStatusMap, orderTagType, shipmentStatusMap, shipmentTagType } from '../utils/format'
import ShipmentMap from '../components/ShipmentMap.vue'
import { trackingTime, type ShipmentTracking } from '../utils/shipmentTracking'

const route = useRoute()
const router = useRouter()
const orderNo = computed(() => typeof route.query.orderNo === 'string' ? route.query.orderNo.trim() : '')
const orderInput = ref('')
interface TrackingOrder {
  id: number
  order_no: string
  created_at?: string
  status: string
  total_amount: number
  pay_amount?: number
}
const orders = ref<TrackingOrder[]>([])
const ordersLoading = ref(false)
const ordersFailed = ref(false)
const data = ref<ShipmentTracking | null>(null)
const loading = ref(false)
const loadFailed = ref(false)
const carriers = ref<{ code: string; name: string; hotline: string }[]>([])
const shipVisible = ref(false)
const carrierCode = ref('')
const loadingCarriers = ref(false)
const shipping = ref(false)
const confirming = ref(false)
let loadId = 0

const shipment = computed(() => data.value?.shipment)
const tracking = computed(() => data.value?.tracking || [])
const steps = computed(() => ['待揽收', '已揽收', '运输中', '派送中', shipment.value?.status === 'signed' ? '已签收' : '已送达'])
const statusSteps: Record<string, number> = {
  created: 0, picked_up: 1, in_transit: 2, out_for_delivery: 3, delivered: 4, signed: 4
}
const progressIndex = computed(() => statusSteps[shipment.value?.status || ''] ?? -1)
const canConfirm = computed(() => ['delivered', 'out_for_delivery'].includes(shipment.value?.status || ''))

async function loadOrders() {
  if (ordersLoading.value) return
  ordersLoading.value = true
  ordersFailed.value = false
  try {
    orders.value = (await shopApi.myOrders()) || []
  } catch {
    ordersFailed.value = true
  } finally {
    ordersLoading.value = false
  }
}

async function load() {
  const id = ++loadId
  const requestedOrder = orderNo.value
  loadFailed.value = false
  if (!requestedOrder) { loading.value = false; return }
  loading.value = true
  try {
    const result = await logisticsApi.byOrder(requestedOrder)
    if (id === loadId) data.value = result
  } catch {
    if (id === loadId) loadFailed.value = true
  } finally {
    if (id === loadId) loading.value = false
  }
}

function search() {
  const value = orderInput.value.trim()
  if (!value) return
  if (value === orderNo.value) void load()
  else void router.push({ path: '/logistics', query: { orderNo: value } })
}

async function copyTracking() {
  if (!shipment.value?.tracking_no) return
  try {
    await navigator.clipboard.writeText(shipment.value.tracking_no)
    ElMessage.success('物流单号已复制')
  } catch {
    ElMessage.info('请选中物流单号后复制')
  }
}

async function openShip() {
  const requestedOrder = orderNo.value
  if (!requestedOrder) return
  loadingCarriers.value = true
  try {
    const result = await logisticsApi.carriers()
    if (requestedOrder !== orderNo.value) return
    carriers.value = result || []
    carrierCode.value = carriers.value[0]?.code || ''
    shipVisible.value = true
  } catch { /* 拦截器已提示 */ }
  finally { loadingCarriers.value = false }
}

async function doShip() {
  const requestedOrder = orderNo.value
  if (!requestedOrder || !carrierCode.value || shipping.value) return
  shipping.value = true
  try {
    await logisticsApi.ship({ orderNo: requestedOrder, carrierCode: carrierCode.value })
    ElMessage.success('发货成功')
    if (requestedOrder === orderNo.value) {
      shipVisible.value = false
      await load()
    }
  } catch { /* 已提示 */ } finally { shipping.value = false }
}

async function confirm() {
  const current = shipment.value
  if (!current || !canConfirm.value || confirming.value) return
  confirming.value = true
  try {
    await ElMessageBox.confirm('确认已收到商品？确认后订单将完成。', '确认收货', { type: 'warning' })
    if (current.id !== shipment.value?.id) return
    await logisticsApi.confirmReceipt(current.id)
    ElMessage.success('确认收货成功')
    if (current.id === shipment.value?.id) await load()
  } catch { /* 取消确认或请求错误 */ }
  finally { confirming.value = false }
}

watch(orderNo, value => {
  orderInput.value = value
  data.value = null
  shipVisible.value = false
  void load()
  if (!value) void loadOrders()
}, { immediate: true })
</script>

<style scoped>
.tracking-page { max-width: 1200px; margin: 0 auto; }
.tracking-heading, .summary-header { display: flex; flex-wrap: wrap; justify-content: space-between; align-items: center; gap: 14px; }
.tracking-heading { margin-bottom: 18px; }
.back-link { color: #aa302e; font-size: 13px; }
.tracking-heading h1 { font-size: 26px; margin: 6px 0 0; }
.tracking-search, .summary-actions { display: flex; gap: 8px; }
.tracking-search { width: min(100%, 340px); }
.tracking-orders h2 { margin: 0 0 12px; font-size: 17px; }
.tracking-order-number { font-variant-numeric: tabular-nums; overflow-wrap: anywhere; }
.tracking-order-link { color: var(--color-primary); font-weight: 600; }
.tracking-order-link:hover { text-decoration: underline; }
.summary-actions .el-button { margin: 0; }
.shipment-summary { margin-bottom: 16px; border-top: 3px solid #da504b; }
.shipment-state { display: flex; flex-wrap: wrap; align-items: center; gap: 10px; }
.shipment-state h2 { margin: 0; font-size: 22px; }
.current-node { color: var(--color-text-secondary); margin: 5px 0 0; font-size: 14px; }
.progress-steps { display: grid; grid-template-columns: repeat(5, 1fr); margin: 20px 0; padding: 0; list-style: none; }
.progress-steps li { position: relative; display: grid; justify-items: center; gap: 8px; font-size: 12px; color: var(--color-text-secondary); }
.progress-steps li::before { content: ''; width: 100%; height: 2px; position: absolute; top: 9px; right: 50%; background: #e6e9ed; }
.progress-steps li:first-child::before { display: none; }
.progress-steps li.completed::before, .progress-steps li.completed .step-dot { background: #bc443f; }
.progress-steps li[aria-current="step"] { color: #a13934; font-weight: 700; }
.step-dot {
  display: grid; place-items: center; position: relative; width: 20px; height: 20px; border-radius: 50%;
  background: #e6e9ed; color: #fff; font-size: 12px; border: 2px solid #fff;
}
.shipment-details { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(100%, 162px), 1fr)); gap: 14px 20px; margin: 16px 0 0; }
.shipment-details dt { color: var(--color-text-secondary); font-size: 12px; margin-bottom: 4px; }
.shipment-details dd { margin: 0; font-size: 14px; font-weight: 600; overflow-wrap: anywhere; }
.shipment-details .delivery-time { color: #a13934; }
.tracking-number .el-button { margin-inline-start: 4px; }
.tracking-content { display: grid; grid-template-columns: minmax(0, 1.4fr) minmax(0, 1fr); gap: 16px; align-items: start; }
.tracking-timeline { min-width: 0; }
.tracking-timeline h2 { margin: 0 0 16px; font-size: 17px; }
.tracking-timeline :deep(.el-timeline) { padding: 0 0 0 3px; }
.track-item { background: #f6f8fa; border-radius: 8px; padding: 10px 12px; overflow-wrap: anywhere; }
.track-item p { margin: 0; font-size: 14px; line-height: 1.55; }
.latest-track { background: #fff2ef; }
.track-location, .timeline-empty { display: block; color: var(--color-text-secondary); font-size: 12px; margin: 4px 0 0; }
@media (max-width: 780px) { .tracking-content { grid-template-columns: 1fr; } }
</style>
