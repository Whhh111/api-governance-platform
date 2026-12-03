<template>
  <section v-loading="loading">
    <div class="shop-heading">
      <h2>店铺管理</h2>
      <div class="shop-actions">
        <el-button @click="router.push('/orders')">查看本店订单</el-button>
        <el-button type="primary" @click="router.push('/support/commerce')">进入电商客服</el-button>
      </div>
    </div>
    <div v-if="shop" class="settings-grid">
      <el-card shadow="never">
        <template #header>店铺资料</template>
        <el-form label-position="top" @submit.prevent="save">
          <el-form-item label="店铺名称"><el-input v-model="profile.name" maxlength="128" /></el-form-item>
          <el-form-item label="店铺简介"><el-input v-model="profile.description" type="textarea" :rows="3" maxlength="500" /></el-form-item>
          <el-form-item label="店铺热度"><span>{{ shop.heat }}（平台管理）</span></el-form-item>
          <el-button type="primary" native-type="submit" :loading="saving" :disabled="!profile.name.trim()">保存资料</el-button>
        </el-form>
      </el-card>

      <el-card shadow="never">
        <template #header>
          <div class="agents-header"><span>本店客服</span>
            <el-button size="small" type="primary" @click="agentOpen = true">新增客服</el-button>
          </div>
        </template>
        <el-table :data="agents" empty-text="暂无专用客服账号，店主可在电商客服工作台接待">
          <el-table-column prop="username" label="账号" min-width="140" />
          <el-table-column prop="real_name" label="姓名" min-width="100" />
          <el-table-column label="状态" width="95">
            <template #default="{ row }">{{ row.status === 'active' ? '启用' : '停用' }}</template>
          </el-table-column>
        </el-table>
      </el-card>
    </div>

    <el-dialog v-model="agentOpen" title="新增本店客服" width="min(460px, 94vw)" @closed="resetAgent">
      <el-form label-position="top" @submit.prevent="createAgent">
        <el-form-item label="登录账号"><el-input v-model="agent.username" maxlength="64" autocomplete="off" /></el-form-item>
        <el-form-item label="客服姓名"><el-input v-model="agent.name" maxlength="64" /></el-form-item>
        <el-form-item label="初始密码"><el-input v-model="agent.password" type="password" show-password autocomplete="new-password" /></el-form-item>
        <el-button type="primary" native-type="submit" :loading="creating" :disabled="!canCreate">创建客服</el-button>
      </el-form>
    </el-dialog>
  </section>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { merchantApi } from '../api'
import { auth } from '../store/auth'

const router = useRouter()
const shop = ref<{ heat: number } | null>(null)
const agents = ref([])
const loading = ref(false)
const saving = ref(false)
const creating = ref(false)
const agentOpen = ref(false)
const profile = reactive({ name: '', description: '' })
const agent = reactive({ username: '', name: '', password: '' })
const canCreate = computed(() => /^[A-Za-z0-9_.-]{3,64}$/.test(agent.username.trim()) && agent.name.trim() && agent.password.length >= 8)

async function load() {
  loading.value = true
  try {
    const result = await merchantApi.shopSettings()
    shop.value = result.shop
    profile.name = result.shop.shop_name
    profile.description = result.shop.shop_description
    agents.value = result.agents
  } catch { /* 请求层已提示 */ } finally { loading.value = false }
}

async function save() {
  if (saving.value) return
  saving.value = true
  try {
    await merchantApi.updateShop(profile)
    auth.setSession(auth.token, { ...auth.account, shop_name: profile.name.trim() })
    ElMessage.success('已保存店铺资料')
    await load()
  } catch { /* 请求层已提示 */ } finally { saving.value = false }
}

function resetAgent() {
  Object.assign(agent, { username: '', name: '', password: '' })
}

async function createAgent() {
  if (!canCreate.value || creating.value) return
  creating.value = true
  try {
    await merchantApi.createAgent(agent)
    agentOpen.value = false
    ElMessage.success('客服账号已创建')
    await load()
  } catch { /* 请求层已提示 */ } finally { creating.value = false }
}

onMounted(load)
</script>

<style scoped>
.settings-grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(100%, 420px), 1fr)); align-items: start; gap: 16px; }
.agents-header { display: flex; justify-content: space-between; align-items: center; }
.shop-heading { display: flex; align-items: center; justify-content: space-between; flex-wrap: wrap; gap: 10px; }
.shop-actions { display: flex; flex-wrap: wrap; gap: 8px; }
.shop-actions .el-button + .el-button { margin: 0; }
</style>
