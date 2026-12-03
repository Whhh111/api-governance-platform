<template>
  <div>
    <h2 class="section-title">购物车</h2>
    <div class="page-box">
      <div v-if="loading" class="empty-box">加载中...</div>
      <template v-else-if="rows.length">
        <el-table :data="rows" size="large" style="width:100%">
          <el-table-column label="商品" min-width="320">
            <template #default="{ row }">
              <div class="cart-product">
                <div class="cart-thumb" :style="{ background: themeOf(row.category_name).bg }">{{ themeOf(row.category_name).emoji }}</div>
                <div>
                  <div class="cart-name" @click="router.push(`/product/${row.product_id}`)">{{ row.name }}</div>
                  <div class="muted" style="font-size:12px;margin-top:4px">{{ row.sku }} · 库存 {{ row.stock }}</div>
                </div>
              </div>
            </template>
          </el-table-column>
          <el-table-column label="单价" width="120">
            <template #default="{ row }"><span class="price">¥{{ money(row.price) }}</span></template>
          </el-table-column>
          <el-table-column label="数量" width="170">
            <template #default="{ row }">
              <el-input-number v-model="row.quantity" :min="1" :max="row.stock" size="small" @change="(v: number) => changeQty(row, v)" />
            </template>
          </el-table-column>
          <el-table-column label="小计" width="130">
            <template #default="{ row }"><span class="price">¥{{ money(row.price * row.quantity) }}</span></template>
          </el-table-column>
          <el-table-column label="操作" width="90">
            <template #default="{ row }">
              <el-button type="danger" link @click="remove(row)">删除</el-button>
            </template>
          </el-table-column>
        </el-table>

        <div class="cart-footer">
          <el-button link type="danger" @click="clear">清空购物车</el-button>
          <div class="cart-summary">
            <span>共 <b>{{ count }}</b> 件商品，合计：</span>
            <span class="price" style="font-size:24px"><span class="price-symbol">¥</span>{{ money(total) }}</span>
            <el-button type="primary" size="large" style="margin-left:20px" @click="router.push('/checkout')">去结算</el-button>
          </div>
        </div>
      </template>
      <div v-else class="empty-box">
        <div style="font-size:52px">🛒</div>
        <p>购物车还是空的</p>
        <el-button type="primary" @click="router.push('/')">去逛逛</el-button>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { shopApi } from '../api'
import { auth } from '../store/auth'
import { themeOf, money } from '../utils/format'

const router = useRouter()
const rows = ref<any[]>([])
const count = ref(0)
const total = ref(0)
const loading = ref(true)

async function load() {
  loading.value = true
  try {
    const res: any = await shopApi.cart()
    rows.value = res.rows || []
    count.value = res.count || 0
    total.value = Number(res.total || 0)
    auth.setCartCount(count.value)
  } finally { loading.value = false }
}

async function changeQty(row: any, v: number) {
  try { await shopApi.updateCart(row.id, v); await load() } catch { /* 已提示 */ }
}

async function remove(row: any) {
  try { await shopApi.deleteCart(row.id); await load(); ElMessage.success('已删除') } catch { /* 已提示 */ }
}

async function clear() {
  await ElMessageBox.confirm('确定清空购物车吗？', '提示', { type: 'warning' })
  try { await shopApi.clearCart(); await load() } catch { /* 取消或失败 */ }
}

onMounted(load)
</script>

<style scoped>
.cart-product { display: flex; align-items: center; gap: 12px; }
.cart-thumb { width: 62px; height: 62px; border-radius: 8px; display: flex; align-items: center; justify-content: center; font-size: 28px; color: #fff; flex-shrink: 0; }
.cart-name { font-size: 14px; cursor: pointer; line-height: 1.4; }
.cart-name:hover { color: #e4393c; }
.cart-footer { display: flex; align-items: center; justify-content: space-between; margin-top: 22px; padding-top: 18px; border-top: 1px solid #eef0f4; }
.cart-summary { display: flex; align-items: center; font-size: 14px; }
</style>
