<template>
  <div v-loading="loading">
    <div class="page-header">
      <h2>订单详情 <span class="mono-num" style="font-size:15px;color:var(--color-text-secondary)">{{ orderNo }}</span></h2>
      <el-space>
        <el-button size="small" @click="$router.push('/commerce/orders')">返回列表</el-button>
        <el-button size="small" @click="load">刷新</el-button>
      </el-space>
    </div>

    <!-- 状态卡：三状态标签并排 -->
    <el-card shadow="never" v-if="d.order">
      <div style="display:flex;align-items:center;gap:16px;flex-wrap:wrap">
        <span :class="'status-tag status-tag--' + tt(payStatusMap[d.order.pay_status]?.type)">{{ payStatusMap[d.order.pay_status]?.text }}</span>
        <span :class="'status-tag status-tag--' + tt(orderStatusMap[d.order.order_status]?.type)">{{ orderStatusMap[d.order.order_status]?.text }}</span>
        <span :class="'status-tag status-tag--' + tt(shipStatusMap[d.order.ship_status]?.type)">{{ shipStatusMap[d.order.ship_status]?.text }}</span>
        <span v-if="d.order.after_sale_status === 10" class="status-tag status-tag--warning">售后中</span>
        <span style="color:var(--color-text-tertiary);font-size:13px">下单时间 <span class="mono-num">{{ d.order.create_time }}</span></span>
        <el-space style="margin-left:auto">
          <el-button v-if="d.order.order_status === 0" size="small" type="primary" @click="doPay">模拟支付回调</el-button>
          <el-button v-if="d.order.order_status === 0" size="small" type="warning" plain @click="doPayFail">模拟支付失败</el-button>
          <el-button v-if="d.order.order_status === 70" size="small" type="success" plain @click="doConfirm">确认收货完成</el-button>
          <el-button v-if="d.order.order_status === 0" size="small" type="danger" plain @click="doCancel">取消订单</el-button>
        </el-space>
      </div>
    </el-card>

    <el-tabs v-model="tab" style="margin-top:14px">
      <!-- 概览 -->
      <el-tab-pane label="概览" name="overview">
        <el-row :gutter="14">
          <el-col :span="14">
            <el-card shadow="never" header="商品清单（快照）">
              <el-table :data="d.items" size="small">
                <el-table-column label="商品" min-width="220">
                  <template #default="{ row }">
                    <div>{{ parseSnap(row.sku_snapshot).title }} · {{ parseSnap(row.sku_snapshot).spec_json ? JSON.parse(parseSnap(row.sku_snapshot).spec_json) : '' }}</div>
                    <div class="mono-num" style="font-size:12px;color:var(--color-text-tertiary)">{{ parseSnap(row.sku_snapshot).sku_code }}</div>
                  </template>
                </el-table-column>
                <el-table-column label="单价" width="100" align="right"><template #default="{ row }">¥{{ fen2yuan(row.price) }}</template></el-table-column>
                <el-table-column prop="quantity" label="数量" width="70" align="center" />
                <el-table-column label="小计" width="110" align="right"><template #default="{ row }"><span class="mono-num">¥{{ fen2yuan(row.real_amount) }}</span></template></el-table-column>
              </el-table>
            </el-card>
          </el-col>
          <el-col :span="10">
            <el-card shadow="never" header="收货地址">
              <template v-if="receiver">
                <div>{{ receiver.receiver }} <span class="mono-num">{{ receiver.phone }}</span></div>
                <div style="color:var(--color-text-secondary);margin-top:6px">{{ receiver.province }}{{ receiver.city }}{{ receiver.district }} {{ receiver.detail }}</div>
              </template>
            </el-card>
            <el-card shadow="never" header="金额明细" style="margin-top:14px">
              <div class="amount-row"><span>商品总额</span><span class="mono-num">¥{{ fen2yuan(d.order?.total_amount) }}</span></div>
              <div class="amount-row"><span>运费</span><span class="mono-num">¥{{ fen2yuan(d.order?.freight_amount) }}</span></div>
              <div class="amount-row" style="font-weight:600"><span>实付</span><span class="mono-num" style="color:var(--color-danger)">¥{{ fen2yuan(d.order?.pay_amount) }}</span></div>
            </el-card>
          </el-col>
        </el-row>
      </el-tab-pane>

      <!-- 支付 -->
      <el-tab-pane label="支付" name="pay">
        <el-card shadow="never" header="支付单">
          <el-table :data="d.payments" size="small">
            <el-table-column prop="payment_no" label="支付单号" min-width="170" class-name="mono-num" />
            <el-table-column prop="channel" label="渠道" width="90" />
            <el-table-column prop="channel_trade_no" label="渠道流水号" min-width="160" class-name="mono-num" />
            <el-table-column label="金额" width="100" align="right"><template #default="{ row }">¥{{ fen2yuan(row.amount) }}</template></el-table-column>
            <el-table-column label="状态" width="90">
              <template #default="{ row }">
                <span :class="'status-tag status-tag--' + (row.status === 10 ? 'success' : row.status === 30 ? 'danger' : row.status === 40 ? 'warning' : 'neutral')">{{ payStText(row.status) }}</span>
              </template>
            </el-table-column>
            <el-table-column prop="pay_time" label="支付时间" width="170" class-name="mono-num" />
          </el-table>
        </el-card>
        <el-row :gutter="14" style="margin-top:14px">
          <el-col :span="12">
            <el-card shadow="never" header="渠道回调原始报文（先落日志再处理）">
              <el-table :data="d.callbackLogs" size="small">
                <el-table-column prop="channel" label="渠道" width="80" />
                <el-table-column prop="channel_trade_no" label="渠道流水号" min-width="150" class-name="mono-num" />
                <el-table-column prop="create_time" label="回调时间" width="170" class-name="mono-num" />
                <el-table-column prop="raw_body" label="报文（截取）" min-width="200" show-overflow-tooltip />
              </el-table>
              <el-empty v-if="!d.callbackLogs?.length" description="暂无回调记录" :image-size="60" />
            </el-card>
          </el-col>
          <el-col :span="12">
            <el-card shadow="never" header="退款单">
              <el-table :data="d.refunds" size="small">
                <el-table-column prop="refund_no" label="退款单号" min-width="160" class-name="mono-num" />
                <el-table-column label="金额" width="100" align="right"><template #default="{ row }"><span class="amount--negative mono-num">−¥{{ fen2yuan(row.amount) }}</span></template></el-table-column>
                <el-table-column prop="status" label="状态" width="80">
                  <template #default="{ row }"><span :class="'status-tag ' + (row.status === 20 ? 'status-tag--success' : row.status === 30 || row.status === 40 ? 'status-tag--neutral' : 'status-tag--warning')">{{ ({0:'待处理',10:'退款中',20:'已退款',30:'退款失败',40:'已关闭'})[row.status] || '退款中' }}</span></template>
                </el-table-column>
                <el-table-column prop="refund_time" label="退款时间" width="170" class-name="mono-num" />
              </el-table>
              <el-empty v-if="!d.refunds?.length" description="暂无退款" :image-size="60" />
            </el-card>
          </el-col>
        </el-row>
      </el-tab-pane>

      <!-- 履约 -->
      <el-tab-pane label="履约" name="fulfill">
        <el-card shadow="never" v-for="f in d.fulfillments" :key="f.fulfill_no" style="margin-bottom:14px">
          <template #header>
            <span class="mono-num">{{ f.fulfill_no }}</span>
            <span :class="'status-tag status-tag--' + tt(fulfillStatusMap[f.fulfill_status]?.type)" style="margin-left:10px">{{ fulfillStatusMap[f.fulfill_status]?.text }}</span>
            <span style="margin-left:12px;color:var(--color-text-tertiary);font-size:12px">仓库 {{ f.warehouse_id }} · 承运商 {{ f.carrier_code }} · 分配 {{ f.allocate_time }}</span>
          </template>
          <el-table :data="f.items" size="small">
            <el-table-column label="SKU" min-width="140"><template #default="{ row }"><span class="mono-num">{{ row.sku_id }}</span></template></el-table-column>
            <el-table-column label="快照" min-width="200" show-overflow-tooltip>
              <template #default="{ row }">{{ typeof row.sku_snapshot === 'string' ? row.sku_snapshot : JSON.stringify(row.sku_snapshot) }}</template>
            </el-table-column>
            <el-table-column prop="quantity" label="数量" width="70" align="center" />
          </el-table>
          <el-descriptions :column="3" size="small" style="margin-top:10px" border>
            <el-descriptions-item label="出库单数">{{ f.outbound_count }}</el-descriptions-item>
            <el-descriptions-item label="出库时间"><span class="mono-num">{{ f.outbound_time || '—' }}</span></el-descriptions-item>
            <el-descriptions-item label="签收时间"><span class="mono-num">{{ f.sign_time || '—' }}</span></el-descriptions-item>
          </el-descriptions>
        </el-card>
        <el-empty v-if="!d.fulfillments?.length" description="暂无履约单，支付成功后 OMS 会自动按仓分配" />
      </el-tab-pane>

      <!-- 物流 -->
      <el-tab-pane label="物流" name="logistics">
        <el-row :gutter="14">
          <el-col :span="9">
            <el-card shadow="never" header="运单">
              <div v-for="wb in d.waybills" :key="wb.waybill_no" style="margin-bottom:10px">
                <div><span class="mono-num">{{ wb.waybill_no }}</span>
                  <span :class="'status-tag status-tag--' + tt(waybillStatusMap[wb.status]?.type)" style="margin-left:8px">{{ waybillStatusMap[wb.status]?.text }}</span></div>
                <div style="font-size:12px;color:var(--color-text-tertiary);margin-top:4px">
                  承运商 {{ wb.carrier_code }} · 面单费 ¥{{ fen2yuan(wb.estimated_fee) }}
                  · 最后同步 <span class="mono-num">{{ wb.trackOffset?.last_sync_time || '—' }}</span>
                </div>
              </div>
              <el-empty v-if="!d.waybills?.length" description="暂无运单，出库后 TMS 自动创建" :image-size="60" />
            </el-card>
          </el-col>
          <el-col :span="15">
            <el-card shadow="never" header="轨迹时间线（最新置顶高亮）">
              <div v-if="tracks.length" class="timeline">
                <div v-for="(t, i) in tracks" :key="i"
                     :class="['timeline-item', i === 0 ? 'timeline-item--latest' : '', isBad(t) ? 'timeline-item--danger' : '']">
                  <div><span class="timeline-time">{{ t.track_time }}</span> <strong style="margin-left:6px">{{ t.track_desc }}</strong></div>
                  <div style="font-size:12px;color:var(--color-text-tertiary)">{{ t.location }}</div>
                </div>
              </div>
              <div v-else class="empty-state">
                承运商暂未回传轨迹，最后同步时间 {{ d.waybills?.[0]?.trackOffset?.last_sync_time || '—' }}
              </div>
            </el-card>
          </el-col>
        </el-row>
      </el-tab-pane>

      <!-- 售后 -->
      <el-tab-pane label="售后" name="aftersale">
        <el-card shadow="never" v-for="as in d.afterSales" :key="as.after_sale_no" style="margin-bottom:14px">
          <template #header>
            <span class="mono-num">{{ as.after_sale_no }}</span>
            <span :class="'status-tag ' + (as.status === 30 ? 'status-tag--success' : as.status === 40 ? 'status-tag--neutral' : 'status-tag--warning')" style="margin-left:10px">
              {{ ({0:'待审核',10:'审核通过',20:'处理中',30:'已完成',40:'已关闭'})[as.status] || '待审核' }}
            </span>
          </template>
          <el-descriptions :column="4" size="small" border>
            <el-descriptions-item label="类型">{{ as.type === 1 ? '仅退款' : '退货退款' }}</el-descriptions-item>
            <el-descriptions-item label="退款金额"><span class="mono-num">¥{{ fen2yuan(as.amount) }}</span></el-descriptions-item>
            <el-descriptions-item label="退款状态">{{ ({0:'未退款',10:'退款中',20:'已退款',30:'退款失败'})[as.refund_status] }}</el-descriptions-item>
            <el-descriptions-item label="退货状态">{{ ({0:'无需退货',10:'待寄回',20:'运输中',30:'已签收',40:'质检中',50:'质检完成',60:'已入库'})[as.return_status] }}</el-descriptions-item>
            <el-descriptions-item label="原因" :span="4">{{ as.reason }}</el-descriptions-item>
          </el-descriptions>
          <div style="margin-top:10px">
            <template v-if="as.status === 0">
              <el-button size="small" type="primary" @click="audit(as, true)">审核通过</el-button>
              <el-button size="small" type="danger" plain @click="audit(as, false)">审核不通过</el-button>
            </template>
            <el-button v-if="as.type === 2 && as.return_status === 10" size="small" type="primary" plain @click="receive(as)">模拟退货签收</el-button>
            <el-button v-if="as.type === 2 && as.return_status === 30" size="small" type="primary" plain @click="inspect(as)">模拟质检（全部合格）</el-button>
          </div>
          <el-divider style="margin:10px 0" />
          <div class="timeline" v-if="as.logs?.length">
            <div v-for="(l, i) in as.logs" :key="i" class="timeline-item" :class="i === 0 ? 'timeline-item--latest' : ''">
              <div><span class="timeline-time">{{ l.create_time }}</span> {{ l.remark }}（{{ l.operator }}）</div>
            </div>
          </div>
        </el-card>
        <el-empty v-if="!d.afterSales?.length" description="暂无售后单" />
      </el-tab-pane>

      <!-- 日志 -->
      <el-tab-pane label="日志" name="logs">
        <el-card shadow="never" header="状态流水（唯一排查依据）">
          <el-table :data="d.stateLogs" size="small">
            <el-table-column label="状态域" width="100">
              <template #default="{ row }">{{ ['', '订单', '支付', '发货', '售后'][row.status_type] }}</template>
            </el-table-column>
            <el-table-column label="流转" min-width="180">
              <template #default="{ row }">{{ row.from_status }} → {{ row.to_status }}</template>
            </el-table-column>
            <el-table-column prop="operator" label="操作方" width="100" />
            <el-table-column prop="remark" label="备注" min-width="200" show-overflow-tooltip />
            <el-table-column prop="create_time" label="时间" width="180" class-name="mono-num" />
          </el-table>
        </el-card>
        <el-card shadow="never" header="操作审计" style="margin-top:14px">
          <el-table :data="d.operateLogs" size="small">
            <el-table-column prop="action" label="动作" width="140" />
            <el-table-column label="操作者类型" width="100">
              <template #default="{ row }">{{ ['用户', '商户', '运营', '系统'][row.operator_type - 1] }}</template>
            </el-table-column>
            <el-table-column prop="detail_json" label="详情" min-width="240" show-overflow-tooltip />
            <el-table-column prop="create_time" label="时间" width="180" class-name="mono-num" />
          </el-table>
        </el-card>
      </el-tab-pane>
    </el-tabs>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { commerceApi, orderStatusMap, payStatusMap, shipStatusMap, fulfillStatusMap, waybillStatusMap, fen2yuan } from '../../api/commerce'

