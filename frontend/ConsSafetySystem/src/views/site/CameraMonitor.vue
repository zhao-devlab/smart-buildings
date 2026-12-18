<template>
  <div class="page">
    <PageHeader group="施工场地" title="现场监控">
      <span v-if="aiOnline" class="mr-2 hidden items-center gap-1 text-xs text-gray-400 sm:flex">
        <i class="h-1.5 w-1.5 animate-pulse rounded-full bg-green-400"></i>
        AI 自动巡检中 · 每 5 秒采样
      </span>
      <span v-else class="mr-2 hidden items-center gap-1 text-xs text-amber-500 sm:flex">
        <i class="h-1.5 w-1.5 rounded-full bg-amber-400"></i>
        AI 服务未连接，检测框暂停
      </span>
      <el-button size="small" :loading="probing" @click="probeStatus">探测流状态</el-button>
      <el-button size="small" @click="load"><el-icon><Refresh /></el-icon>刷新</el-button>
    </PageHeader>

    <div class="card mb-3 flex flex-wrap items-center gap-3 p-3">
      <el-radio-group v-model="viewMode" size="small">
        <el-radio-button :value="1">单画面</el-radio-button>
        <el-radio-button :value="4">四画面</el-radio-button>
        <el-radio-button :value="9">九画面</el-radio-button>
      </el-radio-group>
      <el-button size="small" @click="toggleMute">{{ muted ? '取消静音' : '静音' }}</el-button>
      <span class="text-xs text-gray-500">在线 {{ onlineCount }} / 共 {{ cameras.length }} 路</span>
      <span class="ml-auto text-xs text-gray-400">单画面模式下点击左侧摄像头切换</span>
    </div>

    <div class="grid grid-cols-[280px_minmax(0,1fr)] gap-4">
      <div class="card p-4">
        <div class="panel-title mb-3">摄像头列表</div>
        <div class="space-y-2">
          <div
            v-for="(item, index) in cameras"
            :key="item.id"
            class="cursor-pointer rounded-lg border p-3 transition"
            :class="active === index ? 'border-blue-300 bg-blue-50/60' : 'border-gray-100 hover:bg-slate-50'"
            @click="active = index"
          >
            <div class="flex items-center justify-between text-sm text-slate-700">
              <span>{{ item.assetName }}</span>
              <span
                class="rounded px-2 py-0.5 text-[10px]"
                :class="String(item.status) === '1' ? 'bg-green-50 text-green-600' : 'bg-red-50 text-red-500'"
              >
                {{ String(item.status) === '1' ? '在线' : '离线' }}
              </span>
            </div>
            <div class="mt-1 flex items-center justify-between text-[11px] text-gray-400">
              <span>{{ item.locationName || '--' }} · {{ item.assetCode }}</span>
              <span v-if="aiResults[index]" class="text-red-500">AI 识别中</span>
            </div>
          </div>
        </div>
      </div>

      <div class="grid gap-4" :class="gridClass">
        <div
          v-for="(item, index) in cameras"
          v-show="viewMode !== 1 || index === active"
          :key="item.id"
          class="card overflow-hidden"
          :class="hasRisk(index) ? 'ring-2 ring-red-500' : active === index ? 'ring-2 ring-blue-500' : ''"
        >
          <div class="flex items-center justify-between bg-slate-800 px-3 py-2 text-xs text-white">
            <span>{{ item.assetName }}</span>
            <div class="flex items-center gap-2">
              <span v-if="aiResults[index]" class="rounded bg-red-500 px-1.5 py-0.5 text-[10px] text-white">AI</span>
              <button class="rounded bg-white/15 px-1.5 py-0.5 text-[10px] text-white/80 hover:bg-white/25" @click.stop="snapshot(index)">
                抓拍
              </button>
              <el-icon class="cursor-pointer" @click="toggleFull(index)"><FullScreen /></el-icon>
            </div>
          </div>
          <div class="relative bg-slate-900" :class="fullIndex === index ? 'fixed inset-0 z-50' : 'aspect-video'">
            <video
              :ref="(el) => setVideo(el, index)"
              :data-index="index"
              class="h-full w-full"
              :class="fullIndex === index ? 'h-screen object-contain' : 'object-cover'"
              muted
              autoplay
              playsinline
              controls
            ></video>
            <img
              v-if="!playing[index]"
              :src="feedImage(index)"
              class="absolute inset-0 h-full w-full object-cover opacity-90"
              :class="{ 'h-screen': fullIndex === index }"
              alt="监控画面"
            />

            <template v-if="aiResults[index]">
              <div class="ai-scan-line pointer-events-none absolute inset-x-0 h-0.5 bg-red-400/70"></div>
              <template v-for="(det, di) in aiResults[index] || []" :key="'d-' + di">
                <div
                  v-for="(box, bi) in det.boxes"
                  :key="'b-' + di + '-' + bi"
                  class="pointer-events-none absolute border-2 border-red-500"
                  :style="aiBoxStyle(index, box)"
                >
                  <span class="absolute -top-5 left-0 whitespace-nowrap bg-red-500 px-1 text-[10px] leading-4 text-white">
                    {{ det.detection_name }} {{ Math.round((box.confidence || 0) * 100) }}%
                  </span>
                </div>
              </template>
            </template>

            <div class="absolute left-3 top-3 flex items-center gap-1 rounded bg-black/50 px-2 py-1 text-[11px] text-white">
              <span
                class="h-1.5 w-1.5 rounded-full"
                :class="playing[index] ? 'animate-pulse bg-green-400' : 'bg-red-500'"
              ></span>
              {{ playing[index] ? (usingDemo[index] ? '模拟视频 · 演示' : 'LIVE · 在线') : '等待画面' }}
            </div>
            <div class="absolute bottom-3 left-3 rounded bg-black/45 px-2 py-1 text-[11px] text-white">
              {{ item.locationName || '' }} · {{ item.assetCode }}
            </div>

            <div
              v-if="aiResults[index]"
              class="absolute bottom-3 right-3 rounded bg-black/60 px-2 py-1 text-[10px] text-white"
            >
              <span class="text-red-300">AI 自动识别</span>
              · {{ aiLastScan[index] || '--' }}
              · 新增 {{ aiAlerts[index] || 0 }}
              <span v-if="hasRisk(index)" class="ml-1 text-red-400">风险 {{ aiValidCount(index) }}</span>
            </div>

            <div
              v-if="String(item.status) === '0' && !playing[index]"
              class="absolute inset-0 flex items-center justify-center bg-black/60 text-sm text-white"
            >
              摄像头离线
            </div>
            <el-icon
              v-if="fullIndex === index"
              class="absolute right-4 top-4 cursor-pointer text-2xl text-white"
              @click="fullIndex = -1"
            >
              <Close />
            </el-icon>
          </div>
        </div>
        <div
          v-for="n in viewMode === 9 ? Math.max(0, 9 - cameras.length) : 0"
          :key="'empty-' + n"
          class="card flex aspect-video items-center justify-center overflow-hidden bg-slate-100 text-xs text-gray-400"
        >
          暂无摄像头
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import Hls from 'hls.js'
import PageHeader from '@/components/PageHeader.vue'
import { cameraAiResults, cameraList, refreshCameraStatus } from '@/api/alert'
import { aiHealth } from '@/api/ai'
import hero from '@/assets/img/home-hero.png'
import overview from '@/assets/img/machine-overview.png'
import tower from '@/assets/img/tower.png'
import hf from '@/assets/img/high-formwork.png'

