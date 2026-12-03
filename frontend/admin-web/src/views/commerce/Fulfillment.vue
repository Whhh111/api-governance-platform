<template>
  <div>
    <div class="page-header">
      <h2>履约与运单</h2>
      <el-space>
        <el-switch v-model="abnormalOnly" active-text="仅看异常" @change="load" />
        <el-button size="small" @click="load">刷新</el-button>
      </el-space>
    </div>

    <el-card shadow="never" header="履约单（按仓拆单，物流域主单）">
      <el-table :data="fulfillments" size="small" stripe v-loading="loading">
        <el-table-column label="履约单号" min-width="160" class-name="mono-num">
          <template #default="{ row }"><span class="mono-num">{{ row.fulfill_no }}</span></template>
        </el-table-column>
        <el-table-column label="订单号" min-width="150" class-name="mono-num">
          <template #default="{ row }">
            <el-link type="primary" @click="$router.push(`/commerce/orders/${row.order_no}`)">{{ row.order_no }}</el-link>
          </template>
        </el-table-column>
        <el-table-column label="仓库" width="100"><template #default="{ row }">{{ row.warehouse_name || row.warehouse_id }}</template></el-table-column>
        <el-table-column label="承运商" width="90"><template #default="{ row }">{{ row.carrier_name || row.carrier_code || '待选' }}</template></el-table-column>
        <el-table-column label="履约状态" width="100">
          <template #default="{ row }">
            <span :class="'status-tag status-tag--' + tt(fulfillStatusMap[row.fulfill_status]?.type)">{{ fulfillStatusMap[row.fulfill_status]?.text }}</span>
          </template>
        </el-table-column>
        <el-table-column label="出库单" width="70" align="center"><template #default="{ row }">{{ row.outbound_count }}</template></el-table-column>
        <el-table-column prop="allocate_time" label="分配时间" width="170" class-name="mono-num" />
        <el-table-column prop="outbound_time" label="出库时间" width="170" class-name="mono-num" />
        <el-table-column label="异常" width="120">
          <template #default="{ row }">
            <span v-if="isAbnormal(row)" class="status-tag status-tag--danger">{{ abnormalText(row) }}</span>
            <span v-else style="color:var(--color-text-tertiary)">—</span>
          </template>
        </el-table-column>
      </el-table>
      <el-empty v-if="!loading && fulfillments.length === 0" description="暂无待分配履约单，支付成功后会自动进入这里" />
    </el-card>

    <el-card shadow="never" header="运单" style="margin-top:14px">
      <el-table :data="waybills" size="small" stripe>
        <el-table-column prop="waybill_no" label="运单号" min-width="160" class-name="mono-num" />
        <el-table-column prop="fulfill_no" label="履约单" min-width="160" class-name="mono-num" />
        <el-table-column prop="carrier_name" label="承运商" width="100" />
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <span :class="'status-tag status-tag--' + tt(waybillStatusMap[row.status]?.type)">{{ waybillStatusMap[row.status]?.text }}</span>
          </template>
        </el-table-column>
        <el-table-column label="轨迹数" width="70" align="center"><template #default="{ row }">{{ row.track_count }}</template></el-table-column>
        <el-table-column label="面单费" width="90" align="right" class-name="amount">
          <template #default="{ row }"><span class="mono-num">¥{{ fen2yuan(row.estimated_fee) }}</span></template>
        </el-table-column>
        <el-table-column prop="create_time" label="创建时间" width="170" class-name="mono-num" />
        <el-table-column label="操作" width="90" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" size="small" @click="viewTrack(row)">轨迹</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <el-drawer v-model="drawer" :title="'轨迹 · ' + (current?.waybill_no || '')" size="460px">
      <div v-if="tracks.length" class="timeline">
        <div v-for="(t, i) in tracks" :key="i" class="timeline-item" :class="i === 0 ? 'timeline-item--latest' : ''">
          <div><span class="timeline-time">{{ t.track_time }}</span> <strong style="margin-left:6px">{{ t.track_desc }}</strong></div>
          <div style="font-size:12px;color:var(--color-text-tertiary)">{{ t.location }}</div>
        </div>
      </div>
      <div v-else class="empty-state">
        承运商暂未回传轨迹，最后同步时间 {{ current?.trackOffset?.last_sync_time || '—' }}
      </div>
    </el-drawer>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { commerceApi, fulfillStatusMap, waybillStatusMap, fen2yuan } from '../../api/commerce'

const loading = ref(false)
const abnormalOnly = ref(false)
const fulfillments = ref<any[]>([])
const waybills = ref<any[]>([])
const drawer = ref(false)
const tracks = ref<any[]>([])
const current = ref<any>(null)

const tt = (t?: string) => (t === 'success' ? 'success' : t === 'warning' ? 'warning' : t === 'danger' ? 'danger' : t === 'neutral' ? 'neutral' : 'info')

function isAbnormal(row: any): boolean {
  if (row.fulfill_status === 0) return true
  if (row.fulfill_status === 10 && row.outbound_count === 0) return true
  if (row.fulfill_status >= 30 && row.outbound_count >= 1 && !hasWaybill(row.fulfill_no)) return true
  return false
}
function abnormalText(row: any): string {
  if (row.fulfill_status === 0) return '待分配超时'
  if (row.fulfill_status === 10) return '已分配未出库'
  return '出库无运单'
}
function hasWaybill(fno: string): boolean {
  return waybills.value.some((w) => w.fulfill_no === fno)
}

async function load() {
  loading.value = true
  try {
    fulfillments.value = (await commerceApi.fulfillments({ abnormal: abnormalOnly.value ? '1' : undefined, limit: 50 })) as unknown as any[] || []
    waybills.value = (await commerceApi.waybills({ limit: 50 })) as unknown as any[] || []
  } finally { loading.value = false }
}

async function viewTrack(row: any) {
  current.value = row
  const detail: any = await commerceApi.waybillDetail(row.waybill_no)
  tracks.value = detail.tracks || []
  drawer.value = true
}

onMounted(load)
</script>
