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
          <el-input v-model="query.keyword" placeholder="接口名/路径" clearable style="width: 200px" @keyup.enter="search" />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="search">查询</el-button>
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
            <el-button v-if="['published','deprecated'].includes(row.status)" link type="warning" size="small" @click="offline(row)">下线</el-button>
            <el-button v-if="row.status === 'offline'" link type="success" size="small" @click="act(row, 'restore')">恢复</el-button>
            <el-button link size="small" @click="openEdit(row)">编辑</el-button>
            <el-button link size="small" @click="openHistory(row)">变更记录</el-button>
            <el-button v-if="row.status === 'draft'" link type="danger" size="small" @click="remove(row)">删除</el-button>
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
        <el-form-item label="所属服务">
          <el-input v-if="form.id" :model-value="form.serviceName || String(form.serviceId)" disabled />
          <el-select v-else v-model="form.serviceId" filterable remote :remote-method="loadServices"
            :loading="servicesLoading" placeholder="选择或搜索已纳管服务" style="width: 100%">
            <el-option v-for="service in services" :key="service.id" :label="service.name" :value="service.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="方法">
          <el-select v-model="form.method" :disabled="!!form.id" style="width: 100%"><el-option v-for="m in methods" :key="m" :label="m" :value="m" /></el-select>
        </el-form-item>
        <el-form-item label="路径"><el-input v-model="form.path" :disabled="!!form.id" placeholder="/api/v1/xxx" /></el-form-item>
        <el-form-item label="接口名称"><el-input v-model="form.name" /></el-form-item>
        <el-form-item label="描述"><el-input v-model="form.description" type="textarea" :rows="2" /></el-form-item>
        <el-form-item label="版本"><el-input v-model="form.version" :disabled="!!form.id" /></el-form-item>
        <el-form-item label="负责人"><el-input v-model="form.owner" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="editVisible = false">取消</el-button>
        <el-button type="primary" @click="save">确定</el-button>
      </template>
    </el-dialog>

    <el-drawer v-model="historyVisible" :title="`变更记录 · ${historyName}`" size="min(850px, 90vw)">
      <el-table :data="historyRows" size="small" stripe v-loading="historyLoading">
        <el-table-column label="时间" width="170">
          <template #default="{ row }">{{ row.createdAt?.replace('T', ' ') }}</template>
        </el-table-column>
        <el-table-column label="操作" width="80">
          <template #default="{ row }">{{ actionText(row.action) }}</template>
        </el-table-column>
        <el-table-column prop="field" label="字段" width="130" />
        <el-table-column label="旧值" show-overflow-tooltip>
          <template #default="{ row }">{{ historyValue(row.field, row.oldValue) }}</template>
        </el-table-column>
        <el-table-column label="新值" show-overflow-tooltip>
          <template #default="{ row }">{{ historyValue(row.field, row.newValue) }}</template>
        </el-table-column>
        <el-table-column label="操作人" width="110">
          <template #default="{ row }">{{ row.actorName || '—' }}</template>
        </el-table-column>
        <el-table-column label="兼容性" width="95">
          <template #default="{ row }">
            <el-tag v-if="row.isBreaking" type="warning" size="small">需复核</el-tag>
            <span v-else>—</span>
          </template>
        </el-table-column>
      </el-table>
      <el-pagination v-model:current-page="historyPage" :total="historyTotal"
        layout="total, prev, pager, next" class="history-pagination" @current-change="loadHistory" />
    </el-drawer>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { apiApi, changelogApi, serviceApi } from '../../api'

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
const form = ref<any>({})
const services = ref<{ id: number; name: string }[]>([])
const servicesLoading = ref(false)
const historyVisible = ref(false)
const historyId = ref<number>()
const historyName = ref('')
const historyPage = ref(1)
const historyRows = ref<any[]>([])
const historyTotal = ref(0)
const historyLoading = ref(false)
let serviceSearch = 0

const statusText = (v: string) => ({ draft: '草稿', published: '已发布', deprecated: '已废弃', offline: '已下线' } as any)[v] || v || '—'
const actionText = (v: string) => ({ create: '创建', update: '编辑', delete: '删除', publish: '发布', deprecate: '弃用', offline: '下线', restore: '恢复' } as any)[v] || v
function historyValue(field: string, value: string | null) {
  return field === 'status' && value ? statusText(value) : value ?? '—'
}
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
function search() { query.current = 1; return load() }
function reset() { query.status = ''; query.method = ''; query.keyword = ''; search() }
async function act(row: any, action: 'publish' | 'deprecate' | 'restore') {
  await apiApi[action](row.id)
  ElMessage.success(`${actionText(action)} 成功`); load()
}
async function offline(row: any) {
  const impact = await apiApi.offlineImpact(row.id)
  const confirmed = await ElMessageBox.confirm(
    `将下线「${row.name}」，并停用 ${impact.enabledRoutes} 条启用路由和 ${impact.enabledTools} 个启用工具。审计日志中方法和路径相同的请求，近 7 天 ${impact.calls7d} 次，近 30 天 ${impact.calls30d} 次。`,
    '确认下线', { type: 'warning', confirmButtonText: '确认下线' }
  ).then(() => true, () => false)
  if (!confirmed) return
  await apiApi.offline(row.id, true)
  ElMessage.success('接口已下线')
  await load()
}
async function loadServices(keyword = '') {
  const searchId = ++serviceSearch
  servicesLoading.value = true
  try {
    const result: any = await serviceApi.page({ status: 'managed', size: 20, keyword })
    if (searchId === serviceSearch) services.value = result.records
  } finally {
    if (searchId === serviceSearch) servicesLoading.value = false
  }
}
function openCreate() {
  form.value = { method: 'GET', version: 'v1' }
  editVisible.value = true
  loadServices()
}
function openEdit(row: any) {
  const { id, serviceId, serviceName, method, path, version, name, description, owner } = row
  form.value = { id, serviceId, serviceName, method, path, version, name, description, owner }
  editVisible.value = true
}
async function save() {
  const input = form.value
  if (input.id) await apiApi.update(input); else await apiApi.create(input)
  ElMessage.success('保存成功'); editVisible.value = false; load()
}
async function remove(row: any) {
  const confirmed = await ElMessageBox.confirm(`确认删除接口「${row.name}」？`, '提示', { type: 'warning' })
    .then(() => true, () => false)
  if (!confirmed) return
  await apiApi.remove(row.id); ElMessage.success('已删除'); load()
}
function openHistory(row: any) {
  historyVisible.value = true
  historyId.value = row.id
  historyName.value = row.name
  historyPage.value = 1
  historyRows.value = []
  historyTotal.value = 0
  return loadHistory()
}
async function loadHistory() {
  const entityId = historyId.value
  const current = historyPage.value
  historyLoading.value = true
  try {
    const result: any = await changelogApi.page({ entityType: 'api', entityId, current })
    if (entityId === historyId.value && current === historyPage.value) {
      historyRows.value = result.records
      historyTotal.value = result.total
    }
  } finally {
    if (entityId === historyId.value && current === historyPage.value) historyLoading.value = false
  }
}
onMounted(load)
</script>

<style scoped>
.page-header { display: flex; justify-content: space-between; align-items: center; margin-bottom: 16px; }
.page-header h2 { font-size: 20px; font-weight: 600; }
.search-card { border: 1px solid #e8ecf2; }
.history-pagination { margin-top: 14px; justify-content: flex-end; }
</style>
