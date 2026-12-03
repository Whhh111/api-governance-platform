<template>
  <div>
    <div class="page-header">
      <h2>订单列表</h2>
      <el-button size="small" @click="load">刷新</el-button>
    </div>

    <!-- 筛选区：默认全部展开（规范） -->
    <el-card shadow="never" class="search-card">
      <el-form :inline="true" :model="query" size="small">
        <el-form-item label="订单号">
          <el-input v-model="query.orderNo" placeholder="如 SO 开头的订单号" clearable style="width: 180px" @keyup.enter="load" />
        </el-form-item>
        <el-form-item label="订单状态">
          <el-select v-model="query.orderStatus" clearable placeholder="全部" style="width: 120px">
            <el-option v-for="(v, k) in orderStatusMap" :key="k" :label="v.text" :value="Number(k)" />
          </el-select>
        </el-form-item>
        <el-form-item label="支付状态">
          <el-select v-model="query.payStatus" clearable placeholder="全部" style="width: 120px">
            <el-option v-for="(v, k) in payStatusMap" :key="k" :label="v.text" :value="Number(k)" />
          </el-select>
        </el-form-item>
        <el-form-item label="发货状态">
          <el-select v-model="query.shipStatus" clearable placeholder="全部" style="width: 120px">
            <el-option v-for="(v, k) in shipStatusMap" :key="k" :label="v.text" :value="Number(k)" />
          </el-select>
        </el-form-item>
        <el-form-item label="仅看异常">
          <el-switch v-model="query.abnormal" active-value="1" inactive-value="" />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="() => { page = 1; load() }">查询</el-button>
          <el-button @click="reset">重置</el-button>
        </el-form-item>
      </el-form>
    </el-card>

    <el-card shadow="never" style="margin-top: 14px">
      <el-table :data="rows" size="small" stripe v-loading="loading">
        <el-table-column prop="order_no" label="订单号" min-width="160" class-name="mono-num">
          <template #default="{ row }">
            <el-link type="primary" @click="goDetail(row.order_no)">{{ row.order_no }}</el-link>
          </template>
        </el-table-column>
        <el-table-column prop="user_id" label="用户" width="80" align="center" />
        <!-- 三状态标签并排：不一个 status 扛所有 -->
        <el-table-column label="状态（支付/发货/售后）" min-width="230">
          <template #default="{ row }">
            <span :class="'status-tag status-tag--' + tagType(payStatusMap[row.pay_status]?.type || 'neutral')">{{ payStatusMap[row.pay_status]?.text }}</span>
            <span :class="'status-tag status-tag--' + tagType(orderStatusMap[row.order_status]?.type || 'neutral')" style="margin-left:4px">{{ orderStatusMap[row.order_status]?.text }}</span>
            <span :class="'status-tag status-tag--' + tagType(shipStatusMap[row.ship_status]?.type || 'neutral')" style="margin-left:4px">{{ shipStatusMap[row.ship_status]?.text }}</span>
            <span v-if="row.after_sale_status === 10" class="status-tag status-tag--warning" style="margin-left:4px">售后中</span>
          </template>
        </el-table-column>
        <el-table-column label="实付金额" width="110" align="right" class-name="amount">
          <template #default="{ row }"><span class="mono-num">¥{{ fen2yuan(row.pay_amount) }}</span></template>
        </el-table-column>
        <el-table-column prop="fulfill_count" label="履约单" width="70" align="center" />
        <el-table-column prop="waybill_count" label="运单" width="60" align="center" />
        <el-table-column prop="create_time" label="下单时间" width="170" class-name="mono-num" />
        <el-table-column label="操作" width="150" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" size="small" @click="goDetail(row.order_no)">详情</el-button>
            <el-button v-if="row.order_status === 0" link type="danger" size="small" @click="doCancel(row)">取消</el-button>
            <el-button v-if="row.order_status === 70" link type="success" size="small" @click="doConfirm(row)">确认收货</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-empty v-if="!loading && rows.length === 0" description="暂无订单，用户支付成功后会自动进入这里" />
      <div style="display:flex;justify-content:flex-end;margin-top:12px">
        <el-pagination v-model:current-page="page" v-model:page-size="size" :page-sizes="[20, 50, 100]" :total="total"
          layout="total, sizes, prev, pager, next" small @size-change="load" @current-change="load" />
      </div>
    </el-card>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { commerceApi, orderStatusMap, payStatusMap, shipStatusMap, fen2yuan } from '../../api/commerce'

const router = useRouter()
const loading = ref(false)
const rows = ref<any[]>([])
const page = ref(1)
const size = ref(50)
const total = ref(0)
const query = ref<any>({ orderNo: '', orderStatus: '', payStatus: '', shipStatus: '', abnormal: '' })

function tagType(t: string): string {
  return t === 'success' ? 'success' : t === 'warning' ? 'warning' : t === 'danger' ? 'danger' : t === 'neutral' ? 'neutral' : 'info'
}

async function load() {
  loading.value = true
  try {
    rows.value = (await commerceApi.orders({
      orderNo: query.value.orderNo || undefined,
      orderStatus: query.value.orderStatus || undefined,
      payStatus: query.value.payStatus || undefined,
      shipStatus: query.value.shipStatus || undefined,
      abnormal: query.value.abnormal || undefined,
      page: page.value, size: size.value
    })) as unknown as any[] || []
    // 后端未返回总数：用"满页视为还有下一页"近似，保证翻页可用
    total.value = rows.value.length < size.value
      ? (page.value - 1) * size.value + rows.value.length
      : page.value * size.value + 1
  } finally { loading.value = false }
}

function reset() { query.value = { orderNo: '', orderStatus: '', payStatus: '', shipStatus: '', abnormal: '' }; page.value = 1; load() }
function goDetail(no: string) { router.push(`/commerce/orders/${no}`) }

async function doCancel(row: any) {
  await ElMessageBox.confirm(
    `将取消订单 ${row.order_no}，已预扣库存将立即释放，该操作不可恢复。`,
    '取消订单（二次确认）', { type: 'warning' }
  ).catch(e=>{if(e!=="cancel"&&e!=="close")throw e})
  await commerceApi.cancelOrder(row.order_no, '运营取消')
  ElMessage.success('订单已取消，库存已释放')
  load()
}

async function doConfirm(row: any) {
  await ElMessageBox.confirm('确认收货后订单将推进为「已完成」，不可撤销。', '确认收货（二次确认）', { type: 'warning' }).catch(e=>{if(e!=="cancel"&&e!=="close")throw e})
  await commerceApi.confirmOrder(row.order_no)
  ElMessage.success('订单已完成')
  load()
}

onMounted(load)
</script>
