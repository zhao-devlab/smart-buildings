<template>
  <div class="page">
    <PageHeader group="施工设备" :title="isHf ? '高支模监测分析' : '深基坑监测分析'" />

    <div class="grid grid-cols-1 gap-4 xl:grid-cols-[300px_minmax(0,1fr)_320px]">
      <!-- 左列 -->
      <div class="space-y-4">
        <div class="card p-4">
          <div class="panel-title mb-2">实时监测数据</div>
          <el-table :data="points" size="small" height="260">
            <el-table-column prop="pointName" label="监测项目" min-width="90" show-overflow-tooltip />
            <el-table-column label="采集值" width="75" align="center">
              <template #default="{ row }">
                <span class="font-semibold" :class="statusClass(row)">{{ row.latestValue ?? '--' }}</span>
              </template>
            </el-table-column>
            <el-table-column prop="unit" label="单位" width="60" />
            <el-table-column label="时间" width="85">
              <template #default="{ row }">{{ String(row.latestTime || '--').slice(5, 16) }}</template>
            </el-table-column>
          </el-table>
        </div>

        <div class="card p-4">
          <div class="panel-title mb-2">{{ seriesTitle }}</div>
          <el-table :data="seriesDesc" size="small" height="240">
            <el-table-column label="时间" width="95">
              <template #default="{ row }">{{ String(row.monitorTime || '--').slice(5, 16) }}</template>
            </el-table-column>
            <el-table-column prop="value" label="监测值" width="80" align="center" />
            <el-table-column label="状态" width="70" align="center">
              <template #default="{ row }">
                <span :class="seriesStatus(row) === 'alarm' ? 'text-red-500' : seriesStatus(row) === 'warning' ? 'text-amber-500' : 'text-green-600'">
                  {{ seriesStatus(row) === 'alarm' ? '报警' : seriesStatus(row) === 'warning' ? '预警' : '正常' }}
                </span>
              </template>
            </el-table-column>
          </el-table>
        </div>
      </div>

      <!-- 中间 -->
      <div class="card p-4">
        <div class="mb-3 flex flex-wrap gap-2">
          <button
            v-for="item in devices"
            :key="item.assetId"
            class="flex items-center gap-1.5 rounded px-3 py-1.5 text-xs transition"
            :class="item.assetId === assetId ? 'bg-blue-600 text-white' : 'bg-slate-100 text-gray-600 hover:bg-blue-50'"
            @click="select(item)"
          >
            {{ item.assetName }}
            <span class="h-1.5 w-1.5 rounded-full" :class="String(item.offlineStatus) === '1' ? 'bg-green-400' : 'bg-gray-400'"></span>
          </button>
        </div>

        <Structure3D
          :kind="isHf ? 'hf' : 'dfp'"
          :asset-id="assetId"
          :asset-name="asset.assetName"
          :asset-code="asset.assetCode"
          :points="points"
          :fallback-image="sceneImage"
        />

        <div class="mt-3 flex flex-wrap items-center gap-4 text-[11px] text-gray-500">
          <span class="flex items-center gap-1"><i class="h-2 w-2 rounded-full bg-blue-500"></i>正常</span>
          <span class="flex items-center gap-1"><i class="h-2 w-2 rounded-full bg-amber-400"></i>预警</span>
          <span class="flex items-center gap-1"><i class="h-2 w-2 rounded-full bg-red-500"></i>报警</span>
          <span class="text-gray-400">拖动旋转 · 滚轮缩放 · 右键平移</span>
          <span class="ml-auto">设备编号：{{ asset.assetCode || '--' }}</span>
          <span>上报时间：{{ fmtTime(reportTime || points[0]?.latestTime) }}</span>
        </div>

        <div v-if="propertyList.length" class="mt-4 rounded-lg border border-gray-100 p-3">
          <div class="mb-2 text-xs font-medium text-gray-500">最新原始上报数据（TCP）</div>
          <div class="grid grid-cols-2 gap-x-6 gap-y-1 text-xs md:grid-cols-4">
            <div v-for="item in propertyList" :key="item.key" class="flex justify-between border-b border-dashed border-gray-100 py-1">
              <span class="text-gray-400">{{ item.key }}</span>
              <span class="text-gray-700">{{ item.value }}</span>
            </div>
          </div>
        </div>
      </div>

      <!-- 右列 -->
      <div class="space-y-4">
        <div class="card p-4">
          <div class="panel-title mb-2">一周预警报警数据</div>
          <Chart :option="trendOption" height="230px" />
        </div>
        <div class="card p-4">
          <div class="panel-title mb-2">累计报警类型占比</div>
          <Chart :option="pieOption" height="240px" />
        </div>
        <div class="card p-4">
          <div class="panel-title mb-2">最近报警</div>
          <div class="h-[180px] space-y-2 overflow-y-auto text-xs">
            <div v-for="(a, i) in alarms" :key="i" class="border-b border-dashed border-gray-100 pb-1.5">
              <div class="flex justify-between text-gray-600">
                <span>{{ String(a.alertType) === '1' ? '报警' : '预警' }}</span>
                <span class="text-gray-400">{{ fmtTime(a.createTime).slice(5, 16) }}</span>
              </div>
              <div class="mt-0.5 line-clamp-1 text-[11px] text-gray-400">{{ a.content }}</div>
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
import Structure3D from '@/components/Structure3D.vue'
import { hfList, dfpList, hfDfpMonitor } from '@/api/device'
import { fmtTime } from '@/utils/format'
import hfImage from '@/assets/img/high-formwork.png'
import dfpImage from '@/assets/img/deep-foundation.png'

