<template>
  <div class="page">
    <PageHeader group="施工设备" title="机械设备总览">
      <span class="text-xs text-gray-400">数据更新：{{ updateTime }}</span>
      <el-button size="small" @click="load"><el-icon><Refresh /></el-icon>刷新</el-button>
    </PageHeader>

    <div class="grid grid-cols-[86px_minmax(0,1fr)_360px] gap-4">
      <!-- 左侧类型导航 -->
      <div class="card flex flex-col items-center gap-2 py-4">
        <button
          v-for="item in typeNav"
          :key="item.key"
          class="flex w-[64px] flex-col items-center gap-1 rounded-lg px-1 py-2 text-[11px] transition"
          :class="activeType === item.key ? 'bg-blue-600 text-white shadow' : 'text-gray-500 hover:bg-blue-50 hover:text-blue-600'"
          @click="setType(item.key)"
        >
          <span class="text-xl">{{ item.icon }}</span>
          <span>{{ item.label }}</span>
        </button>
      </div>

      <!-- 施工现场平面图 -->
      <div class="card relative overflow-hidden">
        <img :src="overviewImage" alt="施工现场" class="h-[660px] w-full object-cover" @load="onImageLoad" />
        <div
          v-for="(asset, index) in markers"
          :key="asset.assetId"
          class="group absolute -translate-x-1/2 -translate-y-1/2 cursor-pointer"
          :style="coordinate(asset, index)"
          @click="selected = asset"
        >
          <span
            class="block h-4 w-4 rounded-full border-2 border-white shadow-lg transition group-hover:scale-150"
            :class="[
              String(asset.offlineStatus) === '1' ? 'bg-blue-500' : 'bg-gray-400',
              selected?.assetId === asset.assetId ? 'ring-4 ring-amber-300' : ''
            ]"
          ></span>
          <div class="pointer-events-none absolute left-5 top-1/2 hidden -translate-y-1/2 whitespace-nowrap rounded bg-slate-900/85 px-2 py-1 text-[11px] text-white group-hover:block">
            {{ asset.assetName }}
            <span class="ml-1 text-blue-200">{{ String(asset.offlineStatus) === '1' ? '在线' : '离线' }}</span>
          </div>
        </div>

        <div v-if="selected" class="absolute bottom-4 left-4 rounded-lg bg-white/95 p-3 text-xs shadow-lg">
          <div class="text-sm font-semibold text-slate-700">{{ selected.assetName }}</div>
          <div class="mt-1 text-gray-500">编号：{{ selected.assetCode }} · {{ selected.typeName }}</div>
          <div class="mt-1 text-gray-500">位置：{{ selected.locationName || '--' }}</div>
          <div class="mt-1">
            状态：
            <span :class="String(selected.offlineStatus) === '1' ? 'text-green-600' : 'text-red-500'">
              {{ String(selected.offlineStatus) === '1' ? '在线' : '离线' }}
            </span>
          </div>
          <el-button class="mt-2" size="small" type="primary" plain @click="goAsset(selected)">进入监测</el-button>
        </div>
      </div>

      <!-- 右侧 -->
      <div class="space-y-4">
        <div class="card p-4">
          <div class="panel-title mb-3">今日设备工作情况</div>
          <div class="grid grid-cols-3 gap-2 text-center">
            <div class="rounded-lg bg-blue-50 p-3">
              <div class="text-2xl font-bold text-blue-600">{{ activeStats.online || 0 }}</div>
              <div class="mt-1 text-[11px] text-gray-500">在线设备</div>
            </div>
            <div class="rounded-lg bg-slate-50 p-3">
              <div class="text-2xl font-bold text-slate-600">{{ activeStats.total || 0 }}</div>
              <div class="mt-1 text-[11px] text-gray-500">设备总数</div>
            </div>
            <div class="rounded-lg bg-red-50 p-3">
              <div class="text-2xl font-bold text-red-500">{{ activeStats.alarm || 0 }}</div>
              <div class="mt-1 text-[11px] text-gray-500">告警总数</div>
            </div>
          </div>
          <div class="mt-3 grid grid-cols-2 gap-2 text-xs text-gray-500">
            <div class="rounded bg-slate-50 px-3 py-2">今日作业 <b class="text-slate-700">{{ stats.todayWork || 0 }}</b> 次</div>
            <div class="rounded bg-slate-50 px-3 py-2">喷淋运行 <b class="text-slate-700">{{ stats.sprayOn || 0 }}</b> 台</div>
          </div>
        </div>

        <div class="card p-4">
          <div class="panel-title mb-2">设备实时运行列表</div>
          <div class="h-[430px] space-y-2 overflow-y-auto pr-1">
            <div
              v-for="item in visibleAssets"
              :key="item.assetId"
              class="cursor-pointer rounded-lg border border-gray-100 p-2.5 text-xs transition hover:border-blue-200 hover:bg-blue-50/40"
              @click="selected = item"
            >
              <div class="flex items-center justify-between">
                <span class="font-medium text-slate-700">{{ item.assetName }}</span>
                <span
                  class="rounded px-2 py-0.5 text-[10px]"
                  :class="String(item.offlineStatus) === '1' ? 'bg-green-50 text-green-600' : 'bg-gray-100 text-gray-400'"
                >
                  {{ String(item.offlineStatus) === '1' ? '运行' : '离线' }}
                </span>
              </div>
              <div class="mt-1 flex justify-between text-[10px] text-gray-400">
                <span>{{ item.typeName }}</span>
                <span>{{ fmtTime(item.offlineDate) }}</span>
              </div>
            </div>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import PageHeader from '@/components/PageHeader.vue'
