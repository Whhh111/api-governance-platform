<template>
  <div class="shop-layout">
    <header class="shop-header">
      <div class="shop-container header-inner">
        <router-link to="/" class="brand">
          <span class="brand-mark">云</span>
          <span>云商城</span>
        </router-link>

        <nav class="nav-links">
          <router-link to="/" :class="{ active: route.path === '/' }">首页</router-link>
          <router-link to="/orders" :class="{ active: route.path.startsWith('/order') }">我的订单</router-link>
          <router-link to="/logistics" :class="{ active: route.path === '/logistics' }">物流跟踪</router-link>
        </nav>

        <div class="header-search">
          <el-input v-model="keyword" placeholder="搜索商品" clearable @keyup.enter="doSearch">
            <template #prefix><el-icon><Search /></el-icon></template>
          </el-input>
        </div>

        <div class="header-actions">
          <el-badge :value="auth.cartCount || 0" :hidden="!auth.cartCount" :max="99">
            <el-button text @click="router.push('/cart')">
              <el-icon :size="20"><ShoppingCart /></el-icon>&nbsp;购物车
            </el-button>
          </el-badge>
          <el-dropdown v-if="auth.isLogin" @command="onCommand">
            <span class="user-chip">
              <el-icon><User /></el-icon>&nbsp;{{ auth.user?.nickname || auth.user?.username }}
              <el-icon><ArrowDown /></el-icon>
            </span>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item command="profile">个人中心</el-dropdown-item>
                <el-dropdown-item command="orders">我的订单</el-dropdown-item>
                <el-dropdown-item command="logout" divided>退出登录</el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
          <el-button v-else type="primary" size="small" @click="router.push('/login')">登录 / 注册</el-button>
        </div>
      </div>
    </header>

    <main class="shop-container shop-main">
      <router-view />
    </main>

    <footer class="shop-footer">
      <div class="shop-container">
        <span>云商城 · 电商演示系统</span>
        <span class="muted">数据来自 test-api (8081) / ecommerce_demo · JWT 鉴权</span>
      </div>
    </footer>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { auth } from '../store/auth'
import { shopApi } from '../api'

const route = useRoute()
const router = useRouter()
const keyword = ref('')

function doSearch() {
  router.push({ path: '/', query: { keyword: keyword.value } })
}

function onCommand(cmd: string) {
  if (cmd === 'profile') router.push('/profile')
  else if (cmd === 'orders') router.push('/orders')
  else if (cmd === 'logout') {
    auth.logout()
    ElMessage.success('已退出登录')
    router.push('/login')
  }
}

async function refreshCart() {
  if (!auth.isLogin) return
  try {
    const res: any = await shopApi.cart()
    auth.setCartCount(res.count || 0)
  } catch { /* 401 已由拦截器处理 */ }
}

onMounted(refreshCart)
</script>

<style scoped>
.shop-layout { min-height: 100vh; display: flex; flex-direction: column; }
.shop-header { background: #fff; border-bottom: 1px solid #e8ecf2; position: sticky; top: 0; z-index: 20; }
.header-inner { height: 66px; display: flex; align-items: center; gap: 28px; }
.brand { display: flex; align-items: center; gap: 9px; font-size: 20px; font-weight: 800; color: #e4393c; white-space: nowrap; }
.brand-mark { width: 32px; height: 32px; border-radius: 9px; background: linear-gradient(135deg,#ff6a3d,#e4393c); color: #fff; display: flex; align-items: center; justify-content: center; font-size: 17px; }
.nav-links { display: flex; gap: 22px; font-size: 14px; white-space: nowrap; }
.nav-links a { color: #4b5563; }
.nav-links a.active, .nav-links a:hover { color: #e4393c; font-weight: 600; }
.header-search { flex: 1; max-width: 340px; margin-left: auto; }
.header-actions { display: flex; align-items: center; gap: 14px; white-space: nowrap; }
.user-chip { display: inline-flex; align-items: center; gap: 3px; cursor: pointer; font-size: 14px; color: #374151; outline: none; }
.shop-main { flex: 1; padding-top: 22px; padding-bottom: 40px; }
.shop-footer { border-top: 1px solid #e8ecf2; background: #fff; padding: 20px 0; font-size: 12px; color: #6b7280; }
.shop-footer .shop-container { display: flex; justify-content: space-between; }
</style>
