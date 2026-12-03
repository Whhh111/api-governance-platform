<template>
  <div v-loading="loading" class="carousel-editor">
    <header class="editor-header">
      <div>
        <h1>首页轮播</h1>
        <p>按列表顺序展示已启用的在售商品。没有可用配置时，首页自动展示销量前五。</p>
      </div>
      <div class="editor-actions">
        <el-button :disabled="loading || saving || loadFailed || slides.length >= 10" @click="addSlide">添加轮播</el-button>
        <el-button type="primary" :loading="saving" :disabled="loading || loadFailed" @click="save">保存配置</el-button>
      </div>
    </header>

    <el-empty v-if="loadFailed" description="暂时无法加载轮播配置">
      <el-button @click="load">重试</el-button>
    </el-empty>
    <el-empty v-else-if="!loading && !slides.length" description="当前使用销量前五的自动海报" />
    <ol v-else class="slide-list">
      <li v-for="(slide, index) in slides" :key="slide.key" class="slide-editor">
        <div class="slide-header">
          <span class="slide-order">第 {{ index + 1 }} 张</span>
          <el-tag v-if="slide.productId && !slide.sellable" type="warning">商品当前不可展示</el-tag>
          <el-switch v-model="slide.enabled" :aria-label="`启用第 ${index + 1} 张轮播`" :disabled="saving" active-text="启用" />
          <div class="slide-actions">
            <el-button size="small" :disabled="saving || index === 0" @click="move(index, -1)">上移</el-button>
            <el-button size="small" :disabled="saving || index === slides.length - 1" @click="move(index, 1)">下移</el-button>
            <el-button size="small" type="danger" plain :disabled="saving" @click="slides.splice(index, 1)">移除</el-button>
          </div>
        </div>
        <el-form label-position="top" :disabled="saving" class="slide-fields">
          <el-form-item label="展示商品" required>
            <el-select :model-value="slide.productId" filterable remote placeholder="搜索商品名称或 SKU"
                       :remote-method="findProducts" :loading="searching" @visible-change="openProducts"
                       @change="selectProduct(slide, $event)">
              <el-option v-if="slide.productId && !options.some(p => p.id === slide.productId)"
                         :value="slide.productId" :label="slide.productName || `商品 #${slide.productId}`" />
              <el-option v-for="product in options" :key="product.id" :value="product.id"
                         :label="`${product.name} · ${product.sku}`" />
            </el-select>
          </el-form-item>
          <el-form-item label="海报标题">
            <el-input v-model="slide.title" maxlength="90" placeholder="留空时使用商品名" />
          </el-form-item>
          <el-form-item label="副标题" class="wide-field">
            <el-input v-model="slide.subtitle" maxlength="160" placeholder="可填写活动信息或商品卖点" />
          </el-form-item>
          <el-form-item label="海报图片地址" class="wide-field">
            <el-input v-model="slide.posterUrl" maxlength="2048" placeholder="可选，粘贴 HTTPS 图片链接。留空时使用商品图" />
          </el-form-item>
        </el-form>
      </li>
    </ol>
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { homeCarouselAdminApi, type CarouselProduct, type CarouselSettings } from '../../api'

type DraftSlide = Omit<CarouselSettings, 'productId'> & {
  key: number
  productId?: number
  productName: string
  sellable: boolean
}

const slides = ref<DraftSlide[]>([])
const options = ref<CarouselProduct[]>([])
const loading = ref(true)
const loadFailed = ref(false)
const saving = ref(false)
const searching = ref(false)
let draftKey = 0
let searchId = 0

async function load() {
  loading.value = true
  loadFailed.value = false
  try {
    const result = await homeCarouselAdminApi.list()
    slides.value = result.map(row => ({
      ...row, key: ++draftKey, productName: row.productName || '',
      enabled: Boolean(row.enabled), sellable: Boolean(row.sellable)
    }))
  } catch { loadFailed.value = true } finally { loading.value = false }
}

function addSlide() {
  slides.value.push({ key: ++draftKey, productName: '', sellable: true, enabled: true, title: '', subtitle: '', posterUrl: '' })
}

function move(index: number, offset: number) {
  const [slide] = slides.value.splice(index, 1)
  slides.value.splice(index + offset, 0, slide)
}

async function findProducts(query: string) {
  const id = ++searchId
  searching.value = true
  try {
    const matches = await homeCarouselAdminApi.products(query)
    if (id === searchId) options.value = matches
  } catch { /* 请求层展示错误 */ } finally {
    if (id === searchId) searching.value = false
  }
}

function openProducts(open: boolean) {
  if (open) void findProducts('')
}

function selectProduct(slide: DraftSlide, value: number) {
  const match = options.value.find(product => product.id === value)
  if (!match) return
  slide.productId = match.id
  slide.productName = match.name
  slide.sellable = true
}

async function save() {
  if (saving.value) return
  const settings: CarouselSettings[] = []
  const used = new Set<number>()
  for (const slide of slides.value) {
    if (!slide.productId) {
      ElMessage.warning('请为每张轮播选择商品')
      return
    }
    if (used.has(slide.productId)) {
      ElMessage.warning('同一个商品只能配置一张轮播图')
      return
    }
    used.add(slide.productId)
    settings.push({ productId: slide.productId, title: slide.title, subtitle: slide.subtitle,
      posterUrl: slide.posterUrl, enabled: slide.enabled })
  }
  saving.value = true
  try {
    await homeCarouselAdminApi.save(settings)
    ElMessage.success('已保存首页轮播配置')
  } catch { /* 请求层展示错误 */ } finally { saving.value = false }
}

onMounted(load)
</script>

<style scoped>
.carousel-editor { min-height: 240px; }
.editor-header, .slide-header { display: flex; justify-content: space-between; align-items: center; gap: 12px; }
.editor-header { margin-bottom: 20px; }
.editor-header h1 { margin: 0; font-size: 23px; }
.editor-header p { margin: 7px 0 0; color: #526177; font-size: 13px; }
.editor-actions, .slide-actions { flex-shrink: 0; }
.slide-list { display: grid; gap: 14px; padding: 0; margin: 0; list-style: none; }
.slide-editor { padding: 16px 20px; border: 1px solid #dfe6ef; border-radius: 10px; background: #fff; }
.slide-header { justify-content: flex-start; margin-bottom: 12px; }
.slide-actions { margin-left: auto; }
.slide-order { font-weight: 650; }
.slide-fields { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 0 16px; }
.wide-field { grid-column: 1 / -1; margin-bottom: 12px; }
.slide-fields .el-select { width: 100%; }
</style>
