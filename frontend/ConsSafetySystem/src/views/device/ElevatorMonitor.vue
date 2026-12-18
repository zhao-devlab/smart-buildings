<template>
  <div class="page">
    <PageHeader group="施工设备" title="升降机监测分析" />

    <div class="grid grid-cols-1 gap-4 xl:grid-cols-[300px_minmax(0,1fr)_300px]">
      <!-- 左列 -->
      <div class="space-y-4">
        <div class="card p-4">
          <div class="panel-title mb-3">设备报警</div>
          <div class="grid grid-cols-2 gap-3">
            <div class="rounded-lg bg-blue-50 p-3 text-center">
              <div class="text-2xl font-bold text-blue-600">{{ stats.todayWarn || 0 }}</div>
              <div class="text-xs text-gray-500">今日预警</div>
              <div class="mt-1 text-[10px] text-gray-400">累计 {{ stats.totalWarn || 0 }}</div>
            </div>
            <div class="rounded-lg bg-red-50 p-3 text-center">
              <div class="text-2xl font-bold text-red-500">{{ stats.todayAlarm || 0 }}</div>
              <div class="text-xs text-gray-500">今日报警</div>
              <div class="mt-1 text-[10px] text-gray-400">累计 {{ stats.totalAlarm || 0 }}</div>
            </div>
          </div>
        </div>

        <div class="card p-4">
          <div class="mb-2 flex items-center justify-between">
            <div class="panel-title">报警趋势</div>
            <span class="text-[10px] text-gray-400">近7天</span>
          </div>
          <Chart :option="trendOption" height="180px" />
        </div>

        <div class="card p-4">
          <div class="panel-title mb-2">设备信息</div>
          <div class="space-y-2 text-xs">
            <div class="flex justify-between"><span class="text-gray-400">设备名称</span><span>{{ asset.assetName || '--' }}</span></div>
            <div class="flex justify-between"><span class="text-gray-400">设备编号</span><span>{{ asset.assetCode || '--' }}</span></div>
            <div class="flex justify-between"><span class="text-gray-400">额定载重</span><span>{{ info.ratedWeight || '--' }} KG</span></div>
            <div class="flex justify-between"><span class="text-gray-400">额定速度</span><span>{{ info.ascendingSpeed || '--' }} m/s</span></div>
            <div class="flex justify-between"><span class="text-gray-400">吊笼尺寸</span><span>{{ info.cabinSize || '--' }}</span></div>
            <div class="flex justify-between"><span class="text-gray-400">额定人数</span><span>{{ info.ratedLoad || '--' }}</span></div>
            <div class="flex justify-between"><span class="text-gray-400">最大高度</span><span>{{ info.maxAscendingHeight || '--' }} m</span></div>
            <div class="flex justify-between"><span class="text-gray-400">基本高度</span><span>{{ info.basicHeight || '--' }} m</span></div>
          </div>
        </div>
      </div>

      <!-- 中间 -->
      <div class="card p-4">
        <div class="mb-3 flex flex-wrap gap-2">
          <button
            v-for="item in elevators"
            :key="item.assetId"
            class="flex items-center gap-1.5 rounded px-3 py-1.5 text-xs transition"
            :class="item.assetId === assetId ? 'bg-blue-600 text-white' : 'bg-slate-100 text-gray-600 hover:bg-blue-50'"
            @click="select(item)"
          >
            {{ item.assetName }}
            <span class="h-1.5 w-1.5 rounded-full" :class="String(item.offlineStatus) === '1' ? 'bg-green-400' : 'bg-gray-400'"></span>
          </button>
        </div>

        <div class="mb-2 flex justify-between text-xs text-gray-400">
          <span>设备编号：{{ asset.assetCode || '--' }}</span>
          <span>数据获取时间：{{ fmtTime(latest.monitorTime) }}</span>
        </div>

        <div class="relative flex items-center justify-center rounded-lg bg-gradient-to-b from-slate-50 to-blue-50/40 py-2">
          <img :src="elevatorImage" alt="升降机" class="h-[340px] object-contain" />
          <div class="absolute left-3 top-6 w-[150px] rounded-lg bg-white/90 p-3 shadow">
            <div class="text-[11px] text-gray-400">实时重量</div>
            <div class="text-xl font-bold text-blue-600">{{ fmtNum(latest.weight, 1) }} <span class="text-xs font-normal text-gray-400">KG</span></div>
          </div>
          <div class="absolute right-3 top-6 w-[150px] rounded-lg bg-white/90 p-3 shadow">
            <div class="text-[11px] text-gray-400">实时高度</div>
            <div class="text-xl font-bold text-blue-600">{{ fmtNum(latest.height, 1) }} <span class="text-xs font-normal text-gray-400">m</span></div>
          </div>
          <div class="absolute bottom-24 left-3 w-[150px] rounded-lg bg-white/90 p-3 shadow">
            <div class="text-[11px] text-gray-400">实时速度</div>
            <div class="text-xl font-bold text-emerald-600">{{ fmtNum(latest.speed, 1) }} <span class="text-xs font-normal text-gray-400">m/s</span></div>
          </div>
          <div class="absolute right-3 bottom-24 w-[150px] rounded-lg bg-white/90 p-3 shadow">
            <div class="text-[11px] text-gray-400">实时人数</div>
            <div class="text-xl font-bold text-amber-600">{{ latest.numberOfPeople ?? '--' }} <span class="text-xs font-normal text-gray-400">人</span></div>
          </div>
        </div>

        <div class="mt-3 grid grid-cols-3 gap-3 text-xs">
          <div class="rounded-lg bg-slate-50 p-3 text-center">
            <div class="text-gray-400">运行方向</div>
            <div class="mt-1 text-sm font-semibold text-slate-700">{{ directionText }}</div>
          </div>
          <div class="rounded-lg bg-slate-50 p-3 text-center">
            <div class="text-gray-400">门锁状态</div>
            <div class="mt-1 text-sm font-semibold text-slate-700">前门{{ lockText(latest.beforeLock) }} / 后门{{ lockText(latest.afterLock) }}</div>
          </div>
          <div class="rounded-lg bg-slate-50 p-3 text-center">
            <div class="text-gray-400">运行状态</div>
            <div class="mt-1 text-sm font-semibold" :class="String(latest.warningState) === '0' || !latest.warningState ? 'text-green-600' : 'text-red-500'">
              {{ String(latest.warningState) === '0' || !latest.warningState ? '正常' : '超重报警' }}
            </div>
          </div>
        </div>

        <div class="mt-3 flex items-center justify-between rounded-lg bg-slate-50 px-4 py-2 text-xs text-gray-500">
          <span>今日作业 <b class="text-slate-700">{{ stats.workCount || 0 }}</b> 次</span>
          <span>载重百分比 <b class="text-slate-700">{{ fmtNum(latest.weightPercent, 1) }}</b>%</span>
          <span>X倾角 <b class="text-slate-700">{{ fmtNum(latest.xAngle, 2) }}</b>°</span>
          <span>Y倾角 <b class="text-slate-700">{{ fmtNum(latest.yAngle, 2) }}</b>°</span>
        </div>
      </div>

      <!-- 右列 -->
      <div class="space-y-4">
        <div class="card p-4">
          <div class="panel-title mb-2">实时速度</div>
          <Chart :option="speedOption" height="190px" />
        </div>
        <div class="card p-4">
          <div class="panel-title mb-2">实时载重</div>
          <Chart :option="weightOption" height="190px" />
        </div>
        <div class="card p-4">
          <div class="panel-title mb-2">实时高度</div>
          <Chart :option="heightOption" height="190px" />
        </div>
        <div class="card p-4">
          <div class="panel-title mb-2">最近报警</div>
          <div class="h-[170px] space-y-2 overflow-y-auto text-xs">
            <div v-for="(a, i) in alarms" :key="i" class="border-b border-dashed border-gray-100 pb-1.5">
              <div class="flex items-center justify-between">
                <el-tag size="small" :type="String(a.alertType) === '1' ? 'danger' : 'warning'" effect="light">
                  {{ String(a.alertType) === '1' ? '报警' : '预警' }}
                </el-tag>
                <span class="text-gray-400">{{ fmtTime(a.createTime).slice(5, 16) }}</span>
              </div>
              <div class="mt-0.5 line-clamp-1 text-[11px] text-gray-500">{{ a.content }}</div>
            </div>
            <el-empty v-if="!alarms.length" description="暂无报警" :image-size="50" />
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
import { elevatorList, elevatorData } from '@/api/device'
import { fmtNum, fmtTime } from '@/utils/format'
import elevatorImage from '@/assets/img/elevator.png'

