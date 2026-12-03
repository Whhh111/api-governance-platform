<template>
  <section>
    <div class="heading">
      <div><h2>限时抢购</h2><p class="muted">每天北京时间 19:00 开抢。进行中的场次可新增或关闭商品，已加入商品的价格和名额改动于下一场生效。</p></div>
      <el-button @click="load">刷新</el-button>
    </div>
    <el-card shadow="never">
      <el-table v-loading="loading" :data="rows" empty-text="本店暂无商品，请先到商品管理添加">
        <el-table-column prop="name" label="商品" min-width="210" />
        <el-table-column prop="sku" label="商品编码" min-width="115" />
        <el-table-column label="日常售价" width="120"><template #default="{ row }">¥{{ money(row.regular_price) }}</template></el-table-column>
        <el-table-column prop="available" label="当前可售库存" width="125" />
        <el-table-column label="抢购价" width="115"><template #default="{ row }">{{ row.flash_price == null ? '—' : '¥' + money(row.flash_price) }}</template></el-table-column>
        <el-table-column label="抢购名额" width="110"><template #default="{ row }">{{ row.quantity ?? '—' }}</template></el-table-column>
        <el-table-column label="活动设置" width="115"><template #default="{ row }">
          <el-tag :type="row.enabled && row.status === 'on_sale' ? 'success' : 'info'">
            {{ row.status !== 'on_sale' ? '商品下架' : row.enabled ? '已开启' : '未开启' }}
          </el-tag>
        </template></el-table-column>
        <el-table-column label="操作" width="110"><template #default="{ row }">
          <el-button type="primary" link @click="edit(row)">配置抢购</el-button>
        </template></el-table-column>
      </el-table>
    </el-card>
    <el-dialog v-model="open" title="配置抢购商品" width="460px">
      <el-form label-position="top" @submit.prevent="save">
        <el-form-item label="商品">{{ selected?.name }}</el-form-item>
        <el-form-item label="抢购价（元）"><el-input-number v-model="price" :min="0.01" :max="9999999999.99" :precision="2" /></el-form-item>
        <el-form-item label="每日抢购名额"><el-input-number v-model="quantity" :min="1" :max="2147483647" :precision="0" /></el-form-item>
        <el-form-item label="参与抢购"><el-switch v-model="enabled" /></el-form-item>
        <el-button type="primary" native-type="submit" :loading="saving" :disabled="!price || !quantity">保存</el-button>
      </el-form>
    </el-dialog>
  </section>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { merchantApi, money, type MerchantFlashProduct } from '../api'

const rows = ref<MerchantFlashProduct[]>([])
const selected = ref<MerchantFlashProduct>()
const loading = ref(false)
const saving = ref(false)
const open = ref(false)
const price = ref<number>()
const quantity = ref<number>()
const enabled = ref(true)

async function load() {
  loading.value = true
  try { rows.value = await merchantApi.flashProducts() }
  catch { /* 请求层已提示 */ } finally { loading.value = false }
}

function edit(row: MerchantFlashProduct) {
  selected.value = row
  price.value = Number(row.flash_price ?? row.regular_price)
  quantity.value = row.quantity ?? Math.max(1, row.available)
  enabled.value = row.flash_price == null || Boolean(row.enabled)
  open.value = true
}

async function save() {
  if (!selected.value || !price.value || !quantity.value || saving.value) return
  saving.value = true
  try {
    await merchantApi.saveFlashProduct(selected.value.product_id, {
      price: price.value, quantity: quantity.value, enabled: enabled.value
    })
    open.value = false
    ElMessage.success('抢购设置已保存')
    await load()
  } catch { /* 请求层已提示 */ } finally { saving.value = false }
}

onMounted(load)
</script>

<style scoped>
.heading { display: flex; align-items: center; justify-content: space-between; gap: 16px; margin-bottom: 16px; }
.heading h2 { margin: 0; }
.heading p { margin: 8px 0 0; }
</style>