const route = useRoute()
const orderNo = route.params.orderNo as string
const loading = ref(false)
const tab = ref('overview')
const d = ref<any>({})

const payStText = (s: number) => ({ 0: '待支付', 10: '成功', 20: '失败', 30: '已关闭', 40: '已退款' } as any)[s] || s
const tt = (t?: string) => (t === 'success' ? 'success' : t === 'warning' ? 'warning' : t === 'danger' ? 'danger' : t === 'neutral' ? 'neutral' : 'info')
const isBad = (t: any) => (t.track_desc || '').includes('异常') || (t.track_desc || '').includes('拒收')
const tracks = computed<any[]>(() => {
  const all: any[] = []
  d.value.waybills?.forEach((wb: any) => (wb.tracks || []).forEach((t: any) => all.push(t)))
  return all.sort((a, b) => (a.track_time < b.track_time ? 1 : -1))
})
const receiver = computed(() => {
  try { return typeof d.value.order?.receiver_snapshot === 'string' ? JSON.parse(d.value.order.receiver_snapshot) : d.value.order?.receiver_snapshot } catch { return null }
})
function parseSnap(s: any) { try { return typeof s === 'string' ? JSON.parse(s) : s } catch { return {} } }

async function load() {
  loading.value = true
  try { d.value = (await commerceApi.orderDetail(orderNo)) as unknown as any } finally { loading.value = false }
}

