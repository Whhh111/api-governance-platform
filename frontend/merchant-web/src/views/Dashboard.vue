<template>
  <div>
    <h2 class="section-title">经营概览</h2>
    <div class="stat-grid">
      <div class="stat-box"><b>{{ d.products || 0 }}</b><span>商品总数</span></div>
      <div class="stat-box"><b>{{ d.onSale || 0 }}</b><span>在售商品</span></div>
      <div class="stat-box"><b>{{ d.pendingShip || 0 }}</b><span>待发货订单</span></div>
      <div class="stat-box"><b>¥{{ money(d.gmv) }}</b><span>累计成交额</span></div>
    </div>

    <div class="stat-grid" style="grid-template-columns:repeat(3,1fr)">
      <div class="stat-box"><b>{{ d.orders || 0 }}</b><span>订单总数</span></div>
      <div class="stat-box"><b>{{ d.notices || 0 }}</b><span>取货通知</span></div>
      <div class="stat-box"><b>{{ d.pendingNotices || 0 }}</b><span>待物流受理</span></div>
    </div>

    <div class="page-box">
      <h3 class="box-title">快速操作</h3>
      <el-row :gutter="12">
        <el-col :span="6"><el-button style="width:100%" @click="syncProducts">同步商品</el-button></el-col>
        <el-col :span="6"><el-button style="width:100%" @click="syncOrders">同步订单</el-button></el-col>
        <el-col :span="6"><el-button style="width:100%" type="primary" @click="router.push('/notices')">通知物流取货</el-button></el-col>
        <el-col :span="6"><el-button style="width:100%" @click="router.push('/logistics')">更新物流位置</el-button></el-col>
      </el-row>
    </div>

    <div class="page-box" style="margin-top:16px">
      <h3 class="box-title">微服务注册状态（服务发现）</h3>
      <el-table :data="serviceRows" size="small">
        <el-table-column prop="name" label="服务名" width="220" />
        <el-table-column prop="instances" label="实例地址" />
        <el-table-column label="状态" width="100"><template #default><el-tag type="success" size="small">已注册</el-tag></template></el-table-column>
      </el-table>
      <div v-if="!serviceRows.length" class="empty-box" style="padding:20px 0">注册中心未启动或暂无服务实例</div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { merchantApi, money } from '../api'

const router = useRouter()
const d = ref<any>({})
const discovery = ref<any>({})

const svcText = (v: string) => ({ 'merchant-api': '商户服务', 'test-api': '电商服务', 'logistics-api': '物流服务', 'reconcile-api': '对账服务', 'admin-api': '管理服务', 'commerce-api': '电商中台', nacos: '注册中心' } as any)[v] || v
const serviceRows = computed(() => {
  const out: any[] = []
  const services: string[] = discovery.value.services || []
  for (const s of services) out.push({ name: svcText(s), instances: '—' })
  for (const [k, v] of Object.entries(discovery.value)) {
    if (k === 'services' || !v || typeof v !== 'object') continue
    const inst = (v as any).instances || []
    const row = out.find((r) => r.name === (v as any).serviceName)
    if (row) row.instances = inst.join(', ') || '—'
  }
  return out
})

async function load() {
  d.value = (await merchantApi.overview()) || {}
  try { discovery.value = (await merchantApi.discovery()) || {} } catch { /* 忽略 */ }
}
async function syncProducts() { await merchantApi.syncProducts(); ElMessage.success('商品已同步'); load() }
async function syncOrders() { await merchantApi.syncOrders(); ElMessage.success('订单已同步'); load() }

onMounted(load)
</script>
