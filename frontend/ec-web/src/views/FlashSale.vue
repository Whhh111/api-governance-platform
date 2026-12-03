<template>
  <main>
    <header class="flash-heading">
      <h1>19 点限时抢购</h1>
      <p>每天北京时间 19:00 开抢，每位买家每天限一单。</p>
    </header>
    <div v-if="loading" class="page-box empty-box">正在加载抢购商品…</div>
    <div v-else-if="failed" class="page-box empty-box">
      活动暂时无法加载 <el-button link type="primary" @click="load">重试</el-button>
    </div>
    <div v-else-if="activity?.enabled === false" class="page-box empty-box">抢购活动已关闭</div>
    <div v-else-if="!activity?.items.length" class="page-box empty-box">
      {{ beforeStart ? '今日抢购将在 19:00 开始' : '当前暂无抢购商品' }}
      <el-button v-if="!beforeStart" link type="primary" @click="load">刷新</el-button>
    </div>
    <div v-else class="offer-grid">
      <article v-for="item in activity.items" :key="item.id" class="product-card offer">
        <ProductPhoto :product="item" class="product-thumb" />
        <div class="product-body">
          <div class="muted shop-name">{{ item.shop_name }}</div>
          <h2 class="product-name">{{ item.name }}</h2>
          <div class="product-meta">
            <span class="price">¥{{ money(item.price) }}</span>
            <del class="muted">¥{{ money(item.regular_price) }}</del>
          </div>
          <div class="offer-actions">
            <span class="muted">还可抢 {{ item.available }} 件</span>
            <el-button size="small" type="danger" :disabled="item.available <= 0" @click="choose(item)">
              {{ item.available > 0 ? '立即抢购' : '已抢完' }}
            </el-button>
          </div>
        </div>
      </article>
    </div>
    <el-dialog v-model="open" title="确认抢购订单" width="min(500px, 94vw)" :close-on-click-modal="!submitting">
      <p v-if="selected" class="order-summary">{{ selected.name }} × 1 <b class="price">¥{{ money(selected.price) }}</b></p>
      <el-form label-position="top" @submit.prevent="submit">
        <el-form-item label="收货人"><el-input v-model="form.receiver" maxlength="64" /></el-form-item>
        <el-form-item label="手机号"><el-input v-model="form.receiverPhone" maxlength="20" /></el-form-item>
        <el-form-item label="详细地址"><el-input v-model="form.address" type="textarea" maxlength="200" /></el-form-item>
        <el-form-item label="支付方式">
          <el-radio-group v-model="form.payMethod">
            <el-radio value="alipay">支付宝</el-radio>
            <el-radio value="wechat">微信支付</el-radio>
            <el-radio value="card">银行卡</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-button type="danger" native-type="submit" :loading="submitting"
                   :disabled="activity?.enabled === false || !form.receiver.trim() || !form.address.trim()">提交抢购订单</el-button>
      </el-form>
    </el-dialog>
  </main>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { flashApi, type FlashActivity, type FlashOffer } from '../api'
import ProductPhoto from '../components/ProductPhoto.vue'
import { auth } from '../store/auth'
import { money } from '../utils/format'

const router = useRouter()
const activity = ref<FlashActivity>()
const selected = ref<FlashOffer>()
const loading = ref(false)
const failed = ref(false)
const open = ref(false)
const submitting = ref(false)
const beforeStart = computed(() => !!activity.value && activity.value.serverTime < activity.value.startsAt)
const form = reactive({
  receiver: auth.user?.nickname || auth.user?.username || '',
  receiverPhone: auth.user?.phone || '',
  address: '',
  payMethod: 'alipay'
})
let lastSubmit = Number.NEGATIVE_INFINITY
let timer: ReturnType<typeof setTimeout>
let unmounted = false

async function load() {
  clearTimeout(timer)
  if (loading.value || unmounted) return
  loading.value = true
  failed.value = false
  try {
    const result = await flashApi.activity()
    if (unmounted) return
    activity.value = result
    if (result.enabled === false && !submitting.value) open.value = false
    if (result.serverTime < result.endsAt) {
      const nextCheck = result.enabled !== false && result.serverTime < result.startsAt
        ? Math.min(result.startsAt - result.serverTime + 1000, 15000)
        : 15000
      timer = setTimeout(load, nextCheck)
    }
  } catch { failed.value = true } finally { loading.value = false }
}

function choose(item: FlashOffer) {
  if (submitting.value || item.available <= 0 || activity.value?.enabled === false) return
  selected.value = item
  open.value = true
}

async function submit() {
  const now = performance.now()
  if (!selected.value || submitting.value || activity.value?.enabled === false || now - lastSubmit < 650
    || !form.receiver.trim() || !form.address.trim()) return
  lastSubmit = now
  submitting.value = true
  try {
    const order = await flashApi.buy({ offerId: selected.value.id, ...form })
    open.value = false
    ElMessage.success(order.replayed ? '已为你打开本场已有订单' : '抢购成功，请在订单详情支付')
    await router.push(`/order/${order.orderId}`)
  } catch { void load() } finally { submitting.value = false }
}

onMounted(load)
onBeforeUnmount(() => { unmounted = true; clearTimeout(timer) })
</script>

<style scoped>
.flash-heading { padding: 24px 28px; margin-bottom: 18px; border-radius: 12px; color: #fff; background: linear-gradient(118deg,#782c27,#be3b32); }
.flash-heading h1 { margin: 0; font-size: 26px; }
.flash-heading p { margin: 8px 0 0; }
.offer-grid { display: grid; grid-template-columns: repeat(auto-fill,minmax(min(100%,240px),1fr)); gap: 16px; }
.offer { cursor: default; }
.offer .product-thumb { padding: 12px; }
.offer .product-name { margin: 6px 0 0; }
.shop-name { font-size: 12px; }
.offer-actions, .order-summary { display: flex; align-items: center; justify-content: space-between; gap: 10px; }
.offer-actions { margin-top: 8px; font-size: 13px; }
</style>
