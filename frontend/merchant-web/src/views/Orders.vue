<template>
  <div>
    <div class="page-head">
      <h2 class="section-title">订单管理</h2>
      <div>
        <el-button :loading="loading" @click="load">刷新</el-button>
      </div>
    </div>
    <div class="page-box">
      <form class="number-search" @submit.prevent="search">
        <el-input v-model="orderNo" aria-label="订单号" placeholder="请输入订单号" maxlength="64" clearable />
        <div class="number-search-actions">
          <el-button type="primary" native-type="submit">查询</el-button>
          <el-button @click="resetSearch">重置</el-button>
        </div>
      </form>
      <div class="filter-row" role="group" aria-label="订单状态">
        <button v-for="s in tabs" :key="s.value" type="button" :class="['chip', { active: active === s.value }]"
          :aria-pressed="active === s.value" @click="setStatus(s.value)">{{ s.label }}</button>
      </div>
      <el-table v-loading="loading" :data="rows" :empty-text="loading ? '加载中…' : emptyText" size="small" style="margin-top:14px">
        <el-table-column prop="order_no" label="订单号" width="210" />
        <el-table-column prop="buyer_name" label="买家" min-width="110" />
        <el-table-column prop="product_names" label="本店商品" min-width="220" show-overflow-tooltip />
        <el-table-column label="本店商品金额" width="120"><template #default="{ row }"><span class="price">¥{{ money(row.total_amount) }}</span></template></el-table-column>
        <el-table-column label="状态" width="100"><template #default="{ row }"><el-tag size="small">{{ orderStatusMap[row.status] || '状态未知' }}</el-tag></template></el-table-column>
        <el-table-column prop="receiver" label="收货人" width="100" />
        <el-table-column prop="address" label="收货地址" min-width="200" show-overflow-tooltip />
        <el-table-column prop="order_time" label="下单时间" width="170" />
        <el-table-column label="操作" width="150" fixed="right">
          <template #default="{ row }">
            <el-button v-if="row.pickup_requested" link type="info" @click="router.push('/notices')">查看取货通知</el-button>
            <span v-else-if="row.status === 'pending_ship' && row.mixed_shop" class="muted">历史跨店订单</span>
            <el-button v-else-if="row.status === 'pending_ship'" link type="primary" @click="createNotice(row)">通知取货</el-button>
            <span v-else-if="row.status === 'pending_payment'" class="muted">等待买家付款</span>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <el-dialog v-model="visible" title="通知物流上门取货" width="500px">
      <el-form :model="form" label-width="100px">
        <el-form-item label="订单号"><el-input v-model="form.orderNo" disabled /></el-form-item>
        <el-form-item label="快递公司">
          <el-select v-model="form.carrierCode" placeholder="请选择" style="width:100%">
            <el-option v-for="c in carriers" :key="c.code" :label="c.name" :value="c.code" />
          </el-select>
        </el-form-item>
        <el-form-item label="取货仓库"><el-input v-model="form.warehouseName" /></el-form-item>
        <el-form-item label="取货地址"><el-input v-model="form.pickupAddress" /></el-form-item>
        <el-form-item label="联系人"><el-input v-model="form.contactName" /></el-form-item>
        <el-form-item label="联系电话"><el-input v-model="form.contactPhone" /></el-form-item>
        <el-form-item label="期望取货">
          <el-date-picker v-model="form.expectPickupAt" type="datetime" placeholder="选择时间" style="width:100%" value-format="YYYY-MM-DD HH:mm:ss" />
        </el-form-item>
        <el-form-item label="备注"><el-input v-model="form.remark" type="textarea" :rows="2" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="visible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submit">发送通知</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, ref, reactive, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { merchantApi, orderStatusMap, money, type MerchantOrder } from '../api'
import { auth } from '../store/auth'

const router = useRouter()
const route = useRoute()
const rows = ref<MerchantOrder[]>([])
const active = ref('')
const orderNo = ref('')
const appliedOrderNo = ref('')
const loading = ref(false)
const loadFailed = ref(false)
let loadId = 0
const emptyText = computed(() => {
  if (loadFailed.value) return '订单加载失败，请重试'
  if (active.value || appliedOrderNo.value) return '未找到符合条件的订单'
  return '暂无本店订单'
})
const visible = ref(false)
const saving = ref(false)
const carriers = ref<any[]>([])
const tabs = [
  { value: '', label: '全部' }, { value: 'pending_payment', label: '待支付' }, { value: 'pending_ship', label: '待发货' },
  { value: 'shipped', label: '已发货' }, { value: 'completed', label: '已完成' },
  { value: 'cancelled', label: '已取消' }, { value: 'refunding', label: '退款中' }
]
const form = reactive({
  orderNo: '', carrierCode: 'SF', warehouseName: auth.account?.warehouse_name || '', pickupAddress: auth.account?.pickup_address || '',
  contactName: auth.account?.real_name || '', contactPhone: '', expectPickupAt: '', remark: ''
})

async function load() {
  const id = ++loadId
  loading.value = true
  loadFailed.value = false
  try {
    const result = await merchantApi.orders({ status: active.value, orderNo: appliedOrderNo.value })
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
  appliedOrderNo.value = orderNo.value.trim()
  return load()
}
function resetSearch() {
  orderNo.value = ''
  active.value = ''
  return search()
}
function setStatus(v: string) { active.value = v; load() }
async function createNotice(row: MerchantOrder) {
  form.orderNo = row.order_no
  try { carriers.value = (await merchantApi.carriers()) || [] } catch { /* 已提示 */ }
  visible.value = true
}
async function submit() {
  if (saving.value) return
  saving.value = true
  try {
    await merchantApi.createNotice(form)
    ElMessage.success('已通知物流上门取货')
    visible.value = false
    router.push('/notices')
  } catch { /* 已提示 */ } finally { saving.value = false }
}
watch(() => route.query.orderNo, value => {
  orderNo.value = typeof value === 'string' ? value : ''
  if (orderNo.value) active.value = ''
  void search()
}, { immediate: true })
</script>

<style scoped>
.page-head { display: flex; justify-content: space-between; align-items: center; }
.filter-row { display: flex; gap: 8px; flex-wrap: wrap; }
.chip { padding: 5px 13px; border: 0; border-radius: 16px; font: inherit; font-size: 13px; cursor: pointer; color: #4b5563; background: #f4f5f7; }
.chip.active { background: #e4393c; color: #fff; }
</style>
