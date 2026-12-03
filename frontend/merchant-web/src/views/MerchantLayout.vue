<template>
  <div class="mc-layout">
    <aside class="mc-sidebar">
      <div class="mc-logo"><span class="logo-mark">商</span><span>商家中心</span></div>
      <el-menu :default-active="route.path" router class="mc-menu">
        <el-menu-item v-if="auth.inShopScope" :index="`/shops/${auth.merchantId}`"><el-icon><Shop /></el-icon><span>店铺后台</span></el-menu-item>
        <template v-if="!auth.supportOnly && !auth.inShopScope">
        <el-menu-item index="/"><el-icon><DataAnalysis /></el-icon><span>经营概览</span></el-menu-item>
        <el-menu-item v-if="auth.canManageShop" index="/shop"><el-icon><Shop /></el-icon><span>店铺管理</span></el-menu-item>
        <el-menu-item index="/products"><el-icon><Goods /></el-icon><span>商品管理</span></el-menu-item>
        <el-menu-item index="/flash-sale"><el-icon><Timer /></el-icon><span>限时抢购</span></el-menu-item>
        </template>
        <template v-if="!auth.supportOnly">
        <el-menu-item index="/orders"><el-icon><Tickets /></el-icon><span>订单管理</span></el-menu-item>
        <el-menu-item index="/notices"><el-icon><Bell /></el-icon><span>取货通知</span></el-menu-item>
        </template>
        <template v-if="!auth.supportOnly && !auth.inShopScope">
        <el-menu-item index="/logistics"><el-icon><Van /></el-icon><span>物流管理</span></el-menu-item>
        <el-menu-item index="/support/logistics"><span>物流客服</span></el-menu-item>
        <el-menu-item index="/logs"><el-icon><Document /></el-icon><span>操作日志</span></el-menu-item>
        </template>
        <el-menu-item index="/support/commerce"><span>电商客服</span></el-menu-item>
      </el-menu>
      <div v-if="!auth.supportOnly && !auth.inShopScope" class="side-foot">
        <div class="muted" style="font-size:12px;padding:12px">注册中心 服务注册</div>
        <div class="svc-tags">
          <span v-for="s in services" :key="s" class="svc-tag">● {{ svcText(s) }}</span>
        </div>
      </div>
    </aside>

    <div class="mc-main">
      <header class="mc-header">
        <div class="crumb">云商城 / 商家中心 / <b>{{ route.meta.title || '经营概览' }}</b></div>
        <div class="header-right">
          <OrderNotifications v-if="!auth.supportOnly" :key="auth.merchantId" />
          <span class="muted" style="font-size:13px">{{ auth.account?.shop_name }}</span>
          <el-dropdown @command="onCommand">
            <span class="user-chip">{{ auth.account?.real_name || auth.account?.username }} <el-icon><ArrowDown /></el-icon></span>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item command="ec">买家端商城</el-dropdown-item>
                <el-dropdown-item v-if="auth.inShopScope" command="leave-shop">退出当前店铺</el-dropdown-item>
                <el-dropdown-item command="logout" divided>退出登录</el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </div>
      </header>
      <main class="mc-content"><router-view /></main>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { auth } from '../store/auth'
import { merchantApi } from '../api'
import OrderNotifications from '../components/OrderNotifications.vue'

const route = useRoute()
const router = useRouter()
const svcText = (v: string) => ({ 'merchant-api': '商户服务', 'test-api': '电商服务', 'logistics-api': '物流服务', 'reconcile-api': '对账服务', 'admin-api': '管理服务', 'commerce-api': '电商中台', nacos: '注册中心' } as any)[v] || v
const services = ref<string[]>([])

function onCommand(cmd: string) {
  if (cmd === 'logout') { auth.logout(); ElMessage.success('已退出'); router.push('/login') }
  else if (cmd === 'leave-shop') { auth.clearShopScope(); router.replace('/') }
  else if (cmd === 'ec') window.open('http://localhost:5174', '_blank')
}

onMounted(async () => {
  if (auth.supportOnly || auth.inShopScope) return
  try {
    const d: any = await merchantApi.discovery()
    services.value = d.services || []
  } catch { /* 服务未启动时忽略 */ }
})
</script>

<style scoped>
.mc-layout { display: flex; min-height: 100vh; }
.mc-sidebar { width: 220px; background: #1f2937; color: #fff; display: flex; flex-direction: column; flex-shrink: 0; }
.mc-logo { height: 64px; display: flex; align-items: center; gap: 10px; padding: 0 20px; font-size: 18px; font-weight: 700; border-bottom: 1px solid #374151; }
.logo-mark { width: 30px; height: 30px; border-radius: 8px; background: linear-gradient(135deg,#ff6a3d,#e4393c); display: flex; align-items: center; justify-content: center; font-size: 16px; }
.mc-menu { background: transparent; border: 0; flex: 1; }
.mc-menu :deep(.el-menu-item) { color: #cbd5e1; }
.mc-menu :deep(.el-menu-item.is-active) { background: #374151; color: #fff; }
.mc-menu :deep(.el-menu-item:hover) { background: #374151; color: #fff; }
.side-foot { border-top: 1px solid #374151; padding-bottom: 16px; }
.svc-tags { display: flex; flex-direction: column; gap: 4px; padding: 0 16px; }
.svc-tag { font-size: 11px; color: #86efac; }
.mc-main { flex: 1; display: flex; flex-direction: column; min-width: 0; }
.mc-header { height: 64px; background: #fff; border-bottom: 1px solid #e8ecf2; display: flex; align-items: center; justify-content: space-between; padding: 0 24px; }
.crumb { font-size: 13px; color: #6b7280; }
.header-right { display: flex; align-items: center; gap: 16px; }
.user-chip { display: inline-flex; align-items: center; gap: 4px; cursor: pointer; font-size: 14px; outline: none; }
.mc-content { flex: 1; padding: 22px 24px 40px; }
</style>
