<template>
  <section class="page-box shipment-map" aria-labelledby="shipment-map-title">
    <div class="map-header">
      <div>
        <h2 id="shipment-map-title">物流地图</h2>
        <p>按已记录城市展示</p>
      </div>
      <el-button v-if="markers.length" size="small" @click="showWholeMap = !showWholeMap">
        {{ showWholeMap ? '聚焦城市' : '查看全图' }}
      </el-button>
    </div>

    <div class="map-viewport">
      <canvas ref="canvas" :width="WIDTH" :height="HEIGHT" aria-hidden="true"></canvas>
      <button
        v-for="marker in markers"
        :key="marker.city.name"
        type="button"
        class="map-marker"
        :class="{ current: latest?.city.name === marker.city.name, destination: marker.destination, selected: marker === active }"
        :style="markerStyle(marker.city)"
        :aria-label="`${labelFor(marker)} ${marker.city.name}`"
        :title="`${labelFor(marker)} · ${marker.city.name}`"
        :aria-pressed="marker === active"
        @click="selectedCity = marker.city.name"
      >
        <span class="marker-dot" aria-hidden="true"></span>
        <span v-if="marker === active" class="marker-name" aria-hidden="true">{{ marker.city.name }}</span>
      </button>
    </div>

    <div class="map-details" aria-live="polite">
      <div v-if="active" class="selected-location">
        <span class="location-label">{{ labelFor(active) }}</span>
        <strong>{{ active.city.name }}</strong>
        <span v-if="active.time">{{ trackingTime(active.time) }}</span>
      </div>
      <p v-if="!latest">暂未收到可定位的物流节点，具体进度见物流轨迹。</p>
      <p v-else-if="routeCities.length > 1">虚线表示已记录城市的先后顺序。</p>
    </div>
    <div class="map-credit">
      城市级参考位置 ·
      <a href="https://www.naturalearthdata.com/about/terms-of-use/" target="_blank" rel="noopener noreferrer">Natural Earth</a>
    </div>
  </section>
</template>

<script setup lang="ts">
import { computed, ref, watchEffect } from 'vue'
import mapData from '../assets/tracking-map.json'
import { trackingTime, type Shipment, type TrackingEvent } from '../utils/shipmentTracking'

type Point = readonly [number, number]
type City = { name: string; coordinates: Point }
type Marker = { city: City; time?: string; destination?: boolean }

const WIDTH = 960
const HEIGHT = 540
const fullView = { west: 72, south: 17, east: 138, north: 55 }
const cities: City[] = mapData.cities.map(([name, longitude, latitude]) => ({
  name: String(name),
  coordinates: [Number(longitude), Number(latitude)]
}))
const props = defineProps<{ shipment: Shipment; tracking: TrackingEvent[] }>()
const canvas = ref<HTMLCanvasElement>()
const showWholeMap = ref(false)
const selectedCity = ref('')

function cityFor(location?: string): City | undefined {
  const value = location?.trim()
  if (!value) return
  // Prefer a named city in a complete address over a highway or street with a city name.
  const named = cities.map(city => ({ city, position: value.indexOf(city.name + '市') }))
    .filter(match => match.position >= 0)
    .sort((left, right) => left.position - right.position)
  if (named.length) return named[0].city
  return cities.find(city => value.startsWith(city.name)
    && /^(?:$|[\s·-]|转运|中转|物流|分拨|集散|配送|网点|仓|站|中心|机场)/.test(value.slice(city.name.length)))
}

const history = computed(() => {
  const located: Marker[] = []
  for (const event of [...props.tracking].reverse()) {
    const city = cityFor(event.location)
    if (city) located.push({ city, time: event.node_time })
  }
  const currentCity = cityFor(props.shipment.current_location)
  if (currentCity && located[located.length - 1]?.city !== currentCity) located.push({ city: currentCity })
  return located
})

const latest = computed(() => history.value[history.value.length - 1])
const routeCities = computed(() => history.value
  .filter((marker, index, all) => index === 0 || marker.city !== all[index - 1].city)
  .map(marker => marker.city))

const markers = computed(() => {
  const points = new Map(history.value.map(marker => [marker.city.name, marker]))
  const destination = cityFor(props.shipment.address)
  if (destination) {
    points.set(destination.name, { ...points.get(destination.name), city: destination, destination: true })
  }
  return [...points.values()]
})

const active = computed(() => markers.value.find(marker => marker.city.name === selectedCity.value)
  || markers.value.find(marker => marker.city.name === latest.value?.city.name)
  || markers.value[0])

function labelFor(marker: Marker) {
  const isLatest = marker.city.name === latest.value?.city.name
  if (isLatest) return marker.destination ? '最近物流节点 · 收货城市' : '最近物流节点'
  if (marker.destination) return marker.time ? '历史节点 · 收货城市' : '收货城市'
  return '历史物流节点'
}

const view = computed(() => {
  if (showWholeMap.value || !markers.value.length) return fullView
  const longitudes = markers.value.map(marker => marker.city.coordinates[0])
  const latitudes = markers.value.map(marker => marker.city.coordinates[1])
  const lowLon = Math.min(...longitudes)
  const highLon = Math.max(...longitudes)
  const lowLat = Math.min(...latitudes)
  const highLat = Math.max(...latitudes)
  const width = Math.min(66, Math.max(22, (highLon - lowLon) * 1.35, (highLat - lowLat) * 2.15))
  const height = width * HEIGHT / WIDTH
  const west = Math.max(fullView.west, Math.min(fullView.east - width, (lowLon + highLon - width) / 2))
  const south = Math.max(fullView.south, Math.min(fullView.north - height, (lowLat + highLat - height) / 2))
  return { west, south, east: west + width, north: south + height }
})

