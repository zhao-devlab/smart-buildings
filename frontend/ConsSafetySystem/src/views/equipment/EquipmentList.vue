<template>
  <div class="page">
    <PageHeader group="设备管理" title="设备管理">
      <el-button type="primary" @click="openAdd"><el-icon><Plus /></el-icon>新增</el-button>
    </PageHeader>

    <div class="grid grid-cols-[280px_minmax(0,1fr)] gap-4">
      <TreePanel title="设备类型" :data="typeTree" @select="onTypeSelect" />

      <div class="card p-4">
        <div class="mb-3 flex flex-wrap items-center gap-2">
          <el-input v-model="query.keyword" placeholder="设备名称/编号" clearable class="w-[220px]" @keyup.enter="search">
            <template #prefix><el-icon><Search /></el-icon></template>
          </el-input>
          <el-select v-model="query.offlineStatus" placeholder="在线状态" clearable class="w-[140px]" @change="search">
            <el-option label="在线" value="1" />
            <el-option label="离线" value="0" />
          </el-select>
          <el-button type="primary" @click="search">搜索</el-button>
          <el-button @click="reset">重置</el-button>
          <el-switch v-model="autoRefresh" class="ml-auto" active-text="自动刷新" />
          <span class="text-xs text-gray-400">共 {{ total }} 台设备</span>
        </div>

        <el-table :data="rows" size="small" v-loading="loading">
          <el-table-column label="序号" type="index" width="60" align="center" :index="(i) => (page - 1) * limit + i + 1" />
          <el-table-column label="设备名称" min-width="150">
            <template #default="{ row }">
              <button class="text-blue-600 hover:underline" @click="openEdit(row)">{{ row.assetName }}</button>
            </template>
          </el-table-column>
          <el-table-column prop="assetCode" label="设备编号" min-width="120" show-overflow-tooltip />
          <el-table-column prop="locationName" label="设备位置" min-width="120" show-overflow-tooltip />
          <el-table-column prop="typeName" label="设备类型" width="110" />
          <el-table-column prop="sort" label="排序" width="70" align="center" />
          <el-table-column label="状态" width="90" align="center">
            <template #default="{ row }">
              <span :class="String(row.offlineStatus) === '1' ? 'text-green-600' : 'text-red-500'">
                {{ String(row.offlineStatus) === '1' ? '在线' : '离线' }}
              </span>
            </template>
          </el-table-column>
          <el-table-column label="启用/禁用" width="105" align="center">
            <template #default="{ row }">
              <el-switch
                :model-value="String(row.openStatus) === '1'"
                @change="(val) => toggleOpen(row, val)"
              />
            </template>
          </el-table-column>
          <el-table-column label="操作" width="190" align="center">
            <template #default="{ row }">
              <el-button link type="primary" size="small" @click="openDock(row)">对接配置</el-button>
              <el-button link type="primary" size="small" @click="openEdit(row)">编辑</el-button>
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
    </div>

    <!-- 新增/编辑 -->
    <el-dialog v-model="editVisible" :title="form.assetId ? '编辑设备' : '新增设备'" width="760px" destroy-on-close>
      <el-form :model="form" label-width="100px">
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="设备名称" required>
              <el-input v-model="form.assetName" placeholder="请输入设备名称" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="设备编号">
              <el-input v-model="form.assetCode" placeholder="请输入设备编号" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="设备类型" required>
              <el-tree-select
                v-model="form.typeId"
                :data="typeTree"
                :props="{ label: 'label', value: 'id', children: 'children' }"
                check-strictly
                placeholder="请选择设备类型"
                class="w-full"
              />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="设备位置">
              <el-tree-select
                v-model="form.locationId"
                :data="locationTree"
                :props="{ label: 'label', value: 'id', children: 'children' }"
                check-strictly
                placeholder="请选择设备位置"
                class="w-full"
              />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="品牌">
              <el-input v-model="form.brand" placeholder="品牌" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="规格">
              <el-input v-model="form.specification" placeholder="规格" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="型号">
              <el-input v-model="form.model" placeholder="型号" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="重要程度">
              <el-select v-model="form.level" placeholder="请选择" clearable class="w-full">
                <el-option label="高" value="高" />
                <el-option label="中" value="中" />
                <el-option label="低" value="低" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="排序">
              <el-input-number v-model="form.sort" :min="0" :max="9999" class="w-full" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="启用状态">
              <el-radio-group v-model="form.openStatus">
                <el-radio value="1">启用</el-radio>
                <el-radio value="0">禁用</el-radio>
              </el-radio-group>
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="备注">
              <el-input v-model="form.remarks" type="textarea" :rows="2" placeholder="备注说明" />
            </el-form-item>
          </el-col>
        </el-row>
      </el-form>
      <template #footer>
        <el-button @click="editVisible = false">取消</el-button>
        <el-button type="primary" @click="save">保存</el-button>
      </template>
    </el-dialog>

    <!-- 对接配置 -->
    <el-dialog v-model="dockVisible" title="对接配置" width="560px" destroy-on-close>
      <el-form :model="dockForm" label-width="120px">
        <el-form-item label="平台设备标识">
          <el-input v-model="dockForm.platformEqCode" placeholder="TCP 上报的 code / id" />
        </el-form-item>
        <el-form-item label="对接平台">
          <el-input-number v-model="dockForm.platform" :min="0" class="w-full" />
        </el-form-item>
        <el-form-item label="大屏相对位置">
          <el-input v-model="dockForm.planeCoordinate" placeholder="如：55%,38%" />
        </el-form-item>
        <el-form-item label="PC相对位置">
          <el-input v-model="dockForm.planeCoordinatePc" placeholder="如：55%,38%" />
        </el-form-item>
        <el-form-item label="启用状态">
          <el-radio-group v-model="dockForm.openStatus">
            <el-radio value="1">启用</el-radio>
            <el-radio value="0">禁用</el-radio>
          </el-radio-group>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dockVisible = false">取消</el-button>
        <el-button type="primary" @click="saveDock">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import PageHeader from '@/components/PageHeader.vue'
