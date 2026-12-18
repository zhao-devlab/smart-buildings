<template>
  <div class="page">
    <PageHeader group="监测配置" title="设备监测点管理">
      <el-button type="primary" @click="openAdd"><el-icon><Plus /></el-icon>新增</el-button>
    </PageHeader>

    <div class="card p-4">
      <div class="mb-3 flex flex-wrap items-center gap-2">
        <el-select v-model="query.monitorType" placeholder="监测点类型" clearable class="w-[160px]">
          <el-option v-for="item in monitorTypes" :key="item.value" :label="item.label" :value="item.value" />
        </el-select>
        <el-input v-model="query.pointName" placeholder="监测点名称" clearable class="w-[200px]" @keyup.enter="search" />
        <el-button type="primary" @click="search"><el-icon><Search /></el-icon>搜索</el-button>
        <el-button @click="reset">重置</el-button>
      </div>

      <el-table :data="rows" size="small" v-loading="loading">
        <el-table-column type="index" label="序号" width="60" align="center" :index="(i) => (page - 1) * limit + i + 1" />
        <el-table-column label="监测点类型" width="110">
          <template #default="{ row }">{{ typeName(row.monitorType) }}</template>
        </el-table-column>
        <el-table-column prop="pointCode" label="监测点编号" min-width="120" show-overflow-tooltip />
        <el-table-column prop="pointName" label="监测点名称" min-width="120" show-overflow-tooltip />
        <el-table-column prop="assetName" label="设备名称" min-width="120" show-overflow-tooltip />
        <el-table-column prop="unit" label="单位" width="80" />
        <el-table-column prop="warnUpper" label="预警上限阈值" width="110" align="center" />
        <el-table-column prop="warnLower" label="预警下限阈值" width="110" align="center" />
        <el-table-column prop="alarmUpper" label="报警上限" width="95" align="center" />
        <el-table-column prop="alarmLower" label="报警下限" width="95" align="center" />
        <el-table-column prop="sort" label="排序" width="70" align="center" />
        <el-table-column label="操作" width="130" align="center">
          <template #default="{ row }">
            <el-button link type="primary" size="small" @click="openEdit(row)">修改</el-button>
            <el-button link type="danger" size="small" @click="remove(row)">删除</el-button>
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

    <el-dialog v-model="visible" :title="form.id ? '修改监测点' : '新增监测点'" width="680px" destroy-on-close>
      <el-form :model="form" label-width="110px">
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="监测点类型" required>
              <el-select v-model="form.monitorType" class="w-full" placeholder="请选择">
                <el-option v-for="item in monitorTypes" :key="item.value" :label="item.label" :value="item.value" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="监测点编号" required>
              <el-input v-model="form.pointCode" placeholder="如 GZM1_x" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="监测点名称" required>
              <el-input v-model="form.pointName" placeholder="请输入名称" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="设备名称">
              <el-select v-model="form.equipmentId" class="w-full" placeholder="请选择设备" filterable>
                <el-option v-for="item in assets" :key="item.assetId" :label="`${item.assetName}（${item.assetCode}）`" :value="item.assetId" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="单位">
              <el-input v-model="form.unit" placeholder="如 mm、°、kPa" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="排序">
              <el-input v-model="form.sort" placeholder="99" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="预警上限">
              <el-input-number v-model="form.warnUpper" :precision="2" class="w-full" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="预警下限">
              <el-input-number v-model="form.warnLower" :precision="2" class="w-full" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="报警上限">
              <el-input-number v-model="form.alarmUpper" :precision="2" class="w-full" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="报警下限">
              <el-input-number v-model="form.alarmLower" :precision="2" class="w-full" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="报警范围时间">
              <el-input-number v-model="form.rangeTime" :min="0" class="w-full" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="状态">
              <el-radio-group v-model="form.status">
                <el-radio value="1">启用</el-radio>
                <el-radio value="0">停用</el-radio>
              </el-radio-group>
            </el-form-item>
          </el-col>
        </el-row>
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
import { ElMessage, ElMessageBox } from 'element-plus'
import PageHeader from '@/components/PageHeader.vue'
import { pointList, pointSave, pointDelete } from '@/api/monitor'
import { assetOptions } from '@/api/equipment'

const monitorTypes = [
  { label: '测试监测', value: '1' },
  { label: '塔吊监测', value: '2' },
  { label: '升降机监测', value: '3' },
  { label: '环境监测', value: '14' },
  { label: '高支模监测', value: '11' },
  { label: '深基坑监测', value: '12' },
  { label: '塔机监测（旧）', value: '13' }
]

const rows = ref([])
const assets = ref([])
const total = ref(0)
const page = ref(1)
const limit = ref(10)
const loading = ref(false)
const visible = ref(false)
const query = reactive({ monitorType: '', pointName: '' })

const emptyForm = () => ({
  id: null,
  monitorType: '2',
  pointCode: '',
  pointName: '',
  equipmentId: null,
  unit: '',
  sort: '99',
  warnUpper: null,
  warnLower: null,
  alarmUpper: null,
  alarmLower: null,
  rangeTime: 300,
  status: '1',
  statisticalType: '2'
})
const form = reactive(emptyForm())

function typeName(value) {
  return monitorTypes.find((i) => i.value === String(value))?.label || value || '--'
}

async function load() {
  loading.value = true
  try {
    const data = await pointList({ page: page.value, limit: limit.value, ...query })
    rows.value = data.records || []
    total.value = data.total || 0
  } finally {
    loading.value = false
  }
}

function search() {
  page.value = 1
  load()
}

function reset() {
  query.monitorType = ''
  query.pointName = ''
  page.value = 1
  load()
}

function openAdd() {
  Object.assign(form, emptyForm())
  visible.value = true
}

function openEdit(row) {
  Object.assign(form, emptyForm(), { ...row })
  visible.value = true
}

async function save() {
  if (!form.pointCode || !form.pointName) {
    ElMessage.warning('请填写监测点编号与名称')
    return
  }
  await pointSave({ ...form })
  ElMessage.success('保存成功')
  visible.value = false
  load()
}

async function remove(row) {
  await ElMessageBox.confirm(`确定删除监测点【${row.pointName}】吗？`, '提示', { type: 'warning' })
  await pointDelete(row.id)
  ElMessage.success('删除成功')
  load()
}

onMounted(async () => {
  try {
    assets.value = (await assetOptions()) || []
  } catch (e) {
    // ignore
  }
  load()
})
</script>
