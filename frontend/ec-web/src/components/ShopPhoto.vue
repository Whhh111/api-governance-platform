<template>
  <div class="shop-photo">
    <img v-if="source && source !== failedSource" :key="source" :src="source"
         :alt="`${shop.shop_name}的店铺场景照`" :loading="eager ? 'eager' : 'lazy'"
         decoding="async" @error="failedSource = source" />
  </div>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'

const props = defineProps<{ shop: { merchant_no: string; shop_name: string }; eager?: boolean }>()
const imageBase = (import.meta.env.VITE_SHOP_IMAGE_BASE || '/shop-media').replace(/\/+$/, '')
const failedSource = ref<string>()
const source = computed(() => props.shop.merchant_no
  ? `${imageBase}/${encodeURIComponent(props.shop.merchant_no)}.webp`
  : undefined)
</script>

<style scoped>
.shop-photo { overflow: hidden; background: linear-gradient(120deg, #e8ddd3, #efece8 60%, #e5eaec); }
.shop-photo img { width: 100%; height: 100%; display: block; object-fit: cover; }
</style>
