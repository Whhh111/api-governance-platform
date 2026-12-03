<template>
  <section class="home-carousel" aria-label="首页商品轮播">
    <el-carousel
      v-if="slides.length"
      ref="carousel"
      height="var(--banner-height)"
      :interval="5500"
      :autoplay="slides.length > 1 && !paused"
      :loop="slides.length > 1"
      arrow="never"
      indicator-position="none"
      @change="active = $event"
    >
      <el-carousel-item v-for="(product, index) in slides" :key="product.id" :aria-hidden="index !== active">
        <article class="banner" :class="`banner--${index % 3}`">
          <div class="banner-copy">
            <p class="banner-category">{{ [product.category_name, product.brand].filter(Boolean).join(' · ') }}</p>
            <h2>{{ product.title || product.name }}</h2>
            <p v-if="product.subtitle" class="banner-description">{{ product.subtitle }}</p>
            <p v-else-if="product.title" class="banner-description">{{ product.name }}</p>
            <div class="banner-action">
              <span class="banner-price"><small>¥</small>{{ money(product.price) }}</span>
              <router-link :to="`/product/${product.id}`" :tabindex="index === active ? undefined : -1">
                查看商品 <span aria-hidden="true">→</span>
              </router-link>
            </div>
          </div>
          <div class="banner-visual">
            <img v-if="product.posterUrl && !failedPosters.has(product.posterUrl)" :src="product.posterUrl"
                 alt="" :loading="index === 0 ? 'eager' : 'lazy'" decoding="async"
                 referrerpolicy="no-referrer" class="custom-poster"
                 @error="product.posterUrl && failedPosters.add(product.posterUrl)" />
            <ProductPhoto v-else :product="product" :eager="index === 0" class="banner-photo" />
          </div>
        </article>
      </el-carousel-item>
    </el-carousel>
    <div v-else class="banner-placeholder" role="status">
      {{ loading ? '正在加载推荐商品…' : '暂无推荐商品' }}
    </div>

    <div v-if="slides.length > 1" class="banner-controls" aria-label="切换推荐商品">
      <button type="button" class="banner-control" aria-label="上一张" @click="carousel?.prev()">‹</button>
      <button v-for="(product, index) in slides" :key="product.id" type="button"
              class="banner-dot" :class="{ current: active === index }"
              :aria-label="`第 ${index + 1} 张 · ${product.title || product.name}`"
              :aria-current="active === index ? 'true' : undefined"
              @click="carousel?.setActiveItem(index)">
      </button>
      <button type="button" class="banner-control" aria-label="下一张" @click="carousel?.next()">›</button>
      <button type="button" class="banner-control banner-toggle" :aria-label="paused ? '播放轮播' : '暂停轮播'"
              @click="paused = !paused">{{ paused ? '▶' : 'Ⅱ' }}</button>
    </div>
  </section>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { homeCarouselApi, type HomeCarouselSlide } from '../api'
import { money } from '../utils/format'
import ProductPhoto from './ProductPhoto.vue'

const props = defineProps<{ fallback: HomeCarouselSlide[] }>()
const carousel = ref<{ prev(): void; next(): void; setActiveItem(index: number): void }>()
const configured = ref<HomeCarouselSlide[]>()
const loading = ref(true)
const active = ref(0)
const paused = ref(window.matchMedia('(prefers-reduced-motion: reduce)').matches)
const failedPosters = reactive(new Set<string>())
const slides = computed(() => configured.value ?? (loading.value ? [] : props.fallback.slice(0, 5)))

onMounted(async () => {
  try {
    configured.value = (await homeCarouselApi.get()).slides
  } catch {
    // 首页销量榜已加载时，可继续用它展示默认轮播。
  } finally {
    loading.value = false
  }
})
</script>