const cameras = ref([])
const active = ref(0)
const fullIndex = ref(-1)
const feeds = [hero, overview, tower, hf]
const demoVideo = `${import.meta.env.BASE_URL}videos/monitor-demo.mp4`
const viewMode = ref(4)
const muted = ref(true)
const gridClass = computed(() => (viewMode.value === 1 ? 'grid-cols-1' : viewMode.value === 9 ? 'grid-cols-3' : 'grid-cols-2'))
const onlineCount = computed(() => cameras.value.filter((item) => String(item.status) === '1').length)

const videoEls = []
const players = new Map()
const retryTimers = new Map()
const playing = ref({})
const usingDemo = ref({})
const probing = ref(false)
const aiOnline = ref(true)
const visible = {}
let observer = null
let statusTimer = null
let aiTimer = null
let aiHealthTimer = null

/** 后端视频巡检返回的最新结果，按摄像头下标存储 */
const aiResults = ref({})
const aiFrameSize = ref({})
const aiLastScan = ref({})
const aiAlerts = ref({})

function feedImage(index) {
  return feeds[index % feeds.length]
}

function hasRisk(index) {
  return (aiResults.value[index] || []).some((item) => Number(item.valid_count) > 0)
}

function aiValidCount(index) {
  return (aiResults.value[index] || []).reduce((sum, item) => sum + (Number(item.valid_count) || 0), 0)
}

function aiBoxStyle(index, box) {
  const size = aiFrameSize.value[index]
  if (!size || !size.width || !size.height) {
    return { display: 'none' }
  }
  return {
    left: `${(Number(box.x1) / size.width) * 100}%`,
    top: `${(Number(box.y1) / size.height) * 100}%`,
    width: `${((Number(box.x2) - Number(box.x1)) / size.width) * 100}%`,
    height: `${((Number(box.y2) - Number(box.y1)) / size.height) * 100}%`
  }
}

