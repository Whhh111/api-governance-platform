<template>
  <section v-if="entering" class="page-box workspace-mismatch" role="status">正在打开店铺后台…</section>
  <section v-else-if="belongsToShop">
    <h2 class="section-title">{{ auth.account?.shop_name || '店铺后台' }}</h2>
    <div class="workspace-links">
      <router-link v-if="!auth.supportOnly" class="page-box workspace-link" to="/orders">
        <el-icon aria-hidden="true"><Tickets /></el-icon>
        <div><strong>本店订单</strong><p>查看买家、下单商品及备货进度</p></div>
      </router-link>
      <router-link class="page-box workspace-link" to="/support/commerce">
        <el-icon aria-hidden="true"><Service /></el-icon>
        <div><strong>电商客服</strong><p>接待本店的售前和订单咨询</p></div>
      </router-link>
      <router-link v-if="auth.canManageShop" class="page-box workspace-link" to="/shop">
        <el-icon aria-hidden="true"><Shop /></el-icon>
        <div><strong>店铺管理</strong><p>编辑店铺资料及管理客服账号</p></div>
      </router-link>
    </div>
  </section>
  <section v-else class="page-box workspace-mismatch">
    <h2>{{ auth.platformAdmin ? '无法打开所选店铺' : '当前账号不属于所选店铺' }}</h2>
    <p v-if="!auth.platformAdmin">请切换到该店铺的账号，或使用平台管理员账号。</p>
    <el-button v-if="auth.platformAdmin" type="primary" @click="enterSelectedShop(shopId)">重试</el-button>
    <el-button v-else type="primary" @click="switchAccount">切换店铺账号</el-button>
  </section>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { Service, Shop, Tickets } from '@element-plus/icons-vue'
import { auth } from '../store/auth'
import { merchantApi } from '../api'

const route = useRoute()
const router = useRouter()
const shopId = computed(() => String(route.params.shopId))
const belongsToShop = computed(() => String(auth.merchantId) === shopId.value)
const entering = ref(false)
let attempt = 0

async function enterSelectedShop(id: string) {
  const request = ++attempt
  if (String(auth.merchantId) === id || !auth.platformAdmin) {
    entering.value = false
    return
  }
  entering.value = true
  try {
    const result = await merchantApi.enterShop(id)
    if (request === attempt) auth.setShopScope(result.token, result.account)
  } catch { /* 请求层会显示无法打开的原因 */ }
  finally { if (request === attempt) entering.value = false }
}

watch(shopId, enterSelectedShop, { immediate: true })
onBeforeUnmount(() => { attempt++ })

function switchAccount() {
  auth.logout()
  void router.replace({ path: '/login', query: { shopId: shopId.value } })
}
</script>

<style scoped>
.workspace-links { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(100%, 235px), 1fr)); gap: 16px; }
.workspace-link { display: flex; align-items: center; gap: 14px; color: #1f2937; text-decoration: none; }
.workspace-link:hover { border-color: #dec0b5; background: #fffaf7; }
.workspace-link .el-icon { flex: none; padding: 11px; border-radius: 10px; color: #aa361b; background: #fff0e9; font-size: 22px; }
.workspace-link strong { font-size: 16px; }
.workspace-link p { margin: 5px 0 0; color: #516070; font-size: 13px; }
.workspace-mismatch h2 { margin-top: 0; }
.workspace-mismatch p { color: #516070; }
</style>
