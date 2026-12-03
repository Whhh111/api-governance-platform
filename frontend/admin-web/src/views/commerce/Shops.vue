<template>
  <div>
    <div class="page-header">
      <h2>店铺管理</h2>
      <el-button type="primary" @click="edit()">新增店铺</el-button>
    </div>
    <el-card shadow="never">
      <el-table v-loading="loading" :data="shops" empty-text="暂无店铺">
        <el-table-column prop="merchant_no" label="店铺编码" width="125" />
        <el-table-column prop="shop_name" label="店铺名称" min-width="210">
          <template #default="{ row }">
            <el-link :href="shopBackend(row.id)" target="_blank" rel="noopener noreferrer" type="primary">{{ row.shop_name }}</el-link>
          </template>
        </el-table-column>
        <el-table-column prop="product_count" label="商品数" width="95" />
        <el-table-column prop="heat" label="热度" width="110" />
        <el-table-column label="营业状态" width="110">
          <template #default="{ row }">
            <el-tag :type="row.status === 'active' ? 'success' : 'info'">{{ row.status === 'active' ? '营业中' : '已冻结' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="185">
          <template #default="{ row }">
            <el-link :href="shopBackend(row.id)" target="_blank" rel="noopener noreferrer" type="primary">进入后台</el-link>
            <el-button link type="primary" @click="edit(row)">编辑店铺</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <el-dialog v-model="dialogOpen" :title="selected ? '编辑店铺' : '新增店铺'" width="min(540px, 94vw)" @closed="resetOwner">
      <el-form label-position="top" @submit.prevent="save">
        <el-form-item v-if="!selected" label="店铺编码"><el-input v-model="owner.merchantNo" maxlength="64" placeholder="如 SHOP-001" /></el-form-item>
        <el-form-item label="店铺名称"><el-input v-model="form.name" maxlength="128" /></el-form-item>
        <el-form-item label="店铺简介"><el-input v-model="form.description" type="textarea" :rows="2" maxlength="500" /></el-form-item>
        <el-form-item label="展示热度">
          <el-input-number v-model="form.heat" :min="0" :max="999999999" :precision="0" />
          <span class="heat-note">热度越高，店铺在买家端越靠前</span>
        </el-form-item>
        <el-form-item label="营业状态">
          <el-radio-group v-model="form.status">
            <el-radio value="active">营业中</el-radio>
            <el-radio value="frozen">冻结</el-radio>
          </el-radio-group>
        </el-form-item>
        <template v-if="!selected">
          <el-form-item label="店主账号"><el-input v-model="owner.ownerUsername" autocomplete="off" maxlength="64" /></el-form-item>
          <el-form-item label="初始密码"><el-input v-model="owner.ownerPassword" type="password" show-password autocomplete="new-password" /></el-form-item>
        </template>
        <el-button type="primary" native-type="submit" :loading="saving" :disabled="!canSave">保存</el-button>
      </el-form>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { shopAdminApi, type ManagedShop, type ShopSettings } from '../../api'

const shops = ref<ManagedShop[]>([])
const loading = ref(false)
const saving = ref(false)
const dialogOpen = ref(false)
const selected = ref<ManagedShop | null>(null)
const form = reactive<ShopSettings>({ name: '', description: '', heat: 0, status: 'active' })
const owner = reactive({ merchantNo: '', ownerUsername: '', ownerPassword: '' })
const canSave = computed(() => form.name.trim() && Number.isInteger(form.heat)
  && (selected.value || (/^[A-Za-z0-9_-]{2,64}$/.test(owner.merchantNo)
    && /^[A-Za-z0-9_.-]{3,64}$/.test(owner.ownerUsername) && owner.ownerPassword.length >= 8)))

function shopBackend(id: number) {
  const base = import.meta.env.VITE_MERCHANT_WEB_URL || `${location.protocol}//${location.hostname}:5175`
  const url = new URL(base, location.origin)
  url.hash = `/shops/${id}`
  return url.href
}

async function load() {
  loading.value = true
  try {
    shops.value = await shopAdminApi.list()
  } catch { /* 请求层已提示 */ } finally { loading.value = false }
}

function resetOwner() {
  Object.assign(owner, { merchantNo: '', ownerUsername: '', ownerPassword: '' })
}

function edit(shop?: ManagedShop) {
  selected.value = shop ?? null
  Object.assign(form, {
    name: shop?.shop_name ?? '', description: shop?.shop_description ?? '',
    heat: shop?.heat ?? 0, status: shop?.status ?? 'active'
  })
  dialogOpen.value = true
}

async function save() {
  if (!canSave.value || saving.value) return
  saving.value = true
  try {
    if (selected.value) await shopAdminApi.update(selected.value.id, form)
    else await shopAdminApi.create({ ...owner, shop: form })
    dialogOpen.value = false
    ElMessage.success('店铺已保存')
    await load()
  } catch { /* 请求层已提示 */ } finally { saving.value = false }
}

onMounted(load)
</script>

<style scoped>
.page-header { display: flex; justify-content: space-between; align-items: center; margin-bottom: 16px; }
.el-link + .el-button { margin-left: 14px; }
.heat-note { margin-left: 12px; color: #667085; font-size: 13px; }
</style>
