<template>
  <div>
    <div class="page-header">
      <h2>消费者管理</h2>
      <el-button type="primary" @click="openCreate">新增消费者</el-button>
    </div>
    <el-card shadow="never" class="search-card">
      <el-form :inline="true" :model="query" size="small">
        <el-form-item label="类型">
          <el-select v-model="query.type" clearable placeholder="全部" style="width: 120px">
            <el-option label="人工" value="human" /><el-option label="智能体" value="agent" /><el-option label="服务" value="service" />
          </el-select>
        </el-form-item>
        <el-form-item label="关键词"><el-input v-model="query.keyword" placeholder="消费者名" clearable style="width: 180px" @keyup.enter="load" /></el-form-item>
        <el-form-item><el-button type="primary" @click="load">查询</el-button></el-form-item>
      </el-form>
    </el-card>
    <el-card shadow="never" style="margin-top: 14px">
      <el-table :data="rows" size="small" stripe v-loading="loading">
        <el-table-column prop="name" label="名称" min-width="150" />
        <el-table-column prop="type" label="类型" width="100">
          <template #default="{ row }"><el-tag size="small" :type="typeTag(row.type)">{{ typeText(row.type) }}</el-tag></template>
        </el-table-column>
        <el-table-column prop="ownerTeam" label="负责团队" width="110" />
        <el-table-column prop="description" label="描述" min-width="180" show-overflow-tooltip />
        <el-table-column prop="scopes" label="权限范围" min-width="200" show-overflow-tooltip />
        <el-table-column prop="status" label="状态" width="90">
          <template #default="{ row }"><el-tag size="small" :type="row.status === 'active' ? 'success' : 'danger'">{{ statusText(row.status) }}</el-tag></template>
        </el-table-column>
        <el-table-column label="操作" width="120" fixed="right">
          <template #default="{ row }">
            <el-button link size="small" @click="openEdit(row)">编辑</el-button>
            <el-button link type="danger" size="small" @click="remove(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-pagination style="margin-top: 14px; justify-content: flex-end" background
        layout="total, prev, pager, next" :total="total" v-model:current-page="query.current" @current-change="load" />
    </el-card>
    <el-dialog v-model="editVisible" :title="form.id ? '编辑消费者' : '新增消费者'" width="520px">
      <el-form :model="form" label-width="90px">
        <el-form-item label="名称"><el-input v-model="form.name" /></el-form-item>
        <el-form-item label="类型"><el-select v-model="form.type" style="width: 100%"><el-option label="人工" value="human" /><el-option label="智能体" value="agent" /><el-option label="服务" value="service" /></el-select></el-form-item>
        <el-form-item label="负责团队"><el-input v-model="form.ownerTeam" /></el-form-item>
        <el-form-item label="描述"><el-input v-model="form.description" type="textarea" :rows="2" /></el-form-item>
        <el-form-item label="权限范围"><el-input v-model="form.scopes" placeholder='["api:read","tool:xxx"]' /></el-form-item>
      </el-form>
      <template #footer><el-button @click="editVisible = false">取消</el-button><el-button type="primary" @click="save">确定</el-button></template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
const typeText = (v: string) => ({ human: '人工', agent: '智能体', service: '服务' } as any)[v] || v || '—'
const statusText = (v: string) => ({ active: '启用', inactive: '停用' } as any)[v] || v || '—'
import { ref, reactive, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { consumerApi } from '../../api'
const query = reactive<any>({ current: 1, size: 10, type: '', keyword: '' })
const rows = ref<any[]>([]); const total = ref(0); const loading = ref(false)
const editVisible = ref(false); const form = ref<any>({})
function typeTag(t: string): any { return ({ human: 'primary', agent: 'success', service: 'warning' } as any)[t] || 'info' }
async function load() { loading.value = true; try { const r: any = await consumerApi.page(query); rows.value = r.records; total.value = r.total } finally { loading.value = false } }
function openCreate() { form.value = { type: 'agent', status: 'active' }; editVisible.value = true }
function openEdit(row: any) { form.value = { ...row }; editVisible.value = true }
async function save() { if (form.value.id) await consumerApi.update(form.value); else await consumerApi.create(form.value); ElMessage.success('保存成功'); editVisible.value = false; load() }
async function remove(row: any) { await ElMessageBox.confirm('确认删除?', '提示', { type: 'warning' }); await consumerApi.remove(row.id); ElMessage.success('已删除'); load() }
onMounted(load)
</script>

<style scoped>
.page-header { display: flex; justify-content: space-between; align-items: center; margin-bottom: 16px; }
.page-header h2 { font-size: 20px; font-weight: 600; }
.search-card { border: 1px solid #e8ecf2; }
</style>
