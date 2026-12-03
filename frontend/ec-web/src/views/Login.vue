<template>
  <div class="login-page">
    <div class="login-panel">
      <div class="login-brand">
        <span class="brand-mark">云</span>
        <div>
          <h1>云商城</h1>
          <p>统一接口治理平台 · 电商演示</p>
        </div>
      </div>

      <el-tabs v-model="mode" class="login-tabs">
        <el-tab-pane label="登录" name="login" />
        <el-tab-pane label="注册" name="register" />
      </el-tabs>

      <el-form ref="formRef" :model="form" :rules="rules" label-position="top" @keyup.enter="submit">
        <el-form-item label="用户名" prop="username">
          <el-input v-model="form.username" placeholder="请输入用户名" size="large" :prefix-icon="User" />
        </el-form-item>
        <el-form-item label="密码" prop="password">
          <el-input v-model="form.password" type="password" show-password placeholder="请输入密码" size="large" :prefix-icon="Lock" />
        </el-form-item>
        <template v-if="mode === 'register'">
          <el-form-item label="确认密码" prop="confirmPassword">
            <el-input v-model="form.confirmPassword" type="password" show-password placeholder="请再次输入密码" size="large" :prefix-icon="Lock" />
          </el-form-item>
          <el-form-item label="昵称" prop="nickname">
            <el-input v-model="form.nickname" placeholder="选填，默认同用户名" size="large" />
          </el-form-item>
          <el-form-item label="手机号" prop="phone">
            <el-input v-model="form.phone" placeholder="选填" size="large" />
          </el-form-item>
          <el-form-item label="所在城市" prop="city">
            <el-input v-model="form.city" placeholder="选填，如 北京" size="large" />
          </el-form-item>
        </template>
      </el-form>

      <el-button type="primary" size="large" class="submit-btn" :loading="loading" @click="submit">
        {{ mode === 'login' ? '登 录' : '注 册' }}
      </el-button>

      <div class="demo-tip">
        <strong>演示账号</strong>：zhangsan / 123456（种子用户密码统一为 123456）
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { User, Lock } from '@element-plus/icons-vue'
import { auth } from '../store/auth'
import { shopApi } from '../api'

const router = useRouter()
const mode = ref<'login' | 'register'>('login')
const loading = ref(false)
const formRef = ref()
const form = reactive({ username: '', password: '', confirmPassword: '', nickname: '', phone: '', city: '' })

const rules = {
  username: [{ required: true, message: '请输入用户名', trigger: 'blur' }],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }],
  confirmPassword: [{ validator: (_r: any, v: string, cb: any) => mode.value !== 'register' || v === form.password ? cb() : cb(new Error('两次密码不一致')), trigger: 'blur' }]
}

watch(mode, () => formRef.value?.clearValidate())

async function submit() {
  if (!formRef.value || loading.value) return
  await formRef.value.validate(async (valid: boolean) => {
    if (!valid || loading.value) return
    const registering = mode.value === 'register'
    loading.value = true
    try {
      const payload: any = { username: form.username, password: form.password }
      if (registering) Object.assign(payload, { nickname: form.nickname, phone: form.phone, city: form.city })
      const res: any = registering ? await shopApi.register(payload) : await shopApi.login(payload)
      auth.setSession(res.token, res.user)
      ElMessage.success(registering ? '注册成功，已自动登录' : '登录成功')
      await router.replace(registering ? { path: '/interests', query: { welcome: '1' } } : '/')
    } catch { /* 错误已由拦截器提示 */ } finally { loading.value = false }
  })
}
</script>

<style scoped>
.login-page { min-height: 100vh; display: flex; align-items: center; justify-content: center; background: linear-gradient(135deg,#fff5f2 0%,#f5f7fa 55%,#eef3ff 100%); padding: 24px; }
.login-panel { width: 420px; background: #fff; border-radius: 16px; padding: 34px 36px 28px; box-shadow: 0 18px 50px rgba(31,41,55,.12); }
.login-brand { display: flex; align-items: center; gap: 12px; margin-bottom: 22px; }
.brand-mark { width: 46px; height: 46px; border-radius: 12px; background: linear-gradient(135deg,#ff6a3d,#e4393c); color: #fff; display: flex; align-items: center; justify-content: center; font-size: 24px; font-weight: 700; }
.login-brand h1 { margin: 0; font-size: 23px; color: #e4393c; }
.login-brand p { margin: 3px 0 0; font-size: 12px; color: #9ca3af; }
.login-tabs :deep(.el-tabs__item) { font-size: 15px; }
.submit-btn { width: 100%; margin-top: 6px; background: #e4393c; border-color: #e4393c; font-size: 15px; letter-spacing: 3px; }
.submit-btn:hover { background: #cf2f32; border-color: #cf2f32; }
.demo-tip { margin-top: 18px; padding: 10px 12px; background: #fff7ed; border: 1px solid #ffedd5; border-radius: 8px; font-size: 12px; color: #9a5b13; line-height: 1.6; }
</style>
