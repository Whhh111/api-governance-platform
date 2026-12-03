<template>
  <section class="settings-panel">
    <el-card v-loading="loading" shadow="never">
      <div class="settings-row">
        <div>
          <h2>商城限时抢购</h2>
          <p>开启后每日北京时间 19:00 开抢。在开抢时段关闭后，商城会停止接受新的抢购订单。</p>
        </div>
        <div v-if="enabled !== null" class="switch-group">
          <span>{{ enabled ? '已开启' : '已关闭' }}</span>
          <el-switch :model-value="enabled" :loading="saving" aria-label="商城限时抢购" @change="change" />
        </div>
        <el-button v-else-if="!loading" @click="load">重试加载</el-button>
      </div>
    </el-card>
  </section>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { flashSaleAdminApi } from '../../api'

const enabled = ref<boolean | null>(null)
const loading = ref(true)
const saving = ref(false)

async function load() {
  loading.value = true
  try {
    enabled.value = (await flashSaleAdminApi.get()).enabled
  } catch { /* 请求层已提示 */ }
  finally { loading.value = false }
}

async function change(value: boolean | string | number) {
  if (typeof value !== 'boolean' || saving.value || loading.value) return
  saving.value = true
  try {
    enabled.value = (await flashSaleAdminApi.save(value)).enabled
    ElMessage.success(enabled.value ? '抢购活动已开启' : '抢购活动已关闭')
  } catch { /* 请求层已提示 */ }
  finally { saving.value = false }
}

onMounted(load)
</script>

<style scoped>
.settings-panel { max-width: 800px; }
.settings-row { display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: 16px; }
.settings-row h2 { margin: 0; font-size: 17px; }
.settings-row p { margin: 7px 0 0; color: #58667a; line-height: 1.6; }
.switch-group { display: inline-flex; align-items: center; gap: 10px; color: #344054; }
</style>
