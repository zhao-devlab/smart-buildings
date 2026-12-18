<template>
  <div class="page">
    <PageHeader group="施工环境" title="自动喷淋记录" />

    <div class="card mb-4 flex flex-wrap items-center gap-3 p-4">
      <div class="panel-title mr-2">手动控制</div>
      <el-select v-model="controlForm.equipmentId" placeholder="喷淋设备" class="w-[200px]" @change="loadStatus">
        <el-option v-for="item in sprayAssets" :key="item.assetId" :label="item.assetName" :value="item.assetId" />
      </el-select>
      <el-tag :type="lastStatus.running ? 'success' : 'info'" effect="light">
        {{ lastStatus.running ? '当前运行中' : '当前已停止' }}
      </el-tag>
      <span v-if="lastStatus.last" class="text-xs text-gray-400">
        {{ lastStatus.last.operationReason }} · {{ fmtTime(lastStatus.last.operationTime) }}
      </span>
      <el-input v-model="controlForm.reason" placeholder="操作原因（可选）" class="w-[240px]" />
      <el-button type="primary" @click="control(true)"><el-icon><VideoPlay /></el-icon>开启喷淋</el-button>
      <el-button @click="control(false)"><el-icon><VideoPause /></el-icon>关闭喷淋</el-button>
      <span class="text-xs text-gray-400">手动操作会写入喷淋记录并同步设备启停状态</span>
    </div>

    <div class="card p-4">
      <div class="mb-3 flex flex-wrap items-center gap-2">
        <el-select v-model="query.operationType" placeholder="操作类型" clearable class="w-[140px]" @change="search">
          <el-option label="启动" value="1" />
          <el-option label="关闭" value="0" />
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
        <el-button type="primary" @click="search">搜索</el-button>
        <el-button @click="reset">重置</el-button>
        <el-switch v-model="autoRefresh" class="ml-auto" active-text="自动刷新" />
      </div>

      <el-table :data="rows" size="small" v-loading="loading">
        <el-table-column type="index" label="序号" width="60" align="center" :index="(i) => (page - 1) * limit + i + 1" />
        <el-table-column prop="assetName" label="设备名称" min-width="140" />
        <el-table-column prop="locationName" label="位置" min-width="130" show-overflow-tooltip />
        <el-table-column label="触发类型" width="100" align="center">
          <template #default="{ row }">
            <el-tag size="small" :type="row.triggerType === 1 ? 'warning' : 'info'" effect="light">
              {{ row.triggerType === 1 ? '监测触发' : '定时/手动' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="85" align="center">
          <template #default="{ row }">
            <span :class="String(row.operationType) === '1' ? 'text-red-500' : 'text-green-600'">
              {{ String(row.operationType) === '1' ? '启动' : '关闭' }}
            </span>
          </template>
        </el-table-column>
        <el-table-column prop="operationReason" label="操作原因" min-width="260" show-overflow-tooltip />
        <el-table-column label="操作时间" width="170">
          <template #default="{ row }">{{ fmtTime(row.operationTime) }}</template>
        </el-table-column>
      </el-table>

      <el-pagination
        v-model:current-page="page"
        v-model:page-size="limit"
        :total="total"
        :page-sizes="[10, 20, 50]"
        layout="total, sizes, prev, pager, next"
        @size-change="load"
        @current-change="load"
      />
    </div>
  </div>
</template>

<script setup>
import { onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import PageHeader from '@/components/PageHeader.vue'
import { sprayRecords, controlSpray, sprayLastStatus } from '@/api/spray'
import { assetOptions } from '@/api/equipment'
import { fmtTime } from '@/utils/format'

const rows = ref([])
const sprayAssets = ref([])
const total = ref(0)
const page = ref(1)
const limit = ref(10)
const loading = ref(false)
const dateRange = ref([])
const query = reactive({ operationType: '' })
const controlForm = reactive({ equipmentId: null, reason: '' })
const lastStatus = ref({})
const autoRefresh = ref(true)
let timer = null

async function load(silent = false) {
  if (!silent) loading.value = true
  try {
    const params = { page: page.value, limit: limit.value, operationType: query.operationType }
    if (dateRange.value?.length === 2) {
      params.startTime = `${dateRange.value[0]} 00:00:00`
      params.endTime = `${dateRange.value[1]} 23:59:59`
    }
    const data = await sprayRecords(params)
    rows.value = data.records || []
    total.value = data.total || 0
  } finally {
    if (!silent) loading.value = false
  }
}

function search() {
  page.value = 1
  load()
}

function reset() {
  query.operationType = ''
  dateRange.value = []
  page.value = 1
  load()
}

async function loadStatus() {
  if (!controlForm.equipmentId) return
  try {
    lastStatus.value = (await sprayLastStatus(controlForm.equipmentId)) || {}
  } catch (e) {
    lastStatus.value = {}
  }
}

async function control(on) {
  if (!controlForm.equipmentId) {
    ElMessage.warning('请选择喷淋设备')
    return
  }
  await controlSpray({
    equipmentId: controlForm.equipmentId,
    on,
    operationType: on ? '1' : '0',
    reason: controlForm.reason || (on ? '手动开启喷淋' : '手动关闭喷淋')
  })
  ElMessage.success(on ? '喷淋已开启' : '喷淋已关闭')
  load()
  loadStatus()
}

onMounted(async () => {
  try {
    const list = (await assetOptions(137)) || []
    sprayAssets.value = list
    if (list.length) controlForm.equipmentId = list[0].assetId
  } catch (e) {
    // ignore
  }
  load()
  loadStatus()
  timer = setInterval(() => {
    if (autoRefresh.value) {
      load(true)
      loadStatus()
    }
  }, 30000)
})
onBeforeUnmount(() => timer && clearInterval(timer))
</script>
