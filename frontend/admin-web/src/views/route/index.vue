<template>
  <div>
    <div class="page-header">
      <h2>路由管理</h2>
      <el-button type="primary" @click="openCreate">新增路由</el-button>
    </div>
    <el-card shadow="never" class="search-card">
      <el-form :inline="true" :model="query" size="small">
        <el-form-item label="环境">
          <el-select v-model="query.env" clearable placeholder="全部" style="width: 110px">
            <el-option v-for="e in envOptions" :key="e.value" :label="e.label" :value="e.value" />
          </el-select>
        </el-form-item>
        <el-form-item><el-button type="primary" @click="load">查询</el-button></el-form-item>
      </el-form>
    </el-card>
    <el-card shadow="never" style="margin-top: 14px">
      <el-table :data="rows" size="small" stripe v-loading="loading">
        <el-table-column prop="gatewayRouteId" label="网关路由编号" min-width="150" />
        <el-table-column prop="apiName" label="关联接口" min-width="130" />
        <el-table-column prop="env" label="环境" width="90">
          <template #default="{ row }"><el-tag size="small" :type="row.env === 'prod' ? 'success' : 'warning'">{{ envText(row.env) }}</el-tag></template>
        </el-table-column>
        <el-table-column prop="uri" label="匹配地址" min-width="200" show-overflow-tooltip />
        <el-table-column prop="weight" label="权重" width="70" />
        <el-table-column label="主路由" width="70">
          <template #default="{ row }"><el-tag size="small" :type="row.isPrimary ? 'success' : 'info'">{{ row.isPrimary ? '是' : '否' }}</el-tag></template>
        </el-table-column>
        <el-table-column prop="status" label="状态" width="90">
          <template #default="{ row }"><el-tag size="small" :type="row.status === 'enabled' ? 'success' : 'danger'">{{ statusText(row.status) }}</el-tag></template>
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
    <el-dialog v-model="editVisible" :title="form.id ? '编辑路由' : '新增路由'" width="520px">
      <el-form :model="form" label-width="100px">
        <el-form-item label="接口编号"><el-input-number v-model="form.apiId" :min="1" style="width: 100%" /></el-form-item>
        <el-form-item label="网关路由编号"><el-input v-model="form.gatewayRouteId" /></el-form-item>
        <el-form-item label="环境"><el-select v-model="form.env" style="width: 100%"><el-option v-for="e in envOptions" :key="e.value" :label="e.label" :value="e.value" /></el-select></el-form-item>
        <el-form-item label="匹配地址"><el-input v-model="form.uri" /></el-form-item>
        <el-form-item label="权重"><el-input-number v-model="form.weight" :min="0" :max="100" style="width: 100%" /></el-form-item>
        <el-form-item label="主路由"><el-switch v-model="form.isPrimary" :active-value="1" :inactive-value="0" /></el-form-item>
        <el-form-item label="状态"><el-select v-model="form.status" style="width: 100%"><el-option label="已启用" value="enabled" /><el-option label="已停用" value="disabled" /></el-select></el-form-item>
      </el-form>
      <template #footer><el-button @click="editVisible = false">取消</el-button><el-button type="primary" @click="save">确定</el-button></template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
const envOptions = [ { label: '生产', value: 'prod' }, { label: '预发布', value: 'staging' }, { label: '测试', value: 'test' } ]
const envText = (v: string) => ({ prod: '生产', staging: '预发布', test: '测试' } as any)[v] || v || '—'
const statusText = (v: string) => ({ enabled: '已启用', disabled: '已停用' } as any)[v] || v || '—'

import { ref, reactive, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { routeApi } from '../../api'
const query = reactive<any>({ current: 1, size: 10, env: '' })
const rows = ref<any[]>([]); const total = ref(0); const loading = ref(false)
const editVisible = ref(false); const form = ref<any>({})
async function load() { loading.value = true; try { const r: any = await routeApi.page(query); rows.value = r.records; total.value = r.total } finally { loading.value = false } }
function openCreate() { form.value = { env: 'prod', weight: 100, isPrimary: 0, status: 'enabled' }; editVisible.value = true }
function openEdit(row: any) { form.value = { ...row }; editVisible.value = true }
async function save() { if (form.value.id) await routeApi.update(form.value); else await routeApi.create(form.value); ElMessage.success('保存成功'); editVisible.value = false; load() }
async function remove(row: any) { await ElMessageBox.confirm('确认删除?', '提示', { type: 'warning' }); await routeApi.remove(row.id); ElMessage.success('已删除'); load() }
onMounted(load)
</script>

<style scoped>
.page-header { display: flex; justify-content: space-between; align-items: center; margin-bottom: 16px; }
.page-header h2 { font-size: 20px; font-weight: 600; }
.search-card { border: 1px solid #e8ecf2; }
</style>
