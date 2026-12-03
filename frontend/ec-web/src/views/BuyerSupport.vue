<template>
  <button class="support-trigger" type="button" aria-haspopup="dialog" @click="open = true">
    <el-icon aria-hidden="true"><Service /></el-icon>
    {{ title }}
  </button>

  <el-dialog v-model="open" :title="contactName" class="buyer-support-dialog"
             header-class="buyer-support-dialog-header" body-class="buyer-support-dialog-body"
             width="min(680px, calc(100vw - 32px))" append-to-body align-center
             :show-close="false" :close-on-click-modal="false"
             @open="connect" @close="disconnect">
    <template #header="{ close, titleId }">
      <div class="support-header">
        <span class="support-avatar support-avatar--header" aria-hidden="true"><el-icon><Service /></el-icon></span>
        <div class="support-identity">
          <h2 :id="titleId">{{ contactName }}</h2>
          <p v-if="shopName || orderNo">{{ shopName || (orderNo ? '订单 ' + orderNo : '') }}</p>
        </div>
        <span class="support-status" :class="{ 'is-connected': connected, 'is-connecting': connecting }" role="status">
          <span aria-hidden="true"></span>{{ connectionLabel }}
        </span>
        <button class="support-close" type="button" aria-label="关闭客服" @click="close">
          <el-icon aria-hidden="true"><Close /></el-icon>
        </button>
      </div>
    </template>

    <div class="support-body">
      <div v-if="error || (!connected && !connecting)" class="support-notice">
        <span v-if="error" role="alert">{{ error }}</span>
        <button v-if="!connected && !connecting" class="support-text-button" type="button" @click="connect">重新连接</button>
      </div>

      <div ref="thread" class="support-thread">
        <div v-if="!messages.length" class="support-welcome">
          <span class="support-avatar support-avatar--welcome" aria-hidden="true"><el-icon><ChatDotRound /></el-icon></span>
          <h3>{{ connecting ? '正在打开会话' : sessionReady ? '有什么可以帮您？' : '等待连接客服' }}</h3>
          <p>{{ welcomeText }}</p>
          <div v-if="sessionReady" class="support-topics" aria-label="常见问题">
            <button v-for="topic in topics" :key="topic.label" type="button" @click="selectTopic(topic.text)">
              <el-icon aria-hidden="true"><component :is="topic.icon" /></el-icon>
              {{ topic.label }}
            </button>
          </div>
        </div>

        <template v-else>
          <div v-if="hasMore" class="support-history">
            <button class="support-text-button" type="button" :disabled="!sessionReady || loadingOlder" @click="older">
              {{ loadingOlder ? '正在加载…' : '查看更早消息' }}
            </button>
          </div>
          <div class="support-messages" role="log" aria-label="客服聊天记录">
            <article v-for="message in messages" :key="message.id" class="support-message"
                     :class="{ 'is-mine': message.sender === 'buyer' }">
              <span v-if="message.sender === 'agent'" class="support-avatar support-avatar--message" aria-hidden="true">
                <el-icon><Service /></el-icon>
              </span>
              <div class="support-message-content">
                <div class="support-message-meta">{{ message.sender === 'buyer' ? '我' : '客服' }} · {{ formatTime(message.sentAt) }}</div>
                <p>{{ message.text }}</p>
              </div>
            </article>
          </div>
        </template>
      </div>

      <form class="support-compose" @submit.prevent="send">
        <textarea ref="composer" v-model="draft" aria-label="客服消息" placeholder="输入您想咨询的问题…"
                  rows="2" :maxlength="maxLength" :readonly="sending" @keydown.enter="handleEnter"></textarea>
        <div class="support-compose-actions">
          <span class="support-keyboard-hint">Enter 发送 · Shift + Enter 换行</span>
          <span class="support-counter">{{ draft.length }} / {{ maxLength }}</span>
          <button class="support-send" type="submit" :disabled="!canSend">
            <el-icon aria-hidden="true"><Promotion /></el-icon>{{ sending ? '发送中…' : '发送' }}
          </button>
        </div>
      </form>
    </div>
  </el-dialog>
</template>

<script setup lang="ts">
import { Box, ChatDotRound, Close, Goods, Promotion, Service, Tickets, Van } from '@element-plus/icons-vue'
import { computed, nextTick, onBeforeUnmount, ref } from 'vue'
import { backgroundHttp } from '../api/request'

interface Message { id: number; conversationId: string; sender: 'agent' | 'buyer'; text: string; sentAt: number }

