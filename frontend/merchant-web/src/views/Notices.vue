<template>
  <div>
    <h2 class="section-title">取货通知</h2>
    <el-tabs v-model="tab">
      <el-tab-pane label="商户侧通知" name="merchant" />
      <el-tab-pane label="物流侧待办" name="logistics" />
    </el-tabs>

    <div class="page-box" v-if="tab === 'merchant'">
      <div style="margin-bottom:14px"><el-button @click="load">刷新</el-button></div>
      <el-table :data="notices" size="small">
        <el-table-column prop="notice_no" label="通知单号" width="200" />
        <el-table-column prop="order_no" label="订单号" width="200" />
        <el-table-column prop="carrier_name" label="快递商" width="110" />
        <el-table-column prop="warehouse_name" label="取货仓库" width="130" />
        <el-table-column prop="contact_name" label="联系人" width="100" />
        <el-table-column prop="expect_pickup_at" label="期望取货" width="170" />
        <el-table-column label="状态" width="100"><template #default="{ row }"><el-tag size="small">{{ noticeStatusMap[row.status] || row.status }}</el-tag></template></el-table-column>
        <el-table-column prop="created_at" label="创建时间" width="170" />
      </el-table>
      <div v-if="!notices.length" class="empty-box">暂无取货通知，可在订单管理中创建</div>
    </div>

    <div class="page-box" v-else>
      <div style="margin-bottom:14px"><el-button @click="load">刷新</el-button></div>
      <el-table :data="lgNotices" size="small">
        <el-table-column prop="notice_no" label="通知单号" width="200" />
        <el-table-column prop="order_no" label="订单号" width="190" />
        <el-table-column prop="carrier_code" label="快递商编码" width="110" />
        <el-table-column prop="warehouse_name" label="取货仓库" width="130" />
        <el-table-column prop="pickup_address" label="取货地址" min-width="180" show-overflow-tooltip />
        <el-table-column label="状态" width="100"><template #default="{ row }"><el-tag :type="row.status === 'pending' ? 'warning' : 'success'" size="small">{{ noticeStatusMap[row.status] || row.status }}</el-tag></template></el-table-column>
        <el-table-column label="操作" width="180" fixed="right">
          <template #default="{ row }">
            <el-button v-if="row.status === 'pending'" link type="primary" @click="accept(row)">受理</el-button>
            <el-button v-if="row.status === 'accepted'" link type="success" @click="pickup(row)">上门取货</el-button>
            <span v-if="row.status === 'picked_up'" class="muted" style="font-size:12px">已完成</span>
          </template>
        </el-table-column>
      </el-table>
      <div v-if="!lgNotices.length" class="empty-box">物流侧暂无待办</div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { merchantApi } from '../api'

const tab = ref('merchant')
const notices = ref<any[]>([])
const lgNotices = ref<any[]>([])
const noticeStatusMap: Record<string, string> = {
  pending: '待受理', accepted: '已受理', picked_up: '已取货', shipped: '已发货', cancelled: '已取消'
}

async function load() {
  if (tab.value === 'merchant') notices.value = (await merchantApi.notices()) || []
  else lgNotices.value = (await merchantApi.pickupNotices()) || []
}
async function accept(row: any) { await merchantApi.acceptNotice(row.id); ElMessage.success('已受理'); load() }
async function pickup(row: any) { await merchantApi.pickup(row.id); ElMessage.success('取货完成，运单已生成'); load() }

watch(tab, load)
onMounted(load)
</script>