import TreePanel from '@/components/TreePanel.vue'
import { assetList, assetSave, assetDelete, queryTypeTree, queryLocationTree } from '@/api/equipment'

const typeTree = ref([])
const locationTree = ref([])
const rows = ref([])
const total = ref(0)
const page = ref(1)
const limit = ref(10)
const loading = ref(false)
const editVisible = ref(false)
const dockVisible = ref(false)

const query = reactive({ typeId: null, keyword: '', offlineStatus: '' })

const emptyForm = () => ({
  assetId: null,
  assetName: '',
  assetCode: '',
  typeId: null,
  locationId: null,
  brand: '',
  specification: '',
  model: '',
  level: '中',
  sort: 99,
  openStatus: '1',
  remarks: '',
  platformEqCode: ''
})
const form = reactive(emptyForm())
const dockForm = reactive({ assetId: null, platformEqCode: '', platform: 1, planeCoordinate: '', planeCoordinatePc: '', openStatus: '1' })
const autoRefresh = ref(true)
let timer = null

async function load(silent = false) {
  if (!silent) loading.value = true
  try {
    const data = await assetList({
      page: page.value,
      limit: limit.value,
      typeId: query.typeId,
      keyword: query.keyword,
      offlineStatus: query.offlineStatus
    })
    rows.value = data.records || []
    total.value = data.total || 0
  } finally {
    if (!silent) loading.value = false
  }
}

function onTypeSelect(node) {
  query.typeId = node.typeId
  page.value = 1
  load()
}

function search() {
  page.value = 1
  load()
}

function reset() {
  query.typeId = null
  query.keyword = ''
  query.offlineStatus = ''
  page.value = 1
  load()
}

function openAdd() {
  Object.assign(form, emptyForm())
  if (query.typeId) form.typeId = query.typeId
  editVisible.value = true
}

function openEdit(row) {
  Object.assign(form, emptyForm(), { ...row })
  editVisible.value = true
}

async function save() {
  if (!form.assetName) {
    ElMessage.warning('请输入设备名称')
    return
  }
  if (!form.typeId) {
    ElMessage.warning('请选择设备类型')
    return
  }
  await assetSave({ ...form })
  ElMessage.success('保存成功')
  editVisible.value = false
  load()
}

async function toggleOpen(row, val) {
  await assetSave({ assetId: row.assetId, openStatus: val ? '1' : '0' })
  row.openStatus = val ? '1' : '0'
  ElMessage.success(val ? '已启用' : '已禁用')
}

async function remove(row) {
  await ElMessageBox.confirm(`确定删除设备【${row.assetName}】吗？`, '提示', { type: 'warning' })
  await assetDelete(row.assetId)
  ElMessage.success('删除成功')
  load()
}

function openDock(row) {
  Object.assign(dockForm, {
    assetId: row.assetId,
    platformEqCode: row.platformEqCode || '',
    platform: row.platform ?? 1,
    planeCoordinate: row.planeCoordinate || '',
    planeCoordinatePc: row.planeCoordinatePc || '',
    openStatus: row.openStatus || '1'
  })
  dockVisible.value = true
}

async function saveDock() {
  await assetSave({ ...dockForm })
  ElMessage.success('对接配置已保存')
  dockVisible.value = false
  load()
}

onMounted(async () => {
  try {
    const [types, locations] = await Promise.all([queryTypeTree(), queryLocationTree()])
    typeTree.value = types || []
    locationTree.value = locations || []
  } catch (e) {
    // ignore
  }
  load()
  timer = setInterval(() => {
    if (autoRefresh.value && !editVisible.value && !dockVisible.value) {
      load(true)
    }
  }, 30000)
})
onBeforeUnmount(() => timer && clearInterval(timer))
</script>