const props = defineProps<{ queue: 'commerce' | 'logistics'; orderNo?: string; productId?: number; shopId?: number; shopName?: string; label?: string }>()
const contactName = computed(() => props.shopId ? '店铺客服' : props.queue === 'logistics' ? '物流客服' : '商家客服')
const title = computed(() => props.label || (props.queue === 'commerce' && !props.shopId ? '联系商家' : '联系' + contactName.value))
const topics = computed(() => props.queue === 'logistics' ? [
  { label: '物流进度', text: '您好，请问我的包裹现在到哪里了？', icon: Van },
  { label: '预计送达', text: '您好，请问我的包裹预计什么时候送达？', icon: Box },
  { label: '配送异常', text: '您好，我的包裹配送遇到了问题，麻烦帮我看一下。', icon: Tickets }
] : [
  { label: props.orderNo ? '订单进度' : '商品咨询', text: props.orderNo ? '您好，想咨询一下这个订单的进度。' : '您好，想咨询一下店里的商品。', icon: Goods },
  { label: '发货时间', text: '您好，请问预计什么时候发货？', icon: Van },
  { label: '售后服务', text: '您好，想了解一下退换货和售后服务。', icon: Tickets }
])

const maxLength = 1000
const open = ref(false)
const connected = ref(false)
const connecting = ref(false)
const error = ref('')
const draft = ref('')
const sending = ref(false)
const hasMore = ref(false)
const loadingOlder = ref(false)
const messages = ref<Message[]>([])
const thread = ref<HTMLElement>()
const composer = ref<HTMLTextAreaElement>()
const conversationId = ref('')
const sessionReady = computed(() => connected.value && Boolean(conversationId.value))
const canSend = computed(() => sessionReady.value && !sending.value && Boolean(draft.value.trim()))
const connectionLabel = computed(() => connected.value ? '已连接' : connecting.value ? '连接中' : '未连接')
const welcomeText = computed(() => {
  if (connecting.value) return '正在加载客服会话，请稍候。'
  if (!sessionReady.value) return '连接成功后即可发送消息和查看记录。'
  return props.queue === 'logistics' ? '您可以向人工客服咨询包裹进度和配送问题。' : '您可以向人工客服咨询商品、发货和售后。'
})

let socket: WebSocket | undefined
let generation = 0
let retry: { clientId: string; text: string } | undefined
let suggestedDraft = ''

function selectTopic(text: string) {
  if (!draft.value.trim() || draft.value === suggestedDraft) {
    draft.value = text
    suggestedDraft = text
  }
  composer.value?.focus()
}

function handleEnter(event: KeyboardEvent) {
  if (event.shiftKey || event.isComposing || event.keyCode === 229 || event.repeat) return
  event.preventDefault()
  send()
}

function formatTime(time: number) {
  const date = new Date(time)
  const today = new Date()
  const clock = date.toLocaleTimeString('zh-CN', { hour: '2-digit', minute: '2-digit', hour12: false })
  if (date.toDateString() === today.toDateString()) return clock
  const year = date.getFullYear() === today.getFullYear() ? undefined : 'numeric'
  return date.toLocaleDateString('zh-CN', { year, month: 'numeric', day: 'numeric' }) + ' ' + clock
}

function merge(incoming: Message[], olderPage = false) {
  const previousHeight = thread.value?.scrollHeight ?? 0
  const previousTop = thread.value?.scrollTop ?? 0
  const unique = new Map([...messages.value, ...incoming].map(message => [message.id, message]))
  messages.value = [...unique.values()].sort((a, b) => a.id - b.id)
  void nextTick(() => {
    const scrollArea = thread.value
    if (!scrollArea) return
    scrollArea.scrollTop = olderPage ? previousTop + scrollArea.scrollHeight - previousHeight : scrollArea.scrollHeight
  })
}

async function connect() {
  if (connecting.value || connected.value) return
  const attempt = ++generation
  connecting.value = true
  error.value = ''
  try {
    const response: { ticket: string } = await backgroundHttp.post('/ec/support/ticket', {
      queue: props.queue, orderNo: props.orderNo, productId: props.productId, shopId: props.shopId
    })
    if (attempt !== generation) return
    const url = new URL('/support-ws', window.location.href)
    url.protocol = location.protocol === 'https:' ? 'wss:' : 'ws:'
    const connection = new WebSocket(url)
    socket = connection
    connection.onopen = () => connection.send(JSON.stringify({ type: 'auth', ticket: response.ticket }))
    connection.onmessage = event => {
      if (socket !== connection) return
      const message = JSON.parse(event.data)
      if (message.type === 'history') {
        conversationId.value = message.conversationId
        connecting.value = false
        connected.value = true
        hasMore.value = message.hasMore
        loadingOlder.value = false
        merge(message.items, message.older)
      } else if (message.type === 'message') {
        merge([message.message])
      } else if (message.type === 'accepted' && retry?.clientId === message.clientId) {
        draft.value = ''
        sending.value = false
        retry = undefined
      } else if (message.type === 'error') {
        sending.value = false
        loadingOlder.value = false
        error.value = message.message
      }
    }
    connection.onclose = () => {
      if (socket !== connection) return
      socket = undefined
      connecting.value = false
      connected.value = false
      sending.value = false
      loadingOlder.value = false
      if (!error.value) error.value = '客服连接已断开，请重新连接。'
    }
  } catch (cause: any) {
    if (attempt !== generation) return
    connecting.value = false
    error.value = cause?.response?.data?.message || (cause?.code && typeof cause.code === 'number' && cause.message)
      || '暂时无法连接客服，请重试。'
  }
}

