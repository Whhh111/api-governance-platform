<template>
  <div>
    <div class="page-head">
      <h2 class="section-title">商品管理</h2>
      <div>
        <el-button @click="sync">从电商库同步</el-button>
        <el-button @click="load">刷新</el-button>
        <el-button type="primary" :loading="loadingCategories" @click="openCreate">
          <el-icon><Plus /></el-icon>新增商品
        </el-button>
      </div>
    </div>
    <div class="page-box">
      <div class="filter-row">
        <el-input v-model="keyword" placeholder="搜索商品名" clearable style="width:240px" @keyup.enter="load" @clear="load" />
        <el-select v-model="status" placeholder="状态" clearable style="width:140px;margin-left:10px" @change="load">
          <el-option label="在售" value="on_sale" /><el-option label="下架" value="off_sale" />
        </el-select>
      </div>
      <el-table :data="rows" size="small" style="margin-top:14px">
        <el-table-column prop="id" label="编号" width="70" />
        <el-table-column prop="name" label="商品名称" min-width="240" show-overflow-tooltip />
        <el-table-column prop="sku" label="商品编码" width="140" />
        <el-table-column prop="category_name" label="分类" width="110" />
        <el-table-column label="售价" width="120"><template #default="{ row }"><span class="price">¥{{ money(row.price) }}</span></template></el-table-column>
        <el-table-column prop="stock" label="库存" width="90" />
        <el-table-column prop="sales" label="销量" width="90" />
        <el-table-column label="状态" width="90"><template #default="{ row }"><el-tag :type="row.status === 'on_sale' ? 'success' : 'info'" size="small">{{ row.status === 'on_sale' ? '在售' : '下架' }}</el-tag></template></el-table-column>
        <el-table-column label="操作" width="200" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="edit(row)">编辑</el-button>
            <el-button link :type="row.status === 'on_sale' ? 'danger' : 'success'" @click="toggle(row)">{{ row.status === 'on_sale' ? '下架' : '上架' }}</el-button>
          </template>
        </el-table-column>
      </el-table>
      <div v-if="!rows.length" class="empty-box">{{ keyword || status ? '未找到符合条件的商品' : '暂无商品，可点击「新增商品」' }}</div>
    </div>

    <el-dialog v-model="createVisible" title="新增商品" width="min(520px, 94vw)"
      :close-on-click-modal="!creating" :close-on-press-escape="!creating" :show-close="!creating">
      <el-form ref="createFormRef" :model="draft" :rules="createRules" label-width="96px" @submit.prevent="create">
        <el-form-item label="商品名称" prop="name">
          <el-input v-model.trim="draft.name" maxlength="200" placeholder="请输入商品名称" />
        </el-form-item>
        <el-form-item label="商品编码" prop="sku">
          <el-input v-model.trim="draft.sku" maxlength="64" placeholder="请输入唯一的商品编码" />
        </el-form-item>
        <el-form-item label="商品分类" prop="categoryId">
          <el-select v-model="draft.categoryId" placeholder="请选择分类" filterable style="width:100%">
            <el-option v-for="category in categories" :key="category.id" :label="category.name" :value="category.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="品牌">
          <el-input v-model.trim="draft.brand" maxlength="64" placeholder="选填" />
        </el-form-item>
        <el-form-item label="售价（元）" prop="price">
          <el-input-number v-model="draft.price" :min="0" :max="9999999999.99" :precision="2" :step="0.01" style="width:100%" />
        </el-form-item>
        <el-form-item label="库存" prop="stock">
          <el-input-number v-model="draft.stock" :min="0" :max="2147483647" :precision="0" style="width:100%" />
        </el-form-item>
        <el-form-item label="销售状态">
          <el-radio-group v-model="draft.status">
            <el-radio value="off_sale">下架</el-radio>
            <el-radio value="on_sale">在售</el-radio>
          </el-radio-group>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button :disabled="creating" @click="createVisible = false">取消</el-button>
        <el-button type="primary" :loading="creating" @click="create">保存商品</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="visible" title="编辑商品" width="440px">
      <el-form :model="form" label-width="90px">
        <el-form-item label="商品名称"><el-input :model-value="current?.name" disabled /></el-form-item>
        <el-form-item label="售价"><el-input-number v-model="form.price" :min="0" :precision="2" style="width:100%" /></el-form-item>
        <el-form-item label="库存"><el-input-number v-model="form.stock" :min="0" style="width:100%" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="visible = false">取消</el-button>
        <el-button type="primary" @click="save">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, onMounted } from 'vue'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import { merchantApi, money } from '../api'
import type { NewProduct } from '../api'

const rows = ref<any[]>([])
const keyword = ref('')
const status = ref('')
const visible = ref(false)
const current = ref<any>(null)
const form = reactive({ price: 0, stock: 0 })
const createVisible = ref(false)
const creating = ref(false)
const loadingCategories = ref(false)
const categories = ref<{ id: number; name: string }[]>([])
const createFormRef = ref<FormInstance>()
const initialDraft: NewProduct = { name: '', sku: '', categoryId: undefined, brand: '', price: undefined, stock: 0, status: 'off_sale' }
const draft = reactive<NewProduct>({ ...initialDraft })
const createRules: FormRules<NewProduct> = {
  name: [{ required: true, whitespace: true, message: '请输入商品名称', trigger: 'blur' }],
  sku: [{ required: true, whitespace: true, message: '请输入商品编码', trigger: 'blur' }],
  categoryId: [{ required: true, type: 'number', message: '请选择商品分类', trigger: 'change' }],
  price: [{ required: true, type: 'number', message: '请输入售价', trigger: 'change' }],
  stock: [{ required: true, type: 'integer', message: '请输入整数库存', trigger: 'change' }]
}

async function load() {
  rows.value = (await merchantApi.products({ keyword: keyword.value, status: status.value })) || []
}

async function openCreate() {
  loadingCategories.value = true
  try {
    categories.value = await merchantApi.productCategories()
    Object.assign(draft, initialDraft)
    createFormRef.value?.clearValidate()
    createVisible.value = true
  } catch {
    // 请求拦截器已提示分类加载失败。
  } finally {
    loadingCategories.value = false
  }
}

async function create() {
  if (creating.value || !createFormRef.value) return
  creating.value = true
  try {
    if (!await createFormRef.value.validate().catch(() => false)) return
    await merchantApi.createProduct({ ...draft })
    ElMessage.success('商品已新增')
    createVisible.value = false
    keyword.value = ''
    status.value = ''
    await load()
  } catch {
    // 请求拦截器已提示保存或刷新失败。
  } finally {
    creating.value = false
  }
}
async function sync() { await merchantApi.syncProducts(); ElMessage.success('同步完成'); load() }
function edit(row: any) { current.value = row; form.price = Number(row.price); form.stock = Number(row.stock); visible.value = true }
async function save() {
  await merchantApi.updateProduct(current.value.id, { price: form.price, stock: form.stock })
  ElMessage.success('已保存'); visible.value = false; load()
}
async function toggle(row: any) {
  await ElMessageBox.confirm(`确定${row.status === 'on_sale' ? '下架' : '上架'}该商品吗？`, '提示', { type: 'warning' })
  await merchantApi.updateProduct(row.id, { status: row.status === 'on_sale' ? 'off_sale' : 'on_sale' })
  ElMessage.success('操作成功'); load()
}
onMounted(load)
</script>

<style scoped>
.page-head { display: flex; justify-content: space-between; align-items: center; }
.filter-row { display: flex; }
</style>
