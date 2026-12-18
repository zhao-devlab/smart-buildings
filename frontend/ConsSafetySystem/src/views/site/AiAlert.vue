<template>
  <div class="page">
    <PageHeader group="施工场地" title="AI风险识别与处理" />

    <div class="card p-4">
      <div class="mb-3 flex flex-wrap items-center gap-2">
        <el-select v-model="query.equipmentId" placeholder="设备名称" clearable filterable class="w-[200px]">
          <el-option v-for="item in cameras" :key="item.assetId" :label="item.assetName" :value="item.assetId" />
        </el-select>
        <el-select v-model="query.alertType" placeholder="报警类型" clearable class="w-[150px]">
          <el-option v-for="item in aiTypes" :key="item" :label="item" :value="item" />
        </el-select>
        <el-select v-model="query.alertStatus" placeholder="处理状态" clearable class="w-[130px]">
          <el-option label="未处理" value="1" />
          <el-option label="处理中" value="2" />
          <el-option label="已处理" value="3" />
        </el-select>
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
        <el-button @click="reset"><el-icon><RefreshLeft /></el-icon>重置</el-button>
        <el-button type="primary" plain :disabled="!selection.length" @click="openBatch">
          批量处理{{ selection.length ? `(${selection.length})` : '' }}
        </el-button>
        <el-switch v-model="autoRefresh" active-text="自动刷新" />
        <span class="ml-1 text-xs text-gray-400">视频 AI 自动识别并在现场监控页实时展示</span>
      </div>

      <el-table ref="tableRef" :data="rows" size="small" v-loading="loading" @selection-change="onSelectionChange">
        <el-table-column type="selection" width="42" />
        <el-table-column type="index" label="序号" width="60" align="center" :index="(i) => (page - 1) * limit + i + 1" />
        <el-table-column prop="assetCode" label="设备编号" width="110" />
        <el-table-column prop="assetName" label="设备名称" min-width="140" />
        <el-table-column label="报警时间" width="165">
          <template #default="{ row }">{{ fmtTime(row.alertTime) }}</template>
        </el-table-column>
        <el-table-column label="报警类型" width="125" align="center">
          <template #default="{ row }">
            <el-tag size="small" type="danger" effect="light">{{ row.alertType }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="风险等级" width="90" align="center">
          <template #default="{ row }">
            <el-tag size="small" :type="riskTagType(row.alertType)" effect="plain">{{ riskLevel(row.alertType) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="alertContent" label="报警内容" min-width="260" show-overflow-tooltip />
        <el-table-column label="处理状态" width="120" align="center">
          <template #default="{ row }">
            <span :class="row.alertStatus === '3' ? 'text-green-600' : 'text-red-500'">
              {{ row.alertStatus === '3' ? '已处理' : row.alertStatus === '2' ? '处理中' : '未处理' }}
            </span>
            <el-tag v-if="isOverdue(row)" size="small" type="danger" effect="plain" class="ml-1">超时</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="handleBy" label="处理人" width="85" align="center" />
        <el-table-column label="处理时间" width="165">
          <template #default="{ row }">{{ fmtTime(row.handleTime) }}</template>
        </el-table-column>
        <el-table-column prop="handleContent" label="处理内容" min-width="160" show-overflow-tooltip />
        <el-table-column label="操作" width="110" align="center">
          <template #default="{ row }">
            <el-button link type="primary" size="small" @click="openDetail(row)">详情</el-button>
            <el-button link type="success" size="small" @click="openHandle(row)">
              {{ row.alertStatus === '3' ? '查看' : '处理' }}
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

    <!-- 详情 -->
    <el-dialog v-model="detailVisible" title="告警详情" width="640px" destroy-on-close>
      <div class="flex justify-center overflow-hidden rounded-lg border border-gray-200 bg-slate-900">
        <img :src="imageUrl(current.alertImg)" class="max-h-[360px] w-full object-contain" alt="告警抓拍" />
      </div>
      <div class="mt-3 space-y-2 text-sm text-gray-600">
        <div class="flex justify-between"><span class="text-gray-400">设备</span><span>{{ current.assetName }}</span></div>
        <div class="flex justify-between"><span class="text-gray-400">报警类型</span><span>{{ current.alertType }}</span></div>
        <div class="flex justify-between"><span class="text-gray-400">报警时间</span><span>{{ fmtTime(current.alertTime) }}</span></div>
        <div class="flex justify-between"><span class="text-gray-400">报警内容</span><span>{{ current.alertContent }}</span></div>
      </div>
    </el-dialog>

    <!-- 处理 -->
    <el-dialog v-model="handleVisible" :title="batchMode ? '批量处理 AI 告警' : '告警处理'" width="560px" destroy-on-close>
      <div v-if="batchMode" class="mb-3 rounded-lg bg-blue-50 p-3 text-sm text-blue-700">
        已选择 {{ batchIds.length }} 条未处理 AI 告警，将统一填写处理内容。
      </div>
      <div v-else class="mb-3 rounded-lg bg-slate-50 p-3 text-sm text-gray-600">{{ current.alertContent }}</div>
      <div class="mb-2 flex flex-wrap gap-1">
        <el-button size="small" @click="fillContent('已现场制止并整改')">现场整改</el-button>
        <el-button size="small" @click="fillContent('已通知班组负责人处理')">通知班组</el-button>
        <el-button size="small" @click="fillContent('核实为误报，已忽略')">误报</el-button>
      </div>
      <el-form :model="handleForm" label-width="90px">
        <el-form-item label="处理人"><el-input v-model="handleForm.handleBy" /></el-form-item>
        <el-form-item label="处理内容" required>
          <el-input v-model="handleForm.handleContent" type="textarea" :rows="3" placeholder="请填写现场处理情况" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="handleVisible = false">取消</el-button>
        <el-button type="primary" @click="submitHandle">提交</el-button>
      </template>
    </el-dialog>

  </div>
</template>

<script setup>
import { onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import PageHeader from '@/components/PageHeader.vue'
import { aiAlertList, batchHandleAiAlerts, cameraList, handleAiAlert } from '@/api/alert'
import { fmtTime } from '@/utils/format'

const rows = ref([])
const cameras = ref([])
const total = ref(0)
const page = ref(1)
const limit = ref(10)
const loading = ref(false)
const detailVisible = ref(false)
const handleVisible = ref(false)
const current = ref({})
const dateRange = ref([])
const query = reactive({ equipmentId: null, alertType: '', alertStatus: '1' })
const handleForm = reactive({ handleBy: '', handleContent: '' })
const tableRef = ref(null)
const selection = ref([])
const batchMode = ref(false)
const batchIds = ref([])
const autoRefresh = ref(true)
let timer = null
let loadSeq = 0

const aiTypes = ['未戴安全帽', '未穿安全衣', '工作现场抽烟', '夜间施工', '工作现场明火']

function imageUrl(path) {
  if (!path) return ''
  if (path.startsWith('http')) return path
  return `http://${import.meta.env.VITE_APP_Address}${path}`
}

async function load(silent = false) {
  if (!silent) loading.value = true
  const seq = ++loadSeq
  try {
    const params = { page: page.value, limit: limit.value, ...query }
    if (dateRange.value?.length === 2) {
      params.startTime = `${dateRange.value[0]} 00:00:00`
      params.endTime = `${dateRange.value[1]} 23:59:59`
    }
    const data = await aiAlertList(params)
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
  Object.assign(query, { equipmentId: null, alertType: '', alertStatus: '1' })
  dateRange.value = []
  page.value = 1
  load()
}

function riskLevel(type) {
  const name = String(type || '')
  if (name.includes('明火')) return '高危'
  if (name.includes('安全帽') || name.includes('安全衣') || name.includes('夜间')) return '中危'
  return '低危'
}

function riskTagType(type) {
  const level = riskLevel(type)
  if (level === '高危') return 'danger'
  if (level === '中危') return 'warning'
  return 'info'
}

function isOverdue(row) {
  if (row.alertStatus === '3' || !row.alertTime) return false
  const time = new Date(String(row.alertTime).replace(' ', 'T')).getTime()
  return Number.isFinite(time) && Date.now() - time > 30 * 60 * 1000
}

function onSelectionChange(rows) {
  selection.value = rows
}

function fillContent(content) {
  handleForm.handleContent = content
}

function openDetail(row) {
  current.value = row
  detailVisible.value = true
}

function openHandle(row) {
  batchMode.value = false
  batchIds.value = []
  current.value = row
  Object.assign(handleForm, { handleBy: row.handleBy || '管理员', handleContent: row.handleContent || '' })
  handleVisible.value = true
}

function openBatch() {
  const ids = selection.value.filter((row) => row.alertStatus !== '3').map((row) => row.id)
  if (!ids.length) {
    ElMessage.warning('请选择未处理的告警')
    return
  }
  batchMode.value = true
  batchIds.value = ids
  current.value = {}
  Object.assign(handleForm, { handleBy: '管理员', handleContent: '' })
  handleVisible.value = true
}

async function submitHandle() {
  if (!handleForm.handleContent.trim()) {
    ElMessage.warning('请填写处理内容')
    return
  }
  const payload = {
    handleBy: handleForm.handleBy || '管理员',
    handleContent: handleForm.handleContent,
    alertStatus: '3'
  }
  const ids = batchMode.value ? [...batchIds.value] : [current.value.id]
  if (batchMode.value) {
    const count = await batchHandleAiAlerts({ ids: batchIds.value, ...payload })
    ElMessage.success(`已处理 ${count} 条告警，未处理列表已刷新`)
  } else {
    await handleAiAlert({ id: current.value.id, ...payload })
    ElMessage.success(`已处理：${current.value.assetName || ''} ${current.value.alertType || ''}`)
  }
  // 先更新本地列表，确保刷新返回前不会继续显示“未处理”
  if (String(query.alertStatus) === '1' || String(query.alertStatus) === '2') {
    rows.value = rows.value.filter((row) => !ids.includes(row.id))
    total.value = Math.max(0, Number(total.value || 0) - ids.length)
  } else {
    const handleTime = new Date().toISOString().replace('T', ' ').slice(0, 19)
    rows.value = rows.value.map((row) => ids.includes(row.id)
      ? { ...row, alertStatus: '3', handleBy: payload.handleBy, handleContent: payload.handleContent, handleTime }
      : row)
  }
  handleVisible.value = false
  tableRef.value?.clearSelection()
  selection.value = []
  load()
}

onMounted(async () => {
  try {
    const data = await cameraList({ page: 1, limit: 100 })
    cameras.value = data.records || []
  } catch (e) {
    // ignore
  }
  load()
  timer = setInterval(() => {
    if (autoRefresh.value && !handleVisible.value && !detailVisible.value && !selection.value.length) {
      load(true)
    }
  }, 20000)
})
onBeforeUnmount(() => timer && clearInterval(timer))
</script>
