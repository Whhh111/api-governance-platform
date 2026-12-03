<template>
  <div>
    <div class="page-head">
      <h2 class="section-title">订单管理</h2>
      <div>
        <el-button @click="sync">同步电商订单</el-button>
        <el-button @click="load">刷新</el-button>
      </div>
    </div>
    <div class="page-box">
      <div class="filter-row">
        <span v-for="s in tabs" :key="s.value" :class="['chip', { active: active === s.value }]" @click="setStatus(s.value)">{{ s.label }}</span>
      </div>
      <el-table :data="rows" size="small" style="margin-top:14px">
        <el-table-column prop="order_no" label="订单号" width="210" />
        <el-table-column prop="buyer_name" label="买家" width="100" />
        <el-table-column label="金额" width="120"><template #default="{ row }"><span class="price">¥{{ money(row.total_amount) }}</span></template></el-table-column>
        <el-table-column label="状态" width="100"><template #default="{ row }"><el-tag size="small">{{ orderStatusMap[row.status] || row.status }}</el-tag></template></el-table-column>
        <el-table-column prop="receiver" label="收货人" width="100" />
        <el-table-column prop="address" label="收货地址" min-width="200" show-overflow-tooltip />
        <el-table-column prop="order_time" label="下单时间" width="170" />
        <el-table-column label="操作" width="150" fixed="right">
          <template #default="{ row }">
            <el-button v-if="row.status === 'pending_ship'" link type="primary" @click="createNotice(row)">通知取货</el-button>
            <el-button v-else link type="info" @click="router.push('/notices')">查看通知</el-button>
          </template>
        </el-table-column>
      </el-table>
      <div v-if="!rows.length" class="empty-box">暂无订单，先点「同步电商订单」</div>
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
import { ref, reactive, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { merchantApi, orderStatusMap, money } from '../api'

const router = useRouter()
const rows = ref<any[]>([])
const active = ref('')
const visible = ref(false)
const saving = ref(false)
const carriers = ref<any[]>([])
const tabs = [
  { value: '', label: '全部' }, { value: 'pending_ship', label: '待发货' },
  { value: 'shipped', label: '已发货' }, { value: 'completed', label: '已完成' },
  { value: 'cancelled', label: '已取消' }
]
const form = reactive({
  orderNo: '', carrierCode: 'SF', warehouseName: '华北一号仓', pickupAddress: '北京市顺义区物流园A区1号仓',
  contactName: '仓管员', contactPhone: '13900000001', expectPickupAt: '', remark: ''
})

async function load() { rows.value = (await merchantApi.orders(active.value)) || [] }
function setStatus(v: string) { active.value = v; load() }
async function sync() { await merchantApi.syncOrders(); ElMessage.success('同步完成'); load() }
async function createNotice(row: any) {
  form.orderNo = row.order_no
  try { carriers.value = (await merchantApi.carriers()) || [] } catch { /* 已提示 */ }
  visible.value = true
}
async function submit() {
  saving.value = true
  try {
    await merchantApi.createNotice(form)
    ElMessage.success('已通知物流上门取货')
    visible.value = false
    router.push('/notices')
  } catch { /* 已提示 */ } finally { saving.value = false }
}
onMounted(load)
</script>

<style scoped>
.page-head { display: flex; justify-content: space-between; align-items: center; }
.filter-row { display: flex; gap: 8px; flex-wrap: wrap; }
.chip { padding: 5px 13px; border-radius: 16px; font-size: 13px; cursor: pointer; color: #4b5563; background: #f4f5f7; }
.chip.active { background: #e4393c; color: #fff; }
</style>
