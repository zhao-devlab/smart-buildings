<template>
  <div class="page">
    <div class="grid grid-cols-1 gap-4 xl:grid-cols-[320px_minmax(0,1fr)_330px]">
      <!-- 左列 -->
      <div class="space-y-4">
        <div class="card p-4">
          <div class="panel-title mb-3">环境实时数据</div>
          <div class="grid grid-cols-2 gap-3">
            <div v-for="item in envCards" :key="item.key" class="rounded-lg bg-slate-50 p-3">
              <div class="flex items-center gap-1.5 text-xs text-gray-500">
                <el-icon :color="item.color"><component :is="item.icon" /></el-icon>
                {{ item.label }}
              </div>
              <div class="mt-1.5 text-lg font-bold" :style="{ color: item.color }">
                {{ item.value }}<span class="ml-0.5 text-[11px] font-normal text-gray-400">{{ item.unit }}</span>
              </div>
            </div>
          </div>
        </div>

        <div class="card p-4">
          <div class="panel-title mb-2">安全隐患柱状图</div>
          <Chart :option="hazardOption" height="220px" />
        </div>

        <div class="card p-4">
          <div class="panel-title mb-2">喷淋记录</div>
          <div class="h-[200px] space-y-2 overflow-y-auto pr-1">
            <div
              v-for="item in sprayRecords"
              :key="item.id"
              class="flex items-start justify-between gap-2 border-b border-dashed border-gray-100 pb-2 text-xs"
            >
              <div class="flex-1 leading-5 text-gray-600">
                {{ item.operationReason || item.locationName || '喷淋操作' }}
                <span class="ml-1 rounded bg-blue-50 px-1 text-[10px] text-blue-500">
                  {{ String(item.operationType) === '1' ? '启动' : '关闭' }}
                </span>
              </div>
              <span class="shrink-0 text-gray-400">{{ shortTime(item.operationTime) }}</span>
            </div>
            <el-empty v-if="!sprayRecords.length" description="暂无喷淋记录" :image-size="60" />
          </div>
        </div>
      </div>

      <!-- 中间 -->
      <div class="space-y-4">
        <div class="card overflow-hidden">
          <img :src="hero" class="h-[360px] w-full object-cover" alt="施工现场" />
        </div>

        <div class="card p-4">
          <div class="mb-2 flex items-center justify-between">
            <div class="panel-title">报警列表</div>
            <span class="text-xs text-gray-400">共 {{ summary.alarmUnhandled || 0 }} 条待处理</span>
          </div>
          <el-table :data="alarmList" size="small" height="260" empty-text="暂无报警">
            <el-table-column prop="content" label="报警内容" min-width="260" show-overflow-tooltip />
            <el-table-column label="位置" width="140">
              <template #default="{ row }">{{ row.locationName || row.equipmentName || '--' }}</template>
            </el-table-column>
            <el-table-column label="时间" width="160">
              <template #default="{ row }">{{ fmtTime(row.alertTime) }}</template>
            </el-table-column>
            <el-table-column label="危险等级" width="95" align="center">
              <template #default="{ row }">
                <el-tag size="small" :type="dangerType(row.dangerLevel)" effect="light">
                  {{ row.dangerLevel || (row.source === 'AI识别' ? '中危' : '低危') }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="状态" width="85" align="center">
              <template #default="{ row }">
                <span :class="row.status === '0' || row.status === '1' ? 'text-red-500' : 'text-gray-500'">
                  {{ statusName(row.status) }}
                </span>
              </template>
            </el-table-column>
          </el-table>
        </div>
      </div>

      <!-- 右列 -->
      <div class="space-y-4">
        <div class="card p-4">
          <div class="panel-title mb-3">机械设备</div>
          <div class="space-y-3">
            <div
              v-for="item in deviceStats"
              :key="item.typeId"
              class="flex items-center gap-3 rounded-lg border border-gray-100 p-3"
            >
              <div class="flex h-11 w-11 items-center justify-center rounded-lg text-xl" :style="{ background: typeBg(item.typeId) }">
                {{ typeIcon(item.typeId) }}
              </div>
              <div class="flex-1">
                <div class="text-sm font-medium text-slate-700">{{ item.typeName }}</div>
                <div class="mt-1 flex gap-3 text-[11px] text-gray-400">
                  <span>总数 <b class="text-slate-600">{{ item.total }}</b></span>
                  <span>在线 <b class="text-green-600">{{ item.online }}</b></span>
                  <span>报警 <b class="text-red-500">{{ item.alarm }}</b></span>
                </div>
              </div>
            </div>
          </div>
        </div>

        <div class="card p-4">
          <div class="panel-title mb-2">设备实时运行列表</div>
          <div class="h-[300px] space-y-2 overflow-y-auto pr-1">
            <div
              v-for="item in deviceList"
              :key="item.assetId"
              class="flex items-center justify-between gap-2 border-b border-dashed border-gray-100 pb-2 text-xs"
            >
              <div class="min-w-0 flex-1">
                <div class="truncate text-gray-700">{{ item.assetName }}</div>
                <div class="mt-0.5 text-[10px] text-gray-400">{{ fmtTime(item.offlineDate) }}</div>
              </div>
              <span
                class="shrink-0 rounded px-2 py-0.5"
                :class="String(item.offlineStatus) === '1' ? 'bg-green-50 text-green-600' : 'bg-gray-100 text-gray-400'"
              >
                {{ String(item.offlineStatus) === '1' ? '运行' : '离线' }}
              </span>
            </div>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { getDashboardData, getBuildOverview } from '@/api/dashboard'
import Chart from '@/components/Chart.vue'
import { fmtTime } from '@/utils/format'
import hero from '@/assets/img/home-hero.png'

const env = ref({})
const deviceStats = ref([])
const hazardStats = ref([])
const sprayRecords = ref([])
const alarmList = ref([])
const summary = ref({})
const deviceList = ref([])
let timer = null

const envCards = computed(() => [
  { key: 'temp', label: '温度', value: fmt(env.value.temp), unit: '°C', color: '#3b82f6', icon: 'Sunny' },
  { key: 'humi', label: '湿度', value: fmt(env.value.humi), unit: '%', color: '#8b5cf6', icon: 'Cloudy' },
  { key: 'windspeed', label: '风力', value: fmt(env.value.windspeed), unit: '级', color: '#10b981', icon: 'WindPower' },
  { key: 'noise', label: '噪音', value: fmt(env.value.noise), unit: 'dB', color: '#64748b', icon: 'Bell' },
  { key: 'pm25', label: 'PM2.5', value: fmt(env.value.pm25), unit: 'μg/m³', color: '#ef4444', icon: 'Sunrise' },
  { key: 'pm10', label: 'PM10', value: fmt(env.value.pm10), unit: 'μg/m³', color: '#f59e0b', icon: 'Odometer' }
])

const hazardOption = computed(() => ({
  grid: { left: 8, right: 8, top: 10, bottom: 24, containLabel: true },
  xAxis: {
    type: 'category',
    data: hazardStats.value.map((i) => i.name),
    axisLabel: { fontSize: 10, color: '#94a3b8', interval: 0, rotate: 20 },
    axisLine: { lineStyle: { color: '#e2e8f0' } },
    axisTick: { show: false }
  },
  yAxis: {
    type: 'value',
    splitLine: { lineStyle: { color: '#f1f5f9' } },
    axisLabel: { fontSize: 10, color: '#94a3b8' }
  },
  tooltip: { trigger: 'axis' },
  series: [
    {
      type: 'bar',
      barWidth: 16,
      data: hazardStats.value.map((i, index) => ({
        value: i.value,
        itemStyle: { color: ['#3b82f6', '#ef4444', '#f59e0b', '#10b981', '#8b5cf6', '#06b6d4', '#64748b'][index % 7], borderRadius: [3, 3, 0, 0] }
      }))
    }
  ]
}))

function fmt(value) {
  if (value === null || value === undefined || value === '') return '--'
  const n = Number(value)
  return Number.isNaN(n) ? value : n.toFixed(1)
}

function shortTime(value) {
  if (!value) return '--'
  return String(value).slice(5, 16)
}

function statusName(status) {
  if (status === '0') return '未处理'
  if (status === '2') return '处理中'
  if (status === '3') return '已处理'
  if (status === '1') return '未处理'
  return '--'
}

function dangerType(level) {
  if (level === '高危') return 'danger'
  if (level === '中危') return 'warning'
  return 'info'
}

function typeIcon(typeId) {
  return { 145: '🏗️', 115: '🛗', 147: '🧱', 148: '⛏️' }[typeId] || '📦'
}

function typeBg(typeId) {
  return { 145: '#eff6ff', 115: '#ecfdf5', 147: '#fff7ed', 148: '#f5f3ff' }[typeId] || '#f8fafc'
}

async function load() {
  try {
    const [data, overview] = await Promise.all([getDashboardData(), getBuildOverview()])
    env.value = data.environment || {}
    deviceStats.value = data.deviceStats || []
    hazardStats.value = data.hazardStats || []
    sprayRecords.value = data.sprayRecords || []
    alarmList.value = data.alarmList || []
    summary.value = data.summary || {}
    deviceList.value = (overview?.assets || []).slice(0, 10)
  } catch (e) {
    // ignore
  }
}

onMounted(() => {
  load()
  timer = setInterval(load, 15000)
})
onBeforeUnmount(() => timer && clearInterval(timer))
</script>
