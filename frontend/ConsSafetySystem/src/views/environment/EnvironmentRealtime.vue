<template>
  <div class="page">
    <PageHeader group="施工环境" title="环境实时监测">
      <span class="text-xs text-gray-400">数据更新时间：{{ info.updateTime || '--' }}</span>
      <el-button size="small" @click="load"><el-icon><Refresh /></el-icon>刷新</el-button>
    </PageHeader>

    <div class="grid grid-cols-1 gap-4 xl:grid-cols-3">
      <!-- 左列 -->
      <div class="space-y-4">
        <div class="card p-4">
          <div class="panel-title mb-2">24小时空气质量数据</div>
          <Chart :option="air24Option" height="220px" />
        </div>

        <div class="card p-4">
          <div class="panel-title mb-2">噪声（单位：分贝）</div>
          <Chart :option="noiseOption" height="220px" />
        </div>

        <div class="card p-4">
          <div class="panel-title mb-2">近一周温度</div>
          <Chart :option="tempWeekOption" height="220px" />
        </div>
      </div>

      <!-- 中列 -->
      <div class="space-y-4">
        <div class="card p-4">
          <div class="panel-title mb-3">实时数据</div>
          <div class="grid grid-cols-2 gap-3">
            <div v-for="item in realTimeCards" :key="item.code" class="flex items-center gap-3 rounded-lg border border-gray-100 p-3">
              <div class="flex h-10 w-10 items-center justify-center rounded-lg" :style="{ background: item.bg }">
                <el-icon :size="20" :color="item.color"><component :is="item.icon" /></el-icon>
              </div>
              <div class="min-w-0">
                <div class="text-xs text-gray-400">{{ item.name }}</div>
                <div class="truncate text-xl font-bold" :style="{ color: item.color }">
                  {{ item.value }}<span class="ml-0.5 text-[11px] font-normal text-gray-400">{{ item.unit }}</span>
                </div>
              </div>
            </div>
          </div>
        </div>

        <div class="card p-4">
          <div class="panel-title mb-2">空气质量</div>
          <div class="grid grid-cols-3 gap-2">
            <Chart v-for="g in gauges" :key="g.code" :option="gaugeOption(g)" height="170px" />
          </div>
        </div>

        <div class="card p-4">
          <div class="panel-title mb-2">近7天空气质量</div>
          <Chart :option="airWeekOption" height="220px" />
        </div>
      </div>

      <!-- 右列 -->
      <div class="space-y-4">
        <div class="card p-4">
          <div class="panel-title mb-2">历史空气质量分析</div>
          <Chart :option="distributionOption" height="250px" />
        </div>

        <div class="card p-4">
          <div class="panel-title mb-2">喷淋启停记录</div>
          <div class="h-[300px] space-y-2 overflow-y-auto pr-1">
            <div
              v-for="item in sprayRecords"
              :key="item.id"
              class="flex items-center justify-between gap-2 border-b border-dashed border-gray-100 pb-2 text-xs"
            >
              <div class="flex-1">
                <div class="text-gray-700">{{ item.assetName || '环境监测传感器#12' }}</div>
                <div class="mt-0.5 text-[10px] text-gray-400">{{ item.operationReason }}</div>
              </div>
              <div class="flex flex-col items-end gap-1">
                <span
                  class="rounded px-2 py-0.5 text-[10px]"
                  :class="String(item.operationType) === '1' ? 'bg-red-50 text-red-500' : 'bg-green-50 text-green-600'"
                >
                  {{ String(item.operationType) === '1' ? '启动' : '关闭' }}
                </span>
                <span class="text-[10px] text-gray-400">{{ fmtTime(item.operationTime) }}</span>
              </div>
            </div>
            <el-empty v-if="!sprayRecords.length" description="暂无记录" :image-size="60" />
          </div>
        </div>

        <div class="card p-4">
          <div class="panel-title mb-2">今日概况</div>
          <div class="grid grid-cols-3 gap-2 text-center">
            <div class="rounded-lg bg-slate-50 p-3">
              <div class="text-xs text-gray-400">PM2.5 峰值</div>
              <div class="mt-1 text-xl font-bold text-red-500">{{ fmtNum(stats.pm25Max, 1) }}</div>
            </div>
            <div class="rounded-lg bg-slate-50 p-3">
              <div class="text-xs text-gray-400">噪音峰值</div>
              <div class="mt-1 text-xl font-bold text-amber-500">{{ fmtNum(stats.noiseMax, 1) }}</div>
            </div>
            <div class="rounded-lg bg-slate-50 p-3">
              <div class="text-xs text-gray-400">喷淋次数</div>
              <div class="mt-1 text-xl font-bold text-blue-600">{{ stats.sprayCount || 0 }}</div>
            </div>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import PageHeader from '@/components/PageHeader.vue'
