<template>
  <el-dialog
    v-model="open"
    class="shopping-assistant-dialog"
    modal-class="shopping-assistant-overlay"
    title="商城智能助手"
    :show-close="false"
    @opened="onOpened"
  >
    <template #header="{ close, titleId }">
      <div class="assistant-header">
        <span class="assistant-mark"><ChatDotRound /></span>
        <h2 :id="titleId">商城智能助手</h2>
        <button
          v-if="auth.isLogin"
          class="assistant-header-button new-conversation"
          type="button"
          :disabled="asking || loadingHistory || (!turns.length && !historyError)"
          @click="startOver"
        >
          <Plus />
          新对话
        </button>
        <button class="assistant-header-button assistant-close" type="button" aria-label="关闭商城助手" @click="close">
          <Close />
        </button>
      </div>
    </template>

    <div ref="transcript" class="assistant-scroll">
      <section v-if="!auth.isLogin" class="assistant-welcome">
        <span class="welcome-mark"><ChatDotRound /></span>
        <h3>登录后开始对话</h3>
        <p>查询商品、查看订单和物流进度，了解商城规则。</p>
        <button type="button" class="assistant-primary" @click="goToLogin">前往登录 <ArrowRight /></button>
      </section>

      <template v-else>
        <div v-if="loadingHistory && !turns.length" class="assistant-state" role="status">
          <Loading class="assistant-spinner" />
          正在加载对话记录…
        </div>
        <div v-else-if="historyError" class="assistant-notice" role="alert">
          <Warning />
          <span>{{ historyError }}</span>
          <button type="button" class="assistant-link" @click="loadHistory">重新加载</button>
        </div>
        <section v-else-if="!turns.length" class="assistant-welcome">
          <span class="welcome-mark"><ChatDotRound /></span>
          <h3>想查点什么？</h3>
          <p>选一个常用问题，或直接输入。</p>
          <div class="assistant-suggestions">
            <button v-for="item in suggestions" :key="item.label" type="button" @click="send(item.prompt)">
              <span class="suggestion-mark"><component :is="item.icon" /></span>
              <span>{{ item.label }}</span>
              <ArrowRight class="suggestion-arrow" />
            </button>
          </div>
        </section>

        <div v-if="turns.length" class="assistant-turns" role="log" aria-label="商城助手对话">
          <template v-for="(turn, index) in turns" :key="turn.id">
            <div class="message-row user-row">
              <div class="message-content">
                <span class="message-author">你</span>
                <p class="message-bubble user-bubble">{{ turn.question }}</p>
              </div>
            </div>
            <div class="message-row">
              <span class="message-mark"><ChatDotRound /></span>
              <div class="message-content">
                <span class="message-author">商城助手</span>
                <div v-if="turn.answer" class="message-bubble">
                  <AssistantAnswer :text="turn.answer" :source-numbers="turn.sources?.map(source => source.number) ?? []" />
                  <details v-if="turn.sources?.length" class="answer-sources">
                    <summary>
                      <Document />
                      参考资料 <span class="source-count">{{ turn.sources.length }}</span>
                      <ArrowDown class="source-chevron" />
                    </summary>
                    <ol>
                      <li v-for="source in turn.sources" :key="source.number" :value="source.number">
                        <strong>{{ source.title }}</strong>
                        <p>{{ source.excerpt }}</p>
                      </li>
                    </ol>
                  </details>
                </div>
                <div v-else-if="turn.error" class="message-bubble assistant-notice" role="alert">
                  <Warning />
                  <span>{{ turn.error }}</span>
                  <button
                    v-if="index === turns.length - 1"
                    type="button"
                    class="assistant-link"
                    :disabled="asking"
                    @click="ask(index)"
                  >重试</button>
                </div>
                <div v-else class="message-bubble assistant-state" role="status">
                  <Loading class="assistant-spinner" />
                  正在查询…
                </div>
              </div>
            </div>
          </template>
        </div>
      </template>
    </div>

    <form v-if="auth.isLogin" class="assistant-composer" @submit.prevent="send()">
      <p v-if="resetError" class="composer-error" role="alert">{{ resetError }}</p>
      <div class="composer-field">
        <textarea
          ref="input"
          v-model="question"
          rows="2"
          enterkeyhint="send"
          :maxlength="maxLength"
          :disabled="!historyReady || loadingHistory"
          aria-label="输入商城问题"
          placeholder="问问商品、订单或物流…"
          @keydown.enter="handleEnter"
        />
        <div class="composer-actions">
          <span class="composer-hint">Enter 发送 · Shift + Enter 换行</span>
          <span v-if="question.length" class="composer-count">{{ question.length }}/{{ maxLength }}</span>
          <button
            class="assistant-primary send-button"
            type="submit"
            :disabled="asking || !historyReady || loadingHistory || !question.trim()"
          >
            <Loading v-if="asking" class="assistant-spinner" />
            <Promotion v-else />
            {{ asking ? '查询中' : '发送' }}
          </button>
        </div>
      </div>
    </form>
  </el-dialog>
