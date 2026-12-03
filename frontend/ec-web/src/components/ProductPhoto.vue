<template>
  <div class="product-photo" :style="showPhoto ? undefined : { background: theme.bg }">
    <img v-if="showPhoto" :key="source" :src="source" :alt="product.name" :loading="eager ? 'eager' : 'lazy'"
         decoding="async" @error="failedSource = source" />
    <span v-else aria-hidden="true">{{ theme.emoji }}</span>
  </div>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { themeOf } from '../utils/format'

const imageBase = (import.meta.env.VITE_PRODUCT_IMAGE_BASE || '/product-media').replace(/\/+$/, '')

const props = defineProps<{
  product: { sku: string; name: string; category_name: string }
  eager?: boolean
}>()

const source = computed(() => {
  const sku = props.product.sku
  return sku ? `${imageBase}/${encodeURIComponent(sku)}.webp` : undefined
})
const theme = computed(() => themeOf(props.product.category_name))
const failedSource = ref<string>()
const showPhoto = computed(() => source.value && source.value !== failedSource.value)
</script>

<style scoped>
.product-photo { display: grid; grid-template: minmax(0, 1fr) / minmax(0, 1fr); place-items: center; overflow: hidden; background: #fff; }
img { width: 100%; height: 100%; min-height: 0; display: block; object-fit: contain; }
</style>