function project([lon, lat]: Point): Point {
  const { west, south, east, north } = view.value
  return [(lon - west) * WIDTH / (east - west), (north - lat) * HEIGHT / (north - south)]
}

function markerStyle(city: City) {
  const [x, y] = project(city.coordinates)
  return { left: `${x / WIDTH * 100}%`, top: `${y / HEIGHT * 100}%` }
}

watchEffect(() => {
  const ctx = canvas.value?.getContext('2d')
  if (!ctx) return
  ctx.fillStyle = '#eaf4f8'
  ctx.fillRect(0, 0, WIDTH, HEIGHT)

  ctx.fillStyle = '#edf1e5'
  ctx.strokeStyle = '#cbd9cf'
  ctx.lineWidth = 1.2
  for (const outline of mapData.land) {
    ctx.beginPath()
    for (const [index, coordinate] of outline.entries()) {
      const [x, y] = project([coordinate[0], coordinate[1]])
      if (index === 0) ctx.moveTo(x, y)
      else ctx.lineTo(x, y)
    }
    ctx.closePath()
    ctx.fill()
    ctx.stroke()
  }

  ctx.strokeStyle = '#a0b4b5'
  ctx.lineWidth = 1
  ctx.globalAlpha = 0.34
  ctx.beginPath()
  for (let lon = Math.ceil(view.value.west / 5) * 5; lon < view.value.east; lon += 5) {
    const [x] = project([lon, 0])
    ctx.moveTo(x, 0)
    ctx.lineTo(x, HEIGHT)
  }
  for (let lat = Math.ceil(view.value.south / 5) * 5; lat < view.value.north; lat += 5) {
    const [, y] = project([0, lat])
    ctx.moveTo(0, y)
    ctx.lineTo(WIDTH, y)
  }
  ctx.stroke()
  ctx.globalAlpha = 1

  ctx.font = '15px "Microsoft YaHei", sans-serif'
  ctx.fillStyle = '#71817d'
  const pinned = new Set(markers.value.map(marker => marker.city.name))
  for (const city of cities.filter(c => ['北京', '上海', '广州', '成都', '西安', '武汉', '兰州', '昆明', '哈尔滨', '乌鲁木齐', '拉萨'].includes(c.name))) {
    if (pinned.has(city.name)) continue
    const [x, y] = project(city.coordinates)
    ctx.fillRect(x - 1, y - 1, 3, 3)
    ctx.fillText(city.name, x + 7, y + 5)
  }

  if (routeCities.value.length > 1) {
    ctx.strokeStyle = '#b54440'
    ctx.lineWidth = 3
    ctx.setLineDash([8, 6])
    ctx.beginPath()
    routeCities.value.forEach((city, index) => {
      const [x, y] = project(city.coordinates)
      if (index === 0) ctx.moveTo(x, y)
      else ctx.lineTo(x, y)
    })
    ctx.stroke()
    ctx.setLineDash([])
  }
})
</script>

<style scoped>
.shipment-map { min-width: 0; }
.map-header { display: flex; align-items: center; justify-content: space-between; gap: 12px; margin-bottom: 14px; }
.map-header h2 { font-size: 17px; margin: 0 0 4px; }
.map-header p { color: var(--color-text-secondary); margin: 0; font-size: 12px; }
.map-viewport { position: relative; overflow: hidden; border: 1px solid #d8e5e6; border-radius: 10px; background: #eaf4f8; }
canvas { display: block; width: 100%; height: auto; }
.map-marker {
  position: absolute; translate: -50% -50%; display: grid; place-items: center;
  width: 28px; height: 28px; border: 0; padding: 0; background: transparent;
}
.marker-dot { width: 13px; height: 13px; border-radius: 50%; background: #537187; border: 2px solid white; box-shadow: 0 1px 4px #24364a60; }
.destination .marker-dot { background: #0a6b61; }
.current .marker-dot { width: 17px; height: 17px; background: #cf3632; }
.selected { z-index: 1; }
.selected .marker-dot { outline: 4px solid #fff9; }
.map-marker:focus-visible { outline: 2px solid #20384a; border-radius: 50%; }
.marker-name {
  position: absolute; top: 28px; left: 50%; translate: -50% 0;
  white-space: nowrap; padding: 3px 8px; color: #24364a; background: #fff;
  border: 1px solid #d8e5e6; border-radius: 6px; font-size: 12px; font-weight: 600;
}
.map-details { color: var(--color-text-secondary); font-size: 13px; margin-top: 12px; }
.map-details p { margin: 5px 0 0; }
.selected-location { display: flex; flex-wrap: wrap; align-items: center; gap: 6px 10px; }
.selected-location strong { color: var(--color-text-primary); }
.location-label { color: #87332d; background: #fff0ee; padding: 3px 7px; border-radius: 5px; }
.map-credit { color: var(--color-text-secondary); font-size: 11px; margin-top: 10px; line-height: 1.6; }
.map-credit a { text-decoration: underline; }
</style>
