<template>
  <div>
    <h2 class="section-title">确认订单</h2>
    <el-row :gutter="16">
      <el-col :span="15">
        <div class="page-box" style="margin-bottom:16px">
          <h3 class="box-title">收货信息</h3>
          <el-form :model="form" label-width="90px">
            <el-form-item label="收货人"><el-input v-model="form.receiver" placeholder="请输入收货人姓名" /></el-form-item>
            <el-form-item label="手机号"><el-input v-model="form.receiverPhone" placeholder="请输入手机号" /></el-form-item>
            <el-form-item label="收货地址"><el-input v-model="form.address" type="textarea" :rows="2" placeholder="请输入详细地址" /></el-form-item>
          </el-form>
        </div>
        <div class="page-box">
          <h3 class="box-title">支付方式</h3>
          <el-radio-group v-model="form.payMethod">
            <el-radio-button value="alipay">支付宝</el-radio-button>
            <el-radio-button value="wechat">微信支付</el-radio-button>
            <el-radio-button value="card">银行卡</el-radio-button>
          </el-radio-group>
        </div>
      </el-col>

      <el-col :span="9">
        <div class="page-box">
          <h3 class="box-title">商品清单</h3>
          <div v-for="r in rows" :key="r.id" class="co-item">
            <span class="co-name">{{ r.name }} × {{ r.quantity }}</span>
            <span class="price">¥{{ money(r.price * r.quantity) }}</span>
          </div>
          <div class="co-total">
            <span>应付总额</span>
            <span class="price" style="font-size:24px"><span class="price-symbol">¥</span>{{ money(total) }}</span>
          </div>
          <el-button type="primary" size="large" style="width:100%;margin-top:16px" :loading="submitting" @click="submit">
            提交订单
          </el-button>
          <div class="muted" style="font-size:12px;margin-top:10px;text-align:center">不同店铺的商品会分别下单，提交后可在「我的订单」付款。</div>
        </div>
      </el-col>
    </el-row>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { shopApi } from '../api'
import { auth } from '../store/auth'
import { money } from '../utils/format'

const router = useRouter()
const rows = ref<any[]>([])
const total = ref(0)
const submitting = ref(false)
const form = reactive({ receiver: '', receiverPhone: '', address: '', payMethod: 'alipay' })

async function load() {
  const res: any = await shopApi.cart()
  rows.value = res.rows || []
  total.value = Number(res.total || 0)
  if (!rows.value.length) { ElMessage.warning('购物车是空的'); router.push('/cart') }
  if (auth.user) {
    form.receiver = form.receiver || auth.user.nickname || auth.user.username
    form.receiverPhone = form.receiverPhone || auth.user.phone || ''
    form.address = form.address || (auth.user.city ? auth.user.city + '市 ' : '')
  }
}

async function submit() {
  if (submitting.value) return
  if (!form.receiver.trim() || !form.address.trim()) { ElMessage.warning('请填写收货人和地址'); return }
  submitting.value = true
  try {
    const res: any = await shopApi.checkout(form)
    auth.setCartCount(0)
    ElMessage.success(res.orders?.length ? `已按店铺提交 ${res.orders.length} 笔订单，请分别付款` : `下单成功，订单号 ${res.orderNo}`)
    router.push('/orders')
  } catch { /* 已提示 */ } finally { submitting.value = false }
}

onMounted(load)
</script>

<style scoped>
.box-title { font-size: 16px; margin: 0 0 18px; padding-bottom: 12px; border-bottom: 1px solid #eef0f4; }
.co-item { display: flex; justify-content: space-between; gap: 12px; padding: 9px 0; border-bottom: 1px dashed #eef0f4; font-size: 13px; }
.co-name { flex: 1; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.co-total { display: flex; justify-content: space-between; align-items: center; margin-top: 18px; font-size: 14px; }
</style>
