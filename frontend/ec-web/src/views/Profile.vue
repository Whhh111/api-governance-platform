<template>
  <div>
    <h2 class="section-title">个人中心</h2>
    <el-row :gutter="16">
      <el-col :span="8">
        <div class="page-box">
          <div class="avatar" :style="{ background: levelColor }">{{ (auth.user?.nickname || auth.user?.username || 'U').slice(0, 1) }}</div>
          <h3 style="text-align:center;margin:12px 0 4px">{{ auth.user?.nickname || auth.user?.username }}</h3>
          <div style="text-align:center"><el-tag size="small" :type="levelTag">{{ memberLevelMap[auth.user?.member_level || 'normal'] }}</el-tag></div>
          <el-divider />
          <div class="kv"><span>用户名</span><b>{{ auth.user?.username }}</b></div>
          <div class="kv"><span>手机号</span><b>{{ auth.user?.phone || '-' }}</b></div>
          <div class="kv"><span>所在城市</span><b>{{ auth.user?.city || '-' }}</b></div>
          <div class="kv"><span>账号状态</span><b>{{ auth.user?.status === 'active' ? '正常' : '已禁用' }}</b></div>
          <div class="kv"><span>用户编号</span><b>{{ auth.user?.id }}</b></div>
          <router-link class="interest-link" to="/interests">管理我的兴趣 →</router-link>
        </div>
      </el-col>

      <el-col :span="16">
        <div class="page-box" style="margin-bottom:16px">
          <h3 class="box-title">我的消费概览</h3>
          <el-row :gutter="12">
            <el-col :span="8"><div class="stat-box"><b>{{ orders.length }}</b><span>累计订单</span></div></el-col>
            <el-col :span="8"><div class="stat-box"><b>¥{{ money(totalSpent) }}</b><span>累计消费</span></div></el-col>
            <el-col :span="8"><div class="stat-box"><b>¥{{ money(avgOrder) }}</b><span>客单价</span></div></el-col>
          </el-row>
        </div>

        <div class="page-box">
          <div style="display:flex;justify-content:space-between;align-items:center;margin-bottom:12px">
            <h3 class="box-title" style="margin:0;border:0;padding:0">最近订单</h3>
            <router-link to="/orders" style="color:#e4393c;font-size:13px">查看全部 →</router-link>
          </div>
          <el-table :data="orders.slice(0, 5)" size="small">
            <el-table-column prop="order_no" label="订单号" width="200" />
            <el-table-column label="金额" width="130"><template #default="{ row }"><span class="price">¥{{ money(row.pay_amount) }}</span></template></el-table-column>
            <el-table-column label="状态" width="100"><template #default="{ row }">{{ orderStatusMap[row.status] || '状态未知' }}</template></el-table-column>
            <el-table-column prop="created_at" label="下单时间" />
          </el-table>
          <div v-if="!orders.length" class="empty-box" style="padding:30px 0">还没有订单</div>
        </div>
      </el-col>
    </el-row>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted } from 'vue'
import { shopApi } from '../api'
import { auth } from '../store/auth'
import { memberLevelMap, orderStatusMap, money } from '../utils/format'

const orders = ref<any[]>([])
const levelColors: Record<string, string> = {
  normal: '#94a3b8', silver: '#64748b', gold: '#f59e0b', platinum: '#6366f1'
}
const levelColor = computed(() => levelColors[auth.user?.member_level || 'normal'])
const levelTag = computed(() => auth.user?.member_level === 'gold' ? 'warning' : auth.user?.member_level === 'platinum' ? 'primary' : 'info')

const validOrders = computed(() => orders.value.filter((o: any) => ['paid', 'shipped', 'completed'].includes(o.status)))
const totalSpent = computed(() => validOrders.value.reduce((s: number, o: any) => s + Number(o.pay_amount || 0), 0))
const avgOrder = computed(() => validOrders.value.length ? totalSpent.value / validOrders.value.length : 0)

onMounted(async () => { orders.value = (await shopApi.myOrders()) || [] })
</script>

<style scoped>
.avatar { width: 72px; height: 72px; border-radius: 50%; margin: 6px auto 0; color: #fff; font-size: 30px; font-weight: 700; display: flex; align-items: center; justify-content: center; }
.kv { display: flex; padding: 6px 0; font-size: 13px; }
.kv span { width: 80px; color: #909399; flex-shrink: 0; }
.kv b { font-weight: 500; }
.interest-link { display: inline-block; margin-top: 12px; color: #b6252b; font-size: 13px; }
.box-title { font-size: 16px; margin: 0 0 16px; padding-bottom: 12px; border-bottom: 1px solid #eef0f4; }
.stat-box { background: #f8fafc; border-radius: 9px; padding: 16px; text-align: center; display: flex; flex-direction: column; }
.stat-box b { font-size: 20px; color: #e4393c; }
.stat-box span { font-size: 12px; color: #909399; margin-top: 5px; }
</style>
