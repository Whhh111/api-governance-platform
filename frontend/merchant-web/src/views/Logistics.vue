<template>
  <div>
    <div class="page-head">
      <h2 class="section-title">物流管理（商户侧）</h2>
      <el-button :loading="loading" @click="load">刷新</el-button>
    </div>

    <div class="page-box">
      <form class="number-search" @submit.prevent="search">
        <el-input v-model="searchForm.orderNo" aria-label="订单号" placeholder="请输入订单号" maxlength="64" clearable />
        <el-input v-model="searchForm.trackingNo" aria-label="物流单号" placeholder="请输入物流单号" maxlength="64" clearable />
        <el-input v-model="searchForm.shipmentNo" aria-label="运单号" placeholder="请输入运单号" maxlength="64" clearable />
        <div class="number-search-actions">
          <el-button type="primary" native-type="submit">查询</el-button>
          <el-button @click="resetSearch">重置</el-button>
        </div>
      </form>
      <div class="filter-row" role="group" aria-label="运单状态">
        <button v-for="s in tabs" :key="s.value" type="button" :class="['chip', { active: active === s.value }]"
          :aria-pressed="active === s.value" @click="setStatus(s.value)">{{ s.label }}</button>
      </div>
      <el-table v-loading="loading" :data="rows" :empty-text="loading ? '加载中…' : emptyText" size="small" style="margin-top:14px" @row-click="openDetail">
        <el-table-column prop="shipment_no" label="运单号" width="200" />
        <el-table-column prop="tracking_no" label="物流单号" width="200" />
        <el-table-column prop="order_no" label="订单号" width="190" />
        <el-table-column prop="carrier_name" label="快递商" width="110" />
        <el-table-column label="状态" width="100"><template #default="{ row }"><el-tag :type="shipmentTagType(row.status)" size="small">{{ shipmentStatusMap[row.status] || '状态未知' }}</el-tag></template></el-table-column>
        <el-table-column prop="current_location" label="当前位置" width="150" show-overflow-tooltip />
        <el-table-column prop="estimated_delivery" label="预计送达" width="170" />
        <el-table-column label="操作" width="234" fixed="right">
          <template #default="{ row }">
            <div class="shipment-actions" @click.stop>
              <el-button link type="primary" @click="openDetail(row)">详情</el-button>
              <el-button v-if="canAdvance(row.status)" link type="success" @click="advance(row)">推进节点</el-button>
              <el-dropdown trigger="click" @command="handleAction(row, $event)">
                <el-button link type="primary">更多<el-icon class="el-icon--right"><ArrowDown /></el-icon></el-button>
                <template #dropdown>
                  <el-dropdown-menu>
                    <el-dropdown-item command="location">更新位置</el-dropdown-item>
                    <el-dropdown-item command="eta">更新预计送达</el-dropdown-item>
                    <el-dropdown-item v-if="row.status !== 'signed' && row.status !== 'returned'" command="exception" divided
                      class="exception-action">上报异常</el-dropdown-item>
                  </el-dropdown-menu>
                </template>
              </el-dropdown>
            </div>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <el-dialog v-model="locVisible" title="更新商品当前位置" width="460px">
      <el-form label-width="100px">
        <el-form-item label="运单号"><el-input :model-value="current?.shipment_no" disabled /></el-form-item>
        <el-form-item label="当前位置"><el-input v-model="locForm.location" placeholder="如：上海转运中心" /></el-form-item>
        <el-form-item label="节点描述"><el-input v-model="locForm.currentNode" placeholder="如：快件已到达上海转运中心" /></el-form-item>
      </el-form>
      <template #footer><el-button @click="locVisible = false">取消</el-button><el-button type="primary" @click="saveLocation">保存</el-button></template>
    </el-dialog>

    <el-dialog v-model="etaVisible" title="更新预计配送时间" width="460px">
      <el-form label-width="100px">
        <el-form-item label="运单号"><el-input :model-value="current?.shipment_no" disabled /></el-form-item>
        <el-form-item label="预计送达">
          <el-date-picker v-model="etaForm.estimatedDelivery" type="datetime" placeholder="选择时间" style="width:100%" value-format="YYYY-MM-DD HH:mm:ss" />
        </el-form-item>
      </el-form>
      <template #footer><el-button @click="etaVisible = false">取消</el-button><el-button type="primary" @click="saveEta">保存</el-button></template>
    </el-dialog>

    <el-dialog v-model="excVisible" title="物流异常上报" width="460px">
      <el-form label-width="90px">
        <el-form-item label="异常原因"><el-input v-model="excForm.reason" type="textarea" :rows="3" placeholder="如：收件人地址不详、天气原因延误" /></el-form-item>
      </el-form>
      <template #footer><el-button @click="excVisible = false">取消</el-button><el-button type="danger" @click="saveException">上报</el-button></template>
    </el-dialog>

    <el-drawer v-model="detailVisible" title="运单详情" size="50%">
      <div v-if="detail">
        <el-descriptions :column="2" border size="small">
          <el-descriptions-item label="运单号">{{ detail.shipment.shipment_no }}</el-descriptions-item>
          <el-descriptions-item label="物流单号">{{ detail.shipment.tracking_no }}</el-descriptions-item>
          <el-descriptions-item label="订单号">{{ detail.shipment.order_no }}</el-descriptions-item>
          <el-descriptions-item label="快递商">{{ detail.shipment.carrier_name }}</el-descriptions-item>
          <el-descriptions-item label="状态">{{ shipmentStatusMap[detail.shipment.status] }}</el-descriptions-item>
          <el-descriptions-item label="收货人">{{ detail.shipment.receiver }}</el-descriptions-item>
          <el-descriptions-item label="预计送达">{{ detail.shipment.estimated_delivery || '待更新' }}</el-descriptions-item>
          <el-descriptions-item label="当前位置" :span="2">{{ detail.shipment.current_location || '—' }}</el-descriptions-item>
        </el-descriptions>
        <h3 class="box-title" style="margin-top:20px">物流轨迹</h3>
        <el-timeline>
          <el-timeline-item v-for="t in detail.tracking" :key="t.id" :timestamp="t.node_time" placement="top">
            <div style="font-size:13px">{{ t.description }}</div>
            <div class="muted" style="font-size:12px">📍 {{ t.location || '—' }} · {{ t.operator || '—' }}</div>
          </el-timeline-item>
        </el-timeline>
      </div>
    </el-drawer>
  </div>
