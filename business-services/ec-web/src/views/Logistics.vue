<template>
  <div>
    <el-page-header @back="router.back()" style="margin-bottom:18px">
      <template #content><span style="font-size:17px;font-weight:600">物流跟踪</span></template>
    </el-page-header>

    <div v-if="data">
      <div class="page-box shipment-head">
        <div class="shipment-icon">🚚</div>
        <div class="shipment-info">
          <div class="shipment-title">
            {{ shipment.carrier_name }} · {{ shipment.tracking_no }}
            <el-tag :type="shipmentTagType(shipment.status)" size="small">{{ shipmentStatusMap[shipment.status] || shipment.status }}</el-tag>
          </div>
          <div class="muted" style="font-size:13px;margin-top:6px">
            运单号 {{ shipment.shipment_no }} · 关联订单 {{ shipment.order_no }}
          </div>
          <div class="muted" style="font-size:13px;margin-top:4px">
            当前位置：{{ shipment.current_location || '—' }} · {{ shipment.current_node || '—' }}
          </div>
          <div style="font-size:13px;margin-top:4px">
            预计送达：<b style="color:#e4393c">{{ shipment.estimated_delivery || '待更新' }}</b>
          </div>
        </div>
        <div class="head-actions">
          <el-button v-if="shipment.status !== 'signed'" type="primary" :disabled="!['delivered','out_for_delivery'].includes(shipment.status)" @click="confirm">
            确认收货
          </el-button>
          <el-button @click="load">刷新轨迹</el-button>
        </div>
      </div>

      <div class="page-box">
        <h3 class="box-title">物流轨迹</h3>
        <el-timeline v-if="tracking.length">
          <el-timeline-item v-for="(t, i) in tracking" :key="t.id"
                            :timestamp="t.node_time" placement="top"
                            :type="i === 0 ? 'primary' : 'info'"
                            :hollow="i !== 0">
            <div class="track-item">
              <div class="track-desc">{{ t.description }}</div>
              <div class="muted" style="font-size:12px;margin-top:4px">
                📍 {{ t.location || '—' }} · 操作方：{{ t.operator || '—' }}
              </div>
            </div>
          </el-timeline-item>
        </el-timeline>
        <div v-else class="empty-box">暂无轨迹</div>
      </div>
    </div>

    <div v-else-if="loading" class="page-box empty-box">加载中...</div>
    <div v-else class="page-box empty-box">
      <div style="font-size:48px">📦</div>
      <p>该订单还没有物流信息</p>
      <el-button type="primary" @click="openShip">申请发货</el-button>
    </div>

    <el-dialog v-model="shipVisible" title="选择快递商并发货" width="440px">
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
        <el-button type="primary" :loading="shipping" @click="doShip">确认发货</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { logisticsApi } from '../api'
import { shipmentStatusMap, shipmentTagType } from '../utils/format'

const route = useRoute()
const router = useRouter()
const orderNo = computed(() => String(route.query.orderNo || ''))
const data = ref<any>(null)
const loading = ref(true)
const carriers = ref<any[]>([])
const shipVisible = ref(false)
const carrierCode = ref('SF')
const shipping = ref(false)

const shipment = computed(() => data.value?.shipment || {})
const tracking = computed(() => data.value?.tracking || [])

async function load() {
  if (!orderNo.value) { loading.value = false; return }
  loading.value = true
  try { data.value = await logisticsApi.byOrder(orderNo.value) }
  finally { loading.value = false }
}

async function openShip() {
  try { carriers.value = await logisticsApi.carriers() } catch { /* 已提示 */ }
  shipVisible.value = true
}

async function doShip() {
  shipping.value = true
  try {
    await logisticsApi.ship({ orderNo: orderNo.value, carrierCode: carrierCode.value })
    ElMessage.success('发货成功')
    shipVisible.value = false
    await load()
  } catch { /* 已提示 */ } finally { shipping.value = false }
}

async function confirm() {
  await ElMessageBox.confirm('确认已收到商品？确认后订单将完成。', '确认收货', { type: 'warning' })
  try {
    await logisticsApi.confirmReceipt(shipment.value.id)
    ElMessage.success('确认收货成功')
    await load()
  } catch { /* 已提示 */ }
}

onMounted(load)
</script>

<style scoped>
.box-title { font-size: 16px; margin: 0 0 18px; padding-bottom: 12px; border-bottom: 1px solid #eef0f4; }
.shipment-head { display: flex; align-items: center; gap: 18px; margin-bottom: 16px; }
.shipment-icon { width: 64px; height: 64px; border-radius: 14px; background: linear-gradient(135deg,#ff9a44,#fc6076); color: #fff; font-size: 30px; display: flex; align-items: center; justify-content: center; flex-shrink: 0; }
.shipment-info { flex: 1; }
.shipment-title { font-size: 17px; font-weight: 700; display: flex; align-items: center; gap: 10px; }
.head-actions { display: flex; flex-direction: column; gap: 8px; }
.track-item { background: #f8fafc; border-radius: 8px; padding: 10px 14px; }
.track-desc { font-size: 14px; font-weight: 500; }
</style>
