<template>
  <div class="page">
    <PageHeader group="施工设备" title="塔机监测分析" />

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
            <div class="flex justify-between"><span class="text-gray-400">最大吊重</span><span>{{ info.maxLoad || '--' }} T</span></div>
            <div class="flex justify-between"><span class="text-gray-400">额定力矩</span><span>{{ info.ratedMoment || '--' }} T·M</span></div>
            <div class="flex justify-between"><span class="text-gray-400">前臂长</span><span>{{ info.forwardArmLength || '--' }} m</span></div>
            <div class="flex justify-between"><span class="text-gray-400">后臂长</span><span>{{ info.backwardArmLength || '--' }} m</span></div>
            <div class="flex justify-between"><span class="text-gray-400">最大吊高</span><span>{{ info.maxHeight || '--' }} m</span></div>
            <div class="flex justify-between"><span class="text-gray-400">额定吊重</span><span>{{ info.ratedLoad || '--' }} T</span></div>
          </div>
        </div>
      </div>

      <!-- 中间 -->
      <div class="card p-4">
        <div class="mb-3 flex flex-wrap gap-2">
          <button
            v-for="item in towers"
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

        <div class="grid grid-cols-[minmax(0,1fr)_230px] items-center gap-2">
          <div class="flex items-center justify-center">
            <img :src="towerImage" alt="塔吊" class="h-[300px] object-contain" />
          </div>
          <div class="space-y-2">
            <div v-for="m in mainMetrics" :key="m.label" class="flex items-center justify-between rounded-lg bg-blue-50/70 px-3 py-2">
              <span class="text-xs text-gray-500">{{ m.label }}</span>
              <span class="text-base font-bold text-blue-600">{{ m.value }}</span>
            </div>
            <div class="rounded-lg bg-slate-50 px-3 py-2 text-center text-xs text-gray-500">
              回转角度 <span class="ml-1 text-base font-bold text-slate-700">{{ rotation }}</span> 度
            </div>
          </div>
        </div>

        <div class="mt-4 grid grid-cols-2 gap-2 lg:grid-cols-3">
          <div v-for="item in workCards" :key="item.label" class="rounded-lg border border-blue-100 bg-blue-50/50 px-3 py-2">
            <div class="text-[11px] text-gray-400">{{ item.label }}</div>
            <div class="mt-0.5 text-base font-bold text-slate-700">{{ item.value }}<span class="ml-1 text-[10px] font-normal text-gray-400">{{ item.unit }}</span></div>
          </div>
        </div>

        <div class="mt-4 flex items-center justify-between rounded-lg bg-slate-50 px-4 py-2 text-xs text-gray-500">
          <span>今日吊次 <b class="text-slate-700">{{ stats.todayLifts || 0 }}</b> 次</span>
          <span>今日吊重 <b class="text-slate-700">{{ fmtNum(stats.todayWeight, 2) }}</b> T</span>
          <span>工作时长 <b class="text-slate-700">{{ fmtNum(stats.workDuration, 2) }}</b> h</span>
          <span>今日报警 <b class="text-red-500">{{ stats.todayAlarm || 0 }}</b> 次</span>
        </div>
      </div>

      <!-- 右列 -->
      <div class="space-y-4">
        <div class="card p-4">
          <div class="mb-2 flex items-center justify-between">
            <div class="panel-title">AI 安全预测</div>
            <div class="flex items-center gap-2">
              <el-switch v-model="autoAi" size="small" active-text="自动" />
              <el-button size="small" :loading="aiLoading" @click="predictSafety">预测</el-button>
            </div>
          </div>
          <div v-if="aiResult" class="space-y-2 text-xs">
            <div class="flex items-center justify-between">
              <span class="text-gray-400">预测结论</span>
              <el-tag :type="aiTagType" size="small" effect="light">{{ aiStatus }}</el-tag>
            </div>
            <div class="flex justify-between">
              <span class="text-gray-400">置信度</span>
              <span class="font-semibold">{{ (aiConfidence * 100).toFixed(1) }}%</span>
            </div>
            <div class="flex justify-between">
              <span class="text-gray-400">后10条分布</span>
              <span>安全 {{ aiCounts.safe }} / 预警 {{ aiCounts.warning }} / 危险 {{ aiCounts.danger }}</span>
            </div>
          </div>
          <div v-else class="text-xs leading-5 text-gray-400">
            {{ aiError || '使用最近 20 条实时数据调用本地 AI 模型' }}
          </div>
        </div>

        <div class="card p-4">
          <div class="panel-title mb-2">实时力矩</div>
          <Chart :option="momentOption" height="240px" />
        </div>
        <div class="card p-4">
          <div class="panel-title mb-2">实时吊重</div>
          <Chart :option="weightOption" height="240px" />
        </div>
        <div class="card p-4">
          <el-tabs v-model="recordTab" size="small">
            <el-tab-pane label="最近作业" name="works">
              <div class="h-[140px] space-y-2 overflow-y-auto text-xs">
                <div v-for="(w, i) in works" :key="i" class="flex justify-between border-b border-dashed border-gray-100 pb-1.5">
                  <span class="text-gray-600">{{ fmtTime(w.startTime).slice(5, 16) }}</span>
                  <span class="text-gray-400">{{ fmtNum(w.weight, 2) }}T / {{ fmtNum(w.maxRadius, 0) }}m</span>
                </div>
                <el-empty v-if="!works.length" description="暂无作业记录" :image-size="50" />
              </div>
            </el-tab-pane>
            <el-tab-pane label="最近报警" name="alarms">
              <div class="h-[140px] space-y-2 overflow-y-auto text-xs">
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
            </el-tab-pane>
          </el-tabs>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import PageHeader from '@/components/PageHeader.vue'