const props = defineProps({ kind: { type: String, default: 'hf' } })
const isHf = computed(() => props.kind === 'hf')
const sceneImage = computed(() => (isHf.value ? hfImage : dfpImage))

const devices = ref([])
const assetId = ref(null)
const asset = ref({})
const points = ref([])
const properties = ref({})
const reportTime = ref('')
const series = ref([])
const trend = ref([])
const pie = ref([])
const alarms = ref([])
let timer = null

const seriesDesc = computed(() => [...series.value].reverse().slice(0, 12))
const primaryCode = ref('')
const primaryPoint = computed(() => points.value.find((p) => p.pointCode === primaryCode.value))
const seriesTitle = computed(() => {
  const code = String(primaryCode.value).toUpperCase()
  if (code.includes('CJ')) return '沉降数据'
  if (code.includes('DL')) return '设备电量数据'
  if (code.includes('YBLL')) return '应变拉力数据'
  if (code.includes('WL')) return '地下水位数据'
  return '监测数据'
})

const propertyList = computed(() =>
  Object.entries(properties.value || {})
    .filter(([key]) => ['monitorTime', 'sensorStatus', 'tiltStatus', 'batteryStatus', 'batteryLevel', 'settlement', 'pressure', 'xAngle', 'yAngle', 'strain', 'settlementRate', 'earthPressure', 'waterLevel', 'horizontalDisplacement'].includes(key))
    .map(([key, value]) => ({ key: propName(key), value }))
)

function propName(key) {
  return {
    monitorTime: '监测时间', sensorStatus: '传感器状态', tiltStatus: '倾斜状态', batteryStatus: '电池状态',
    batteryLevel: '电池电量', settlement: '沉降量', pressure: '压力值', xAngle: 'X倾角', yAngle: 'Y倾角',
    strain: '应变拉力', settlementRate: '沉降率', earthPressure: '土压力', waterLevel: '地下水位',
    horizontalDisplacement: '水平位移'
  }[key] || key
}

