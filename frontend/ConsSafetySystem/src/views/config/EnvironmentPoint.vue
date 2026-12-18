<template>
  <div class="page">
    <PageHeader group="监测配置" title="环境监测管理" />

    <div class="card p-4">
      <div class="mb-3 flex items-center justify-between">
        <div class="panel-title">环境监测点阈值配置</div>
        <span class="text-xs text-gray-400">环境设备通过 TCP 上报后按以下阈值自动生成预警/报警</span>
      </div>

      <el-table :data="rows" size="small" v-loading="loading">
        <el-table-column type="index" label="序号" width="60" align="center" />
        <el-table-column prop="pointCode" label="监测点编号" min-width="110" />
        <el-table-column prop="pointName" label="监测点名称" min-width="110" />
        <el-table-column prop="deviceCode" label="设备编号" min-width="100" />
        <el-table-column prop="unit" label="单位" width="90" />
        <el-table-column prop="warnUpper" label="预警上限" width="100" align="center" />
        <el-table-column prop="warnLower" label="预警下限" width="100" align="center" />
        <el-table-column prop="alarmUpper" label="报警上限" width="100" align="center" />
        <el-table-column prop="alarmLower" label="报警下限" width="100" align="center" />
        <el-table-column prop="updateTime" label="更新时间" width="160" />
        <el-table-column label="操作" width="90" align="center">
          <template #default="{ row }">
            <el-button link type="primary" size="small" @click="openEdit(row)">修改</el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <el-dialog v-model="visible" title="修改环境监测点" width="520px" destroy-on-close>
      <el-form :model="form" label-width="100px">
        <el-form-item label="监测点编号">
          <el-input v-model="form.pointCode" disabled />
        </el-form-item>
        <el-form-item label="监测点名称">
          <el-input v-model="form.pointName" />
        </el-form-item>
        <el-form-item label="单位">
          <el-input v-model="form.unit" />
        </el-form-item>
        <el-form-item label="预警上限">
          <el-input-number v-model="form.warnUpper" :precision="2" class="w-full" />
        </el-form-item>
        <el-form-item label="预警下限">
          <el-input-number v-model="form.warnLower" :precision="2" class="w-full" />
        </el-form-item>
        <el-form-item label="报警上限">
          <el-input-number v-model="form.alarmUpper" :precision="2" class="w-full" />
        </el-form-item>
        <el-form-item label="报警下限">
          <el-input-number v-model="form.alarmLower" :precision="2" class="w-full" />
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
import { envPointList, envPointUpdate } from '@/api/monitor'

const rows = ref([])
const visible = ref(false)
const loading = ref(false)
const form = reactive({})

async function load() {
  loading.value = true
  try {
    rows.value = (await envPointList()) || []
  } finally {
    loading.value = false
  }
}

function openEdit(row) {
  Object.assign(form, row)
  visible.value = true
}

async function save() {
  await envPointUpdate({ ...form })
  ElMessage.success('保存成功')
  visible.value = false
  load()
}

onMounted(load)
</script>
