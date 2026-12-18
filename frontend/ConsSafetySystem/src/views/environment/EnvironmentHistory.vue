<template>
  <div class="page">
    <PageHeader group="施工环境" title="环境监测历史数据" />

    <div class="card mb-4 p-4">
      <div class="mb-3 flex flex-wrap items-center gap-2">
        <el-select v-model="query.pointCode" placeholder="监测点" class="w-[170px]" @change="loadChart">
          <el-option v-for="item in points" :key="item.id" :label="item.pointName" :value="item.pointCode" />
        </el-select>
        <el-date-picker
          v-model="dateRange"
          type="daterange"
          range-separator="至"
          start-placeholder="开始日期"
          end-placeholder="结束日期"
          value-format="YYYY-MM-DD"
          class="!w-[260px]"
          @change="search"
        />
        <el-button type="primary" @click="search"><el-icon><Search /></el-icon>搜索</el-button>
        <el-button @click="reset">重置</el-button>
      </div>

      <div class="mb-2 panel-title">监测趋势（{{ chartTitle }}）</div>
      <Chart :option="chartOption" height="260px" />
    </div>

    <div class="card p-4">
      <el-table :data="rows" size="small" v-loading="loading">
        <el-table-column type="index" label="序号" width="60" align="center" :index="(i) => (page - 1) * limit + i + 1" />
        <el-table-column prop="monitorPointCode" label="监测点编号" width="130" />
        <el-table-column prop="pointName" label="监测点名称" min-width="120" />
        <el-table-column label="监测值" width="110" align="center">
          <template #default="{ row }">
            <span class="font-semibold text-slate-700">{{ row.value }}</span>
            <span class="ml-1 text-xs text-gray-400">{{ row.unit }}</span>
          </template>
        </el-table-column>
        <el-table-column label="监测时间" width="170">
          <template #default="{ row }">{{ fmtTime(row.monitorTime) }}</template>
        </el-table-column>
        <el-table-column label="数据类型" width="100" align="center">
          <template #default="{ row }">
            <el-tag size="small" :type="typeTag(row.dateType)" effect="light">
              {{ typeLabel(row.dateType) }}
            </el-tag>
          </template>
        </el-table-column>
      </el-table>

      <el-pagination
        v-model:current-page="page"
        v-model:page-size="limit"
        :total="total"
        :page-sizes="[15, 30, 50, 100]"
        layout="total, sizes, prev, pager, next"
        @size-change="load"
        @current-change="load"
      />
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import PageHeader from '@/components/PageHeader.vue'
import Chart from '@/components/Chart.vue'
import { envPointList } from '@/api/monitor'
import { environmentList, environmentDaily } from '@/api/environment'
import { fmtTime, fmtNum } from '@/utils/format'

const points = ref([])
const rows = ref([])
const daily = ref([])
const total = ref(0)
const page = ref(1)
const limit = ref(15)
const loading = ref(false)
const dateRange = ref([])
const query = reactive({ pointCode: 'pm25' })

function typeLabel(value) {
  if (value === 'day_time') return '日均值'
  if (value === 'hour_time') return '小时均值'
  return '实时'
}

function typeTag(value) {
  return value === 'real_time' ? 'success' : 'info'
}

const chartOption = computed(() => ({
  grid: { left: 10, right: 20, top: 30, bottom: 24, containLabel: true },
  tooltip: { trigger: 'axis' },
  legend: { top: 0, right: 0, textStyle: { fontSize: 11, color: '#64748b' }, data: ['平均值', '最大值', '最小值'] },
  xAxis: {
    type: 'category',
    data: daily.value.map((i) => String(i.d).slice(5)),
    axisLabel: { fontSize: 10, color: '#94a3b8' },
    axisLine: { lineStyle: { color: '#e2e8f0' } }
  },
  yAxis: {
    type: 'value',
    axisLabel: { fontSize: 10, color: '#94a3b8' },
    splitLine: { lineStyle: { color: '#f1f5f9' } }
  },
  series: [
    { name: '平均值', type: 'line', smooth: true, data: daily.value.map((i) => Number(fmtNum(i.avgValue, 1, 0))), lineStyle: { color: '#2563eb', width: 2 }, itemStyle: { color: '#2563eb' } },
    { name: '最大值', type: 'line', smooth: true, data: daily.value.map((i) => Number(fmtNum(i.maxValue, 1, 0))), lineStyle: { color: '#ef4444', width: 1.5, type: 'dashed' }, itemStyle: { color: '#ef4444' } },
    { name: '最小值', type: 'line', smooth: true, data: daily.value.map((i) => Number(fmtNum(i.minValue, 1, 0))), lineStyle: { color: '#22c55e', width: 1.5, type: 'dashed' }, itemStyle: { color: '#22c55e' } }
  ]
}))

const chartTitle = computed(() => {
  if (dateRange.value?.length === 2) {
    return `${dateRange.value[0]} 至 ${dateRange.value[1]} 日均值`
  }
  return '近7天日均值'
})

async function loadChart() {
  const startDate = dateRange.value?.length === 2 ? dateRange.value[0] : null
  const endDate = dateRange.value?.length === 2 ? dateRange.value[1] : null
  daily.value = (await environmentDaily(query.pointCode, 7, startDate, endDate)) || []
}

async function load() {
  loading.value = true
  try {
    const params = { page: page.value, limit: limit.value, pointCode: query.pointCode }
    if (dateRange.value?.length === 2) {
      params.startTime = `${dateRange.value[0]} 00:00:00`
      params.endTime = `${dateRange.value[1]} 23:59:59`
    }
    const data = await environmentList(params)
    rows.value = data.records || []
    total.value = data.total || 0
  } finally {
    loading.value = false
  }
}

function search() {
  page.value = 1
  load()
  loadChart()
}

function reset() {
  query.pointCode = 'pm25'
  dateRange.value = []
  page.value = 1
  load()
  loadChart()
}

onMounted(async () => {
  try {
    points.value = (await envPointList()) || []
  } catch (e) {
    // ignore
  }
  load()
  loadChart()
})
</script>