<style scoped>
.home-carousel {
  --banner-height: clamp(255px, 19vw, 324px);
  position: relative;
  min-width: 0;
  overflow: hidden;
  margin-bottom: 18px;
  border-radius: 16px;
  background: #f0e6de;
}
.banner {
  --banner-ink: #382117;
  --banner-accent: #9d3426;
  --banner-background: #f5e8df;
  --banner-surface: #fffbf7;
  display: grid;
  grid-template-columns: minmax(0, 1.05fr) minmax(0, 1fr);
  align-items: stretch;
  gap: clamp(12px, 2vw, 28px);
  box-sizing: border-box;
  height: 100%;
  padding: 20px clamp(20px, 3.2vw, 54px) 42px;
  color: var(--banner-ink);
  background: linear-gradient(110deg, var(--banner-background), var(--banner-surface));
}
.banner--1 { --banner-ink: #17352f; --banner-accent: #16624e; --banner-background: #e3f0e8; --banner-surface: #f7fbf6; }
.banner--2 { --banner-ink: #20344a; --banner-accent: #2c5586; --banner-background: #e4ecf7; --banner-surface: #f8fbff; }
.banner-copy { display: flex; min-width: 0; flex-direction: column; align-items: flex-start; justify-content: center; }
.banner-category { margin: 0 0 9px; color: var(--banner-accent); font-weight: 600; font-size: 13px; }
.banner-copy h2 {
  display: -webkit-box;
  overflow: hidden;
  margin: 0;
  font-size: clamp(22px, 2.45vw, 39px);
  font-weight: 750;
  line-height: 1.22;
  overflow-wrap: anywhere;
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 2;
}
.banner-description {
  display: -webkit-box;
  overflow: hidden;
  color: #4a5360;
  margin: 8px 0 0;
  font-size: 13px;
  line-height: 1.45;
  overflow-wrap: anywhere;
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 2;
}
.banner-action { display: flex; flex-wrap: wrap; align-items: center; gap: 7px 16px; margin-top: 14px; }
.banner-price { color: var(--banner-accent); font-size: clamp(18px, 2.1vw, 31px); font-weight: 750; font-variant-numeric: tabular-nums; }
.banner-price small { font-size: .68em; margin-right: 2px; }
.banner-action a {
  display: inline-flex;
  gap: 8px;
  align-items: center;
  padding: 8px 13px;
  border-radius: 8px;
  color: #fff;
  background: var(--banner-accent);
  font-size: 13px;
  font-weight: 600;
}
.banner-action a:hover { filter: brightness(.91); }
.banner-visual { min-height: 0; overflow: hidden; border-radius: 12px; background: #fff; }
.banner-photo, .custom-poster { width: 100%; height: 100%; }
.banner-photo { box-sizing: border-box; padding: 10px; }
.custom-poster { display: block; object-fit: contain; }
.banner-placeholder { display: grid; height: var(--banner-height); place-items: center; color: #655650; font-size: 14px; }
.banner-controls {
  position: absolute;
  bottom: 7px;
  left: 50%;
  display: flex;
  align-items: center;
  transform: translateX(-50%);
}
.banner-control, .banner-dot { display: grid; width: 28px; height: 27px; padding: 0; place-items: center; border: 0; border-radius: 5px; color: #243244; background: transparent; cursor: pointer; }
.banner-control { font-size: 25px; line-height: 1; }
.banner-toggle { margin-left: 5px; font-size: 13px; font-weight: 700; }
.banner-dot { width: 17px; }
.banner-dot::before { width: 7px; height: 7px; border-radius: 6px; background: #818894; content: ''; }
.banner-dot.current::before { width: 13px; background: #243244; }
.banner-controls button:hover { background: #fff9; }
.banner-controls button:focus-visible, .banner-action a:focus-visible { outline: 2px solid #243244; outline-offset: 2px; }
@media (prefers-reduced-motion: reduce) {
  .home-carousel :deep(.el-carousel__item) { transition-duration: .01ms; }
}
</style>