import Chart from '@/components/Chart.vue'
import { towerList, towerData } from '@/api/device'
import { aiCraneSafety } from '@/api/ai'
import { fmtNum, fmtTime } from '@/utils/format'
import towerImage from '@/assets/img/tower.png'

const towers = ref([])
const assetId = ref(null)
const asset = ref({})
const info = ref({})
const stats = ref({})
const latest = ref({})
const series = ref([])
const works = ref([])
const alarms = ref([])
const trend = ref([])
const recordTab = ref('works')
let timer = null
let aiTimer = null

const aiLoading = ref(false)
const aiResult = ref(null)
const aiError = ref('')
const autoAi = ref(true)

const rotation = computed(() => fmtNum(latest.value.rotation, 0, '0'))

const aiStatus = computed(() => aiResult.value?.last_10_safety_results?.[0]?.safety_status || '--')
const aiConfidence = computed(() => Number(aiResult.value?.last_10_safety_results?.[0]?.confidence) || 0)
const aiTagType = computed(() => {
  if (aiStatus.value === '危险') return 'danger'
  if (aiStatus.value === '预警') return 'warning'
  return 'success'
})
const aiCounts = computed(() => ({
  safe: aiResult.value?.request_info?.safety_count ?? 0,
  warning: aiResult.value?.request_info?.warning_count ?? 0,
  danger: aiResult.value?.request_info?.danger_count ?? 0
}))

const mainMetrics = computed(() => [
  { label: '工作时长', value: `${fmtNum(stats.value.workDuration, 2)} h` },
  { label: '今日吊次', value: `${stats.value.todayLifts || 0} 次` },
  { label: '今日吊重', value: `${fmtNum(stats.value.todayWeight, 2)} T` },
  { label: '今日功效', value: `${fmtNum(stats.value.efficiency, 2)} T/min` },
  { label: '今日报警', value: `${stats.value.todayAlarm || 0} 次` }
])

const workCards = computed(() => [
  { label: '吊重', value: fmtNum(latest.value.weight, 2), unit: 'T' },
  { label: '幅度', value: fmtNum(latest.value.amplitude, 2), unit: 'm' },
  { label: '倾度', value: fmtNum(latest.value.obliguity, 2), unit: '°' },
  { label: '风速', value: fmtNum(latest.value.windSpeed, 2), unit: 'm/s' },
  { label: '力矩', value: fmtNum(latest.value.moment, 2), unit: 'T·M' },
  { label: '高度', value: fmtNum(latest.value.height, 2), unit: 'm' }
])

const trendOption = computed(() => ({
  grid: { left: 6, right: 10, top: 12, bottom: 20, containLabel: true },
  tooltip: { trigger: 'axis' },
  xAxis: {
    type: 'category',
    data: trend.value.map((i) => String(i.d).slice(5)),
    axisLabel: { fontSize: 10, color: '#94a3b8' },
    axisLine: { lineStyle: { color: '#e2e8f0' } }
  },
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
    series: [{ name, type: 'line', smooth: true, symbol: 'none', data: series.value.map((i) => i[field]), lineStyle: { color, width: 2 }, itemStyle: { color }, areaStyle: { opacity: 0.12 } }]
  }
}

const momentOption = computed(() => lineOption('moment', '力矩', '#2563eb'))
const weightOption = computed(() => lineOption('weight', '吊重', '#0ea5e9'))

async function load() {
  if (!assetId.value) return
  try {
    const data = await towerData(assetId.value)
    asset.value = data.asset || {}
    info.value = data.info || {}
    stats.value = data.stats || {}
    latest.value = data.latest || {}
    series.value = data.series || []
    works.value = data.works || []
    alarms.value = data.alarms || []
    trend.value = data.trend || []
  } catch (e) {
    // ignore
  }
}

function select(item) {
  assetId.value = item.assetId
  aiResult.value = null
  aiError.value = ''
  load()
}

async function predictSafety() {
  if (series.value.length < 20) {
    aiError.value = '实时数据不足 20 条，暂时无法预测'
    return
  }
  if (aiLoading.value) return
  aiLoading.value = true
  aiError.value = ''
  try {
    const craneData = series.value.slice(-20).map((item) => ({
      weight: Number(item.weight) || 0,
      amplitude: Number(item.amplitude) || 0,
      obliguity: Number(item.obliguity) || 0,
      windSpeed: Number(item.windSpeed) || 0,
      moment: Number(item.moment) || 0,
      height: Number(item.height) || 0,
      rotation: Number(item.rotation) || 0
    }))
    aiResult.value = await aiCraneSafety({ crane_data: craneData })
  } catch (e) {
    aiResult.value = null
    aiError.value = 'AI 服务不可用，请先运行 scripts\\start-ai.bat'
  } finally {
    aiLoading.value = false
  }
}

onMounted(async () => {
  try {
    towers.value = (await towerList()) || []
    const preferred = towers.value.find((i) => i.assetId === 373) || towers.value[0]
    if (preferred) assetId.value = preferred.assetId
    await load()
    if (autoAi.value && series.value.length >= 20) predictSafety()
    timer = setInterval(load, 10000)
    aiTimer = setInterval(() => {
      if (autoAi.value && series.value.length >= 20 && !aiLoading.value) predictSafety()
    }, 60000)
  } catch (e) {
    // ignore
  }
})
onBeforeUnmount(() => {
  if (timer) clearInterval(timer)
  if (aiTimer) clearInterval(aiTimer)
})
</script>
