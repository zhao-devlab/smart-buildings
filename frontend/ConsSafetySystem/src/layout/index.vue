<template>
  <div class="flex min-h-screen flex-col bg-[#f3f5f9]">
    <header class="sticky top-0 z-30 h-[64px] bg-[#1b3557] text-white shadow-md">
      <div class="mx-auto flex h-full max-w-[1920px] items-center px-5">
        <!-- logo -->
        <div class="flex w-[360px] shrink-0 items-center gap-3">
          <img :src="logo" alt="logo" class="h-10 w-10 rounded object-contain" />
          <div>
            <div class="text-[19px] font-bold tracking-wide">建筑安全智能监控平台</div>
            <div class="text-[9px] uppercase tracking-[0.5px] text-blue-200/80">
              Intelligent Building Safety Monitoring Platform
            </div>
          </div>
        </div>

        <!-- 导航 -->
        <nav class="flex flex-1 items-center gap-1 text-[14px]">
          <router-link
            to="/home/dashboard"
            class="rounded px-3 py-2 transition hover:bg-white/10"
            :class="isActive('首页') ? 'bg-white/10 font-medium' : ''"
          >
            首页
          </router-link>

          <el-dropdown
            v-for="menu in menus"
            :key="menu.label"
            trigger="hover"
            placement="bottom-start"
            popper-class="header-menu"
            @command="go"
          >
            <span
              class="flex cursor-pointer items-center gap-1 rounded px-3 py-2 transition hover:bg-white/10"
              :class="isActive(menu.label) ? 'bg-white/10 font-medium' : ''"
            >
              {{ menu.label }}
              <el-icon class="text-[10px]"><ArrowDown /></el-icon>
            </span>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item v-for="item in menu.items" :key="item.path" :command="item.path">
                  <span :class="route.path === item.path ? 'text-blue-600 font-medium' : ''">{{ item.title }}</span>
                </el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </nav>

        <!-- 报警中心 -->
        <AlarmBell class="mr-3" />

        <!-- 用户 -->
        <el-dropdown trigger="click" @command="onUserCommand">
          <div class="flex cursor-pointer items-center gap-2 rounded px-2 py-1 hover:bg-white/10">
            <div class="flex h-8 w-8 items-center justify-center rounded-full bg-blue-500/30 text-sm">
              {{ userName.slice(0, 1) }}
            </div>
            <span class="text-sm">{{ userName }}</span>
            <el-icon class="text-[10px]"><ArrowDown /></el-icon>
          </div>
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item command="profile">个人信息</el-dropdown-item>
              <el-dropdown-item command="logout" divided>退出登录</el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
      </div>
    </header>

    <!-- 面包屑 -->
    <div class="border-b border-gray-200 bg-white/80">
      <div class="mx-auto flex h-10 max-w-[1920px] items-center px-5 text-[13px] text-gray-500">
        <span>{{ route.meta.group || '首页' }}</span>
        <template v-if="route.meta.title && route.meta.title !== route.meta.group">
          <span class="mx-1 text-gray-300">›</span>
          <span class="text-gray-700">{{ route.meta.title }}</span>
        </template>
      </div>
    </div>

    <main class="mx-auto w-full max-w-[1920px] flex-1">
      <router-view v-slot="{ Component }">
        <transition name="fade" mode="out-in">
          <component :is="Component" />
        </transition>
      </router-view>
    </main>

    <footer class="py-3 text-center text-xs text-gray-400">
      建筑安全智能监控平台 · Intelligent Building Safety Monitoring Platform © 2026
    </footer>
  </div>
</template>

<script setup>
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { useStore } from 'vuex'
import AlarmBell from '@/components/AlarmBell.vue'
import logo from '@/assets/img/logo.png'

const route = useRoute()
const router = useRouter()
const store = useStore()

const userName = computed(() => store.getters.userName)

const menus = [
  {
    label: '施工场地',
    items: [
      { title: '现场监控', path: '/home/camera' },
      { title: '视频模拟', path: '/home/video-simulation' },
      { title: '风险识别设置', path: '/home/risk-setting' },
      { title: 'AI风险识别与处理', path: '/home/ai-alert' }
    ]
  },
  {
    label: '施工设备',
    items: [
      { title: '机械设备总览', path: '/home/machine-overview' },
      { title: '塔机监测分析', path: '/home/tower' },
      { title: '升降机监测分析', path: '/home/elevator' },
      { title: '高支模监测分析', path: '/home/high-formwork' },
      { title: '深基坑监测分析', path: '/home/deep-foundation' },
      { title: '设备上下线记录', path: '/home/offline' },
      { title: '监测报警记录', path: '/home/alerts' }
    ]
  },
  {
    label: '施工环境',
    items: [
      { title: '环境实时监测', path: '/home/environment' },
      { title: '环境监测历史数据', path: '/home/environment-history' },
      { title: '喷淋任务', path: '/home/spray-task' },
      { title: '自动喷淋记录', path: '/home/spray-record' },
      { title: '环境监测报警记录', path: '/home/environment-alert' }
    ]
  },
  {
    label: '设备管理',
    items: [
      { title: '设备类型管理', path: '/home/equipment-type' },
      { title: '设备位置管理', path: '/home/equipment-location' },
      { title: '设备管理', path: '/home/equipment' }
    ]
  },
  {
    label: '监测配置',
    items: [
      { title: '设备监测点管理', path: '/home/monitor-point' },
      { title: '环境监测管理', path: '/home/environment-point' }
    ]
  }
]

function isActive(group) {
  if (group === '首页') return route.path === '/home/dashboard'
  return route.meta.group === group
}

function go(path) {
  if (path !== route.path) router.push(path)
}

function onUserCommand(command) {
  if (command === 'logout') {
    ElMessageBox.confirm('确定退出登录吗？', '提示', { type: 'warning' })
      .then(() => {
        store.dispatch('logout')
        router.push('/login')
      })
      .catch(() => {})
  } else {
    ElMessage.info(`当前账号：${userName.value}`)
  }
}
</script>

<style scoped>
.fade-enter-active,
.fade-leave-active {
  transition: opacity 0.15s ease;
}
.fade-enter-from,
.fade-leave-to {
  opacity: 0;
}
:deep(.el-dropdown) {
  color: inherit;
  outline: none;
}
</style>