function statusOf(point, valueKey = 'latestValue') {
  const raw = point?.[valueKey]
  const value = Number(raw)
  if (raw === null || raw === undefined || raw === '' || Number.isNaN(value)) return 'normal'
  const code = String(point.pointCode || '').toUpperCase()
  if (code.endsWith('_DL')) {
    if (value < 10) return 'alarm'
    if (value < 20) return 'warning'
    return 'normal'
  }
  if (point.alarmUpper !== null && point.alarmUpper !== undefined && value > Number(point.alarmUpper)) return 'alarm'
  if (point.alarmLower !== null && point.alarmLower !== undefined && value < Number(point.alarmLower)) return 'alarm'
  if (point.warnUpper !== null && point.warnUpper !== undefined && value > Number(point.warnUpper)) return 'warning'
  if (point.warnLower !== null && point.warnLower !== undefined && value < Number(point.warnLower)) return 'warning'
  return 'normal'
}

function statusClass(row) {
  const status = statusOf(row)
  if (status === 'alarm') return 'text-red-500'
  if (status === 'warning') return 'text-amber-500'
  return Number(row.latestValue) === null || row.latestValue === undefined || row.latestValue === ''
    ? 'text-gray-500' : 'text-blue-600'
}

function seriesStatus(row) {
  if (!primaryPoint.value) return 'normal'
  return statusOf({ ...primaryPoint.value, latestValue: row.value })
}

const trendOption = computed(() => ({
  grid: { left: 8, right: 12, top: 16, bottom: 24, containLabel: true },
  tooltip: { trigger: 'axis' },
  xAxis: {
    type: 'category',
    data: trend.value.map((i) => String(i.d).slice(5)),
    axisLabel: { fontSize: 10, color: '#94a3b8' },
    axisLine: { lineStyle: { color: '#e2e8f0' } }
  },
  yAxis: { type: 'value', axisLabel: { fontSize: 10, color: '#94a3b8' }, splitLine: { lineStyle: { color: '#f1f5f9' } } },
  series: [{ type: 'line', smooth: true, symbol: 'circle', symbolSize: 4, data: trend.value.map((i) => i.count), lineStyle: { color: '#ef4444', width: 2 }, itemStyle: { color: '#ef4444' }, areaStyle: { opacity: 0.15 } }]
}))

const pieOption = computed(() => ({
  tooltip: { trigger: 'item' },
  legend: { bottom: 0, icon: 'circle', itemWidth: 8, itemHeight: 8, textStyle: { fontSize: 10, color: '#64748b' } },
  color: ['#3b82f6', '#22c55e', '#f59e0b', '#a855f7', '#ef4444', '#06b6d4', '#64748b'],
  series: [
    {
      type: 'pie',
      radius: ['35%', '62%'],
      center: ['50%', '42%'],
      itemStyle: { borderColor: '#fff', borderWidth: 2 },
      label: { fontSize: 9, color: '#64748b' },
      labelLine: { length: 6, length2: 6 },
      data: pie.value.filter((i) => i.value > 0)
    }
  ]
}))

async function load() {
  if (!assetId.value) return
  try {
    const data = await hfDfpMonitor(assetId.value)
    asset.value = data.asset || {}
    points.value = data.points || []
    properties.value = data.properties || {}
    reportTime.value = data.reportTime || ''
    series.value = data.series || []
    primaryCode.value = data.primaryCode || ''
    trend.value = data.trend || []
    pie.value = data.pie || []
    alarms.value = data.alarms || []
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
    devices.value = (isHf.value ? await hfList() : await dfpList()) || []
    // 默认选中已接入监测点的设备（高支模 361 / 深基坑 362）
    const preferredId = isHf.value ? 361 : 362
    const preferred = devices.value.find((i) => i.assetId === preferredId) || devices.value[0]
    if (preferred) assetId.value = preferred.assetId
    await load()
    timer = setInterval(load, 10000)
  } catch (e) {
    // ignore
  }
})
onBeforeUnmount(() => timer && clearInterval(timer))
</script>
