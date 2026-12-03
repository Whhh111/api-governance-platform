<template>
  <div>
    <div class="page-header">
      <div>
        <h2>仪表盘</h2>
        <p>平台资产与调用概览</p>
      </div>
      <el-button @click="load">刷新</el-button>
    </div>

    <el-row :gutter="16">
      <el-col :span="6" v-for="c in statCards" :key="c.label">
        <el-card class="stat-card" shadow="never">
          <div class="stat-label">{{ c.label }}</div>
          <div class="stat-value" :style="{ color: c.color }">{{ c.value }}</div>
          <div class="stat-hint">{{ c.hint }}</div>
        </el-card>
      </el-col>
    </el-row>

    <el-row :gutter="16" style="margin-top: 16px">
      <el-col :span="8">
        <el-card shadow="never" header="接口状态分布">
          <div ref="pieRef" style="height: 260px"></div>
        </el-card>
      </el-col>
      <el-col :span="16">
        <el-card shadow="never" header="最近变更">
          <el-table :data="data.recentChanges || []" size="small" stripe>
            <el-table-column prop="createdAt" label="时间" width="160" />
            <el-table-column prop="entityType" label="类型" width="100" :formatter="fmtEntity" />
            <el-table-column prop="action" label="动作" width="100" :formatter="fmtAction" />
            <el-table-column prop="field" label="字段" width="120" :formatter="fmtField" />
            <el-table-column prop="newValue" label="新值" show-overflow-tooltip :formatter="fmtValue" />
            <el-table-column prop="actorName" label="操作人" width="100" />
          </el-table>
        </el-card>
      </el-col>
    </el-row>

    <el-row :gutter="16" style="margin-top: 16px">
      <el-col :span="24">
        <el-card shadow="never" header="治理视图">
          <el-row :gutter="16">
            <el-col :span="8">
              <div class="gov-item">
                <div class="gov-num">{{ data.discoveredServices || 0 }}</div>
                <div class="gov-label">待认领服务</div>
                <router-link to="/services?status=discovered">查看 →</router-link>
              </div>
            </el-col>
            <el-col :span="8">
              <div class="gov-item">
                <div class="gov-num warn">{{ data.publishedApis || 0 }}</div>
                <div class="gov-label">已发布接口</div>
                <router-link to="/apis">查看 →</router-link>
              </div>
            </el-col>
            <el-col :span="8">
              <div class="gov-item">
                <div class="gov-num">{{ data.error24h || 0 }}</div>
                <div class="gov-label">24h 错误请求</div>
                <router-link to="/audit">查看 →</router-link>
              </div>
            </el-col>
          </el-row>
        </el-card>
      </el-col>
    </el-row>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, computed, onMounted, onBeforeUnmount } from 'vue'
import { init, use, type EChartsType } from 'echarts/core'
import { PieChart } from 'echarts/charts'
import { LegendComponent, TooltipComponent } from 'echarts/components'
import { CanvasRenderer } from 'echarts/renderers'
import { dashboardApi } from '../../api'

use([PieChart, LegendComponent, TooltipComponent, CanvasRenderer])

const data = reactive<any>({})
const pieRef = ref<HTMLElement>()
let chart: EChartsType | undefined
let observer: ResizeObserver | undefined

const entityMap: Record<string, string> = {
  service: '服务', api: '接口', api_route: '网关路由', route: '网关路由',
  mcp_tool: 'MCP工具', consumer: '消费者', team: '团队',
  credential: '凭证', health_check: '健康检查', registry_source: '注册源'
}
const actionMap: Record<string, string> = {
  create: '创建', update: '更新', delete: '删除', publish: '发布',
  deprecate: '废弃', offline: '下线', claim: '认领', archive: '归档',
  register: '注册', import: '导入', restore: '恢复'
}
const fieldMap: Record<string, string> = {
  status: '状态', name: '名称', description: '描述', owner_team: '负责团队',
  response_schema: '响应结构', registry_snapshot: '注册快照', method: '请求方法',
  path: '路径', endpoint: '地址', version: '版本'
}
const statusMap: Record<string, string> = {
  draft: '草稿', published: '已发布', deprecated: '已废弃', offline: '已下线',
  discovered: '待认领', managed: '已纳管', archived: '已归档', stale: '已过期'
}
const valueMap: Record<string, string> = { ...statusMap, create_order: '创建订单', enabled: '已启用', disabled: '已停用', active: '启用', inactive: '停用', prod: '生产', staging: '预发布', test: '测试' }

const fmtEntity = (row: any) => entityMap[row.entityType] || row.entityType || '未知对象'
const fmtAction = (row: any) => actionMap[row.action] || row.action || '未知操作'
const fmtField = (row: any) => fieldMap[row.field] || row.field || '未知字段'
const fmtValue = (row: any) => valueMap[row.newValue] || row.newValue || '—'

const statCards = computed(() => [
  { label: '服务总数', value: data.services || 0, hint: `已纳管 ${data.managedServices || 0}`, color: '#4dabf7' },
  { label: '接口总数', value: data.apis || 0, hint: `已发布 ${data.publishedApis || 0}`, color: '#7048e8' },
  { label: '网关路由', value: data.routes || 0, hint: '生产 + 灰度', color: '#37b24d' },
  { label: 'MCP 工具', value: data.tools || 0, hint: 'AI 可调用', color: '#f76707' }
])

function renderPie() {
  const status = data.apiStatus || []
  chart?.setOption({
    tooltip: { trigger: 'item' },
    legend: { bottom: 0, textStyle: { fontSize: 11 } },
    color: ['#adb5bd', '#4dabf7', '#ffa94d', '#37b24d'],
    series: [{
      type: 'pie', radius: ['40%', '65%'], center: ['50%', '45%'],
      data: status.map((s: any) => ({ name: statusMap[s.name] || s.name || '其他', value: s.value })),
      label: { fontSize: 11 }
    }]
  })
}

async function load() {
  const res: any = await dashboardApi.overview()
  Object.assign(data, res)
  renderPie()
}

onMounted(() => {
  if (pieRef.value) {
    chart = init(pieRef.value)
    observer = new ResizeObserver(() => chart?.resize())
    observer.observe(pieRef.value)
  }
  return load()
})
onBeforeUnmount(() => {
  observer?.disconnect()
  chart?.dispose()
  chart = undefined
})
</script>

<style scoped>
.page-header { display: flex; justify-content: space-between; align-items: center; margin-bottom: 18px; }
.page-header h2 { font-size: 20px; font-weight: 600; }
.page-header p { color: #909399; font-size: 13px; margin-top: 4px; }
.stat-card { border: 1px solid #e8ecf2; }
.stat-label { color: #7a8699; font-size: 13px; }
.stat-value { font-size: 32px; font-weight: 700; margin: 10px 0 6px; }
.stat-hint { color: #a0a8b5; font-size: 12px; }
.gov-item { text-align: center; padding: 18px; background: #f8fafc; border-radius: 8px; }
.gov-num { font-size: 30px; font-weight: 700; color: #4dabf7; }
.gov-num.warn { color: #ffa94d; }
.gov-label { color: #7a8699; font-size: 13px; margin: 6px 0 10px; }
.gov-item a { color: #4dabf7; font-size: 12px; text-decoration: none; }
</style>
