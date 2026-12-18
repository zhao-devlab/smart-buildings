<template>
  <div class="page">
    <PageHeader group="施工设备" title="设备上下线记录" />

    <div class="card p-4">
      <div class="mb-3 flex flex-wrap items-center gap-2">
        <el-input v-model="query.keyword" placeholder="设备名称/编号" clearable class="w-[200px]" @keyup.enter="search" />
        <el-select v-model="query.status" placeholder="状态" clearable class="w-[140px]" @change="search">
          <el-option label="上线" :value="1" />
          <el-option label="离线" :value="2" />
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
        <el-button type="primary" @click="search"><el-icon><Search /></el-icon>搜索</el-button>
        <el-button @click="reset">重置</el-button>
      </div>

      <el-table :data="rows" size="small" v-loading="loading">
        <el-table-column type="index" label="序号" width="60" align="center" :index="(i) => (page - 1) * limit + i + 1" />
        <el-table-column prop="assetName" label="设备名称" min-width="150" />
        <el-table-column prop="assetCode" label="设备编号" min-width="120" />
        <el-table-column prop="typeName" label="设备类型" width="120" />
        <el-table-column label="状态" width="100" align="center">
          <template #default="{ row }">
            <el-tag size="small" :type="row.status === 1 ? 'success' : 'danger'" effect="light">
              {{ row.status === 1 ? '上线' : '离线' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="监测时间" width="180">
          <template #default="{ row }">{{ fmtTime(row.monitorTime) }}</template>
        </el-table-column>
      </el-table>

      <el-pagination
        v-model:current-page="page"
        v-model:page-size="limit"
        :total="total"
        :page-sizes="[10, 20, 50, 100]"
        layout="total, sizes, prev, pager, next"
        @size-change="load"
        @current-change="load"
      />
    </div>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import PageHeader from '@/components/PageHeader.vue'
import { offlineList } from '@/api/alert'
import { fmtTime } from '@/utils/format'

const rows = ref([])
const total = ref(0)
const page = ref(1)
const limit = ref(10)
const loading = ref(false)
const dateRange = ref([])
const query = reactive({ keyword: '', status: null })

async function load() {
  loading.value = true
  try {
    const params = { page: page.value, limit: limit.value, keyword: query.keyword, status: query.status }
    if (dateRange.value?.length === 2) {
      params.startTime = `${dateRange.value[0]} 00:00:00`
      params.endTime = `${dateRange.value[1]} 23:59:59`
    }
    const data = await offlineList(params)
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
  query.keyword = ''
  query.status = null
  dateRange.value = []
  page.value = 1
  load()
}

onMounted(load)
</script>
