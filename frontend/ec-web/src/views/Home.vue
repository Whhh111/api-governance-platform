<template>
  <div class="home-layout">
    <FlashSaleAd />
    <div class="home-catalog">
      <HomeCarousel class="hero" :fallback="ranking" />

      <aside class="home-sidebar page-box" aria-labelledby="sales-ranking-title">
        <h2 id="sales-ranking-title" class="section-title">销量排行榜</h2>
        <p v-if="rankingState === 'loading'" class="ranking-feedback" role="status">正在加载销量榜…</p>
        <div v-else-if="rankingState === 'error'" class="ranking-feedback">
          <span role="status">销量榜暂时无法加载</span>
          <el-button link type="primary" @click="loadRanking">重试</el-button>
        </div>
        <p v-else-if="!ranking.length" class="ranking-feedback" role="status">暂无销量数据</p>
        <ol v-else class="ranking-list">
          <li v-for="(product, index) in ranking" :key="product.id">
            <router-link :to="`/product/${product.id}`" class="ranking-link">
              <span class="rank-number" aria-hidden="true">{{ index + 1 }}</span>
              <ProductPhoto :product="product" class="ranking-photo" aria-hidden="true" />
              <span class="ranking-details">
                <span class="ranking-name">{{ product.name }}</span>
                <span class="ranking-sales">已售 {{ (product.sales ?? 0).toLocaleString('zh-CN') }} 件</span>
              </span>
            </router-link>
          </li>
        </ol>
      </aside>

      <section v-if="featuredShops.length" class="page-box featured-shops" aria-labelledby="featured-shops-title">
        <div class="section-head">
          <h2 id="featured-shops-title" class="section-title">热门店铺</h2>
          <router-link to="/shops">全部店铺 →</router-link>
        </div>
        <div class="featured-links">
          <router-link v-for="shop in featuredShops" :key="shop.id" :to="`/shops/${shop.id}`">
            <ShopPhoto :shop="shop" class="featured-photo" />
            <b>{{ shop.shop_name }}</b><span>{{ shop.product_count }} 件在售</span>
          </router-link>
        </div>
      </section>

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
          <ProductSearchBox v-model="keyword" :category-id="activeCategory" placeholder="搜索商品名" class="filter-search" @search="load" />
        </div>
      </div>

      <section class="home-results" aria-labelledby="catalog-title">
        <div class="section-head">
          <h2 id="catalog-title" class="section-title">商品列表</h2>
          <span class="muted">{{ products.some(product => product.interest_match) ? '兴趣优先 · ' : '' }}已展示 {{ products.length }} 件商品</span>
        </div>

        <div v-if="loading" class="empty-box">加载中...</div>
        <div v-else-if="loadFailed" class="empty-box">
          商品列表暂时无法加载 <el-button link type="primary" @click="load">重试</el-button>
        </div>
        <div v-else-if="!products.length" class="empty-box">没有找到符合条件的商品</div>
        <div v-else class="product-grid">
          <div v-for="p in products" :key="p.id" class="product-card" @click="router.push(`/product/${p.id}`)">
            <div class="product-thumb">
              <ProductPhoto class="card-photo" :product="p" />
              <span v-if="p.status !== 'on_sale'" class="off-sale-tag">已下架</span>
            </div>
            <div class="product-body">
              <div class="product-name">{{ p.name }}</div>
              <div class="muted" style="font-size:12px;margin-top:4px">{{ p.brand }} · {{ p.category_name }}</div>
              <router-link v-if="p.shop_id" :to="`/shops/${p.shop_id}`" class="product-shop" @click.stop>{{ p.shop_name }}</router-link>
              <div class="product-meta">
                <span class="price"><span class="price-symbol">¥</span>{{ money(p.price) }}</span>
                <span class="muted" style="font-size:12px">已售 {{ p.sales }}</span>
              </div>
              <el-button type="primary" size="small" style="width:100%;margin-top:10px" @click.stop="addToCart(p)">
                <el-icon><ShoppingCart /></el-icon>&nbsp;加入购物车
              </el-button>
            </div>
          </div>
        </div>
        <div v-if="!loading && !loadFailed && hasMore" class="load-more">
          <el-button :loading="loadingMore" @click="loadPage(true)">加载更多商品</el-button>
        </div>
      </section>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { catalogApi, shopApi, type HomeCarouselSlide } from '../api'