const elevators = ref([])
const assetId = ref(null)
const asset = ref({})
const info = ref({})
const stats = ref({})
const latest = ref({})
const series = ref([])
const trend = ref([])
const alarms = ref([])
let timer = null

const directionText = computed(() => {
  const v = String(latest.value.liftingDirection)
  if (v === '2') return '上升'
  if (v === '3') return '下降'
  if (v === '1') return '静止'
  return '--'
})

const lockText = (v) => (String(v) === '1' ? '开启' : '关闭')

const trendOption = computed(() => ({
  grid: { left: 6, right: 10, top: 12, bottom: 20, containLabel: true },
  tooltip: { trigger: 'axis' },
  xAxis: { type: 'category', data: trend.value.map((i) => String(i.d).slice(5)), axisLabel: { fontSize: 10, color: '#94a3b8' }, axisLine: { lineStyle: { color: '#e2e8f0' } } },
  yAxis: { type: 'value', axisLabel: { fontSize: 10, color: '#94a3b8' }, splitLine: { lineStyle: { color: '#f1f5f9' } } },
  series: [{ type: 'line', smooth: true, symbol: 'circle', symbolSize: 4, data: trend.value.map((i) => i.count), lineStyle: { color: '#ef4444', width: 2 }, itemStyle: { color: '#ef4444' }, areaStyle: { opacity: 0.12 } }]
}))

