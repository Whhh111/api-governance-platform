<template>
  <el-card>
    <template #header>
      <div class="knowledge-header">
        <el-input v-model="keyword" clearable placeholder="按标题搜索" aria-label="搜索知识条目"
                  @keyup.enter="search" @clear="search" />
        <el-button @click="search">查询</el-button>
        <el-button type="primary" @click="edit()">添加知识</el-button>
      </div>
    </template>
    <el-table v-loading="loading" :data="items" row-key="id" empty-text="暂无知识条目">
      <el-table-column prop="title" label="标题" min-width="240" />
      <el-table-column label="状态" width="140">
        <template #default="{ row }">
          <el-tag v-if="!row.enabled" type="info">已停用</el-tag>
          <el-tag v-else-if="row.indexedAt" type="success">已建立向量索引</el-tag>
          <el-tag v-else type="warning">等待向量索引</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="updatedAt" label="更新时间" min-width="170" />
      <el-table-column label="操作" width="155">
        <template #default="{ row }">
          <el-button link type="primary" @click="edit(row.id)">编辑</el-button>
          <el-button link :type="row.enabled ? 'danger' : 'primary'" @click="toggle(row)">
            {{ row.enabled ? '停用' : '启用' }}
          </el-button>
        </template>
      </el-table-column>
    </el-table>
    <el-pagination v-model:current-page="current" class="knowledge-pagination" :page-size="10"
                   layout="total, prev, pager, next" :total="total" @current-change="load" />
  </el-card>

  <el-dialog v-model="open" :title="selectedId ? '编辑知识' : '添加知识'" width="min(680px, 94vw)">
    <el-form label-position="top" @submit.prevent="save">
      <el-form-item label="标题">
        <el-input v-model="draft.title" maxlength="160" aria-label="标题" />
      </el-form-item>
      <el-form-item label="正文">
        <el-input v-model="draft.content" type="textarea" :rows="10" maxlength="10000" show-word-limit aria-label="正文"
                  placeholder="填写可公开给买家查阅的操作说明或常见问题" />
      </el-form-item>
      <input ref="filePicker" type="file" accept=".txt,.md,text/plain,text/markdown" hidden @change="importText" />
      <div class="editor-actions">
        <el-button @click="filePicker?.click()">导入 TXT / Markdown</el-button>
        <el-button native-type="submit" type="primary" :loading="saving"
                   :disabled="!draft.title.trim() || !draft.content.trim()">保存</el-button>
      </div>
    </el-form>
  </el-dialog>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import request from '../../api/request'

interface Article { id: number; revision: number; title: string; content?: string; enabled: number; indexedAt?: string; updatedAt: string }

const keyword = ref('')
const current = ref(1)
const total = ref(0)
const items = ref<Article[]>([])
const loading = ref(false)
const open = ref(false)
const saving = ref(false)
const selectedId = ref<number>()
const draft = ref({ title: '', content: '', revision: 0 })
const filePicker = ref<HTMLInputElement>()

async function load() {
  loading.value = true
  try {
    const page: { records: Article[]; total: number } = await request.get('/knowledge/articles', {
      params: { current: current.value, size: 10, keyword: keyword.value.trim() }
    })
    items.value = page.records
    total.value = page.total
  } catch { /* 请求层已提示 */ }
  finally { loading.value = false }
}

function search() {
  current.value = 1
  void load()
}

async function edit(id?: number) {
  try {
    const article: Article | undefined = id ? await request.get('/knowledge/articles/' + id) : undefined
    selectedId.value = id
    draft.value = { title: article?.title ?? '', content: article?.content ?? '', revision: article?.revision ?? 0 }
    open.value = true
  } catch { /* 请求层已提示 */ }
}

async function importText(event: Event) {
  const picker = event.target as HTMLInputElement
  const file = picker.files?.[0]
  picker.value = ''
  if (!file) return
  if (!/\.(txt|md)$/i.test(file.name) || file.size > 40000) {
    ElMessage.error('请选择不超过 10,000 字符的 TXT 或 Markdown 文件')
    return
  }
  try {
    const content = (await file.text()).trim()
    if (!content || content.length > 10000) {
      ElMessage.error('正文应为 1 至 10,000 字符')
      return
    }
    if (!draft.value.title.trim()) draft.value.title = file.name.replace(/\.(txt|md)$/i, '').slice(0, 160)
    draft.value.content = content
  } catch { ElMessage.error('无法读取文件') }
}

async function save() {
  if (saving.value || !draft.value.title.trim() || !draft.value.content.trim()) return
  saving.value = true
  try {
    if (selectedId.value) await request.put('/knowledge/articles/' + selectedId.value, draft.value)
    else await request.post('/knowledge/articles', draft.value)
    open.value = false
    ElMessage.success('知识条目已保存')
    await load()
  } catch { /* 请求层已提示 */ }
  finally { saving.value = false }
}

async function toggle(article: Article) {
  try {
    await request.put('/knowledge/articles/' + article.id + '/status', { enabled: !article.enabled, revision: article.revision })
    await load()
  } catch { /* 请求层已提示 */ }
}

onMounted(load)
</script>

<style scoped>
.knowledge-header { display: flex; flex-wrap: wrap; align-items: center; gap: 10px; }
.knowledge-header .el-input { width: min(260px, 100%); }
.knowledge-pagination { margin-top: 16px; justify-content: flex-end; }
.editor-actions { display: flex; justify-content: space-between; gap: 12px; }
</style>