function disconnect() {
  generation++
  const connection = socket
  socket = undefined
  connection?.close()
  connecting.value = false
  connected.value = false
  sending.value = false
  conversationId.value = ''
  messages.value = []
  hasMore.value = false
  loadingOlder.value = false
}

function send() {
  if (!canSend.value || socket?.readyState !== WebSocket.OPEN) return
  const text = draft.value.trim()
  error.value = ''
  if (retry?.text !== text) retry = { clientId: crypto.randomUUID(), text }
  sending.value = true
  socket.send(JSON.stringify({ type: 'send', conversationId: conversationId.value, ...retry }))
}

function older() {
  const beforeId = messages.value[0]?.id
  if (!beforeId || loadingOlder.value || socket?.readyState !== WebSocket.OPEN) return
  loadingOlder.value = true
  socket.send(JSON.stringify({ type: 'history', conversationId: conversationId.value, beforeId }))
}

onBeforeUnmount(disconnect)
</script>

<style scoped>
:global(.el-dialog.buyer-support-dialog) {
  padding: 0;
  overflow: hidden;
  border-radius: 20px;
  background: #fff;
  box-shadow: 0 24px 80px rgb(29 33 41 / 24%), 0 4px 16px rgb(29 33 41 / 10%);
}
:global(.buyer-support-dialog-header), :global(.buyer-support-dialog-body) { margin: 0; padding: 0; }