</template>

<script setup lang="ts">
import { nextTick, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ArrowDown, ArrowRight, ChatDotRound, Close, Document, Loading, Plus, Promotion, TrendCharts, Van, Wallet, Warning } from '@element-plus/icons-vue'
import { shoppingAssistantApi, type AssistantTurn } from '../api'
import { auth } from '../store/auth'
import AssistantAnswer from './AssistantAnswer.vue'

const open = defineModel<boolean>({ required: true })
const router = useRouter()
const turns = ref<AssistantTurn[]>([])
const question = ref('')
const asking = ref(false)
const historyReady = ref(false)
const loadingHistory = ref(false)
const historyError = ref('')
const resetError = ref('')
const transcript = ref<HTMLDivElement>()
const input = ref<HTMLTextAreaElement>()
const maxLength = 500
const suggestions = [
  { icon: TrendCharts, label: '商品销量排行', prompt: '看看销量排行榜' },
  { icon: Document, label: '我的最近订单', prompt: '查一下我最近的订单' },
  { icon: Van, label: '订单物流进度', prompt: '查一下我最近发货的订单的物流进度' },
  { icon: Wallet, label: '订单支付时限', prompt: '待支付订单保留多久？' },
]

watch(() => auth.token, () => {
  turns.value = []
  question.value = ''
  asking.value = false
  historyReady.value = false
  loadingHistory.value = false
  historyError.value = ''
  resetError.value = ''
  if (open.value && auth.isLogin) void loadHistory()
})

async function scrollToLatest() {
  await nextTick()
  if (transcript.value) transcript.value.scrollTop = transcript.value.scrollHeight
}

function focusInput() {
  if (open.value && window.matchMedia('(hover: hover) and (pointer: fine)').matches) input.value?.focus()
}

function goToLogin() {
  open.value = false
  void router.push('/login')
}

function errorText(error: unknown, fallback: string) {
  if (error && typeof error === 'object' && 'message' in error && !('isAxiosError' in error)
      && typeof error.message === 'string' && error.message) return error.message
  return fallback
}

async function loadHistory() {
  if (!auth.isLogin || loadingHistory.value) return
  const token = auth.token
  loadingHistory.value = true
  historyError.value = ''
  resetError.value = ''
  try {
    const history = await shoppingAssistantApi.history()
    if (auth.token !== token) return
    turns.value = history
    historyReady.value = true
  } catch (error) {
    if (auth.token === token) historyError.value = errorText(error, '无法加载对话记录，请重试。')
  } finally {
    if (auth.token === token) {
      loadingHistory.value = false
      void scrollToLatest()
    }
  }
}

async function onOpened() {
  if (!historyReady.value) await loadHistory()
  await scrollToLatest()
  focusInput()
}

function handleEnter(event: KeyboardEvent) {
  if (event.shiftKey || event.isComposing || event.keyCode === 229) return
  event.preventDefault()
  void send()
}

async function startOver() {
  if (!auth.isLogin || asking.value || loadingHistory.value) return
  const token = auth.token
  loadingHistory.value = true
  resetError.value = ''
  try {
    await shoppingAssistantApi.reset()
    if (auth.token !== token) return
    turns.value = []
    question.value = ''
    historyError.value = ''
    historyReady.value = true
  } catch (error) {
    if (auth.token === token) resetError.value = errorText(error, '无法开启新对话，请重试。')
  } finally {
    if (auth.token === token) {
      loadingHistory.value = false
      await nextTick()
      focusInput()
    }
  }
}

async function send(text = question.value) {
  const message = text.trim()
  if (!message || !auth.isLogin || asking.value || !historyReady.value || loadingHistory.value) return
  const id = Array.from(crypto.getRandomValues(new Uint8Array(16)), byte => byte.toString(16).padStart(2, '0')).join('')
  turns.value.push({ id, question: message })
  question.value = ''
  resetError.value = ''
  focusInput()
  await ask(turns.value.length - 1)
}

async function ask(index: number) {
  if (asking.value) return
  const token = auth.token
  const turn = turns.value[index]
  turn.error = undefined
  asking.value = true
  void scrollToLatest()
  try {
    const { answer, sources } = await shoppingAssistantApi.ask(turn.question, turn.id)
    if (auth.token !== token) return
    turn.answer = answer
    turn.sources = sources
  } catch (error) {
    if (auth.token === token) turn.error = errorText(error, '暂时无法获取回答，请重试。')
  } finally {
    if (auth.token === token) {
      asking.value = false
      const pane = transcript.value
      if (pane && pane.scrollHeight - pane.scrollTop - pane.clientHeight < 80) void scrollToLatest()
    }
  }
}
</script>

