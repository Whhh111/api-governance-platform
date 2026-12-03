<template>
  <div class="page-box" v-if="p">
    <el-breadcrumb separator="/" style="margin-bottom: 20px">
      <el-breadcrumb-item><router-link to="/">首页</router-link></el-breadcrumb-item>
      <el-breadcrumb-item>{{ p.category_name }}</el-breadcrumb-item>
      <el-breadcrumb-item>{{ p.name }}</el-breadcrumb-item>
    </el-breadcrumb>

    <el-row :gutter="32">
      <el-col :span="10">
        <ProductPhoto class="detail-thumb" :product="p" eager />
      </el-col>
      <el-col :span="14">
        <h1 class="detail-name">{{ p.name }}</h1>
        <div class="detail-sub muted">{{ p.brand }} · 商品编码 {{ p.sku }} · {{ p.category_name }}</div>
        <div v-if="p.shop_id" class="detail-shop">
          <router-link :to="`/shops/${p.shop_id}`">{{ p.shop_name }}</router-link>
          <BuyerSupport :key="p.shop_id" queue="commerce" :shop-id="p.shop_id" :shop-name="p.shop_name" />
        </div>

        <div class="price-panel">
          <div><span class="muted" style="font-size:13px">售价</span><div class="price" style="font-size:30px"><span class="price-symbol">¥</span>{{ money(p.price) }}</div></div>
          <div v-if="p.original_price"><span class="muted" style="font-size:13px">原价</span><div class="old-price" style="font-size:18px">¥{{ money(p.original_price) }}</div></div>
          <div><span class="muted" style="font-size:13px">评分</span><div style="font-size:18px;color:#f59e0b">⭐ {{ p.rating }}</div></div>
        </div>

        <div class="detail-row"><span class="detail-label">库存</span><span>{{ p.stock }} 件</span></div>
        <div class="detail-row"><span class="detail-label">销量</span><span>已售 {{ p.sales }} 件</span></div>
        <div class="detail-row"><span class="detail-label">状态</span><el-tag :type="p.status === 'on_sale' ? 'success' : 'info'" size="small">{{ p.status === 'on_sale' ? '在售' : '已下架' }}</el-tag></div>

        <div class="detail-row" style="margin-top: 18px">
          <span class="detail-label">数量</span>
          <el-input-number v-model="quantity" :min="1" :max="p.stock" />
          <span class="muted" style="margin-left:12px;font-size:12px">小计 ¥{{ money(p.price * quantity) }}</span>
        </div>

        <div class="detail-actions">
          <el-button type="primary" size="large" :disabled="p.status !== 'on_sale'" @click="addToCart">
            <el-icon><ShoppingCart /></el-icon>&nbsp;加入购物车
          </el-button>
          <el-button size="large" :disabled="p.status !== 'on_sale'" @click="buyNow">立即购买</el-button>
        </div>
      </el-col>
    </el-row>
  </div>
  <div v-else class="page-box empty-box">加载中...</div>
</template>

<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { catalogApi, shopApi } from '../api'
import ProductPhoto from '../components/ProductPhoto.vue'
import BuyerSupport from './BuyerSupport.vue'
import { auth } from '../store/auth'
import { money } from '../utils/format'

const route = useRoute()
const router = useRouter()
const p = ref<any>(null)
const quantity = ref(1)

async function syncCartCount() {
  const cart: any = await shopApi.cart()
  auth.setCartCount(cart.count || 0)
}

async function addToCart() {
  try {
    await shopApi.addCart({ productId: p.value.id, quantity: quantity.value })
    await syncCartCount()
    ElMessage.success('已加入购物车')
  } catch { /* 拦截器已提示 */ }
}

async function buyNow() {
  await addToCart()
  router.push('/cart')
}

onMounted(async () => {
  p.value = await catalogApi.product(Number(route.params.id))
})
</script>

<style scoped>
.detail-thumb { height: 360px; border: 1px solid #eef0f4; border-radius: 12px; padding: 16px; font-size: 140px; }
.detail-name { font-size: 23px; margin: 0 0 8px; line-height: 1.4; }
.detail-sub { font-size: 13px; margin-bottom: 18px; }
.detail-shop { display: flex; align-items: center; gap: 16px; margin-bottom: 16px; font-size: 14px; }
.detail-shop a:hover { color: #e4393c; }
.price-panel { display: flex; gap: 40px; background: #fff5f5; border-radius: 10px; padding: 16px 20px; margin-bottom: 18px; }
.detail-row { display: flex; align-items: center; padding: 8px 0; font-size: 14px; }
.detail-label { width: 62px; color: #909399; flex-shrink: 0; }
.detail-actions { margin-top: 26px; display: flex; gap: 12px; }
</style>
