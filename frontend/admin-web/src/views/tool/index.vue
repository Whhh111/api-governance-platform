<template>
  <div>
    <div class="page-header">
      <h2>MCP 工具目录</h2>
      <el-button type="primary" @click="openCreate">新增工具</el-button>
    </div>
    <el-card shadow="never" class="search-card">
      <el-form :inline="true" :model="query" size="small">
        <el-form-item label="模式">
          <el-select v-model="query.mode" clearable placeholder="全部" style="width: 130px">
            <el-option label="透传" value="transparent" /><el-option label="原生" value="native" />
          </el-select>
        </el-form-item>
        <el-form-item label="关键词"><el-input v-model="query.keyword" placeholder="工具名" clearable style="width: 180px" @keyup.enter="load" /></el-form-item>
        <el-form-item><el-button type="primary" @click="load">查询</el-button></el-form-item>
      </el-form>
    </el-card>
    <el-card shadow="never" style="margin-top: 14px">
      <el-table :data="rows" size="small" stripe v-loading="loading">
        <el-table-column prop="toolName" label="工具名" min-width="150" />
        <el-table-column prop="toolDescription" label="描述" min-width="260" show-overflow-tooltip />
        <el-table-column prop="apiName" label="关联接口" min-width="120" />
        <el-table-column prop="mode" label="模式" width="110">
          <template #default="{ row }"><el-tag size="small" :type="row.mode === 'native' ? 'warning' : 'primary'">{{ modeText(row.mode) }}</el-tag></template>
        </el-table-column>
        <el-table-column prop="descriptionQuality" label="描述质量" width="90">
          <template #default="{ row }"><el-progress :percentage="row.descriptionQuality || 0" :stroke-width="6" :show-text="false" /></template>
        </el-table-column>
        <el-table-column label="启用" width="70">
          <template #default="{ row }"><el-tag size="small" :type="row.enabled ? 'success' : 'danger'">{{ row.enabled ? '是' : '否' }}</el-tag></template>
        </el-table-column>
        <el-table-column label="操作" width="150" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" size="small" @click="toggle(row)">{{ row.enabled ? '停用' : '启用' }}</el-button>
            <el-button link size="small" @click="openEdit(row)">编辑</el-button>
            <el-button link type="danger" size="small" @click="remove(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-pagination style="margin-top: 14px; justify-content: flex-end" background
        layout="total, prev, pager, next" :total="total" v-model:current-page="query.current" @current-change="load" />
    </el-card>
    <el-dialog v-model="editVisible" :title="form.id ? '编辑工具' : '新增工具'" width="560px">
      <el-form :model="form" label-width="90px">
        <el-form-item label="工具名"><el-input v-model="form.toolName" placeholder="如 创建订单" /></el-form-item>
        <el-form-item label="接口编号"><el-input-number v-model="form.apiId" :min="1" style="width: 100%" /></el-form-item>
        <el-form-item label="描述"><el-input v-model="form.toolDescription" type="textarea" :rows="4" placeholder="描述何时调用、需要什么参数" /></el-form-item>
        <el-form-item label="模式"><el-select v-model="form.mode" style="width: 100%"><el-option label="透传" value="transparent" /><el-option label="原生" value="native" /></el-select></el-form-item>
        <el-form-item label="描述质量"><el-input-number v-model="form.descriptionQuality" :min="0" :max="100" style="width: 100%" /></el-form-item>
      </el-form>
      <template #footer><el-button @click="editVisible = false">取消</el-button><el-button type="primary" @click="save">确定</el-button></template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
const modeText = (v: string) => ({ transparent: '透传', native: '原生' } as any)[v] || v || '—'
import { ref, reactive, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { toolApi } from '../../api'
const query = reactive<any>({ current: 1, size: 10, mode: '', keyword: '' })
const rows = ref<any[]>([]); const total = ref(0); const loading = ref(false)
const editVisible = ref(false); const form = ref<any>({})
async function load() { loading.value = true; try { const r: any = await toolApi.page(query); rows.value = r.records; total.value = r.total } finally { loading.value = false } }
function openCreate() { form.value = { mode: 'transparent', enabled: 1, version: 'v1', descriptionQuality: 60 }; editVisible.value = true }
function openEdit(row: any) { form.value = { ...row }; editVisible.value = true }
async function save() { if (form.value.id) await toolApi.update(form.value); else await toolApi.create(form.value); ElMessage.success('保存成功'); editVisible.value = false; load() }
async function toggle(row: any) { await toolApi.toggle(row.id); ElMessage.success('状态已切换'); load() }
async function remove(row: any) { await ElMessageBox.confirm('确认删除?', '提示', { type: 'warning' }); await toolApi.remove(row.id); ElMessage.success('已删除'); load() }
onMounted(load)
</script>

<style scoped>
.page-header { display: flex; justify-content: space-between; align-items: center; margin-bottom: 16px; }
.page-header h2 { font-size: 20px; font-weight: 600; }
.search-card { border: 1px solid #e8ecf2; }
</style>
