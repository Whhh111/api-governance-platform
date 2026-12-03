<template>
  <div>
    <el-breadcrumb v-if="route.params.id" separator="/" class="shop-breadcrumb">
      <el-breadcrumb-item to="/shops">店铺</el-breadcrumb-item>
      <el-breadcrumb-item v-if="shop">{{ shop.shop_name }}</el-breadcrumb-item>
    </el-breadcrumb>
    <h2 v-else class="section-title">商城店铺</h2>

    <div v-if="loading" class="page-box empty-box">加载中…</div>
    <div v-else-if="failed" class="page-box empty-box">
      加载失败 <el-button link type="primary" @click="load">重试</el-button>
    </div>
    <template v-else-if="!route.params.id">
      <div v-if="!shops.length" class="page-box empty-box">暂无营业中的店铺</div>
      <div v-else class="shop-grid">
        <router-link v-for="entry in shops" :key="entry.id" :to="`/shops/${entry.id}`" class="page-box shop-card">
          <ShopPhoto :shop="entry" class="shop-card-photo" />
          <h3>{{ entry.shop_name }}</h3>
          <p v-if="entry.shop_description" class="muted">{{ entry.shop_description }}</p>
          <span class="muted">{{ entry.product_count }} 件在售商品</span>
          <span class="shop-link">进店逛逛 →</span>
        </router-link>
      </div>
    </template>
    <div v-else-if="!shop" class="page-box empty-box">该店铺暂未营业</div>
    <template v-else>
      <section class="page-box storefront">
        <ShopPhoto :shop="shop" class="storefront-photo" eager />
        <div class="storefront-content">
          <div>
            <h1>{{ shop.shop_name }}</h1>
            <p v-if="shop.shop_description">{{ shop.shop_description }}</p>
            <span class="muted">{{ shop.product_count }} 件在售商品</span>
          </div>
          <BuyerSupport :key="shop.id" queue="commerce" :shop-id="shop.id" :shop-name="shop.shop_name" />
        </div>
      </section>
      <h2 class="section-title">店铺商品</h2>
      <div v-if="!products.length" class="page-box empty-box">暂无在售商品</div>
      <div v-else class="store-products">
        <router-link v-for="product in products" :key="product.id" :to="`/product/${product.id}`" class="product-card">
          <ProductPhoto class="product-thumb" :product="product" />
          <div class="product-body">
            <div class="product-name">{{ product.name }}</div>
            <div class="product-meta">
              <span class="price">¥{{ money(product.price) }}</span>
              <span class="muted">已售 {{ product.sales }} 件</span>
            </div>
          </div>
        </router-link>
      </div>
      <el-pagination v-if="shop.product_count > pageSize" v-model:current-page="page"
                     :page-size="pageSize" :total="shop.product_count" layout="prev, pager, next"
                     class="shop-pagination" @current-change="load" />
    </template>
  </div>
</template>

<script setup lang="ts">
import { ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { catalogApi } from '../api'
import ProductPhoto from '../components/ProductPhoto.vue'
import ShopPhoto from '../components/ShopPhoto.vue'
import BuyerSupport from './BuyerSupport.vue'
import { money } from '../utils/format'

interface Shop { id: number; merchant_no: string; shop_name: string; shop_description: string; product_count: number }
interface Product { id: number; sku: string; name: string; category_name: string; price: number; sales: number }

const route = useRoute()
const shops = ref<Shop[]>([])
const shop = ref<Shop | null>(null)
const products = ref<Product[]>([])
const loading = ref(true)
const failed = ref(false)
const page = ref(1)
const pageSize = 24
let request = 0

async function load() {
  const attempt = ++request
  loading.value = true
  failed.value = false
  try {
    if (!route.params.id) {
      const data = await catalogApi.shops()
      if (attempt === request) shops.value = data.rows
      return
    }
    const id = Number(route.params.id)
    if (!Number.isSafeInteger(id) || id <= 0) {
      shop.value = null
      return
    }
    const [info, data] = await Promise.all([
      catalogApi.shop(id),
      catalogApi.products({ shopId: id, limit: pageSize, offset: (page.value - 1) * pageSize })
    ])
    if (attempt !== request) return
    shop.value = info
    products.value = data.rows
  } catch {
    if (attempt === request) failed.value = true
  } finally {
    if (attempt === request) loading.value = false
  }
}

watch(() => route.params.id, () => {
  page.value = 1
  shop.value = null
  void load()
}, { immediate: true })
</script>

<style scoped>
.shop-breadcrumb, .storefront { margin-bottom: 20px; }
.shop-grid, .store-products { display: grid; grid-template-columns: repeat(auto-fill, minmax(min(100%, 240px), 1fr)); gap: 16px; }
.shop-card { display: grid; gap: 10px; align-content: start; }
.shop-card-photo { aspect-ratio: 16 / 9; border-radius: 8px; }
.shop-card:hover { border-color: #e4393c; }
.shop-card h3, .shop-card p, .storefront h1 { margin: 0; }
.shop-link { color: #b6252b; }
.storefront { padding: 0; overflow: hidden; }
.storefront-photo { height: clamp(210px, 20vw, 330px); }
.storefront-content { display: flex; align-items: center; justify-content: space-between; gap: 18px; padding: 18px 22px; }
.storefront h1 { margin-bottom: 8px; font-size: 26px; }
.store-products .product-thumb { padding: 10px; }
.store-products .product-meta { font-size: 13px; }
.shop-pagination { justify-content: center; margin-top: 20px; }
</style>