import ProductPhoto from '../components/ProductPhoto.vue'
import ShopPhoto from '../components/ShopPhoto.vue'
import ProductSearchBox from '../components/ProductSearchBox.vue'
import FlashSaleAd from '../components/FlashSaleAd.vue'
import HomeCarousel from '../components/HomeCarousel.vue'
import { auth } from '../store/auth'
import { money } from '../utils/format'

const route = useRoute()
const router = useRouter()
const categories = ref<any[]>([])
const products = ref<any[]>([])
const featuredShops = ref<{ id: number; merchant_no: string; shop_name: string; product_count: number }[]>([])
const ranking = ref<HomeCarouselSlide[]>([])
const rankingState = ref<'loading' | 'ready' | 'error'>('loading')
const activeCategory = ref<number | null>(null)
const sortKey = ref('id')
const sortOrder = ref('asc')
const keyword = ref('')
const loading = ref(true)
const loadFailed = ref(false)
const hasMore = ref(false)
const loadingMore = ref(false)
const PAGE_SIZE = 24
let loadId = 0

const sorts = [
  { key: 'id', label: '默认' }, { key: 'price', label: '价格' },
  { key: 'sales', label: '销量' }, { key: 'rating', label: '评分' }
]

function setSort(s: any) {
  if (s.key === 'id') sortOrder.value = 'asc'
  else if (sortKey.value === s.key) sortOrder.value = sortOrder.value === 'asc' ? 'desc' : 'asc'
  else sortOrder.value = 'desc'
  sortKey.value = s.key
  load()
}

function selectCategory(id: number | null) { activeCategory.value = id; load() }

function load() { return loadPage(false) }

async function loadPage(append: boolean) {
  if (append && (loading.value || loadingMore.value)) return
  const id = ++loadId
  loading.value = !append
  loadingMore.value = append
  loadFailed.value = false
  const search = keyword.value.trim()
  const offset = append ? products.value.length : 0
  const limit = PAGE_SIZE + 1
  try {
    const res = auth.isLogin && !activeCategory.value && !search && sortKey.value === 'id'
      ? await shopApi.recommendedProducts(limit, offset)
      : await catalogApi.products({
        categoryId: activeCategory.value || undefined,
        keyword: search || undefined,
        sortBy: search && sortKey.value === 'id' ? 'relevance' : sortKey.value,
        order: sortOrder.value, limit, offset
      })
    if (id !== loadId) return
    const rows = res.rows || []
    hasMore.value = rows.length > PAGE_SIZE
    const page = rows.slice(0, PAGE_SIZE)
    products.value = append ? [...products.value, ...page] : page
  } catch {
    if (id === loadId && !append) {
      products.value = []
      hasMore.value = false
      loadFailed.value = true
    }
  } finally {
    if (id === loadId) {
      loading.value = false
      loadingMore.value = false
    }
  }
}