.support-trigger, .support-close, .support-topics button, .support-text-button, .support-send {
  font: inherit;
  cursor: pointer;
}
.support-trigger {
  display: inline-flex; align-items: center; justify-content: center; gap: 7px;
  padding: 7px 12px; border: 1px solid #f5d6ca; border-radius: var(--radius-full);
  background: #fff7f3; color: #a53817; font-size: 13px; font-weight: 600; white-space: nowrap;
}
.support-trigger:hover, .support-topics button:hover { background: #ffede4; border-color: #eab49e; }

.support-header {
  display: flex; align-items: center; gap: 12px; padding: 18px 20px;
  border-bottom: 1px solid #f1e5df; background: linear-gradient(110deg, #fff1e9, #fffaf7 72%, #fff);
}
.support-avatar {
  display: grid; flex: none; place-items: center; color: #aa3514; background: #ffeadf;
}
.support-avatar--header {
  width: 46px; height: 46px; border-radius: 14px; color: #fff; font-size: 25px;
  background: linear-gradient(145deg, #ed591f, #c93d14); box-shadow: 0 4px 12px rgb(201 61 20 / 18%);
}
.support-identity { flex: 1; min-width: 0; }
.support-identity h2 { margin: 0; color: var(--color-text-primary); font-size: 18px; line-height: 1.35; }
.support-identity p { margin: 4px 0 0; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; color: var(--color-text-secondary); font-size: 12px; }
.support-status {
  display: inline-flex; flex: none; align-items: center; gap: 6px; padding: 5px 9px;
  border-radius: var(--radius-full); color: #595f69; background: #efeff1; font-size: 12px; font-weight: 600;
}
.support-status span { width: 6px; height: 6px; border-radius: 50%; background: currentColor; }
.support-status.is-connected { color: #17643e; background: #e6f5ec; }
.support-status.is-connecting { color: #885118; background: #fbeddc; }
.support-close {
  display: grid; flex: none; place-items: center; width: 34px; height: 34px;
  border: 1px solid #ebdfd8; border-radius: 10px; color: var(--color-text-secondary); background: #fff; font-size: 17px;
}
.support-close:hover { background: #f6ece7; color: var(--color-text-primary); }

.support-body { display: flex; flex-direction: column; height: min(505px, calc(100dvh - 132px)); color: var(--color-text-primary); }
.support-notice {
  display: flex; flex: none; flex-wrap: wrap; align-items: center; gap: 4px 12px;
  padding: 9px 20px; border-bottom: 1px solid #f2ded1; background: #fff4ed; color: #963617; font-size: 13px;
}
.support-text-button { padding: 4px 0; border: 0; color: #a53817; background: transparent; font-size: 13px; font-weight: 600; }
.support-text-button:hover:not(:disabled) { text-decoration: underline; }
.support-text-button:disabled { color: var(--color-text-secondary); cursor: default; }
.support-thread {
  flex: 1; min-height: 0; padding: 20px 24px; overflow: auto; overscroll-behavior: contain; overflow-anchor: none;
  background: radial-gradient(ellipse at top, #fff8f3, #faf9f8 65%);
}
.support-welcome {
  display: flex; flex-direction: column; align-items: center; justify-content: center; min-height: 100%;
  padding: 10px 0; box-sizing: border-box; text-align: center;
}
.support-avatar--welcome {
  width: 68px; height: 68px; margin-bottom: 16px; border: 1px solid #f7d8c9; border-radius: 23px;
  box-shadow: 0 0 0 7px #fff2ea; font-size: 34px;
}
.support-welcome h3 { margin: 0; font-size: 22px; line-height: 1.4; }
.support-welcome p { margin: 6px 0 0; color: var(--color-text-secondary); line-height: 1.6; }
.support-topics { display: flex; flex-wrap: wrap; justify-content: center; gap: 8px; margin-top: 20px; }
.support-topics button {
  display: inline-flex; align-items: center; gap: 6px; padding: 7px 11px;
  border: 1px solid #eadbd4; border-radius: var(--radius-full); background: #fff; color: #794332; font-size: 13px;
}

.support-history { margin-bottom: 14px; text-align: center; }
.support-messages { display: flex; flex-direction: column; gap: 16px; }
.support-message { display: flex; align-items: flex-end; gap: 9px; }
.support-message.is-mine { justify-content: flex-end; }
.support-avatar--message { width: 29px; height: 29px; border-radius: 9px; font-size: 16px; }
.support-message-content { min-width: 0; max-width: 82%; }
.support-message-meta { margin-bottom: 5px; color: var(--color-text-secondary); font-size: 12px; line-height: 1.4; }
.is-mine .support-message-meta { text-align: right; }
.support-message p {
  width: fit-content; margin: 0; padding: 9px 13px; border: 1px solid #ece5e0; border-radius: 14px 14px 14px 4px;
  background: #fff; font-size: 14px; line-height: 1.55; white-space: pre-wrap; overflow-wrap: anywhere;
}
.is-mine p { margin-left: auto; border-color: #f4d4c5; border-radius: 14px 14px 4px 14px; background: #ffebdf; color: #4b2518; }

.support-compose { flex: none; padding: 13px 20px 15px; border-top: 1px solid #f0e7e2; background: #fff; }
.support-compose textarea {
  display: block; box-sizing: border-box; width: 100%; min-height: 61px; resize: none; padding: 10px 12px;
  border: 1px solid #e5d9d2; border-radius: 11px; background: #fffcfa; color: var(--color-text-primary);
  font: inherit; font-size: 14px; line-height: 1.45;
}
.support-compose textarea::placeholder { color: #6f6865; }
.support-compose textarea:focus { outline: 2px solid #d85a32; outline-offset: -1px; }
.support-compose-actions { display: flex; align-items: center; gap: 12px; margin-top: 9px; }
.support-keyboard-hint, .support-counter { color: var(--color-text-secondary); font-size: 12px; }
.support-counter { margin-left: auto; font-variant-numeric: tabular-nums; }
.support-send {
  display: inline-flex; align-items: center; justify-content: center; gap: 6px; min-height: 36px; min-width: 88px;
  padding: 0 12px; border: 0; border-radius: 9px; background: #c8421b; color: #fff; font-size: 14px; font-weight: 600;
}
.support-send:hover:not(:disabled) { background: #ae3514; }
.support-send:disabled { color: #805748; background: #f6e5dd; cursor: default; }

@media (max-width: 560px) {
  :global(.el-dialog.buyer-support-dialog) { width: calc(100vw - 20px); border-radius: 16px; }
  .support-header { gap: 8px; padding: 13px 12px; }
  .support-avatar--header { width: 38px; height: 38px; border-radius: 11px; font-size: 21px; }
  .support-identity h2 { font-size: 16px; }
  .support-status { padding: 4px 7px; }
  .support-body { height: min(530px, calc(100dvh - 94px)); }
  .support-thread { padding: 14px 12px; }
  .support-notice, .support-compose { padding-inline: 12px; }
  .support-welcome h3 { font-size: 20px; }
  .support-topics { gap: 6px; }
  .support-topics button { padding-inline: 8px; }
  .support-keyboard-hint { display: none; }
  .support-compose textarea { font-size: 16px; }
}
</style>