import { getBuildOverview } from '@/api/dashboard'
import { fmtTime } from '@/utils/format'
import overviewImage from '@/assets/img/machine-overview.png'

const router = useRouter()

const typeNav = [
  { key: 'all', label: '总览', icon: '🗺️' },
  { key: 145, label: '塔吊', icon: '🏗️' },
  { key: 115, label: '升降机', icon: '🛗' },
  { key: 148, label: '深基坑', icon: '⛏️' },
  { key: 147, label: '高支模', icon: '🧱' },
  { key: 137, label: '喷淋', icon: '💦' }
]

const activeType = ref('all')
const selected = ref(null)
const assets = ref([])
const stats = ref({})
const statsByType = ref([])
const imageSize = ref({ width: 1920, height: 1080 })
const updateTime = ref('--')

const visibleAssets = computed(() =>
  activeType.value === 'all'
    ? assets.value
    : assets.value.filter((a) => String(a.typeId) === String(activeType.value))
)

const markers = computed(() => visibleAssets.value)

const activeStats = computed(() => {
  if (activeType.value === 'all') {
    const total = assets.value.length
    const online = assets.value.filter((a) => String(a.offlineStatus) === '1').length
    const alarm = statsByType.value.reduce((sum, item) => sum + Number(item.alarm || 0), 0)
    return { total, online, alarm }
  }
  const typeStat = statsByType.value.find((item) => String(item.typeId) === String(activeType.value))
  if (typeStat) {
    return {
      total: Number(typeStat.total || 0),
      online: Number(typeStat.online || 0),
      alarm: Number(typeStat.alarm || 0)
    }
  }
  const list = visibleAssets.value
  return {
    total: list.length,
    online: list.filter((a) => String(a.offlineStatus) === '1').length,
    alarm: 0
  }
})

function onImageLoad(event) {
  const width = Number(event?.target?.naturalWidth)
  const height = Number(event?.target?.naturalHeight)
  if (width > 0 && height > 0) imageSize.value = { width, height }
}

function parseCoordinate(raw) {
  if (!raw) return null
  const text = String(raw).trim()
  const parts = text.split(',')
  if (parts.length !== 2) return null
  if (text.includes('%')) {
    const x = parseFloat(parts[0])
    const y = parseFloat(parts[1])
    if (Number.isFinite(x) && Number.isFinite(y)) {
      return { left: `${Math.min(98, Math.max(2, x))}%`, top: `${Math.min(96, Math.max(3, y))}%` }
    }
    return null
  }
  const x = Number(parts[0])
  const y = Number(parts[1])
  if (!Number.isFinite(x) || !Number.isFinite(y)) return null
  return {
    left: `${Math.min(98, Math.max(2, (x / imageSize.value.width) * 100))}%`,
    top: `${Math.min(96, Math.max(3, (y / imageSize.value.height) * 100))}%`
  }
}

function coordinate(asset, index) {
  return parseCoordinate(asset.planeCoordinatePc)
    || parseCoordinate(asset.planeCoordinate)
    || fallbackCoordinate(asset, index)
}

function fallbackCoordinate(asset, index) {
  const slots = {
    145: [[24, 34], [44, 28], [64, 38], [34, 52]],
    115: [[26, 62], [52, 58], [72, 64]],
    147: [[32, 24], [56, 22], [76, 30]],
    148: [[38, 72], [62, 70], [78, 76]],
    137: [[22, 44], [68, 48]]
  }
  const list = slots[Number(asset.typeId)] || [[30, 50], [50, 45], [70, 55]]
  const [x, y] = list[index % list.length]
  return { left: `${x}%`, top: `${y}%` }
}

function setType(key) {
  activeType.value = key
  const list = key === 'all'
    ? assets.value
    : assets.value.filter((a) => String(a.typeId) === String(key))
  selected.value = list[0] || null
}

function goAsset(asset) {
  if (!asset) return
  const routes = {
    145: '/home/tower',
    115: '/home/elevator',
    147: '/home/high-formwork',
    148: '/home/deep-foundation',
    137: '/home/spray-record'
  }
  const path = routes[Number(asset.typeId)]
  if (path) router.push(path)
}

async function load() {
  try {
    const data = await getBuildOverview()
    assets.value = data.assets || []
    stats.value = data.stats || {}
    statsByType.value = data.statsByType || []
    updateTime.value = new Date().toLocaleTimeString()
    const current = visibleAssets.value.find((item) => item.assetId === selected.value?.assetId)
    selected.value = current || visibleAssets.value[0] || null
  } catch (e) {
    // ignore
  }
}

let timer = null
onMounted(() => {
  load()
  timer = setInterval(load, 30000)
})
onBeforeUnmount(() => timer && clearInterval(timer))
</script>
