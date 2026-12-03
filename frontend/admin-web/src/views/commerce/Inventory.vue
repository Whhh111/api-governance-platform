<template>
  <div>
    <div class="page-header">
      <h2>库存总览</h2>
      <el-space>
        <el-button size="small" @click="load">刷新</el-button>
        <el-button size="small" @click="showFlows = !showFlows">{{ showFlows ? '隐藏流水' : '查看流水' }}</el-button>
      </el-space>
    </div>

    <el-card shadow="never">
      <el-table :data="rows" size="small" stripe v-loading="loading">
        <el-table-column label="SKU" min-width="130">
          <template #default="{ row }"><span class="mono-num">{{ row.sku_code }}</span></template>
        </el-table-column>
        <el-table-column prop="title" label="商品" min-width="150" />
        <el-table-column label="仓库" width="110">
          <template #default="{ row }">{{ row.warehouse_name }} <span class="mono-num" style="color:var(--color-text-tertiary)">#{{ row.warehouse_id }}</span></template>
        </el-table-column>
        <el-table-column prop="total_qty" label="现货总量" width="90" align="right" />
        <el-table-column prop="locked_qty" label="锁定" width="80" align="right" />
        <el-table-column prop="safety_qty" label="安全库存" width="90" align="right" />
        <!-- 可售高亮：一眼解释"可售 0 但现货 10" -->
        <el-table-column label="可售" width="90" align="right">
          <template #default="{ row }">
            <span class="mono-num" :style="{ color: row.available_qty === 0 ? 'var(--color-danger)' : 'var(--color-success)', fontWeight: 600 }">{{ row.available_qty }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="version" label="版本号" width="80" align="center" class-name="mono-num" />
        <el-table-column prop="update_time" label="更新时间" width="170" class-name="mono-num" />
        <el-table-column label="操作" width="110" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" size="small" @click="openFlows(row)">查看流水</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <el-card v-if="showFlows" shadow="never" header="库存流水（append-only，唯一键幂等）" style="margin-top:14px">
      <el-table :data="flows" size="small" :max-height="420">
        <el-table-column prop="flow_no" label="流水号" min-width="160" class-name="mono-num" />
        <el-table-column prop="sku_code" label="SKU" width="120" class-name="mono-num" />
        <el-table-column label="类型" width="90">
          <template #default="{ row }">
            <span :class="'status-tag ' + flowTag(row.biz_type)">{{ flowText(row.biz_type) }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="biz_no" label="业务单号" min-width="160" class-name="mono-num" />
        <el-table-column label="变化" width="80" align="right">
          <template #default="{ row }">
            <span :class="row.change_qty < 0 ? 'amount--negative' : ''" class="mono-num">{{ row.change_qty > 0 ? '+' : '' }}{{ row.change_qty }}</span>
          </template>
        </el-table-column>
        <el-table-column label="before → after" width="130" align="right" class-name="mono-num">
          <template #default="{ row }">{{ row.before_qty }} → {{ row.after_qty }}</template>
        </el-table-column>
        <el-table-column prop="create_time" label="时间" width="170" class-name="mono-num" />
      </el-table>
    </el-card>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { commerceApi } from '../../api/commerce'

const loading = ref(false)
const rows = ref<any[]>([])
const flows = ref<any[]>([])
const showFlows = ref(false)

const flowText = (t: number) => ({ 1: '锁定', 2: '确认扣减', 3: '释放', 7: '质检回补' } as any)[t] || ('类型' + t)
const flowTag = (t: number) => ({ 1: 'status-tag--warning', 2: 'status-tag--danger', 3: 'status-tag--info', 7: 'status-tag--success' } as any)[t] || 'status-tag--neutral'

async function load() {
  loading.value = true
  try { rows.value = (await commerceApi.inventory()) as unknown as any[] || [] } finally { loading.value = false }
}

async function openFlows(row: any) {
  showFlows.value = true
  flows.value = (await commerceApi.inventoryFlows({ skuId: row.sku_id, limit: 50 })) as unknown as any[] || []
}

onMounted(load)
</script>