function lineOption(field, name, color) {
  return {
    grid: { left: 6, right: 12, top: 16, bottom: 22, containLabel: true },
    tooltip: { trigger: 'axis' },
    xAxis: {
      type: 'category',
      data: series.value.map((i) => String(i.monitorTime).slice(11, 16)),
      boundaryGap: false,
      axisLabel: { fontSize: 9, color: '#94a3b8' },
      axisLine: { lineStyle: { color: '#e2e8f0' } }
    },
    yAxis: { type: 'value', axisLabel: { fontSize: 9, color: '#94a3b8' }, splitLine: { lineStyle: { color: '#f1f5f9' } } },
    series: [{ name, type: 'line', smooth: true, symbol: 'none', data: series.value.map((i) => i[field]), lineStyle: { color, width: 2 }, itemStyle: { color }, areaStyle: { opacity: 0.14 } }]
  }
}

const speedOption = computed(() => lineOption('speed', '速度', '#2563eb'))
const weightOption = computed(() => lineOption('weight', '载重', '#22c55e'))
const heightOption = computed(() => lineOption('height', '高度', '#f59e0b'))

async function load() {
  if (!assetId.value) return
  try {
    const data = await elevatorData(assetId.value)
    asset.value = data.asset || {}
    info.value = data.info || {}
    stats.value = data.stats || {}
    latest.value = data.latest || {}
    series.value = data.series || []
    alarms.value = data.alarms || []
    trend.value = data.trend || []
  } catch (e) {
    // ignore
  }
}

function select(item) {
  assetId.value = item.assetId
  load()
}

onMounted(async () => {
  try {
    elevators.value = (await elevatorList()) || []
    const preferred = elevators.value.find((i) => i.assetId === 360) || elevators.value[0]
    if (preferred) assetId.value = preferred.assetId
    await load()
    timer = setInterval(load, 10000)
  } catch (e) {
    // ignore
  }
})
onBeforeUnmount(() => timer && clearInterval(timer))
</script>