<style scoped>
:global(.shopping-assistant-overlay) { background: rgb(23 22 33 / 24%); }
:global(.shopping-assistant-dialog.el-dialog) {
  display: flex;
  flex-direction: column;
  width: min(548px, calc(100vw - 36px));
  height: min(730px, calc(100dvh - 102px));
  margin: 80px clamp(18px, 2.1vw, 40px) 0 auto;
  padding: 0;
  border-radius: 20px;
  overflow: hidden;
  color: var(--color-text-primary);
  box-shadow: 0 24px 72px rgb(26 21 37 / 25%);
}
:global(.shopping-assistant-dialog .el-dialog__header) { padding: 0; margin: 0; }
:global(.shopping-assistant-dialog .el-dialog__body) {
  display: flex;
  min-height: 0;
  padding: 0;
  flex: 1;
  flex-direction: column;
  color: var(--color-text-primary);
  background: #f8f8fa;
}

.assistant-header {
  display: flex;
  align-items: center;
  gap: 10px;
  min-height: 70px;
  padding: 14px 19px;
  background: linear-gradient(112deg, #222635 20%, #392c42 76%, #53323e);
  color: #fff;
}
.assistant-header h2 { flex: 1; margin: 0; font-size: 17px; font-weight: 720; line-height: 1.25; }
.assistant-mark, .welcome-mark, .message-mark, .suggestion-mark { display: inline-grid; flex: none; place-items: center; }
.assistant-mark { width: 38px; height: 38px; border-radius: 12px; background: #ffd9c9; color: #85352a; }
.assistant-mark svg { width: 21px; }
.assistant-header-button {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 5px;
  min-height: 34px;
  padding: 0 10px;
  border: 1px solid transparent;
  border-radius: 9px;
  background: transparent;
  color: inherit;
  font: inherit;
  font-size: 12px;
  white-space: nowrap;
}
.new-conversation { border-color: rgb(255 255 255 / 21%); }
.assistant-header-button:not(:disabled):hover { background: rgb(255 255 255 / 13%); }
.assistant-header-button:disabled { color: #d6ceda; opacity: .68; }
.assistant-header-button svg { width: 15px; }
.assistant-close { width: 34px; padding: 0; }
.assistant-close svg { width: 19px; }

.assistant-scroll { display: flex; flex: 1; flex-direction: column; min-height: 0; overflow: auto; overscroll-behavior: contain; padding: 24px; }
.assistant-welcome { width: min(100%, 424px); margin: auto; text-align: center; }
.welcome-mark { width: 64px; height: 64px; border-radius: 20px; background: #fae9e2; color: #a84636; }
.welcome-mark svg { width: 31px; }
.assistant-welcome h3 { margin: 17px 0 6px; font-size: 25px; letter-spacing: -.02em; }
.assistant-welcome p { margin: 0; color: var(--color-text-secondary); font-size: 14px; }
.assistant-welcome .assistant-primary { margin-top: 20px; }
.assistant-suggestions { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 10px; margin-top: 24px; text-align: left; }
.assistant-suggestions button {
  display: flex;
  align-items: center;
  gap: 9px;
  min-height: 55px;
  padding: 8px 10px;
  border: 1px solid #e9e5e9;
  border-radius: 12px;
  background: #fff;
  color: #352f3b;
  font: inherit;
  font-size: 13px;
  font-weight: 640;
  text-align: left;
}
.assistant-suggestions button:hover { border-color: #dbb7aa; background: #fffaf8; }
.suggestion-mark { width: 28px; height: 28px; border-radius: 8px; background: #f9eee8; color: #984435; }
.suggestion-mark svg { width: 15px; }
.suggestion-arrow { flex: none; width: 13px; margin-left: auto; color: #827381; }

.assistant-turns { display: flex; flex-direction: column; gap: 20px; min-width: 0; }
.message-row { display: flex; align-items: flex-start; gap: 9px; }
.user-row { justify-content: flex-end; }
.message-mark { width: 29px; height: 29px; margin-top: 3px; border-radius: 9px; background: #f6e7e1; color: #a14535; }
.message-mark svg { width: 16px; }
.message-content { display: flex; flex-direction: column; align-items: flex-start; gap: 5px; min-width: 0; max-width: calc(100% - 38px); }
.user-row .message-content { align-items: flex-end; max-width: 84%; }
.message-author { color: var(--color-text-secondary); font-size: 12px; font-weight: 600; }
.message-bubble { min-width: 0; max-width: 100%; margin: 0; padding: 11px 14px; border: 1px solid #ece9ed; border-radius: 5px 14px 14px; background: #fff; font-size: 14px; line-height: 1.65; overflow-wrap: anywhere; }
.user-bubble { border-color: #f5ded4; border-radius: 14px 5px 14px 14px; background: #fcefe9; color: #563027; white-space: pre-wrap; }

.answer-sources { margin-top: 10px; border-top: 1px solid #efebef; font-size: 12px; }
.answer-sources summary { display: flex; align-items: center; gap: 6px; padding-top: 8px; color: #5f4c5c; font-weight: 650; cursor: pointer; list-style: none; }
.answer-sources summary::-webkit-details-marker { display: none; }
.answer-sources summary svg { width: 14px; flex: none; }
.source-count { min-width: 17px; padding: 0 3px; border-radius: 5px; background: #f3edf2; text-align: center; font-size: 11px; }
.source-chevron { margin-left: auto; }
.answer-sources[open] .source-chevron { transform: rotate(180deg); }
.answer-sources ol { margin: 9px 0 0; padding-inline-start: 19px; }
.answer-sources li + li { margin-top: 7px; }
.answer-sources li p { margin: 2px 0 0; color: var(--color-text-secondary); white-space: pre-wrap; }

.assistant-state, .assistant-notice { display: flex; align-items: center; gap: 7px; font-size: 13px; }
.assistant-scroll > .assistant-state { min-height: 75px; margin: auto; }
.assistant-state { color: var(--color-text-secondary); }
.assistant-notice { flex-wrap: wrap; color: #91352b; }
.assistant-notice svg, .assistant-state svg { flex: none; width: 15px; height: 15px; }
.assistant-link { padding: 0; border: 0; background: none; color: #97392b; font: inherit; font-weight: 700; text-decoration: underline; text-underline-offset: 3px; }
.assistant-spinner { animation: assistant-spin 1s linear infinite; }
@keyframes assistant-spin { to { transform: rotate(360deg); } }

.assistant-composer { padding: 13px 17px 15px; border-top: 1px solid #eae6eb; background: #fff; }
.composer-field { border: 1px solid #e5e0e6; border-radius: 13px; background: #fdfcfd; }
.composer-field:focus-within { border-color: #c39280; box-shadow: 0 0 0 3px #faf0eb; }
.composer-field textarea {
  display: block;
  width: 100%;
  min-height: 47px;
  padding: 10px 12px 2px;
  border: 0;
  outline: 0;
  resize: none;
  background: transparent;
  color: var(--color-text-primary);
  font: inherit;
  font-size: 14px;
  line-height: 1.45;
}
.composer-field textarea::placeholder { color: #756d7b; }
.composer-actions { display: flex; align-items: center; justify-content: flex-end; gap: 10px; padding: 5px 7px 7px 12px; }
.composer-hint, .composer-count { color: #6f6777; font-size: 11px; }
.composer-hint { margin-right: auto; }
.composer-count { font-variant-numeric: tabular-nums; }
.composer-error { margin: 0 0 5px; color: #91352b; font-size: 12px; }
.assistant-primary {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  min-height: 35px;
  padding: 0 13px;
  border: 0;
  border-radius: 9px;
  background: #a74131;
  color: #fff;
  font: inherit;
  font-size: 13px;
  font-weight: 650;
}
.assistant-primary svg { width: 15px; }
.assistant-primary:not(:disabled):hover { background: #913225; }
.assistant-primary:disabled { background: #eee7ed; color: #736673; }
.send-button { min-width: 76px; }
.assistant-header-button:focus-visible { outline: 2px solid #fdd4c0; outline-offset: 2px; }
:where(.assistant-scroll, .assistant-composer) :is(button, summary):focus-visible { outline: 2px solid #a74131; outline-offset: 2px; }

@media (max-width: 600px) {
  :global(.shopping-assistant-dialog.el-dialog) { width: 100%; height: 100dvh; margin: 0; border-radius: 0; }
  .assistant-header { padding: 12px 14px; }
  .assistant-scroll { padding: 17px; }
  .assistant-composer { padding: 10px 12px calc(10px + env(safe-area-inset-bottom)); }
  .composer-field textarea { font-size: 16px; }
  .composer-hint { display: none; }
  .assistant-suggestions button { gap: 6px; padding-inline: 7px; }
}
@media (max-height: 650px) and (min-width: 601px) {
  :global(.shopping-assistant-dialog.el-dialog) { height: calc(100dvh - 28px); margin-top: 14px; }
}
@media (prefers-reduced-motion: reduce) {
  .assistant-spinner { animation: none; }
}
</style>
