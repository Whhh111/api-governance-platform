<template>
  <div class="login-page">
    <div class="login-panel">
      <div class="login-brand">
        <span class="brand-mark">商</span>
        <div><h1>商家中心</h1><p>云商城 · 电商商户侧 / 物流商户侧</p></div>
      </div>
      <p v-if="targetShop" class="shop-login-note">请使用平台管理员或所选店铺的账号登录。</p>
      <el-form ref="formRef" :model="form" :rules="rules" label-position="top" @keyup.enter="submit">
        <el-form-item label="账号" prop="username"><el-input v-model="form.username" placeholder="请输入商户账号" size="large" :prefix-icon="User" /></el-form-item>
        <el-form-item label="密码" prop="password"><el-input v-model="form.password" type="password" show-password placeholder="请输入密码" size="large" :prefix-icon="Lock" /></el-form-item>
      </el-form>
      <el-button type="primary" size="large" class="submit-btn" :loading="loading" @click="submit">登 录</el-button>
      <div class="demo-tip"><strong>演示账号</strong>：merchant / 123456（平台管理员）、shop2 / 123456（店主）</div>
      <div class="link-row"><a href="http://localhost:5174" target="_blank">前往买家端商城 →</a></div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, ref, reactive } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { User, Lock } from '@element-plus/icons-vue'
import { auth } from '../store/auth'
import { merchantApi } from '../api'

const router = useRouter()
const route = useRoute()
const targetShop = computed(() => typeof route.query.shopId === 'string' && /^\d+$/.test(route.query.shopId) ? route.query.shopId : '')
const formRef = ref()
const loading = ref(false)
const form = reactive({ username: '', password: '' })
const rules = {
  username: [{ required: true, message: '请输入账号', trigger: 'blur' }],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }]
}

async function submit() {
  if (!formRef.value || loading.value) return
  await formRef.value.validate(async (valid: boolean) => {
    if (!valid) return
    loading.value = true
    try {
      const res: any = await merchantApi.login(form)
      if (targetShop.value && res.account.role !== 'platform_admin' && String(res.account.merchant_id) !== targetShop.value) {
        ElMessage.error('此账号不属于所选店铺，请使用该店铺的账号')
        return
      }
      auth.setSession(res.token, res.account)
      ElMessage.success('登录成功')
      await router.replace(targetShop.value ? { name: 'shop-workspace', params: { shopId: targetShop.value } } : '/')
    } catch { /* 已提示 */ } finally { loading.value = false }
  })
}
</script>

<style scoped>
.login-page { min-height: 100vh; display: flex; align-items: center; justify-content: center; background: linear-gradient(135deg,#1f2937,#3b2f4a 60%,#7f2f39); padding: 24px; }
.login-panel { width: 410px; background: #fff; border-radius: 16px; padding: 34px 36px 26px; box-shadow: 0 18px 50px rgba(0,0,0,.25); }
.login-brand { display: flex; align-items: center; gap: 12px; margin-bottom: 24px; }
.brand-mark { width: 46px; height: 46px; border-radius: 12px; background: linear-gradient(135deg,#ff6a3d,#e4393c); color: #fff; display: flex; align-items: center; justify-content: center; font-size: 23px; font-weight: 700; }
.login-brand h1 { margin: 0; font-size: 22px; }
.login-brand p { margin: 3px 0 0; font-size: 12px; color: #9ca3af; }
.submit-btn { width: 100%; margin-top: 6px; background: #e4393c; border-color: #e4393c; font-size: 15px; letter-spacing: 3px; }
.demo-tip { margin-top: 18px; padding: 10px 12px; background: #fff7ed; border: 1px solid #ffedd5; border-radius: 8px; font-size: 12px; color: #9a5b13; line-height: 1.6; }
.link-row { text-align: center; margin-top: 14px; font-size: 13px; color: #e4393c; }
.shop-login-note { color: #475569; font-size: 13px; }
</style>
