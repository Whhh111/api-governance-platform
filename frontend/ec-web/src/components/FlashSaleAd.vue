<template>
  <el-dialog v-model="open" title="19 点限时抢购" width="min(570px, 94vw)" append-to-body @close="dismiss">
    <div v-if="featured" class="promotion">
      <ProductPhoto class="promotion-image" :product="featured" eager />
      <div>
        <h2>{{ featured.name }}</h2>
        <div class="prices"><strong>¥{{ money(featured.price) }}</strong><del>¥{{ money(featured.regular_price) }}</del></div>
        <p>今日每人限购一单，售完即止</p>
        <el-button type="danger" size="large" @click="browse">查看抢购</el-button>
      </div>
    </div>
  </el-dialog>
</template>

<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import type { FlashActivity, FlashOffer } from '../api'
import { money } from '../utils/format'
import ProductPhoto from './ProductPhoto.vue'

const router = useRouter()
const featured = ref<FlashOffer>()
const open = ref(false)
let dismissalKey = ''
let timer: ReturnType<typeof setTimeout>
const request = new AbortController()

async function check() {
  try {
    const response = await fetch('/test-api/ec/flash-sale', { signal: request.signal })
    const result = await response.json()
    if (result.code !== 0 || request.signal.aborted) return
    const activity: FlashActivity = result.data
    dismissalKey = 'mall:flash-ad:' + activity.saleDate
    if (sessionStorage.getItem(dismissalKey)) return
    featured.value = activity.enabled === false ? undefined : activity.items.find(offer => offer.available > 0)
    open.value = Boolean(featured.value)
    if (activity.serverTime < activity.endsAt) {
      const nextCheck = activity.enabled !== false && activity.serverTime < activity.startsAt
        ? Math.min(activity.startsAt - activity.serverTime + 1000, 30000)
        : 30000
      timer = setTimeout(check, nextCheck)
    }
  } catch { /* 广告加载失败不影响首页浏览 */ }
}

function dismiss() {
  if (dismissalKey && featured.value) sessionStorage.setItem(dismissalKey, '1')
}

function browse() {
  dismiss()
  open.value = false
  void router.push('/flash-sale')
}

onMounted(check)
onBeforeUnmount(() => { request.abort(); clearTimeout(timer) })
</script>

<style scoped>
.promotion { display: grid; grid-template-columns: minmax(0, 1fr) minmax(0, 1fr); align-items: center; gap: 20px; padding: 18px; border-radius: 12px; background: #fff4ee; }
.promotion-image { height: 176px; border-radius: 8px; }
.promotion h2 { margin: 0 0 12px; font-size: 19px; color: #292524; }
.prices { display: flex; flex-wrap: wrap; align-items: baseline; gap: 8px; }
.prices strong { font-size: 26px; color: #b42318; }
.prices del { color: #75716c; }
.promotion p { font-size: 13px; color: #595352; }
</style>
