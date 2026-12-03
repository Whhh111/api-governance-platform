<template>
  <el-card>
    <template #header>
      <div class="desk-header">
        <strong>{{ queue === 'commerce' ? '电商客服' : '物流客服' }}</strong>
        <span v-if="connected" class="muted">已连接</span>
        <el-button v-else type="primary" link :loading="connecting" @click="connect">重新连接</el-button>
      </div>
    </template>
    <p v-if="error" role="alert" class="desk-error">{{ error }}</p>
    <div class="desk">
      <aside class="inbox" aria-label="买家会话">
        <el-empty v-if="!conversations.length" :description="connecting ? '正在连接客服服务' : '暂无买家会话'" :image-size="56" />
        <button v-for="conversation in conversations" :key="conversation.conversationId" class="conversation"
                type="button" :aria-pressed="conversation.conversationId === selected"
                @click="select(conversation.conversationId)">
          <strong>{{ conversation.orderNo || '售前咨询' }}</strong>
          <small>买家 {{ conversation.buyerId }}</small>
          <span>{{ conversation.text }}</span>
        </button>
      </aside>
      <section v-if="current" class="chat" aria-label="会话详情">
        <h3>{{ current.orderNo ? `订单 ${current.orderNo}` : '售前咨询' }} · 买家 {{ current.buyerId }}</h3>
        <div ref="thread" class="thread" role="log" aria-label="聊天记录">
          <el-button v-if="hasMore" link type="primary" :disabled="!connected" @click="older">查看更早消息</el-button>
          <article v-for="message in messages" :key="message.id" :class="{ mine: message.sender === 'agent' }">
            <small>{{ message.sender === 'agent' ? '客服' : '买家' }} · {{ formatTime(message.sentAt) }}</small>
            <p>{{ message.text }}</p>
          </article>
        </div>
        <el-form class="compose" @submit.prevent="send">
          <el-input v-model="draft" aria-label="回复内容" maxlength="1000" placeholder="输入回复" :disabled="sending" />
          <el-button native-type="submit" type="primary" :loading="sending" :disabled="!connected || !draft.trim()">发送</el-button>
        </el-form>
      </section>
      <el-empty v-else description="选择一个买家会话" :image-size="84" />
    </div>
  </el-card>
</template>

<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { auth } from '../store/auth'

interface Message { id: number; conversationId: string; text: string; sentAt: number; sender: 'agent' | 'buyer' }
interface Conversation { id: number; conversationId: string; text: string; sentAt: number; buyerId: number; orderNo: string }

const props = defineProps<{ queue: 'commerce' | 'logistics' }>()
const router = useRouter()
const connected = ref(false)
const connecting = ref(false)
const error = ref('')
const conversations = ref<Conversation[]>([])
const messages = ref<Message[]>([])
const selected = ref('')
const current = computed(() => conversations.value.find(item => item.conversationId === selected.value))
const draft = ref('')
const sending = ref(false)
const hasMore = ref(false)
const thread = ref<HTMLElement>()
let socket: WebSocket | undefined
let generation = 0
let retry: { clientId: string; text: string } | undefined

function formatTime(time: number) {
  return new Date(time).toLocaleString('zh-CN', { hour12: false })
}

function mergeConversations(incoming: Conversation[]) {
  const latest = new Map(conversations.value.map(item => [item.conversationId, item]))
  for (const item of incoming) {
    if ((latest.get(item.conversationId)?.id ?? 0) < item.id) latest.set(item.conversationId, item)
  }
  const ordered = [...latest.values()].sort((a, b) => b.id - a.id)
  const visible = ordered.slice(0, 100)
  if (current.value && !visible.some(item => item.conversationId === selected.value)) visible.push(current.value)
  conversations.value = visible
}

function mergeMessages(incoming: Message[], scroll = true) {
  const unique = new Map([...messages.value, ...incoming].map(message => [message.id, message]))
  messages.value = [...unique.values()].sort((a, b) => a.id - b.id)
  if (scroll) void nextTick(() => thread.value?.scrollTo(0, thread.value.scrollHeight))
}

