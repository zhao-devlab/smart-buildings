<template>
  <div class="page">
    <PageHeader group="施工场地" title="视频模拟">
      <el-button type="primary" :loading="batchLoading" @click="startAll"><el-icon><VideoPlay /></el-icon>全部启动</el-button>
      <el-button :loading="batchLoading" @click="stopAll"><el-icon><VideoPause /></el-icon>全部停止</el-button>
      <el-button @click="refreshAll"><el-icon><Refresh /></el-icon>刷新</el-button>
      <el-button @click="goMonitor"><el-icon><Monitor /></el-icon>打开现场监控</el-button>
    </PageHeader>

    <el-alert
      v-if="systemAlert"
      :title="systemAlert"
      :type="systemAlertType"
      :closable="false"
      show-icon
      class="mb-3"
    />

    <div class="card p-4">
      <div class="mb-3 flex flex-wrap items-center gap-2">
        <span class="text-xs text-gray-500">
          运行 <b class="text-green-600">{{ runningCount }}</b>
          / 启用 <b class="text-blue-600">{{ enabledCount }}</b>
          / 在线 <b class="text-slate-700">{{ onlineCount }}</b>
        </span>
        <el-tag v-if="system?.rtmpBaseUrl" size="small" effect="plain">{{ system.rtmpBaseUrl }}</el-tag>
        <span class="text-xs text-gray-400">视频流由后端启动 FFmpeg 推送，在线状态和 AI 识别与真实摄像头一致</span>
        <el-switch v-model="autoRefresh" class="ml-auto" active-text="自动刷新" />
      </div>

      <el-table :data="rows" size="small" v-loading="loading">
        <el-table-column type="index" label="序号" width="60" align="center" />
        <el-table-column label="设备" min-width="180">
          <template #default="{ row }">
            <div class="font-medium text-slate-700">{{ row.assetName || '--' }}</div>
            <div class="text-xs text-gray-400">{{ row.assetCode || '--' }} · {{ row.locationName || '未配置位置' }}</div>
          </template>
        </el-table-column>
        <el-table-column label="推流码" width="120" show-overflow-tooltip>
          <template #default="{ row }">{{ row.streamKey || '--' }}</template>
        </el-table-column>
        <el-table-column label="视频源" min-width="170" show-overflow-tooltip>
          <template #default="{ row }">
            <span>{{ sourceName(row.sourceEffective) }}</span>
            <div v-if="row.source" class="text-[11px] text-gray-400">{{ row.source }}</div>
            <div v-else class="text-[11px] text-gray-400">内置演示视频</div>
          </template>
        </el-table-column>
        <el-table-column label="AI识别" min-width="170">
          <template #default="{ row }">
            <el-tag v-for="label in aiLabels(row.aiMonitorType)" :key="label" size="small" effect="plain" class="mr-1 mb-1">
              {{ label }}
            </el-tag>
            <span v-if="!aiLabels(row.aiMonitorType).length" class="text-xs text-gray-400">未配置</span>
          </template>
        </el-table-column>
        <el-table-column label="模拟状态" width="105" align="center">
          <template #default="{ row }">
            <el-tooltip :disabled="!row.lastError" :content="row.lastError || ''" placement="top">
              <el-tag size="small" :type="statusType(row.simStatus)" effect="light">
                {{ statusText(row.simStatus) }}
              </el-tag>
            </el-tooltip>
            <div v-if="row.pid" class="mt-1 text-[10px] text-gray-400">PID {{ row.pid }}</div>
          </template>
        </el-table-column>
        <el-table-column label="摄像头状态" width="105" align="center">
          <template #default="{ row }">
            <el-tag size="small" :type="String(row.cameraStatus) === '1' ? 'success' : 'danger'" effect="light">
              {{ String(row.cameraStatus) === '1' ? '在线' : '离线' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="自动启动" width="90" align="center">
          <template #default="{ row }">
            <el-tag size="small" :type="String(row.autoStart) === '1' ? 'success' : 'info'" effect="plain">
              {{ String(row.autoStart) === '1' ? '是' : '否' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="235" align="center">
          <template #default="{ row }">
            <el-button
              link
              type="primary"
              size="small"
              :loading="actionLoading[row.cameraId] === 'start'"
              :disabled="String(row.simEnabled) !== '1' || isActive(row)"
              @click="startOne(row)"
            >启动</el-button>
            <el-button
              link
              type="warning"
              size="small"
              :loading="actionLoading[row.cameraId] === 'stop'"
              :disabled="!row.processAlive"
              @click="stopOne(row)"
            >停止</el-button>
            <el-button
              link
              type="success"
              size="small"
              :loading="actionLoading[row.cameraId] === 'restart'"
              :disabled="String(row.simEnabled) !== '1'"
              @click="restartOne(row)"
            >重启</el-button>
            <el-button link type="primary" size="small" @click="openConfig(row)">配置</el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <el-dialog v-model="visible" title="视频模拟配置" width="640px" destroy-on-close>
      <el-form :model="form" label-width="105px">
        <el-form-item label="摄像头">
          <el-input :model-value="`${form.assetName || ''}（${form.assetCode || ''}）`" disabled />
        </el-form-item>
        <el-form-item label="推流码">
          <el-input v-model="form.streamKey" placeholder="如 test1，仅支持字母、数字、下划线、短横线" @input="updateHlsUrl" />
          <div class="mt-1 text-xs text-gray-400">保存后会同步到摄像头推流码，现场监控按此地址播放 HLS</div>
        </el-form-item>
        <el-form-item label="视频源">
          <el-select
            v-model="form.source"
            filterable
            allow-create
            default-first-option
            clearable
            placeholder="留空使用内置演示视频，也可填本地路径/RTSP/RTMP/HTTP"
            class="w-full"
          >
            <el-option v-for="item in sources" :key="item.path" :label="item.name" :value="item.path" />
          </el-select>
          <div class="mt-1 text-xs text-gray-400">支持 mp4/flv/mov/mkv/ts/avi，或 rtsp://、rtmp://、http(s):// 地址</div>
        </el-form-item>
        <el-form-item label="启用模拟">
          <el-switch v-model="form.enabled" active-value="1" inactive-value="0" />
        </el-form-item>
        <el-form-item label="自动启动">
          <el-switch v-model="form.autoStart" active-value="1" inactive-value="0" />
          <span class="ml-2 text-xs text-gray-400">后端启动时自动拉起该路推流</span>
        </el-form-item>
        <el-form-item label="循环播放">
          <el-switch v-model="form.loopPlay" active-value="1" inactive-value="0" :disabled="isNetwork(form.source)" />
          <span class="ml-2 text-xs text-gray-400">本地文件有效；网络流不循环</span>
        </el-form-item>
        <el-form-item label="HLS地址">
          <el-input :model-value="form.hlsUrl" readonly />
        </el-form-item>
        <el-form-item label="AI识别类别">
          <div>
            <el-tag v-for="label in aiLabels(form.aiMonitorType)" :key="label" size="small" effect="plain" class="mr-1 mb-1">
              {{ label }}
            </el-tag>
            <span v-if="!aiLabels(form.aiMonitorType).length" class="text-xs text-gray-400">未配置</span>
            <el-button link type="primary" size="small" class="ml-2" @click="goRiskSetting">去配置</el-button>
          </div>
        </el-form-item>
        <el-form-item label="运行日志">
          <el-input :model-value="form.logPath" readonly />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="visible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="saveConfig">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import PageHeader from '@/components/PageHeader.vue'
import {
  simulationList,
  simulationRestart,
  simulationSave,
  simulationSources,
  simulationStart,
  simulationStartAll,
  simulationStop,
  simulationStopAll,
  simulationSystem
} from '@/api/videoSimulation'

const router = useRouter()
const rows = ref([])
const sources = ref([])
const system = ref({})
const loading = ref(false)
const batchLoading = ref(false)
const saving = ref(false)
const visible = ref(false)
const autoRefresh = ref(true)
const actionLoading = reactive({})
let timer = null

const aiTypes = {
  1: '未戴安全帽',
  2: '未穿安全衣',
  3: '工作现场抽烟',
  4: '夜间施工',
  5: '工作现场明火',
  6: '工作现场明火'
}

const form = reactive({
  cameraId: null,
  assetName: '',
  assetCode: '',
  aiMonitorType: '',
  streamKey: '',
  source: '',
  enabled: '1',
  autoStart: '0',
  loopPlay: '1',
  hlsUrl: '',
  logPath: ''
})

const runningCount = computed(() => rows.value.filter((row) => row.processAlive || row.simStatus === 'running').length)
const enabledCount = computed(() => rows.value.filter((row) => String(row.simEnabled) === '1').length)
const onlineCount = computed(() => rows.value.filter((row) => String(row.cameraStatus) === '1').length)

const systemAlert = computed(() => {
  if (!system.value || system.value.ffmpeg === undefined) return ''
  const problems = []
  if (!system.value.ffmpeg) problems.push('FFmpeg 不可用')
  if (!system.value.nginx) problems.push('nginx-rtmp 1935 未启动')
  if (!system.value.ai) problems.push('AI 服务未启动（视频可播放，但不会产生 AI 告警）')
  return problems.length ? problems.join('；') : ''
})
const systemAlertType = computed(() => {
  if (!system.value?.ffmpeg || !system.value?.nginx) return 'error'
  return 'warning'
})

function statusType(status) {
  if (status === 'running') return 'success'
  if (status === 'starting') return 'warning'
  if (status === 'error') return 'danger'
  return 'info'
}

function statusText(status) {
  return { running: '运行中', starting: '启动中', error: '异常', stopped: '已停止' }[status] || '已停止'
}

function isActive(row) {
  return row.processAlive || row.simStatus === 'running' || row.simStatus === 'starting'
}

function sourceName(path) {
  const text = String(path || '')
  if (!text) return '内置演示视频'
  const parts = text.split(/[\\/]/)
  return parts[parts.length - 1] || text
}

function splitTypes(value) {
  return value ? String(value).split(',').filter(Boolean) : []
}

function aiTypeName(code) {
  return aiTypes[String(code)] || `类型${code}`
}

function aiLabels(value) {
  const labels = []
  for (const code of splitTypes(value)) {
    const label = aiTypeName(code)
    if (!labels.includes(label)) labels.push(label)
  }
  return labels
}

function isNetwork(source) {
  return /^(https?|rtsp|rtmp):\/\//i.test(String(source || ''))
}

function updateHlsUrl() {
  const key = String(form.streamKey || '').trim()
  if (!/^[A-Za-z0-9_-]{1,64}$/.test(key) || !system.value?.hlsBaseUrl) {
    form.hlsUrl = ''
    return
  }
  form.hlsUrl = `${String(system.value.hlsBaseUrl).replace(/\/+$/, '')}/${key}/index.m3u8`
}

async function load(silent = false) {
  if (!silent) loading.value = true
  try {
    const [list, status] = await Promise.all([simulationList(), simulationSystem()])
    rows.value = list || []
    system.value = status || {}
  } finally {
    if (!silent) loading.value = false
  }
}

async function refreshAll() {
  await load()
  ElMessage.success('已刷新')
}

function openConfig(row) {
  const existing = String(row.streamKey || row.wvpOpenUrl || '')
  const key = existing && !existing.includes('://') ? existing : (row.assetCode || '')
  Object.assign(form, {
    cameraId: row.cameraId,
    assetName: row.assetName,
    assetCode: row.assetCode,
    aiMonitorType: row.aiMonitorType,
    streamKey: key,
    source: row.source || '',
    enabled: String(row.simEnabled ?? '1'),
    autoStart: String(row.autoStart ?? '0'),
    loopPlay: String(row.loopPlay ?? '1'),
    hlsUrl: row.hlsUrl || '',
    logPath: row.logPath || ''
  })
  updateHlsUrl()
  visible.value = true
}

async function saveConfig() {
  if (!/^[A-Za-z0-9_-]{1,64}$/.test(String(form.streamKey || '').trim())) {
    ElMessage.warning('推流码只能包含字母、数字、下划线或短横线')
    return
  }
  saving.value = true
  try {
    await simulationSave({
      cameraId: form.cameraId,
      streamKey: form.streamKey.trim(),
      source: form.source || '',
      enabled: form.enabled,
      autoStart: form.autoStart,
      loopPlay: form.loopPlay
    })
    ElMessage.success('保存成功')
    visible.value = false
    await load()
  } finally {
    saving.value = false
  }
}

async function startOne(row) {
  actionLoading[row.cameraId] = 'start'
  try {
    await simulationStart(row.cameraId)
    ElMessage.success(`${row.assetName || '摄像头'} 推流已启动`)
    await load(true)
  } finally {
    delete actionLoading[row.cameraId]
  }
}

async function stopOne(row) {
  actionLoading[row.cameraId] = 'stop'
  try {
    await simulationStop(row.cameraId)
    ElMessage.success(`${row.assetName || '摄像头'} 推流已停止`)
    await load(true)
  } finally {
    delete actionLoading[row.cameraId]
  }
}

async function restartOne(row) {
  actionLoading[row.cameraId] = 'restart'
  try {
    await simulationRestart(row.cameraId)
    ElMessage.success(`${row.assetName || '摄像头'} 推流已重启`)
    await load(true)
  } finally {
    delete actionLoading[row.cameraId]
  }
}

async function startAll() {
  batchLoading.value = true
  try {
    const result = await simulationStartAll()
    const failed = Number(result?.failed || 0)
    ElMessage[failed ? 'warning' : 'success'](
      `已启动 ${result?.started || 0} 路${failed ? `，失败 ${failed} 路` : ''}`
    )
    await load(true)
  } finally {
    batchLoading.value = false
  }
}

async function stopAll() {
  await ElMessageBox.confirm('确定停止所有正在运行的模拟视频流吗？', '提示', { type: 'warning' })
  batchLoading.value = true
  try {
    const result = await simulationStopAll()
    ElMessage.success(`已停止 ${result?.stopped || 0} 路模拟视频`)
    await load(true)
  } finally {
    batchLoading.value = false
  }
}

function goMonitor() {
  router.push('/home/camera')
}

function goRiskSetting() {
  visible.value = false
  router.push('/home/risk-setting')
}

onMounted(async () => {
  try {
    sources.value = (await simulationSources()) || []
  } catch (e) {
    // ignore
  }
  await load()
  timer = setInterval(() => {
    if (autoRefresh.value && !visible.value && !Object.keys(actionLoading).length) {
      load(true)
    }
  }, 10000)
})
onBeforeUnmount(() => timer && clearInterval(timer))
</script>