</template>

<script setup lang="ts">
import { computed, ref, reactive, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { merchantApi, shipmentStatusMap, shipmentTagType } from '../api'

const rows = ref<any[]>([])
const active = ref('')
const searchForm = reactive({ orderNo: '', trackingNo: '', shipmentNo: '' })
const appliedSearch = ref({ ...searchForm })
const loading = ref(false)
const loadFailed = ref(false)
let loadId = 0
const emptyText = computed(() => {
  if (loadFailed.value) return '运单加载失败，请重试'
  if (active.value || Object.values(appliedSearch.value).some(Boolean)) return '未找到符合条件的运单'
  return '暂无运单，可在「取货通知」完成上门取货'
})
const current = ref<any>(null)
const detail = ref<any>(null)
const detailVisible = ref(false)
const locVisible = ref(false)
const etaVisible = ref(false)
const excVisible = ref(false)
const locForm = reactive({ location: '', currentNode: '' })
const etaForm = reactive({ estimatedDelivery: '' })
const excForm = reactive({ reason: '' })
const tabs = [
  { value: '', label: '全部' }, { value: 'picked_up', label: '已揽收' }, { value: 'in_transit', label: '运输中' },
  { value: 'out_for_delivery', label: '派送中' }, { value: 'delivered', label: '已送达' },
  { value: 'signed', label: '已签收' }, { value: 'exception', label: '异常' }
]

async function load() {
  const id = ++loadId
  loading.value = true
  loadFailed.value = false
  try {
    const result = await merchantApi.shipments({ status: active.value, ...appliedSearch.value })
    if (id === loadId) rows.value = result || []
  } catch {
    if (id === loadId) {
      rows.value = []
      loadFailed.value = true
    }
  } finally {
    if (id === loadId) loading.value = false
  }
}

function search() {
  appliedSearch.value = {
    orderNo: searchForm.orderNo.trim(),
    trackingNo: searchForm.trackingNo.trim(),
    shipmentNo: searchForm.shipmentNo.trim()
  }
  return load()
}

function resetSearch() {
  Object.assign(searchForm, { orderNo: '', trackingNo: '', shipmentNo: '' })
  active.value = ''
  return search()
}

function setStatus(v: string) { active.value = v; load() }
function canAdvance(status: string) {
  return ['picked_up', 'in_transit', 'out_for_delivery'].includes(status)
}
function handleAction(row: any, command: string) {
  if (command === 'location') editLocation(row)
  if (command === 'eta') editEta(row)
  if (command === 'exception') exception(row)
}
function editLocation(row: any) { current.value = row; locForm.location = row.current_location || ''; locForm.currentNode = row.current_node || ''; locVisible.value = true }
function editEta(row: any) { current.value = row; etaForm.estimatedDelivery = row.estimated_delivery || ''; etaVisible.value = true }
function exception(row: any) { current.value = row; excForm.reason = ''; excVisible.value = true }
async function openDetail(row: any) { detail.value = (await merchantApi.shipment(row.id)) || null; detailVisible.value = true }

async function saveLocation() {
  await merchantApi.updateLocation(current.value.id, { ...locForm })
  ElMessage.success('位置已更新'); locVisible.value = false; load()
}
async function saveEta() {
  await merchantApi.updateEta(current.value.id, { estimatedDelivery: etaForm.estimatedDelivery })
  ElMessage.success('预计送达已更新'); etaVisible.value = false; load()
}
async function advance(row: any) {
  try {
    await ElMessageBox.confirm(`确认将运单 ${row.shipment_no} 推进到下一个物流节点？`, '推进节点', {
      type: 'info', confirmButtonText: '确认推进', cancelButtonText: '取消'
    })
  } catch { return }
  await merchantApi.advance(row.id); ElMessage.success('节点已推进'); load()
}
async function saveException() {
  await merchantApi.exception(current.value.id, { reason: excForm.reason })
  ElMessage.success('异常已上报'); excVisible.value = false; load()
}
onMounted(load)
</script>

<style scoped>
.page-head { display: flex; justify-content: space-between; align-items: center; }
.filter-row { display: flex; gap: 8px; flex-wrap: wrap; }
.chip { padding: 5px 13px; border: 0; border-radius: 16px; font: inherit; font-size: 13px; cursor: pointer; color: #4b5563; background: #f4f5f7; }
.chip.active { background: #e4393c; color: #fff; }
.shipment-actions { display: flex; align-items: center; gap: 12px; white-space: nowrap; }
.shipment-actions .el-button + .el-button { margin-left: 0; }
.exception-action { color: var(--el-color-danger); }
</style>