async function toggleFull(index) {
  const next = fullIndex.value === index ? -1 : index
  fullIndex.value = next
  if (next === index) {
    await nextTick()
    startPlayback(index)
  }
}

function setVideo(el, index) {
  if (!el) return
  videoEls[index] = el
  el.muted = muted.value
  if (observer) {
    observer.observe(el)
  }
}

function toggleMute() {
  muted.value = !muted.value
  videoEls.forEach((el) => {
    if (el) el.muted = muted.value
  })
}

function snapshot(index) {
  const el = videoEls[index]
  const cam = cameras.value[index]
  if (!el || !el.videoWidth) {
    ElMessage.warning('画面尚未就绪，请稍后再试')
    return
  }
  try {
    const canvas = document.createElement('canvas')
    canvas.width = el.videoWidth
    canvas.height = el.videoHeight
    canvas.getContext('2d').drawImage(el, 0, 0, canvas.width, canvas.height)
    canvas.toBlob((blob) => {
      if (!blob) return
      const url = URL.createObjectURL(blob)
      const link = document.createElement('a')
      link.href = url
      link.download = `${cam?.assetCode || 'camera'}-${new Date().toISOString().replace(/[:.]/g, '-')}.jpg`
      link.click()
      URL.revokeObjectURL(url)
      ElMessage.success('抓拍已保存')
    }, 'image/jpeg', 0.9)
  } catch (e) {
    ElMessage.error('抓拍失败')
  }
}

function destroyPlayer(index) {
  const hls = players.get(index)
  if (hls) {
    try {
      hls.destroy()
    } catch (e) {
      // ignore
    }
    players.delete(index)
  }
  const timer = retryTimers.get(index)
  if (timer) {
    clearTimeout(timer)
    retryTimers.delete(index)
  }
  const el = videoEls[index]
  if (el) {
    el.pause()
  }
  playing.value[index] = false
  usingDemo.value[index] = false
}

function playDemo(index, el) {
  const video = videoEls[index] || el
  if (!video) return
  video.loop = true
  video.muted = muted.value
  if (!video.src || !video.src.includes('monitor-demo.mp4')) {
    video.src = demoVideo
    video.addEventListener(
      'loadedmetadata',
      () => {
        video.currentTime = Math.min((index * 1.7) % 8, Math.max(0, (video.duration || 8) - 1))
      },
      { once: true }
    )
  }
  video
    .play()
    .then(() => {
      playing.value[index] = true
      usingDemo.value[index] = true
    })
    .catch(() => {
      playing.value[index] = false
    })
}

function isFlvUrl(url) {
  return /\.flv(\?|$)/i.test(String(url || ''))
}

function playFlv(index, el, url) {
  const flvjs = window.flvjs
  if (!flvjs || !flvjs.isSupported()) return false
  try {
    const player = flvjs.createPlayer(
      { type: 'flv', url, isLive: true, hasAudio: false },
      { enableStashBuffer: false, stashInitialSize: 128, lazyLoad: false }
    )
    player.attachMediaElement(el)
    player.on(flvjs.Events.ERROR, () => {
      destroyPlayer(index)
      playDemo(index, el)
    })
    player.load()
    player.play()
    players.set(index, player)
    playing.value[index] = true
    usingDemo.value[index] = false
    return true
  } catch (e) {
    return false
  }
}

function startPlayback(index, attempt = 0) {
  const el = videoEls[index]
  const cam = cameras.value[index]
  if (!el || !cam) return
  destroyPlayer(index)

  if (cam.streamUrl && String(cam.status) === '1') {
    if (isFlvUrl(cam.streamUrl) && playFlv(index, el, cam.streamUrl)) {
      return
    }
    if (Hls.isSupported()) {
      const hls = new Hls({ lowLatencyMode: true, maxBufferLength: 10 })
      hls.loadSource(cam.streamUrl)
      hls.attachMedia(el)
      hls.on(Hls.Events.MANIFEST_PARSED, () => {
        el.muted = muted.value
        el.play().catch(() => {})
        playing.value[index] = true
        usingDemo.value[index] = false
      })
      hls.on(Hls.Events.ERROR, (_, data) => {
        if (!data.fatal) return
        playing.value[index] = false
        try {
          hls.destroy()
        } catch (e) {
          // ignore
        }
        players.delete(index)
        if (attempt < 2) {
          retryTimers.set(index, setTimeout(() => startPlayback(index, attempt + 1), 5000))
        } else {
          playDemo(index, el)
        }
      })
      players.set(index, hls)
      return
    }
    if (el.canPlayType('application/vnd.apple.mpegurl')) {
      el.src = cam.streamUrl
      el.addEventListener(
        'loadedmetadata',
        () => {
          el.muted = muted.value
          el.play().catch(() => {})
          playing.value[index] = true
          usingDemo.value[index] = false
        },
        { once: true }
      )
      return
    }
  }
  // 未推流或设备离线：用本地模拟视频保持“实时监控”效果
  playDemo(index, el)
}

