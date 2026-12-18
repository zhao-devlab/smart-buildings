<template>
  <div class="page">
    <PageHeader group="施工场地" title="风险识别设置" />

    <div class="card p-4">
      <div class="mb-3 flex flex-wrap items-center gap-2">
        <el-input v-model="query.keyword" placeholder="设备名称/编号" clearable class="w-[200px]" @keyup.enter="load" />
        <el-button type="primary" @click="load"><el-icon><Search /></el-icon>搜索</el-button>
        <el-button @click="reset">重置</el-button>
      </div>

      <el-table :data="rows" size="small" v-loading="loading">
        <el-table-column type="index" label="序号" width="60" align="center" />
        <el-table-column prop="assetName" label="设备名称" min-width="160" />
        <el-table-column prop="assetCode" label="设备编号" width="120" />
        <el-table-column label="推流码 / 播放地址" width="180" show-overflow-tooltip>
          <template #default="{ row }">{{ row.wvpOpenUrl || row.assetCode || '--' }}</template>
        </el-table-column>
        <el-table-column label="AI识别类别" min-width="320">
          <template #default="{ row }">
            <span v-for="code in splitTypes(row.aiMonitorType)" :key="code" class="mr-1 inline-block rounded bg-blue-50 px-2 py-0.5 text-[11px] text-blue-600">
              {{ typeName(code) }}
            </span>
            <span v-if="!splitTypes(row.aiMonitorType).length" class="text-gray-400">未配置</span>
          </template>
        </el-table-column>
        <el-table-column label="设备状态" width="95" align="center">
          <template #default="{ row }">
            <el-tag size="small" :type="String(row.status) === '1' ? 'success' : 'danger'" effect="light">
              {{ String(row.status) === '1' ? '在线' : '离线' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="90" align="center">
          <template #default="{ row }">
            <el-button link type="primary" size="small" @click="openEdit(row)">修改</el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <el-dialog v-model="visible" title="修改风险识别配置" width="560px" destroy-on-close>
      <el-form :model="form" label-width="110px">
        <el-form-item label="设备名称">
          <el-input v-model="form.assetName" disabled />
        </el-form-item>
        <el-form-item label="设备编号">
          <el-input v-model="form.assetCode" disabled />
        </el-form-item>
        <el-form-item label="推流码 / 播放地址">
          <el-input
            v-model="form.wvpOpenUrl"
            placeholder="推流码（如 live01）或完整 HLS 地址；留空则按设备编号拼接"
          />
        </el-form-item>
        <el-form-item label="AI识别类别">
          <el-checkbox-group v-model="form.aiCodes">
            <el-checkbox v-for="item in aiTypes" :key="item.value" :value="item.value">{{ item.label }}</el-checkbox>
          </el-checkbox-group>
        </el-form-item>
        <el-form-item label="设备状态">
          <el-radio-group v-model="form.status">
            <el-radio value="1">在线</el-radio>
            <el-radio value="0">离线</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="是否启用">
          <el-radio-group v-model="form.isEnable">
            <el-radio value="1">启用</el-radio>
            <el-radio value="0">禁用</el-radio>
          </el-radio-group>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="visible = false">取消</el-button>
        <el-button type="primary" @click="save">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import PageHeader from '@/components/PageHeader.vue'
import { cameraList, cameraUpdate } from '@/api/alert'

const rows = ref([])
const loading = ref(false)
const visible = ref(false)
const query = reactive({ keyword: '' })
const form = reactive({
  id: null,
  assetName: '',
  assetCode: '',
  wvpOpenUrl: '',
  aiCodes: [],
  status: '1',
  isEnable: '1'
})

const aiTypes = [
  { label: '未戴安全帽', value: '1' },
  { label: '未穿安全衣', value: '2' },
  { label: '工作现场抽烟', value: '3' },
  { label: '夜间施工', value: '4' },
  { label: '工作现场明火', value: '5' }
]

const typeName = (code) => aiTypes.find((i) => i.value === String(code))?.label || `类型${code}`
const splitTypes = (value) => (value ? String(value).split(',').filter(Boolean) : [])

async function load() {
  loading.value = true
  try {
    const data = await cameraList({ keyword: query.keyword, page: 1, limit: 100 })
    rows.value = data.records || []
  } finally {
    loading.value = false
  }
}

function reset() {
  query.keyword = ''
  load()
}

function openEdit(row) {
  Object.assign(form, {
    id: row.id,
    assetName: row.assetName,
    assetCode: row.assetCode,
    wvpOpenUrl: row.wvpOpenUrl || row.assetCode || '',
    aiCodes: splitTypes(row.aiMonitorType),
    status: String(row.status || '0'),
    isEnable: String(row.isEnable || '1')
  })
  visible.value = true
}

async function save() {
  await cameraUpdate({
    id: form.id,
    aiMonitorType: form.aiCodes.join(','),
    status: form.status,
    isEnable: form.isEnable,
    wvpOpenUrl: form.wvpOpenUrl
  })
  ElMessage.success('保存成功')
  visible.value = false
  load()
}

onMounted(load)
</script>
