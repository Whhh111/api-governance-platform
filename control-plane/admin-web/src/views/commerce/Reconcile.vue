<template>
  <div class="page">
    <div class="head">
      <div>
        <h2>对账差异工作台</h2>
        <p class="sub">差异不是日志页，每条必须有闭环状态；自动补偿优先，人工兜底。</p>
      </div>
      <div class="actions">
        <el-button :loading="running" @click="runReconcile">执行对账</el-button>
        <el-button type="primary" :loading="healing" @click="autoHeal">自动补偿</el-button>
      </div>
    </div>

    <el-row :gutter="12" class="stats">
      <el-col :span="6"><el-card><div class="stat-label">对账任务</div><div class="stat-value mono-num">{{ summary.tasks ?? 0 }}</div></el-card></el-col>
      <el-col :span="6"><el-card><div class="stat-label">差异总数</div><div class="stat-value mono-num">{{ summary.diffTotal ?? 0 }}</div></el-card></el-col>
      <el-col :span="6"><el-card><div class="stat-label">待处理</div><div class="stat-value mono-num status-tag--warning">{{ summary.open ?? 0 }}</div></el-card></el-col>
      <el-col :span="6"><el-card><div class="stat-label">已闭环</div><div class="stat-value mono-num status-tag--success">{{ summary.closed ?? 0 }}</div></el-card></el-col>
    </el-row>

    <el-card class="section">
      <template #header>差异单 <span class="hint">本地值 / 远端值并排对比，闭环后留痕</span></template>
      <el-table :data="diffs" v-loading="loading" size="small" border>
        <el-table-column prop="id" label="ID" width="80" />
        <el-table-column prop="task_no" label="任务号" width="160" />
        <el-table-column prop="biz_type" label="业务类型" width="100" />
        <el-table-column prop="biz_no" label="业务单号" min-width="180" />
        <el-table-column prop="diff_type" label="差异类型" width="140" />
        <el-table-column prop="local_value" label="本地值" min-width="160" />
        <el-table-column prop="remote_value" label="远端值" min-width="180" />
        <el-table-column label="处理状态" width="110">
          <template #default="{ row }">
            <span :class="'status-tag--' + handleMap[row.handle_status]?.type">{{ handleMap[row.handle_status]?.text }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="handle_remark" label="处理说明" min-width="180" />
        <el-table-column label="操作" width="90" fixed="right">
          <template #default="{ row }">
            <el-button v-if="row.handle_status !== 30" link type="primary" @click="resolve(row)">闭环</el-button>
            <span v-else class="hint">已闭环</span>
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <el-card class="section">
      <template #header>
        Outbox 事件 <span class="hint">40 死信可人工重投或忽略；消费端幂等保证不重复处理</span>
        <el-button style="float:right" size="small" @click="loadEvents">刷新</el-button>
      </template>
      <el-table :data="events" v-loading="loading" size="small" border>
        <el-table-column prop="id" label="ID" width="80" />
        <el-table-column prop="event_type" label="事件类型" width="160" />
        <el-table-column prop="biz_no" label="业务单号" min-width="180" />
        <el-table-column prop="status" label="状态" width="90">
          <template #default="{ row }">
            <span :class="'status-tag--' + eventMap[row.status]?.type">{{ eventMap[row.status]?.text }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="retry_count" label="重试次数" width="90" />
        <el-table-column prop="create_time" label="创建时间" width="170" />
        <el-table-column label="操作" width="150" fixed="right">
          <template #default="{ row }">
            <template v-if="row.status === 40">
              <el-button link type="primary" @click="retry(row)">重投</el-button>
              <el-button link type="danger" @click="ignore(row)">忽略</el-button>
            </template>
          </template>
        </el-table-column>
      </el-table>
    </el-card>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { commerceApi } from '../../api/commerce'

const loading = ref(false)
const running = ref(false)
const healing = ref(false)
const summary = ref<any>({})
const diffs = ref<any[]>([])
const events = ref<any[]>([])

const handleMap: Record<number, { text: string; type: string }> = {
  0: { text: '待处理', type: 'warning' },
  10: { text: '自动重试', type: 'info' },
  20: { text: '人工处理', type: 'danger' },
  30: { text: '已闭环', type: 'success' }
}
const eventMap: Record<number, { text: string; type: string }> = {
  0: { text: '待投递', type: 'warning' },
  10: { text: '已投递', type: 'info' },
  20: { text: '重试中', type: 'warning' },
  30: { text: '已消费', type: 'success' },
  40: { text: '死信', type: 'danger' }
}

async function load() {
  loading.value = true
  try {
    const [s, d, e] = await Promise.all([
      commerceApi.reconcileSummary(),
      commerceApi.reconcileDiffs({ limit: 100 }),
      commerceApi.events({ limit: 100 })
    ])
    summary.value = s as unknown as any
    diffs.value = (d as unknown as any[]) || []
    events.value = (e as unknown as any[]) || []
  } finally { loading.value = false }
}
async function loadEvents() { events.value = (await commerceApi.events({ limit: 100 })) as unknown as any[] || [] }
async function runReconcile() {
  running.value = true
  try { const r: any = await commerceApi.reconcileRun(); ElMessage.success(`对账完成：检查 ${r.checked} 项，发现 ${r.diffs} 差异`); await load() } finally { running.value = false }
}
async function autoHeal() {
  healing.value = true
  try {
    const r: any = await commerceApi.reconcileAutoHeal()
    ElMessage.success(`补偿完成：扫描 ${r.scanned}，闭环 ${r.healed}，转人工 ${r.failed}`)
    await load()
  } finally { healing.value = false }
}
async function resolve(row: any) {
  if (row.handle_status === 20) {
    const ret: any = await ElMessageBox.prompt('该差异已转人工，请填写处理说明后闭环。', '人工确认闭环', {
      confirmButtonText: '确认闭环', inputPlaceholder: '如：已联系财务核实，无需退款',
      inputValidator: (v) => (v && v.trim() ? true : '处理说明不能为空')
    }).catch((e) => { if (e !== 'cancel' && e !== 'close') throw e; return null })
    if (!ret) return
    const r: any = await commerceApi.resolveDiff(row.id, ret.value)
    ElMessage.success(r.message)
    await load()
    return
  }
  await ElMessageBox.confirm(`将按「${row.biz_type}/${row.diff_type}」尝试真实补偿（补释放/补运单/自动退款），失败则转人工。`, '差异闭环（二次确认）', { type: 'warning' }).catch(e=>{if(e!=="cancel"&&e!=="close")throw e})
  const r: any = await commerceApi.resolveDiff(row.id, '运营人工触发')
  r.handleStatus === 30 ? ElMessage.success(r.message) : ElMessage.warning(r.message)
  await load()
}
async function retry(row: any) {
  await ElMessageBox.confirm(`重投死信事件 ${row.event_type}/${row.biz_no}，消费端幂等不会重复处理。`, '人工重投（二次确认）', { type: 'warning' }).catch(e=>{if(e!=="cancel"&&e!=="close")throw e})
  await commerceApi.retryEvent(row.id)
  ElMessage.success('已重新入队')
  await load()
}
async function ignore(row: any) {
  await ElMessageBox.confirm(`确认放弃事件 ${row.event_no}，此操作不可恢复。`, '忽略死信（二次确认）', { type: 'error' }).catch(e=>{if(e!=="cancel"&&e!=="close")throw e})
  await commerceApi.ignoreEvent(row.id)
  ElMessage.success('已人工忽略')
  await load()
}
onMounted(load)
</script>

<style scoped>
.page { padding: 16px; }
.head { display: flex; justify-content: space-between; align-items: center; margin-bottom: 12px; }
h2 { margin: 0; font-size: 20px; font-weight: 600; }
.sub, .hint { color: var(--color-text-tertiary); font-size: 12px; margin: 4px 0 0; }
.stats { margin-bottom: 12px; }
.stat-label { font-size: 12px; color: var(--color-text-secondary); }
.stat-value { font-size: 24px; font-weight: 600; margin-top: 4px; }
.mono-num { font-variant-numeric: tabular-nums; }
.section { margin-bottom: 16px; }
</style>
