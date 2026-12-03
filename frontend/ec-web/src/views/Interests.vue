<template>
  <section class="interest-panel page-box" aria-labelledby="interests-title">
    <h1 id="interests-title">{{ welcome ? '你对哪些商品感兴趣？' : '我的兴趣' }}</h1>
    <p class="interest-description">选择感兴趣的商品分类，首页会优先展示这些商品。你可以随时修改。</p>

    <p v-if="loading" role="status">正在加载商品分类…</p>
    <div v-else-if="failed" class="interest-feedback">
      <p role="alert">兴趣设置暂时无法加载。</p>
      <el-button @click="load">重试</el-button>
    </div>
    <p v-else-if="!categories.length" role="status">暂无可选分类。</p>
    <div v-else class="interest-options" role="group" aria-label="商品分类">
      <button v-for="category in categories" :key="category.id" type="button"
        :aria-pressed="selected.includes(category.id)" :disabled="saving"
        @click="toggle(category.id)">
        {{ category.name }}
      </button>
    </div>

    <div class="interest-actions">
      <el-button :disabled="saving" @click="leave">{{ welcome ? '先逛逛' : '取消' }}</el-button>
      <el-button type="primary" :loading="saving" :disabled="loading || failed || (welcome && !selected.length)" @click="save">
        {{ welcome ? '保存并逛商城' : '保存兴趣' }}
      </el-button>
    </div>
  </section>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { catalogApi, shopApi } from '../api'

const route = useRoute()
const router = useRouter()
const welcome = computed(() => route.query.welcome === '1')
const categories = ref<{ id: number; name: string }[]>([])
const selected = ref<number[]>([])
const loading = ref(true)
const failed = ref(false)
const saving = ref(false)

async function load() {
  loading.value = true
  failed.value = false
  try {
    const [catalog, interests] = await Promise.all([catalogApi.categories(), shopApi.interests()])
    categories.value = catalog.rows
    selected.value = interests.categoryIds.filter(id => categories.value.some(category => category.id === id))
  } catch {
    failed.value = true
  } finally {
    loading.value = false
  }
}

function toggle(id: number) {
  selected.value = selected.value.includes(id) ? selected.value.filter(value => value !== id) : [...selected.value, id]
}

function leave() {
  return router.replace(welcome.value ? '/' : '/profile')
}

async function save() {
  if (saving.value) return
  saving.value = true
  try {
    await shopApi.saveInterests(selected.value)
    ElMessage.success('兴趣已保存')
    await leave()
  } catch {
    // 请求拦截器已提示错误，保留已选分类以便重试。
  } finally {
    saving.value = false
  }
}

onMounted(load)
</script>

<style scoped>
.interest-panel { max-width: 620px; margin: clamp(16px, 6vh, 64px) auto; padding: clamp(20px, 4vw, 36px); }
.interest-panel h1 { font-size: 24px; margin: 0 0 10px; }
.interest-description { color: var(--color-text-secondary); font-size: 14px; margin: 0 0 22px; }
.interest-options { display: flex; flex-wrap: wrap; gap: 10px; }
.interest-options button {
  border: 1px solid #dfe3e8;
  border-radius: 8px;
  background: #fff;
  color: #303642;
  padding: 10px 14px;
  font: inherit;
}
.interest-options button:hover, .interest-options button[aria-pressed="true"] { border-color: #ba3033; }
.interest-options button[aria-pressed="true"] { background: #fff0ec; color: #a82529; }
.interest-options button:focus-visible { outline: 2px solid #ba3033; outline-offset: 2px; }
.interest-actions { display: flex; justify-content: flex-end; gap: 10px; margin-top: 28px; flex-wrap: wrap; }
.interest-actions .el-button { margin: 0; }
</style>
