<template>
  <div>
    <h2 class="section-title">操作日志</h2>
    <div class="page-box">
      <el-table :data="rows" size="small">
        <el-table-column prop="created_at" label="时间" width="180" />
        <el-table-column prop="username" label="操作人" width="120" />
        <el-table-column prop="module" label="模块" width="120" />
        <el-table-column prop="action" label="操作" width="120" />
        <el-table-column prop="target_no" label="关联单号" width="200" />
        <el-table-column prop="detail" label="详情" min-width="260" show-overflow-tooltip />
      </el-table>
      <div v-if="!rows.length" class="empty-box">暂无操作记录</div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { merchantApi } from '../api'
const rows = ref<any[]>([])
onMounted(async () => { rows.value = (await merchantApi.logs()) || [] })
</script>
