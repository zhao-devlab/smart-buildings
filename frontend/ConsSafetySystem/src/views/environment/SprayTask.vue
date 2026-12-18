<template>
  <div class="page">
    <PageHeader group="施工环境" title="喷淋任务">
      <el-button type="primary" @click="openAdd"><el-icon><Plus /></el-icon>新增</el-button>
    </PageHeader>

    <div class="card p-4">
      <div class="mb-3 flex flex-wrap items-center gap-2">
        <el-input v-model="query.keyword" placeholder="任务名称" clearable class="w-[200px]" @keyup.enter="search" />
        <el-select v-model="query.isEnable" placeholder="启用状态" clearable class="w-[140px]" @change="search">
          <el-option label="启动" value="1" />
          <el-option label="停止" value="0" />
        </el-select>
        <el-button type="primary" @click="search"><el-icon><Search /></el-icon>搜索</el-button>
        <el-button @click="reset">重置</el-button>
        <el-switch v-model="autoRefresh" class="ml-auto" active-text="自动刷新" />
      </div>

      <el-table :data="rows" size="small" v-loading="loading">
        <el-table-column type="index" label="序号" width="60" align="center" :index="(i) => (page - 1) * limit + i + 1" />
        <el-table-column prop="taskName" label="任务名称" min-width="170" />
        <el-table-column label="启动时间" width="170">
          <template #default="{ row }">{{ fmtTime(row.startTime) }}</template>
        </el-table-column>
        <el-table-column prop="duration" label="喷淋时长(分钟)" width="120" align="center" />
        <el-table-column prop="cycle" label="执行周期" width="90" align="center" />
        <el-table-column label="执行周期单位" width="120" align="center">
          <template #default="{ row }">{{ unitName(row.cycleUnit) }}</template>
        </el-table-column>
        <el-table-column label="启停状态" width="95" align="center">
          <template #default="{ row }">
            <el-switch
              :model-value="String(row.isEnable) === '1'"
              @change="(val) => toggleEnable(row, val)"
            />
          </template>
        </el-table-column>
        <el-table-column label="下次执行时间" width="170">
          <template #default="{ row }">{{ fmtTime(row.nextTime) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="140" align="center">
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

    <el-dialog v-model="visible" :title="form.id ? '修改喷淋任务' : '新增喷淋任务'" width="600px" destroy-on-close>
      <el-form :model="form" label-width="120px">
        <el-form-item label="任务名称" required>
          <el-input v-model="form.taskName" placeholder="请输入任务名称" />
        </el-form-item>
        <el-form-item label="启动时间">
          <el-date-picker
            v-model="form.startTime"
            type="datetime"
            value-format="YYYY-MM-DD HH:mm:ss"
            placeholder="选择启动时间"
            class="!w-full"
          />
        </el-form-item>
        <el-form-item label="喷淋时长">
          <el-input-number v-model="form.duration" :min="1" :max="600" class="w-full" />
          <span class="ml-2 text-xs text-gray-400">单位：分钟</span>
        </el-form-item>
        <el-form-item label="执行周期">
          <el-input-number v-model="form.cycle" :min="1" :max="999" class="w-full" />
        </el-form-item>
        <el-form-item label="周期单位">
          <el-select v-model="form.cycleUnit" class="w-full">
            <el-option label="分钟" value="MINUTES" />
            <el-option label="小时" value="HOURS" />
            <el-option label="天" value="DAYS" />
            <el-option label="周" value="WEEKS" />
            <el-option label="月" value="MONTHS" />
          </el-select>
        </el-form-item>
        <el-form-item label="喷淋位置">
          <el-tree-select
            v-model="form.locationId"
            :data="locationTree"
            :props="{ label: 'label', value: 'id', children: 'children' }"
            check-strictly
            placeholder="请选择位置"
            class="w-full"
          />
        </el-form-item>
        <el-form-item label="启停状态">
          <el-radio-group v-model="form.isEnable">
            <el-radio value="1">启动</el-radio>
            <el-radio value="0">停止</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="下次执行时间">
          <el-date-picker
            v-model="form.nextTime"
            type="datetime"
            value-format="YYYY-MM-DD HH:mm:ss"
            placeholder="保存后按周期自动计算"
            class="!w-full"
            disabled
          />
          <div class="mt-1 text-xs text-gray-400">由启动时间和执行周期自动计算，无需手动填写</div>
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
import { onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import PageHeader from '@/components/PageHeader.vue'
import { sprayTasks, saveSprayTask, deleteSprayTask } from '@/api/spray'
import { queryLocationTree } from '@/api/equipment'
import { fmtTime } from '@/utils/format'

const rows = ref([])
const locationTree = ref([])
const total = ref(0)
const page = ref(1)
const limit = ref(10)
const loading = ref(false)
const visible = ref(false)
const query = reactive({ keyword: '', isEnable: '' })

const emptyForm = () => ({
  id: null,
  taskName: '',
  startTime: null,
  nextTime: null,
  duration: 10,
  cycle: 1,
  cycleUnit: 'DAYS',
  locationId: null,
  isEnable: '1'
})
const form = reactive(emptyForm())
const autoRefresh = ref(true)
let timer = null

const unitNames = { MINUTES: '分钟', HOURS: '小时', DAYS: '天', WEEKS: '周', MONTHS: '月' }
const unitName = (u) => unitNames[u] || u || '--'

async function load(silent = false) {
  if (!silent) loading.value = true
  try {
    const data = await sprayTasks({ page: page.value, limit: limit.value, ...query })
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
  query.keyword = ''
  query.isEnable = ''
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
  if (!form.taskName) {
    ElMessage.warning('请输入任务名称')
    return
  }
  await saveSprayTask({ ...form })
  ElMessage.success('保存成功')
  visible.value = false
  load()
}

async function toggleEnable(row, enabled) {
  await saveSprayTask({
    id: row.id,
    taskName: row.taskName,
    startTime: row.startTime,
    duration: row.duration,
    cycle: row.cycle,
    cycleUnit: row.cycleUnit,
    locationId: row.locationId,
    isEnable: enabled ? '1' : '0'
  })
  ElMessage.success(enabled ? '任务已启动' : '任务已停止')
  load()
}

async function remove(row) {
  await ElMessageBox.confirm(`确定删除任务【${row.taskName}】吗？`, '提示', { type: 'warning' })
  await deleteSprayTask(row.id)
  ElMessage.success('删除成功')
  load()
}

onMounted(async () => {
  try {
    locationTree.value = (await queryLocationTree()) || []
  } catch (e) {
    // ignore
  }
  load()
  timer = setInterval(() => {
    if (autoRefresh.value && !visible.value) {
      load(true)
    }
  }, 30000)
})
onBeforeUnmount(() => timer && clearInterval(timer))
</script>
