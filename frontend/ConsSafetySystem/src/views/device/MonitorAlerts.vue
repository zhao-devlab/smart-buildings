<template>
  <div class="page">
    <PageHeader group="施工设备" title="监测报警记录" />

    <div class="card p-4">
      <div class="mb-3 flex flex-wrap items-center gap-2">
        <el-select v-model="query.monitorAlertType" placeholder="报警类型" clearable class="w-[150px]">
          <el-option label="高支模/基坑" value="1" />
          <el-option label="塔机报警" value="2" />
          <el-option label="升降机报警" value="3" />
          <el-option label="环境报警" value="4" />
        </el-select>
        <el-select v-model="query.alertType" placeholder="提醒类型" clearable class="w-[130px]">
          <el-option label="预警" value="0" />
          <el-option label="报警" value="1" />
        </el-select>
        <el-select v-model="query.handleState" placeholder="处理状态" clearable class="w-[130px]">
          <el-option label="未处理" value="0" />
          <el-option label="已处理" value="1" />
        </el-select>
        <el-input v-model="query.keyword" placeholder="报警内容" clearable class="w-[180px]" @keyup.enter="search" />
        <el-date-picker
          v-model="dateRange"
          type="daterange"
          range-separator="至"
          start-placeholder="开始日期"
          end-placeholder="结束日期"
          value-format="YYYY-MM-DD"
          class="!w-[250px]"
        />
        <el-button type="primary" @click="search"><el-icon><Search /></el-icon>搜索</el-button>
        <el-button @click="reset">重置</el-button>
        <el-button type="primary" plain :disabled="!selection.length" @click="openBatch">
          批量处理{{ selection.length ? `(${selection.length})` : '' }}
        </el-button>
        <el-switch v-model="autoRefresh" class="ml-auto" active-text="自动刷新" />
      </div>

      <el-table ref="tableRef" :data="rows" size="small" v-loading="loading" @selection-change="onSelectionChange">
        <el-table-column type="selection" width="42" />
        <el-table-column type="index" label="序号" width="60" align="center" :index="(i) => (page - 1) * limit + i + 1" />
        <el-table-column label="报警时间" width="165">
          <template #default="{ row }">{{ fmtTime(row.createTime) }}</template>
        </el-table-column>
        <el-table-column label="报警类型" width="110" align="center">
          <template #default="{ row }">{{ typeName(row.monitorAlertType) }}</template>
        </el-table-column>
        <el-table-column label="提醒级别" width="85" align="center">
          <template #default="{ row }">
            <el-tag size="small" :type="row.alertType === '1' ? 'danger' : 'warning'" effect="light">
              {{ row.alertType === '1' ? '报警' : '预警' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="assetName" label="设备名称" min-width="120" show-overflow-tooltip />
        <el-table-column prop="pointName" label="监测点" width="110" show-overflow-tooltip />
        <el-table-column label="监测值" width="100" align="center">
          <template #default="{ row }">
            <span class="font-semibold text-red-500">{{ row.monitorData }}</span>
            <span class="ml-1 text-[10px] text-gray-400">{{ row.unit }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="content" label="报警内容" min-width="280" show-overflow-tooltip />
        <el-table-column label="处理状态" width="120" align="center">
          <template #default="{ row }">
            <span :class="row.handleState === '0' ? 'text-red-500' : 'text-green-600'">
              {{ row.handleState === '0' ? '未处理' : '已处理' }}
            </span>
            <el-tag v-if="isOverdue(row)" size="small" type="danger" effect="plain" class="ml-1">超时</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="handleBy" label="处理人" width="85" align="center" />
        <el-table-column label="操作" width="80" align="center">
          <template #default="{ row }">
            <el-button link type="primary" size="small" @click="openHandle(row)">
              {{ row.handleState === '0' ? '处理' : '详情' }}
            </el-button>
          </template>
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

    <el-dialog v-model="visible" :title="batchMode ? '批量处理报警' : '报警处理'" width="560px" destroy-on-close>
      <div v-if="batchMode" class="mb-3 rounded-lg bg-blue-50 p-3 text-sm text-blue-700">
        已选择 {{ batchIds.length }} 条未处理报警，将统一填写处理措施和结论。
      </div>
      <div v-else class="mb-3 space-y-2 rounded-lg bg-slate-50 p-3 text-sm text-gray-600">
        <div>{{ current.content }}</div>
        <div class="text-xs text-gray-400">
          设备：{{ current.assetName || '--' }} · 监测值：{{ current.monitorData }} {{ current.unit }} ·
          {{ fmtTime(current.createTime) }}
        </div>
      </div>
      <div class="mb-2 flex flex-wrap gap-1">
        <el-button size="small" @click="fillConclusion('已现场整改', '已现场整改并复查')">现场整改</el-button>
        <el-button size="small" @click="fillConclusion('已通知班组整改', '已通知班组，等待整改反馈')">通知班组</el-button>
        <el-button size="small" @click="fillConclusion('误报', '核实为误报，已忽略')">误报</el-button>
      </div>
      <el-form :model="handleForm" label-width="90px">
        <el-form-item label="处理人"><el-input v-model="handleForm.handleBy" /></el-form-item>
        <el-form-item label="处理措施" required>
          <el-input v-model="handleForm.handleMeasures" type="textarea" :rows="2" placeholder="请填写现场采取的措施" />
        </el-form-item>
        <el-form-item label="处理结论"><el-input v-model="handleForm.handleConclu" type="textarea" :rows="2" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="visible = false">取消</el-button>
        <el-button type="primary" @click="submitHandle">提交</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import PageHeader from '@/components/PageHeader.vue'
import { batchHandleMonitorAlerts, handleMonitorAlert, monitorAlertList } from '@/api/alert'
import { fmtTime } from '@/utils/format'

const rows = ref([])
const total = ref(0)
const page = ref(1)
const limit = ref(10)
const loading = ref(false)
const visible = ref(false)
const current = ref({})
const dateRange = ref([])
const query = reactive({ monitorAlertType: '', alertType: '', handleState: '0', keyword: '' })
const handleForm = reactive({ handleBy: '', handleMeasures: '', handleConclu: '' })
const tableRef = ref(null)
const selection = ref([])
const batchMode = ref(false)
const batchIds = ref([])
const autoRefresh = ref(true)
let timer = null
let loadSeq = 0

const typeName = (v) => ({ 1: '高支模/基坑', 2: '塔机监测', 3: '升降机监测', 4: '环境监测' }[String(v)] || '其他')

async function load(silent = false) {
  if (!silent) loading.value = true
  const seq = ++loadSeq
  try {
    const params = { page: page.value, limit: limit.value, ...query }
    if (dateRange.value?.length === 2) {
      params.startTime = `${dateRange.value[0]} 00:00:00`
      params.endTime = `${dateRange.value[1]} 23:59:59`
    }
    const data = await monitorAlertList(params)
    if (seq !== loadSeq) return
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
  Object.assign(query, { monitorAlertType: '', alertType: '', handleState: '0', keyword: '' })
  dateRange.value = []
  page.value = 1
  load()
}

function isOverdue(row) {
  if (row.handleState !== '0' || !row.createTime) return false
  const time = new Date(String(row.createTime).replace(' ', 'T')).getTime()
  return Number.isFinite(time) && Date.now() - time > 30 * 60 * 1000
}

function onSelectionChange(rows) {
  selection.value = rows
}

function fillConclusion(measures, conclusion) {
  handleForm.handleMeasures = measures
  handleForm.handleConclu = conclusion
}

function openHandle(row) {
  batchMode.value = false
  batchIds.value = []
  current.value = row
  Object.assign(handleForm, {
    handleBy: row.handleBy || '管理员',
    handleMeasures: row.handleMeasures || '',
    handleConclu: row.handleConclu || ''
  })
  visible.value = true
}

function openBatch() {
  const ids = selection.value.filter((row) => row.handleState === '0').map((row) => row.id)
  if (!ids.length) {
    ElMessage.warning('请选择未处理的报警')
    return
  }
  batchMode.value = true
  batchIds.value = ids
  current.value = {}
  Object.assign(handleForm, { handleBy: '管理员', handleMeasures: '', handleConclu: '' })
  visible.value = true
}

async function submitHandle() {
  if (!handleForm.handleMeasures.trim()) {
    ElMessage.warning('请填写处理措施')
    return
  }
  const payload = {
    handleBy: handleForm.handleBy || '管理员',
    handleMeasures: handleForm.handleMeasures,
    handleConclu: handleForm.handleConclu,
    handleState: '1'
  }
  const ids = batchMode.value ? [...batchIds.value] : [current.value.id]
  if (batchMode.value) {
    const count = await batchHandleMonitorAlerts({ ids: batchIds.value, ...payload })
    ElMessage.success(`已处理 ${count} 条报警，未处理列表已刷新`)
  } else {
    await handleMonitorAlert({ id: current.value.id, ...payload })
    ElMessage.success(`已处理：${current.value.equipmentName || ''} ${current.value.pointName || ''}`)
  }
  if (String(query.handleState) === '0') {
    rows.value = rows.value.filter((row) => !ids.includes(row.id))
    total.value = Math.max(0, Number(total.value || 0) - ids.length)
  } else {
    const handleTime = new Date().toISOString().replace('T', ' ').slice(0, 19)
    rows.value = rows.value.map((row) => ids.includes(row.id)
      ? { ...row, handleState: '1', handleBy: payload.handleBy, handleMeasures: payload.handleMeasures, handleConclu: payload.handleConclu, handleTime }
      : row)
  }
  visible.value = false
  tableRef.value?.clearSelection()
  selection.value = []
  load()
}

onMounted(() => {
  load()
  timer = setInterval(() => {
    if (autoRefresh.value && !visible.value && !selection.value.length) {
      load(true)
    }
  }, 20000)
})
onBeforeUnmount(() => timer && clearInterval(timer))
</script>