function stopAll() {
  ;[...players.keys()].forEach(destroyPlayer)
  retryTimers.forEach((timer) => clearTimeout(timer))
  retryTimers.clear()
  playing.value = {}
  usingDemo.value = {}
}

/** 轮询后端自动巡检结果，映射到当前摄像头列表 */
async function refreshAi() {
  try {
    const data = await cameraAiResults()
    const byCamera = data || {}
    const results = {}
    const sizes = {}
    const lastScan = {}
    const alerts = {}
    cameras.value.forEach((cam, index) => {
      const item = byCamera[cam.id] ?? byCamera[String(cam.id)]
      if (!item) return
      results[index] = item.detections || []
      sizes[index] = { width: item.width || 0, height: item.height || 0 }
      lastScan[index] = item.scanTime || ''
      alerts[index] = item.alertsCreated || 0
    })
    aiResults.value = results
    aiFrameSize.value = sizes
    aiLastScan.value = lastScan
    aiAlerts.value = alerts
  } catch (e) {
    aiOnline.value = false
  }
}

async function load() {
  try {
    const data = await cameraList({ page: 1, limit: 100 })
    cameras.value = (data.records || []).filter((cam) => String(cam.isEnable ?? '1') === '1')
    if (active.value >= cameras.value.length) active.value = 0
    await nextTick()
    stopAll()
    videoEls.forEach((el, index) => {
      if (!el || !observer) return
      // 重新观察，避免刷新后 IntersectionObserver 不再触发导致不播放
      observer.unobserve(el)
      observer.observe(el)
      if (visible[index]) startPlayback(index)
    })
    await refreshAi()
  } catch (e) {
    // ignore
  }
}

/** 轮询摄像头状态；只有状态/流地址变化时才重建播放器 */
async function refreshStatus() {
  try {
    const data = await cameraList({ page: 1, limit: 100 })
    const next = (data.records || []).filter((cam) => String(cam.isEnable ?? '1') === '1')
    const changed =
      next.length !== cameras.value.length ||
      next.some((cam, index) => {
        const old = cameras.value[index]
        return !old || old.status !== cam.status || old.streamUrl !== cam.streamUrl
      })
    cameras.value = next
    if (active.value >= cameras.value.length) active.value = 0
    if (changed) {
      await nextTick()
      stopAll()
      Object.keys(visible).forEach((key) => {
        if (visible[key]) startPlayback(Number(key))
      })
    }
    await refreshAi()
  } catch (e) {
    // ignore
  }
}

async function checkAi() {
  try {
    const data = await aiHealth()
    aiOnline.value = String(data?.status || '') === 'ok'
  } catch (e) {
    aiOnline.value = false
  }
}

async function probeStatus() {
  probing.value = true
  try {
    await refreshCameraStatus()
    await refreshStatus()
  } catch (e) {
    // ignore
  } finally {
    probing.value = false
  }
}

onMounted(() => {
  observer = new IntersectionObserver(
    (entries) => {
      entries.forEach((entry) => {
        const index = Number(entry.target.dataset.index)
        if (entry.isIntersecting) {
          visible[index] = true
          startPlayback(index)
        } else {
          visible[index] = false
          destroyPlayer(index)
        }
      })
    },
    { threshold: 0.25 }
  )
  load()
  checkAi()
  statusTimer = setInterval(refreshStatus, 30000)
  aiTimer = setInterval(refreshAi, 3000)
  aiHealthTimer = setInterval(checkAi, 30000)
})

onBeforeUnmount(() => {
  if (statusTimer) clearInterval(statusTimer)
  if (aiTimer) clearInterval(aiTimer)
  if (aiHealthTimer) clearInterval(aiHealthTimer)
  if (observer) observer.disconnect()
  stopAll()
})
</script>

<style scoped>
@keyframes ai-scan {
  0% {
    top: 0;
    opacity: 0.2;
  }
  50% {
    opacity: 0.9;
  }
  100% {
    top: calc(100% - 2px);
    opacity: 0.2;
  }
}
.ai-scan-line {
  animation: ai-scan 2.4s linear infinite;
}
</style>
