<template>
  <div>
    <div class="page-header">
      <h2>接口目录</h2>
      <el-button type="primary" @click="openCreate">新增接口</el-button>
    </div>

    <el-card shadow="never" class="search-card">
      <el-form :inline="true" :model="query" size="small">
        <el-form-item label="状态">
          <el-select v-model="query.status" clearable placeholder="全部" style="width: 120px">
            <el-option v-for="s in statuses" :key="s.value" :label="s.label" :value="s.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="方法">
          <el-select v-model="query.method" clearable placeholder="全部" style="width: 100px">
            <el-option v-for="m in methods" :key="m" :label="m" :value="m" />
          </el-select>
        </el-form-item>
        <el-form-item label="关键词">
          <el-input v-model="query.keyword" placeholder="接口名/路径" clearable style="width: 200px" @keyup.enter="load" />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="load">查询</el-button>
          <el-button @click="reset">重置</el-button>
        </el-form-item>
      </el-form>
    </el-card>

    <el-card shadow="never" style="margin-top: 14px">
      <el-table :data="rows" size="small" stripe v-loading="loading">
        <el-table-column label="方法" width="80">
          <template #default="{ row }"><el-tag size="small" :type="methodType(row.method)">{{ row.method }}</el-tag></template>
        </el-table-column>
        <el-table-column prop="name" label="接口名称" min-width="130" />
        <el-table-column prop="path" label="路径" min-width="220" show-overflow-tooltip />
        <el-table-column prop="serviceName" label="所属服务" width="140" />
        <el-table-column prop="version" label="版本" width="70" />
        <el-table-column prop="status" label="状态" width="100">
          <template #default="{ row }"><el-tag size="small" :type="statusType(row.status)">{{ statusText(row.status) }}</el-tag></template>
        </el-table-column>
        <el-table-column prop="source" label="来源" width="120" />
        <el-table-column label="操作" width="260" fixed="right">
          <template #default="{ row }">
            <el-button v-if="row.status === 'draft'" link type="primary" size="small" @click="act(row, 'publish')">发布</el-button>
            <el-button v-if="row.status === 'published'" link size="small" @click="act(row, 'deprecate')">弃用</el-button>
            <el-button v-if="['published','deprecated'].includes(row.status)" link type="warning" size="small" @click="act(row, 'offline')">下线</el-button>
            <el-button v-if="row.status === 'offline'" link type="success" size="small" @click="act(row, 'restore')">恢复</el-button>
            <el-button link size="small" @click="openEdit(row)">编辑</el-button>
            <el-button link type="danger" size="small" @click="remove(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-pagination style="margin-top: 14px; justify-content: flex-end"
        background layout="total, sizes, prev, pager, next" :total="total"
        v-model:current-page="query.current" v-model:page-size="query.size"
        :page-sizes="[10, 20, 50]" @current-change="load" @size-change="load" />
    </el-card>

    <el-dialog v-model="editVisible" :title="form.id ? '编辑接口' : '新增接口'" width="560px">
      <el-form :model="form" label-width="90px">
        <el-form-item label="所属服务编号"><el-input-number v-model="form.serviceId" :min="1" style="width: 100%" /></el-form-item>
        <el-form-item label="方法">
          <el-select v-model="form.method" style="width: 100%"><el-option v-for="m in methods" :key="m" :label="m" :value="m" /></el-select>
        </el-form-item>
        <el-form-item label="路径"><el-input v-model="form.path" placeholder="/api/v1/xxx" /></el-form-item>
        <el-form-item label="接口名称"><el-input v-model="form.name" /></el-form-item>
        <el-form-item label="描述"><el-input v-model="form.description" type="textarea" :rows="2" /></el-form-item>
        <el-form-item label="版本"><el-input v-model="form.version" /></el-form-item>
        <el-form-item label="负责人"><el-input v-model="form.owner" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="editVisible = false">取消</el-button>
        <el-button type="primary" @click="save">确定</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { apiApi } from '../../api'

const statuses = [
  { label: '草稿', value: 'draft' },
  { label: '已发布', value: 'published' },
  { label: '已废弃', value: 'deprecated' },
  { label: '已下线', value: 'offline' }
]
const methods = ['GET', 'POST', 'PUT', 'DELETE', 'PATCH']
const query = reactive<any>({ current: 1, size: 10, status: '', method: '', keyword: '' })
const rows = ref<any[]>([])
const total = ref(0)
const loading = ref(false)
const editVisible = ref(false)
const form = reactive<any>({})

const statusText = (v: string) => ({ draft: '草稿', published: '已发布', deprecated: '已废弃', offline: '已下线' } as any)[v] || v || '—'
const actionText = (v: string) => ({ publish: '发布', deprecate: '弃用', offline: '下线', restore: '恢复' } as any)[v] || v
function methodType(m: string): any {
  return ({ GET: 'success', POST: 'primary', PUT: 'warning', DELETE: 'danger' } as any)[m] || 'info'
}
function statusType(s: string): any {
  return ({ draft: 'info', published: 'success', deprecated: 'warning', offline: 'danger' } as any)[s] || 'info'
}
async function load() {
  loading.value = true
  try { const res: any = await apiApi.page(query); rows.value = res.records; total.value = res.total }
  finally { loading.value = false }
}
function reset() { query.status = ''; query.method = ''; query.keyword = ''; query.current = 1; load() }
async function act(row: any, action: string) {
  await (apiApi as any)[action](row.id)
  ElMessage.success(`${actionText(action)} 成功`); load()
}
function openCreate() { Object.assign(form, { method: 'GET', version: 'v1', status: 'draft' }); editVisible.value = true }
function openEdit(row: any) { Object.assign(form, row); editVisible.value = true }
async function save() {
  if (form.id) await apiApi.update(form); else await apiApi.create(form)
  ElMessage.success('保存成功'); editVisible.value = false; load()
}
async function remove(row: any) {
  await ElMessageBox.confirm(`确认删除接口 ${row.name}? 已发布接口将被拒绝。`, '提示', { type: 'warning' })
  await apiApi.remove(row.id); ElMessage.success('已删除'); load()
}
onMounted(load)
</script>

<style scoped>
.page-header { display: flex; justify-content: space-between; align-items: center; margin-bottom: 16px; }
.page-header h2 { font-size: 20px; font-weight: 600; }
.search-card { border: 1px solid #e8ecf2; }
</style>
