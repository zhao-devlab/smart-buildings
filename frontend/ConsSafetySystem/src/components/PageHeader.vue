<template>
  <div class="mb-3 flex items-center justify-between gap-2">
    <div class="min-w-0">
      <h1 class="truncate text-base font-semibold text-slate-700">{{ title }}</h1>
    </div>
    <div class="flex shrink-0 items-center gap-2">
      <slot />
    </div>
  </div>
</template>

<script setup>
defineProps({
  group: { type: String, default: '' },
  title: { type: String, default: '' }
})
</script>
