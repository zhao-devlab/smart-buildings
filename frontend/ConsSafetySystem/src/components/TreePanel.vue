<template>
  <div class="card flex h-full flex-col p-4">
    <div class="panel-title mb-3">{{ title }}</div>
    <el-input v-model="keyword" size="small" placeholder="请输入名称搜索" clearable class="mb-3" />
    <div class="min-h-0 flex-1 overflow-y-auto">
      <el-tree
        ref="treeRef"
        :data="data"
        node-key="id"
        :props="{ label: 'label', children: 'children' }"
        highlight-current
        default-expand-all
        :expand-on-click-node="false"
        :filter-node-method="filterNode"
        @node-click="onNodeClick"
      >
        <template #default="{ data: node }">
          <span class="flex w-full items-center justify-between pr-2 text-[13px]">
            <span>{{ node.label }}</span>
            <span v-if="node.assetCount" class="text-xs text-gray-400">{{ node.assetCount }}</span>
          </span>
        </template>
      </el-tree>
    </div>
    <slot name="footer" />
  </div>
</template>

<script setup>
import { ref, watch } from 'vue'

const props = defineProps({
  title: { type: String, default: '信息' },
  data: { type: Array, default: () => [] }
})
const emit = defineEmits(['select'])

const keyword = ref('')
const treeRef = ref(null)

watch(keyword, (val) => treeRef.value?.filter(val))

function filterNode(value, data) {
  if (!value) return true
  return (data.label || '').includes(value)
}

function onNodeClick(node) {
  emit('select', node)
}
</script>
