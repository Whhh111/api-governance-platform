<template>
  <div>
    <div class="page-header">
      <h2>服务管理</h2>
      <el-button type="primary" @click="openCreate">新增服务</el-button>
    </div>

    <el-card shadow="never" class="search-card">
      <el-form :inline="true" :model="query" size="small">
        <el-form-item label="状态">
          <el-select v-model="query.status" clearable placeholder="全部" style="width: 130px">
            <el-option v-for="s in statuses" :key="s.value" :label="s.label" :value="s.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="关键词">
          <el-input v-model="query.keyword" placeholder="服务名" clearable style="width: 200px" @keyup.enter="search" />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="search">查询</el-button>
          <el-button @click="reset">重置</el-button>
        </el-form-item>
      </el-form>
    </el-card>

    <el-card shadow="never" style="margin-top: 14px">
      <el-table :data="rows" size="small" stripe v-loading="loading">
        <el-table-column prop="name" label="服务名" min-width="160" />
        <el-table-column prop="displayName" label="显示名" min-width="130" />
        <el-table-column prop="source" label="来源" width="100">
          <template #default="{ row }"><el-tag size="small" type="info">{{ sourceText(row.source) }}</el-tag></template>
        </el-table-column>
        <el-table-column prop="status" label="状态" width="110">
          <template #default="{ row }"><el-tag size="small" :type="statusType(row.status)">{{ statusText(row.status) }}</el-tag></template>
        </el-table-column>
        <el-table-column prop="ownerTeam" label="负责团队" width="110" />
        <el-table-column prop="apiCount" label="接口数" width="80" align="center" />
        <el-table-column prop="toolCount" label="工具数" width="80" align="center" />
        <el-table-column prop="createdAt" label="创建时间" width="160" />
        <el-table-column label="操作" width="230" fixed="right">
          <template #default="{ row }">
            <el-button v-if="row.status === 'discovered'" link type="primary" size="small" @click="openClaim(row)">认领</el-button>
            <el-button v-if="row.status === 'managed'" link size="small" @click="changeStatus(row, 'stale')">置失联</el-button>
            <el-button v-if="row.status === 'stale'" link type="success" size="small" @click="changeStatus(row, 'managed')">恢复</el-button>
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

    <el-dialog v-model="claimVisible" title="认领服务" width="440px">
      <el-form :model="claimForm" label-width="90px">
        <el-form-item label="服务名"><el-input :model-value="claimForm.name" disabled /></el-form-item>
        <el-form-item label="负责团队"><el-input v-model="claimForm.ownerTeam" placeholder="如 订单团队" /></el-form-item>
        <el-form-item label="描述"><el-input v-model="claimForm.description" type="textarea" :rows="3" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="claimVisible = false">取消</el-button>
        <el-button type="primary" @click="doClaim">确认认领</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="createVisible" :title="createForm.id ? '编辑服务' : '新增服务'" width="480px">
      <el-form :model="createForm" label-width="90px">
        <el-form-item label="服务名"><el-input v-model="createForm.name" /></el-form-item>
        <el-form-item label="显示名"><el-input v-model="createForm.displayName" /></el-form-item>
        <el-form-item label="负责团队"><el-input v-model="createForm.ownerTeam" /></el-form-item>
        <el-form-item label="描述"><el-input v-model="createForm.description" type="textarea" :rows="2" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="createVisible = false">取消</el-button>
        <el-button type="primary" @click="saveService">确定</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, onMounted } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { serviceApi } from '../../api'

const sourceText = (v: string) => ({ both: '双源', registry: '注册中心', manual: '手工录入' } as any)[v] || v || '—'
const statusText = (v: string) => ({ discovered: '待认领', managed: '已纳管', stale: '失联', archived: '已归档' } as any)[v] || v || '—'

const statuses = [
  { label: '待认领', value: 'discovered' },
  { label: '已纳管', value: 'managed' },
  { label: '失联', value: 'stale' },
  { label: '已归档', value: 'archived' }
]
const route = useRoute()
const query = reactive({ current: 1, size: 10, status: typeof route.query.status === 'string' ? route.query.status : '', keyword: '' })
const rows = ref<any[]>([])
const total = ref(0)
const loading = ref(false)
const claimVisible = ref(false)
const claimForm = reactive<any>({ id: null, name: '', ownerTeam: '', description: '' })
const createVisible = ref(false)
const createForm = ref({ id: undefined as number | undefined, name: '', displayName: '', ownerTeam: '', description: '' })

function statusType(s: string) {
  return ({ managed: 'success', discovered: 'warning', stale: 'danger', archived: 'info' } as any)[s] || 'info'
}

async function load() {
  loading.value = true
  try {
    const res: any = await serviceApi.page(query)
    rows.value = res.records
    total.value = res.total
  } finally { loading.value = false }
}
function search() { query.current = 1; return load() }
function reset() { query.status = ''; query.keyword = ''; search() }
function openClaim(row: any) { Object.assign(claimForm, { id: row.id, name: row.name, ownerTeam: row.ownerTeam || '', description: '' }); claimVisible.value = true }
async function doClaim() {
  await serviceApi.claim(claimForm.id, { ownerTeam: claimForm.ownerTeam, description: claimForm.description })
  ElMessage.success('认领成功'); claimVisible.value = false; load()
}
async function changeStatus(row: any, status: string) {
  await serviceApi.changeStatus(row.id, status); ElMessage.success('状态已更新'); load()
}
function openCreate() {
  createForm.value = { id: undefined, name: '', displayName: '', ownerTeam: '', description: '' }
  createVisible.value = true
}
function openEdit(row: any) {
  createForm.value = { id: row.id, name: row.name, displayName: row.displayName ?? '', ownerTeam: row.ownerTeam ?? '', description: row.description ?? '' }
  createVisible.value = true
}
async function saveService() {
  const input = createForm.value
  if (!input.name.trim()) {
    ElMessage.warning('请填写服务名')
    return
  }
  if (input.id) await serviceApi.update(input)
  else await serviceApi.create(input)
  ElMessage.success('保存成功'); createVisible.value = false; load()
}
async function remove(row: any) {
  await ElMessageBox.confirm(`确认删除服务 ${row.name}?`, '提示', { type: 'warning' })
  await serviceApi.remove(row.id); ElMessage.success('已删除'); load()
}
onMounted(load)
</script>

<style scoped>
.page-header { display: flex; justify-content: space-between; align-items: center; margin-bottom: 16px; }
.page-header h2 { font-size: 20px; font-weight: 600; }
.search-card { border: 1px solid #e8ecf2; }
</style>
