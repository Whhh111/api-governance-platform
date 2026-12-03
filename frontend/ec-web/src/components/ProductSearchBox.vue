<template>
  <el-autocomplete
    ref="autocomplete"
    v-model="keyword"
    :aria-label="placeholder"
    :placeholder="placeholder"
    :fetch-suggestions="fetchSuggestions"
    :debounce="180"
    :trigger-on-focus="false"
    :loop-navigation="false"
    :maxlength="120"
    value-key="name"
    popper-class="product-search-popper"
    fit-input-width
    select-when-unmatched
    clearable
    @input="clearSuggestions"
    @select="select"
    @clear="emit('search', '')"
  >
    <template #prefix><el-icon><Search /></el-icon></template>
    <template #default="{ item }">
      <div class="suggestion-item">
        <ProductPhoto :product="item" class="suggestion-image" aria-hidden="true" />
        <span class="suggestion-text">
          <span class="suggestion-name" :title="item.name">{{ item.name }}</span>
          <span class="suggestion-price">¥{{ money(item.price) }}</span>
        </span>
      </div>
    </template>
  </el-autocomplete>
</template>

<script setup lang="ts">
import { nextTick, onBeforeUnmount, ref } from 'vue'
import { useRouter } from 'vue-router'
import { Search } from '@element-plus/icons-vue'
import { catalogApi, type ProductSuggestion } from '../api'
import { money } from '../utils/format'
import ProductPhoto from './ProductPhoto.vue'

const props = withDefaults(defineProps<{ placeholder?: string; categoryId?: number | null }>(), {
  placeholder: '搜索商品',
})
const emit = defineEmits<{ search: [keyword: string] }>()
const keyword = defineModel<string>({ required: true })
const router = useRouter()
const autocomplete = ref<{ suggestions: ProductSuggestion[]; close: () => void }>()
let pending: AbortController | undefined

function clearSuggestions() {
  pending?.abort()
  autocomplete.value?.suggestions.splice(0)
}

async function fetchSuggestions(input: string, done: (rows: ProductSuggestion[]) => void) {
  const query = input.trim()
  if (!query) {
    done([])
    return
  }
  const request = new AbortController()
  pending = request
  try {
    const rows = await catalogApi.suggestions(query, props.categoryId, request.signal)
    if (!request.signal.aborted && query === keyword.value.trim()) done(rows)
  } catch {
    if (!request.signal.aborted) done([])
  } finally {
    if (pending === request) pending = undefined
  }
}

function select(item: ProductSuggestion | { value: string }) {
  void nextTick(() => autocomplete.value?.close())
  if ('id' in item) void router.push(`/product/${item.id}`)
  else emit('search', item.value.trim())
}

onBeforeUnmount(() => pending?.abort())
</script>

<style scoped>
.suggestion-item { display: flex; align-items: center; gap: 9px; padding: 6px 0; line-height: 1.35; }
.suggestion-image { flex: none; width: 36px; height: 36px; border: 1px solid #f0eded; border-radius: 7px; }
.suggestion-text { display: grid; gap: 3px; min-width: 0; }
.suggestion-name { color: #273044; font-size: 13px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.suggestion-price { color: #a7362c; font-size: 12px; font-weight: 650; }
:global(.product-search-popper .el-autocomplete-suggestion__list li) { padding-inline: 10px; }
</style>
