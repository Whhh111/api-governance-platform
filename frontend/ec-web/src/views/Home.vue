<template>
  <div>
    <div class="hero">
      <div>
        <div class="hero-tag">电商演示 · 真实数据</div>
        <h1>好物精选，一站购齐</h1>
        <p>商品 / 分类 / 购物车 / 订单 / 支付，全链路贯通 test-api 测试服务</p>
      </div>
      <div class="hero-stats" v-if="stats">
        <div><b>{{ stats.products }}</b><span>在售商品</span></div>
        <div><b>{{ stats.categories }}</b><span>商品分类</span></div>
        <div><b>{{ stats.users }}</b><span>注册用户</span></div>
        <div><b>¥{{ money(stats.order?.gmv) }}</b><span>累计 GMV</span></div>
      </div>
    </div>

    <div class="filter-bar page-box">
      <div class="filter-row">
        <span class="filter-label">商品分类</span>
        <div class="chips">
          <span :class="['chip', { active: !activeCategory }]" @click="selectCategory(null)">全部</span>
          <span v-for="c in categories" :key="c.id" :class="['chip', { active: activeCategory === c.id }]" @click="selectCategory(c.id)">
            {{ c.name }} <em>({{ c.product_count }})</em>
          </span>
        </div>
      </div>
      <div class="filter-row">
        <span class="filter-label">排序</span>
        <div class="chips">
          <span v-for="s in sorts" :key="s.key" :class="['chip', { active: sortKey === s.key }]" @click="setSort(s)">{{ s.label }}</span>
        </div>
        <el-input v-model="keyword" placeholder="搜索商品名" clearable style="width: 220px; margin-left: auto" @keyup.enter="load" @clear="load">
          <template #prefix><el-icon><Search /></el-icon></template>
        </el-input>
      </div>
    </div>

    <div class="section-head">
      <h2 class="section-title">商品列表</h2>
      <span class="muted">共 {{ products.length }} 件商品</span>
    </div>

    <div v-if="loading" class="empty-box">加载中...</div>
    <div v-else-if="!products.length" class="empty-box">没有找到符合条件的商品</div>
    <el-row v-else :gutter="16">
      <el-col v-for="p in products" :key="p.id" :xs="12" :sm="8" :md="6" style="margin-bottom: 16px">
        <div class="product-card" @click="router.push(`/product/${p.id}`)">
          <div class="product-thumb" :style="{ background: themeOf(p.category_name).bg }">
            {{ themeOf(p.category_name).emoji }}
            <span v-if="p.status !== 'on_sale'" class="off-sale-tag">已下架</span>
          </div>
          <div class="product-body">
            <div class="product-name">{{ p.name }}</div>
            <div class="muted" style="font-size:12px;margin-top:4px">{{ p.brand }} · {{ p.category_name }}</div>
            <div class="product-meta">
              <span class="price"><span class="price-symbol">¥</span>{{ money(p.price) }}</span>
              <span class="muted" style="font-size:12px">已售 {{ p.sales }}</span>
            </div>
            <el-button type="primary" size="small" style="width:100%;margin-top:10px" @click.stop="addToCart(p)">
              <el-icon><ShoppingCart /></el-icon>&nbsp;加入购物车
            </el-button>
          </div>
        </div>
      </el-col>
    </el-row>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { catalogApi, shopApi } from '../api'
import { auth } from '../store/auth'
import { themeOf, money } from '../utils/format'

const route = useRoute()
const router = useRouter()
const categories = ref<any[]>([])
const products = ref<any[]>([])
const stats = ref<any>(null)
const activeCategory = ref<number | null>(null)
const sortKey = ref('id')
const sortOrder = ref('asc')
const keyword = ref('')
const loading = ref(true)

const sorts = [
  { key: 'id', label: '默认' }, { key: 'price', label: '价格' },
  { key: 'sales', label: '销量' }, { key: 'rating', label: '评分' }
]

function setSort(s: any) {
  if (sortKey.value === s.key) sortOrder.value = sortOrder.value === 'asc' ? 'desc' : 'asc'
  else { sortKey.value = s.key; sortOrder.value = s.key === 'id' ? 'asc' : 'desc' }
  load()
}

function selectCategory(id: number | null) { activeCategory.value = id; load() }

async function load() {
  loading.value = true
  try {
    const res: any = await catalogApi.products({
      categoryId: activeCategory.value || undefined,
      keyword: keyword.value || undefined,
      sortBy: sortKey.value, order: sortOrder.value, limit: 100
    })
    products.value = res.rows || []
  } finally { loading.value = false }
}

async function addToCart(p: any) {
  try {
    await shopApi.addCart({ productId: p.id, quantity: 1 })
    ElMessage.success(`「${p.name}」已加入购物车`)
    const cart: any = await shopApi.cart()
    auth.setCartCount(cart.count || 0)
  } catch { /* 拦截器已提示 */ }
}

watch(() => route.query.keyword, (v) => { keyword.value = String(v || ''); load() })

onMounted(async () => {
  keyword.value = String(route.query.keyword || '')
  const [c, s]: any = await Promise.all([catalogApi.categories(), catalogApi.stats()])
  categories.value = c.rows || []
  stats.value = s
  await load()
})
</script>

<style scoped>
.hero { background: linear-gradient(120deg,#1f2937,#3b2f4a 60%,#7f2f39); border-radius: 14px; padding: 28px 32px; color: #fff; display: flex; align-items: center; justify-content: space-between; margin-bottom: 18px; }
.hero-tag { display: inline-block; background: rgba(255,255,255,.15); padding: 3px 10px; border-radius: 20px; font-size: 12px; }
.hero h1 { margin: 12px 0 6px; font-size: 27px; }
.hero p { margin: 0; color: #d1d5db; font-size: 13px; }
.hero-stats { display: flex; gap: 26px; }
.hero-stats div { display: flex; flex-direction: column; text-align: center; }
.hero-stats b { font-size: 20px; }
.hero-stats span { font-size: 11px; color: #c9cdd6; margin-top: 3px; }
.filter-bar { margin-bottom: 22px; padding: 14px 20px; }
.filter-row { display: flex; align-items: center; gap: 14px; padding: 6px 0; }
.filter-label { color: #6b7280; font-size: 13px; width: 60px; flex-shrink: 0; }
.chips { display: flex; flex-wrap: wrap; gap: 8px; }
.chip { padding: 5px 13px; border-radius: 16px; font-size: 13px; cursor: pointer; color: #4b5563; background: #f4f5f7; transition: .15s; }
.chip:hover { color: #e4393c; }
.chip.active { background: #e4393c; color: #fff; }
.chip em { font-style: normal; opacity: .75; font-size: 11px; }
.section-head { display: flex; align-items: baseline; justify-content: space-between; }
.off-sale-tag { position: absolute; top: 8px; right: 8px; background: rgba(0,0,0,.5); font-size: 11px; padding: 2px 7px; border-radius: 4px; }
</style>