async function connect() {
  if (connecting.value || connected.value) return
  const attempt = ++generation
  connecting.value = true
  error.value = ''
  try {
    const reply = await fetch('/test-api/support/merchant/ticket', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', Authorization: 'Bearer ' + auth.token },
      body: JSON.stringify({ queue: props.queue })
    })
    if (attempt !== generation) return
    if (reply.status === 401) {
      auth.logout()
      await router.push('/login')
      return
    }
    const { data, message } = await reply.json()
    if (attempt !== generation) return
    if (!reply.ok || !data?.ticket) throw new Error(message || '无法取得客服连接凭证')
    const url = new URL('/support-ws', location.href)
    url.protocol = location.protocol === 'https:' ? 'wss:' : 'ws:'
    const connection = new WebSocket(url)
    socket = connection
    connection.onopen = () => connection.send(JSON.stringify({ type: 'auth', ticket: data.ticket }))
    connection.onmessage = event => {
      if (socket !== connection) return
      const message = JSON.parse(event.data)
      if (message.type === 'ready') {
        connecting.value = false
        connected.value = true
        if (selected.value) sendFrame({ type: 'history', conversationId: selected.value })
      } else if (message.type === 'conversations') mergeConversations(message.items)
      else if (message.type === 'history' && message.conversationId === selected.value) {
        hasMore.value = message.hasMore
        mergeMessages(message.items, !message.older)
      } else if (message.type === 'message') {
        mergeConversations([{ ...message.message, buyerId: message.buyerId, orderNo: message.orderNo }])
        if (message.message.conversationId === selected.value) mergeMessages([message.message])
      } else if (message.type === 'accepted' && retry?.clientId === message.clientId) {
        draft.value = ''
        sending.value = false
        retry = undefined
      } else if (message.type === 'error') {
        sending.value = false
        error.value = message.message
      }
    }
    connection.onclose = () => {
      if (socket !== connection) return
      disconnect()
      error.value = '客服连接已断开，可以重新连接。'
    }
  } catch (cause) {
    if (attempt !== generation) return
    connecting.value = false
    error.value = cause instanceof Error ? cause.message : '暂时无法连接客服。'
  }
}

function sendFrame(payload: object) {
  if (socket?.readyState !== WebSocket.OPEN || !connected.value) return false
  socket.send(JSON.stringify(payload))
  return true
}

function select(id: string) {
  if (id === selected.value || sending.value) return
  selected.value = id
  draft.value = ''
  retry = undefined
  messages.value = []
  hasMore.value = false
  error.value = ''
  sendFrame({ type: 'history', conversationId: id })
}

function send() {
  const text = draft.value.trim()
  if (!selected.value || !text || sending.value) return
  if (retry?.text !== text) retry = { clientId: crypto.randomUUID(), text }
  if (sendFrame({ type: 'send', conversationId: selected.value, ...retry })) {
    sending.value = true
    error.value = ''
  }
}

function older() {
  const beforeId = messages.value[0]?.id
  if (beforeId) sendFrame({ type: 'history', conversationId: selected.value, beforeId })
}

function disconnect() {
  generation++
  const connection = socket
  socket = undefined
  connection?.close()
  connected.value = false
  connecting.value = false
  sending.value = false
}

onMounted(connect)
watch(() => props.queue, () => {
  disconnect()
  selected.value = ''
  conversations.value = []
  messages.value = []
  hasMore.value = false
  draft.value = ''
  retry = undefined
  void connect()
})
onBeforeUnmount(disconnect)
</script>

<style scoped>
.desk-header { display: flex; align-items: center; justify-content: space-between; }
.desk-error { color: var(--el-color-danger); }
.desk { display: grid; grid-template-columns: minmax(165px, 240px) minmax(0, 1fr); gap: 20px; }
.inbox { max-height: 520px; overflow: auto; }
.conversation { display: grid; gap: 5px; width: 100%; padding: 10px 12px; text-align: left; background: var(--el-bg-color); border: 1px solid var(--el-border-color-lighter); cursor: pointer; }
.conversation[aria-pressed='true'] { background: var(--el-color-primary-light-9); }
.conversation span { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; color: var(--el-text-color-secondary); }
.chat h3 { margin: 0 0 10px; }
.thread { height: min(380px, 50vh); overflow: auto; padding: 12px; background: var(--el-fill-color-lighter); }
article { width: fit-content; max-width: 85%; margin-bottom: 14px; }
article.mine { margin-left: auto; text-align: right; }
article p { margin: 4px 0; padding: 8px 12px; border-radius: 8px; background: var(--el-bg-color); white-space: pre-wrap; overflow-wrap: anywhere; }
article.mine p { background: var(--el-color-primary-light-9); text-align: left; }
.compose { display: flex; gap: 8px; margin-top: 12px; }
@media (max-width: 760px) {
  .desk { grid-template-columns: minmax(0, 1fr); gap: 12px; }
  .inbox { max-height: 150px; }
}
</style>
