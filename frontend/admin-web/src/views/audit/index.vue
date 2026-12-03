<template>
  <div>
    <div class="page-header">
      <h2>审计日志</h2>
      <span class="hint">API 与 MCP 链路共用 · 不含密钥与敏感头</span>
    </div>
    <el-card shadow="never" class="search-card">
      <el-form :inline="true" :model="query" size="small">
        <el-form-item label="链路">
          <el-select v-model="query.chain" clearable placeholder="全部" style="width: 110px">
            <el-option label="接口" value="api" /><el-option label="工具" value="mcp" />
          </el-select>
        </el-form-item>
        <el-form-item label="工具名"><el-input v-model="query.toolName" placeholder="工具名" clearable style="width: 150px" /></el-form-item>
        <el-form-item label="状态码">
          <el-select v-model="query.statusCode" clearable placeholder="全部" style="width: 110px">
            <el-option v-for="c in [200, 400, 401, 403, 404, 429, 500]" :key="c" :label="c" :value="c" />
          </el-select>
        </el-form-item>
        <el-form-item><el-button type="primary" @click="load">查询</el-button></el-form-item>
      </el-form>
    </el-card>
    <el-card shadow="never" style="margin-top: 14px">
      <el-table :data="rows" size="small" stripe v-loading="loading">
        <el-table-column prop="createdAt" label="时间" width="160" />
        <el-table-column prop="chain" label="链路" width="70">
          <template #default="{ row }"><el-tag size="small" :type="row.chain === 'mcp' ? 'warning' : 'primary'">{{ chainText(row.chain) }}</el-tag></template>
        </el-table-column>
        <el-table-column prop="consumerName" label="消费者" width="130" />
        <el-table-column prop="toolName" label="工具" width="130" />
        <el-table-column prop="method" label="方法" width="75" />
        <el-table-column prop="path" label="路径" min-width="200" show-overflow-tooltip />
        <el-table-column prop="statusCode" label="状态" width="75">
          <template #default="{ row }">
            <span :style="{ color: row.statusCode >= 400 ? '#e03131' : '#37b24d', fontWeight: 600 }">{{ row.statusCode }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="durationMs" label="耗时(ms)" width="90" />
        <el-table-column prop="errorCode" label="错误码" width="160" />
        <el-table-column prop="traceId" label="追踪编号" width="100" show-overflow-tooltip />
      </el-table>
      <el-pagination style="margin-top: 14px; justify-content: flex-end" background
        layout="total, prev, pager, next" :total="total" v-model:current-page="query.current" @current-change="load" />
    </el-card>
  </div>
</template>

<script setup lang="ts">
const chainText = (v: string) => ({ api: '接口', mcp: '工具' } as any)[v] || v || '—'
import { ref, reactive, onMounted } from 'vue'
import { auditApi } from '../../api'
const query = reactive<any>({ current: 1, size: 10, chain: '', toolName: '', statusCode: null })
const rows = ref<any[]>([]); const total = ref(0); const loading = ref(false)
async function load() { loading.value = true; try { const r: any = await auditApi.page(query); rows.value = r.records; total.value = r.total } finally { loading.value = false } }
onMounted(load)
</script>

<style scoped>
.page-header { display: flex; justify-content: space-between; align-items: center; margin-bottom: 16px; }
.page-header h2 { font-size: 20px; font-weight: 600; }
.hint { color: #909399; font-size: 12px; }
.search-card { border: 1px solid #e8ecf2; }
</style>
