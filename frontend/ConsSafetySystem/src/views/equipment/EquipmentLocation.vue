<template>
  <div class="page">
    <PageHeader group="设备管理" title="设备位置管理" />

    <div class="grid grid-cols-[280px_minmax(0,1fr)] gap-4">
      <TreePanel title="位置信息" :data="tree" @select="onSelect" />

      <div class="card p-5">
        <div class="mb-4 flex items-center gap-2">
          <el-button type="primary" @click="addChild"><el-icon><Plus /></el-icon>新增</el-button>
          <el-button type="danger" plain @click="remove"><el-icon><Delete /></el-icon>删除</el-button>
        </div>

        <div class="mb-3 text-[15px] font-semibold text-slate-700">基本信息</div>
        <el-form :model="form" label-width="110px" class="max-w-[760px]">
          <el-row :gutter="24">
            <el-col :span="12">
              <el-form-item label="上级位置编号">
                <el-input v-model="parentCode" disabled placeholder="顶级位置" />
              </el-form-item>
            </el-col>
            <el-col :span="12">
              <el-form-item label="上级位置名称">
                <el-input v-model="parentName" disabled placeholder="顶级位置" />
              </el-form-item>
            </el-col>
            <el-col :span="12">
              <el-form-item label="位置编号" required>
                <el-input v-model="form.locationCode" placeholder="如：WSC-01" />
              </el-form-item>
            </el-col>
            <el-col :span="12">
              <el-form-item label="位置名称" required>
                <el-input v-model="form.locationName" placeholder="请输入位置名称" />
              </el-form-item>
            </el-col>
            <el-col :span="12">
              <el-form-item label="排序">
                <el-input-number v-model="form.sort" :min="0" :max="9999" class="w-full" />
              </el-form-item>
            </el-col>
          </el-row>
          <el-form-item>
            <el-button type="primary" @click="save">保存</el-button>
            <el-button @click="reset">重置</el-button>
          </el-form-item>
        </el-form>
      </div>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import PageHeader from '@/components/PageHeader.vue'
import TreePanel from '@/components/TreePanel.vue'
import { queryLocationTree, saveLocation, deleteLocation } from '@/api/equipment'

const tree = ref([])
const selected = ref(null)
const form = reactive({ locationId: null, locationCode: '', locationName: '', locationPid: 0, sort: 99 })

const parentCode = computed(() => findNode(selected.value?.pid)?.code || '')
const parentName = computed(() => findNode(selected.value?.pid)?.label || '')

function findNode(id, nodes = tree.value) {
  for (const node of nodes || []) {
    if (node.id === id) return node
    const found = findNode(id, node.children)
    if (found) return found
  }
  return null
}

async function load() {
  tree.value = (await queryLocationTree()) || []
}

function onSelect(node) {
  selected.value = node
  form.locationId = node.locationId
  form.locationCode = node.code
  form.locationName = node.locationName
  form.locationPid = node.pid || 0
  form.sort = node.sort ?? 99
}

function addChild() {
  if (!selected.value) {
    ElMessage.warning('请先在左侧选择一个位置')
    return
  }
  form.locationId = null
  form.locationCode = ''
  form.locationName = ''
  form.locationPid = selected.value.locationId
  form.sort = 99
}

function reset() {
  if (selected.value) onSelect(selected.value)
}

async function save() {
  if (!form.locationName) {
    ElMessage.warning('请输入位置名称')
    return
  }
  await saveLocation({ ...form })
  ElMessage.success('保存成功')
  await load()
}

async function remove() {
  if (!selected.value) {
    ElMessage.warning('请先选择要删除的位置')
    return
  }
  await ElMessageBox.confirm(`确定删除位置【${selected.value.label}】吗？`, '提示', { type: 'warning' })
  await deleteLocation(selected.value.id)
  ElMessage.success('删除成功')
  selected.value = null
  reset()
  await load()
}

onMounted(load)
</script>
