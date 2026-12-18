<template>
  <el-popover v-model:visible="visible" placement="bottom-end" :width="320" trigger="click" @show="refresh">
    <template #reference>
      <button class="relative flex h-9 w-9 items-center justify-center rounded-full text-white/90 transition hover:bg-white/10" title="报警中心">
        <el-icon :size="18"><Bell /></el-icon>
        <span
          v-if="total > 0"
          class="absolute -right-0.5 -top-0.5 min-w-[18px] rounded-full bg-red-500 px-1 text-center text-[10px] font-semibold leading-[18px] text-white"
        >
          {{ total > 99 ? '99+' : total }}
        </span>
      </button>
    </template>

    <div class="space-y-3">
      <div class="flex items-center justify-between">
        <span class="text-sm font-semibold text-slate-700">报警中心</span>
        <span class="text-[11px] text-gray-400">{{ refreshedAt || '--' }} 更新</span>
      </div>

      <div class="grid grid-cols-3 gap-2 text-center">
        <div class="rounded-lg bg-red-50 p-2">
          <div class="text-xl font-bold text-red-500">{{ summary.unhandledAlarm || 0 }}</div>
          <div class="text-[11px] text-gray-500">监测报警</div>
        </div>
        <div class="rounded-lg bg-amber-50 p-2">
          <div class="text-xl font-bold text-amber-500">{{ summary.unhandledWarn || 0 }}</div>
          <div class="text-[11px] text-gray-500">监测预警</div>
        </div>
        <div class="rounded-lg bg-orange-50 p-2">
          <div class="text-xl font-bold text-orange-500">{{ aiUnhandled }}</div>
          <div class="text-[11px] text-gray-500">AI 风险</div>
        </div>
      </div>

      <div class="space-y-1 rounded-lg bg-slate-50 p-2 text-[11px] text-gray-500">
        <div class="flex justify-between"><span>塔机</span><span>{{ summary.tower || 0 }}</span></div>
        <div class="flex justify-between"><span>升降机</span><span>{{ summary.elevator || 0 }}</span></div>
        <div class="flex justify-between"><span>高支模 / 基坑</span><span>{{ summary.hfDfp || 0 }}</span></div>
        <div class="flex justify-between"><span>环境</span><span>{{ summary.environment || 0 }}</span></div>
      </div>

      <div class="flex items-center justify-between">
        <span class="text-xs text-gray-500">新报警提示音</span>
        <el-switch v-model="muted" size="small" inline-prompt active-text="关" inactive-text="开" @change="saveMuted" />
      </div>

      <div class="flex gap-2">
        <el-button class="flex-1" size="small" @click="go('/home/alerts')">监测报警</el-button>
        <el-button class="flex-1" size="small" type="danger" plain @click="go('/home/ai-alert')">AI 报警</el-button>
      </div>
    </div>
  </el-popover>
</template>

<script setup>
import { onBeforeUnmount, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElNotification } from 'element-plus'
import { alertCenterSummary } from '@/api/alert'

const router = useRouter()
const visible = ref(false)
const summary = ref({})
const aiUnhandled = ref(0)
const total = ref(0)
const refreshedAt = ref('')
const muted = ref(localStorage.getItem('alarm_muted') === '1')
let timer = null
let lastTotal = null
let audioContext = null

async function refresh() {
  try {
    const data = await alertCenterSummary()
    const monitor = data?.monitor || {}
    summary.value = monitor
    aiUnhandled.value = Number(data?.aiUnhandled) || 0
    total.value = Number(data?.totalUnhandled) || 0
    refreshedAt.value = new Date().toLocaleTimeString('zh-CN', { hour12: false })

    if (lastTotal !== null && total.value > lastTotal && !muted.value) {
      beep()
      ElNotification({
        title: '有新的安全报警',
        message: `当前未处理报警 ${total.value} 条，请及时处理`,
        type: 'warning',
        position: 'bottom-right',
        duration: 5000
      })
    }
    lastTotal = total.value
  } catch (e) {
    // 后端重启或网络异常时保持上次数据
  }
}

function beep() {
  const Ctx = window.AudioContext || window.webkitAudioContext
  if (!Ctx) return
  if (!audioContext) audioContext = new Ctx()
  audioContext
    .resume()
    .then(() => {
      const oscillator = audioContext.createOscillator()
      const gain = audioContext.createGain()
      oscillator.type = 'sine'
      oscillator.frequency.value = 880
      gain.gain.value = 0.06
      oscillator.connect(gain)
      gain.connect(audioContext.destination)
      oscillator.start()
      oscillator.stop(audioContext.currentTime + 0.22)
    })
    .catch(() => {})
}

function saveMuted() {
  localStorage.setItem('alarm_muted', muted.value ? '1' : '0')
}

function go(path) {
  visible.value = false
  router.push(path)
}

onMounted(() => {
  refresh()
  timer = setInterval(refresh, 20000)
})

onBeforeUnmount(() => {
  if (timer) clearInterval(timer)
  if (audioContext) audioContext.close().catch(() => {})
})
</script>