async function loadRanking() {
  rankingState.value = 'loading'
  try {
    const result: { rows: HomeCarouselSlide[] } = await catalogApi.salesRanking()
    ranking.value = result.rows
    rankingState.value = 'ready'
  } catch {
    rankingState.value = 'error'
  }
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

onMounted(() => {
  keyword.value = String(route.query.keyword || '')
  void load()
  void loadRanking()
  void catalogApi.shops().then(data => { featuredShops.value = data.rows.slice(0, 4) }).catch(() => {})
  void catalogApi.categories().then(data => { categories.value = data.rows || [] }).catch(() => {})
})
</script>

<style scoped>
.home-layout { display: grid; grid-template-columns: minmax(0, 1fr) clamp(280px, 24%, 440px); grid-template-areas: "hero ranking" "shops ranking" "filters ranking" "results ranking"; align-items: start; column-gap: 24px; }
.home-catalog { display: contents; }
.hero { grid-area: hero; }
.filter-bar { grid-area: filters; }
.home-results { grid-area: results; }
.featured-shops { grid-area: shops; margin-bottom: 16px; }
.featured-shops .section-head > a { color: #b6252b; font-size: 13px; }
.featured-links { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(100%, 165px), 1fr)); gap: 10px; }
.featured-links a { display: grid; gap: 5px; border-radius: 8px; background: #f7f8fa; padding: 12px; font-size: 14px; }
.featured-links a:hover { color: #b6252b; background: #fff0ec; }
.featured-photo { aspect-ratio: 16 / 9; border-radius: 6px; }
.featured-links span { font-size: 12px; color: #667085; }
.product-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(min(100%, 215px), 1fr)); gap: 16px; }
.load-more { display: flex; justify-content: center; margin-top: 20px; }
.card-photo { width: 100%; height: 100%; padding: 10px; }
.product-shop { display: inline-block; margin-top: 5px; font-size: 12px; color: #667085; }
.product-shop:hover { color: #e4393c; }
.filter-bar { margin-bottom: 22px; padding: 14px 20px; }
.filter-row { display: flex; align-items: center; gap: 14px; padding: 6px 0; }
.filter-search { width: 220px; margin-left: auto; }
.filter-label { color: #6b7280; font-size: 13px; width: 60px; flex-shrink: 0; }
.chips { display: flex; flex-wrap: wrap; gap: 8px; }
.chip { padding: 5px 13px; border-radius: 16px; font-size: 13px; cursor: pointer; color: #4b5563; background: #f4f5f7; transition: .15s; }
.chip:hover { color: #e4393c; }
.chip.active { background: #e4393c; color: #fff; }
.chip em { font-style: normal; opacity: .75; font-size: 11px; }
.section-head { display: flex; align-items: baseline; justify-content: space-between; }
.off-sale-tag { position: absolute; top: 8px; right: 8px; background: rgba(0,0,0,.5); font-size: 11px; padding: 2px 7px; border-radius: 4px; }
.home-sidebar { grid-area: ranking; min-width: 0; }
.home-sidebar .section-title { margin-bottom: 8px; }
.ranking-list { list-style: none; margin: 0; padding: 0; }
.ranking-list li + li { border-top: 1px solid var(--color-border); }
.ranking-link { display: grid; grid-template-columns: 24px 52px minmax(0, 1fr); align-items: center; gap: 10px; padding: 12px 0; }
.ranking-link:hover .ranking-name { color: var(--color-primary-hover); }
.ranking-link:focus-visible { outline: 2px solid var(--color-primary); outline-offset: 2px; border-radius: var(--radius-sm); }
.rank-number { display: grid; place-items: center; width: 24px; height: 24px; border-radius: var(--radius-sm); font-weight: 700; color: var(--color-text-secondary); background: var(--color-neutral-bg); }
.ranking-list li:nth-child(-n + 3) .rank-number { color: #b52d27; background: #fff0ec; }
.ranking-photo { width: 52px; height: 52px; border-radius: var(--radius-sm); }
.ranking-details { min-width: 0; display: grid; gap: 4px; }
.ranking-name { color: var(--color-text-primary); font-size: 14px; overflow-wrap: anywhere; }
.ranking-sales, .ranking-feedback { color: var(--color-text-secondary); font-size: 13px; }
.ranking-feedback { display: flex; align-items: center; gap: 8px; margin: 16px 0 2px; }
@media (max-width: 1023px) {
  .home-layout { grid-template-columns: minmax(0, 1fr); grid-template-areas: "hero" "ranking" "shops" "filters" "results"; gap: 16px; }
  .hero, .filter-bar, .featured-shops { margin-bottom: 0; }
}
@media (max-width: 560px) {
  .filter-row { flex-wrap: wrap; }
  .filter-search { width: 100%; }
  .product-grid { grid-template-columns: repeat(auto-fill, minmax(min(100%, 150px), 1fr)); gap: 12px; }
}
</style>