import Chart from '@/components/Chart.vue'
import { getEnvironmentInfo } from '@/api/environment'
import { fmtNum, fmtTime } from '@/utils/format'

const info = ref({})
const realTime = ref([])
const series24 = ref({})
const tempSeries = ref([])
const airDaily = ref([])
const distribution = ref([])
const sprayRecords = ref([])
const stats = ref({})
let timer = null

const valueOf = (code) => realTime.value.find((i) => String(i.code).toLowerCase() === code)?.value

const realTimeCards = computed(() => [
  { code: 'temp', name: '温度', value: fmtNum(valueOf('temp'), 1), unit: '℃', color: '#3b82f6', bg: '#eff6ff', icon: 'Sunny' },
  { code: 'humi', name: '湿度', value: fmtNum(valueOf('humi'), 1), unit: '%RH', color: '#6366f1', bg: '#eef2ff', icon: 'Cloudy' },
  { code: 'windspeed', name: '风速', value: fmtNum(valueOf('windspeed'), 1), unit: 'm/s', color: '#f59e0b', bg: '#fffbeb', icon: 'WindPower' },
  { code: 'noise', name: '噪声', value: fmtNum(valueOf('noise'), 1), unit: 'dB', color: '#0891b2', bg: '#ecfeff', icon: 'Bell' },
  { code: 'winddir', name: '风向', value: fmtNum(valueOf('winddir'), 0), unit: '°', color: '#10b981', bg: '#ecfdf5', icon: 'Compass' },
  { code: 'airpres', name: '气压', value: fmtNum(valueOf('airpres'), 0), unit: 'hPa', color: '#8b5cf6', bg: '#f5f3ff', icon: 'Odometer' }
])

const gauges = computed(() => [
  { code: 'tsp', name: 'TSP', value: Number(valueOf('tsp') || 0), max: 500, unit: 'μg/m³' },
  { code: 'pm10', name: 'PM10', value: Number(valueOf('pm10') || 0), max: 250, unit: 'μg/m³' },
  { code: 'pm25', name: 'PM2.5', value: Number(valueOf('pm25') || 0), max: 150, unit: 'μg/m³' }
])

function seriesOf(code) {
  return series24.value[code] || []
}

function lineOption(list, name, color, area) {
  return {
    grid: { left: 10, right: 16, top: 30, bottom: 24, containLabel: true },
    tooltip: { trigger: 'axis' },
    legend: { top: 0, right: 0, textStyle: { fontSize: 10, color: '#94a3b8' }, data: [name] },
    xAxis: {
      type: 'category',
      data: list.map((i) => i.time),
      boundaryGap: false,
      axisLabel: { fontSize: 10, color: '#94a3b8' },
      axisLine: { lineStyle: { color: '#e2e8f0' } }
    },
    yAxis: {
      type: 'value',
      axisLabel: { fontSize: 10, color: '#94a3b8' },
      splitLine: { lineStyle: { color: '#f1f5f9' } }
    },
    series: [
      {
        name,
        type: 'line',
        smooth: true,
        symbol: 'none',
        data: list.map((i) => i.value),
        lineStyle: { width: 2, color },
        itemStyle: { color },
        areaStyle: area ? { opacity: 0.15 } : undefined
      }
    ]
  }
}

const air24Option = computed(() => {
  const pm25 = seriesOf('pm25')
  const pm10 = seriesOf('pm10')
  return {
    grid: { left: 10, right: 16, top: 30, bottom: 24, containLabel: true },
    tooltip: { trigger: 'axis' },
    legend: { top: 0, right: 0, textStyle: { fontSize: 10, color: '#64748b' }, data: ['PM2.5', 'PM10'] },
    xAxis: {
      type: 'category',
      data: pm25.map((i) => i.time),
      boundaryGap: false,
      axisLabel: { fontSize: 10, color: '#94a3b8' },
      axisLine: { lineStyle: { color: '#e2e8f0' } }
    },
    yAxis: {
      type: 'value',
      name: 'μg/m³',
      nameTextStyle: { fontSize: 10, color: '#94a3b8' },
      axisLabel: { fontSize: 10, color: '#94a3b8' },
      splitLine: { lineStyle: { color: '#f1f5f9' } }
    },
    series: [
      { name: 'PM2.5', type: 'line', smooth: true, symbol: 'none', data: pm25.map((i) => i.value), lineStyle: { color: '#16a34a', width: 2 }, itemStyle: { color: '#16a34a' } },
      { name: 'PM10', type: 'line', smooth: true, symbol: 'none', data: pm10.map((i) => i.value), lineStyle: { color: '#2563eb', width: 2 }, itemStyle: { color: '#2563eb' } }
    ]
  }
})