async function doPay() {
  const r: any = await commerceApi.pay({ orderNo, channel: 'wxpay' })
  if (r?.result === 'fail') { ElMessage.warning(r.reason || '支付未受理'); load(); return }
  ElMessage.success(r?.message || '支付回调已受理，履约链路异步执行中')
  load()
}

async function doPayFail() {
  const r: any = await commerceApi.payFail({ orderNo, channel: 'wxpay', reason: '用户取消支付' })
  ElMessage.success(r.message || '支付失败已记录')
  load()
}

async function doConfirm() {
  await ElMessageBox.confirm('确认收货后订单将推进为「已完成」，不可撤销。', '确认收货（二次确认）', { type: 'warning' }).catch(e=>{if(e!=="cancel"&&e!=="close")throw e})
  await commerceApi.confirmOrder(orderNo)
  ElMessage.success('订单已完成')
  load()
}

async function doCancel() {
  await ElMessageBox.confirm('将取消该订单并释放预扣库存，不可恢复。', '取消订单（二次确认）', { type: 'warning' }).catch(e=>{if(e!=="cancel"&&e!=="close")throw e})
  await commerceApi.cancelOrder(orderNo, '运营取消')
  ElMessage.success('订单已取消，库存已释放')
  load()
}

async function audit(as: any, pass: boolean) {
  await ElMessageBox.confirm(`售后单 ${as.after_sale_no} 审核${pass ? '通过' : '不通过'}，${pass ? (as.type === 1 ? '将立即执行退款' : '等待用户寄回') : '将关闭售后单'}。`, '审核（二次确认）', { type: 'warning' }).catch(e=>{if(e!=="cancel"&&e!=="close")throw e})
  await commerceApi.auditAfterSale(as.after_sale_no, pass)
  ElMessage.success('已提交')
  load()
}

async function receive(as: any) {
  await commerceApi.receiveReturn(as.after_sale_no, 'RT-' + Date.now())
  ElMessage.success('退货已签收，进入质检')
  load()
}

async function inspect(as: any) {
  await ElMessageBox.confirm(`质检合格品将回补可售库存并触发退款。`, '质检（二次确认）', { type: 'warning' }).catch(e=>{if(e!=="cancel"&&e!=="close")throw e})
  const r: any = await commerceApi.inspectAfterSale(as.after_sale_no, as.quantity || 1, 0)
  if (r?.restockedQty == null) ElMessage.success(r?.message || '质检已处理（幂等返回）')
  else ElMessage.success(`质检完成：回补 ${r.restockedQty} 件，${r.refund}`)
  load()
}

onMounted(load)
</script>

<style scoped>
.amount-row { display: flex; justify-content: space-between; padding: 6px 0; border-bottom: 1px dashed var(--color-border); font-size: 14px; }
.amount-row:last-child { border-bottom: none; }
</style>