const noiseOption = computed(() => lineOption(seriesOf('noise'), '噪声', '#0ea5e9', false))
const tempWeekOption = computed(() => ({
  grid: { left: 10, right: 16, top: 30, bottom: 24, containLabel: true },
  tooltip: { trigger: 'axis' },
  legend: { top: 0, right: 0, textStyle: { fontSize: 10, color: '#64748b' }, data: ['最高气温', '最低气温'] },
  xAxis: { type: 'category', data: tempSeries.value.map((i) => i.time), axisLabel: { fontSize: 10, color: '#94a3b8' }, axisLine: { lineStyle: { color: '#e2e8f0' } } },
  yAxis: { type: 'value', name: '℃', nameTextStyle: { fontSize: 10, color: '#94a3b8' }, axisLabel: { fontSize: 10, color: '#94a3b8' }, splitLine: { lineStyle: { color: '#f1f5f9' } } },
  series: [
    { name: '最高气温', type: 'line', smooth: true, symbol: 'circle', symbolSize: 4, data: tempSeries.value.map((i) => i.max), lineStyle: { color: '#f59e0b', width: 2 }, itemStyle: { color: '#f59e0b' } },
    { name: '最低气温', type: 'line', smooth: true, symbol: 'circle', symbolSize: 4, data: tempSeries.value.map((i) => i.min), lineStyle: { color: '#3b82f6', width: 2 }, itemStyle: { color: '#3b82f6' } }
  ]
}))

const distributionOption = computed(() => ({
  tooltip: { trigger: 'item' },
  legend: { bottom: 0, icon: 'circle', itemWidth: 8, itemHeight: 8, textStyle: { fontSize: 10, color: '#64748b' } },
  color: ['#22c55e', '#3b82f6', '#f59e0b', '#f97316', '#ef4444'],
  series: [
    {
      type: 'pie',
      radius: ['45%', '68%'],
      center: ['50%', '44%'],
      avoidLabelOverlap: true,
      itemStyle: { borderColor: '#fff', borderWidth: 2 },
      label: { show: false },
      data: distribution.value.filter((i) => i.value > 0)
    }
  ]
}))

const airWeekOption = computed(() => ({
  grid: { left: 10, right: 16, top: 24, bottom: 28, containLabel: true },
  tooltip: { trigger: 'axis' },
  xAxis: { type: 'category', data: airDaily.value.map((i) => i.time), axisLabel: { fontSize: 10, color: '#94a3b8' }, axisLine: { lineStyle: { color: '#e2e8f0' } } },
  yAxis: { type: 'value', axisLabel: { fontSize: 10, color: '#94a3b8' }, splitLine: { lineStyle: { color: '#f1f5f9' } } },
  series: [
    {
      type: 'bar',
      barWidth: 22,
      data: airDaily.value.map((i) => ({
        value: i.value,
        itemStyle: {
          color: { 优: '#22c55e', 良: '#3b82f6', 轻度污染: '#f59e0b', 中度污染: '#f97316', 重度污染: '#ef4444' }[i.level] || '#94a3b8',
          borderRadius: [3, 3, 0, 0]
        }
      }))
    }
  ]
}))

function gaugeOption(g) {
  return {
    series: [
      {
        type: 'gauge',
        min: 0,
        max: g.max,
        radius: '90%',
        center: ['50%', '60%'],
        progress: { show: true, width: 8, itemStyle: { color: 'auto' } },
        axisLine: { lineStyle: { width: 8, color: [[0.5, '#22c55e'], [0.75, '#f59e0b'], [1, '#ef4444']] } },
        pointer: { width: 4, length: '55%', itemStyle: { color: '#334155' } },
        axisTick: { show: false },
        splitLine: { show: false },
        axisLabel: { show: false },
        detail: {
          valueAnimation: true,
          fontSize: 14,
          fontWeight: 'bold',
          offsetCenter: [0, '72%'],
          formatter: (v) => `${Number(v).toFixed(1)}`,
          color: '#334155'
        },
        title: { offsetCenter: [0, '95%'], fontSize: 10, color: '#94a3b8' },
        data: [{ value: g.value, name: g.name }]
      }
    ]
  }
}

async function load() {
  try {
    const data = await getEnvironmentInfo()
    info.value = data || {}
    realTime.value = data.realTime || []
    series24.value = data.series24 || {}
    tempSeries.value = data.tempSeries || []
    airDaily.value = data.airDaily || []
    distribution.value = data.distribution || []
    sprayRecords.value = data.sprayRecords || []
    stats.value = data.stats || {}
  } catch (e) {
    // ignore
  }
}

onMounted(() => {
  load()
  timer = setInterval(load, 30000)
})
onBeforeUnmount(() => timer && clearInterval(timer))
</script>
