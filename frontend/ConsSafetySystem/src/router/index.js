import { createRouter, createWebHistory } from 'vue-router'
import store from '@/store'

const routes = [
  { path: '/', redirect: '/login' },
  {
    path: '/login',
    name: 'Login',
    component: () => import('../views/Login.vue'),
    meta: { requiresAuth: false }
  },
  {
    path: '/home',
    component: () => import('../layout/index.vue'),
    meta: { requiresAuth: true },
    redirect: '/home/dashboard',
    children: [
      { path: 'dashboard', name: 'Dashboard', component: () => import('../views/Home.vue'), meta: { requiresAuth: true, group: '首页', title: '首页' } },

      { path: 'camera', name: 'Camera', component: () => import('../views/site/CameraMonitor.vue'), meta: { requiresAuth: true, group: '施工场地', title: '现场监控' } },
      { path: 'video-simulation', name: 'VideoSimulation', component: () => import('../views/site/VideoSimulation.vue'), meta: { requiresAuth: true, group: '施工场地', title: '视频模拟' } },
      { path: 'risk-setting', name: 'RiskSetting', component: () => import('../views/site/RiskSetting.vue'), meta: { requiresAuth: true, group: '施工场地', title: '风险识别设置' } },
      { path: 'ai-alert', name: 'AiAlert', component: () => import('../views/site/AiAlert.vue'), meta: { requiresAuth: true, group: '施工场地', title: 'AI风险识别与处理' } },

      { path: 'machine-overview', name: 'MachineOverview', component: () => import('../views/device/MachineOverview.vue'), meta: { requiresAuth: true, group: '施工设备', title: '机械设备总览' } },
      { path: 'tower', name: 'Tower', component: () => import('../views/device/TowerMonitor.vue'), meta: { requiresAuth: true, group: '施工设备', title: '塔机监测分析' } },
      { path: 'elevator', name: 'Elevator', component: () => import('../views/device/ElevatorMonitor.vue'), meta: { requiresAuth: true, group: '施工设备', title: '升降机监测分析' } },
      { path: 'high-formwork', name: 'HighFormwork', component: () => import('../views/device/HighFormworkMonitor.vue'), meta: { requiresAuth: true, group: '施工设备', title: '高支模监测分析' } },
      { path: 'deep-foundation', name: 'DeepFoundation', component: () => import('../views/device/DeepFoundationMonitor.vue'), meta: { requiresAuth: true, group: '施工设备', title: '深基坑监测分析' } },
      { path: 'offline', name: 'Offline', component: () => import('../views/device/EquipmentOffline.vue'), meta: { requiresAuth: true, group: '施工设备', title: '设备上下线记录' } },
      { path: 'alerts', name: 'Alerts', component: () => import('../views/device/MonitorAlerts.vue'), meta: { requiresAuth: true, group: '施工设备', title: '监测报警记录' } },

      { path: 'environment', name: 'Environment', component: () => import('../views/environment/EnvironmentRealtime.vue'), meta: { requiresAuth: true, group: '施工环境', title: '环境实时监测' } },
      { path: 'environment-history', name: 'EnvironmentHistory', component: () => import('../views/environment/EnvironmentHistory.vue'), meta: { requiresAuth: true, group: '施工环境', title: '环境监测历史数据' } },
      { path: 'spray-task', name: 'SprayTask', component: () => import('../views/environment/SprayTask.vue'), meta: { requiresAuth: true, group: '施工环境', title: '喷淋任务' } },
      { path: 'spray-record', name: 'SprayRecord', component: () => import('../views/environment/SprayRecord.vue'), meta: { requiresAuth: true, group: '施工环境', title: '自动喷淋记录' } },
      { path: 'environment-alert', name: 'EnvironmentAlert', component: () => import('../views/environment/EnvironmentAlert.vue'), meta: { requiresAuth: true, group: '施工环境', title: '环境监测报警记录' } },

      { path: 'equipment-type', name: 'EquipmentType', component: () => import('../views/equipment/EquipmentType.vue'), meta: { requiresAuth: true, group: '设备管理', title: '设备类型管理' } },
      { path: 'equipment-location', name: 'EquipmentLocation', component: () => import('../views/equipment/EquipmentLocation.vue'), meta: { requiresAuth: true, group: '设备管理', title: '设备位置管理' } },
      { path: 'equipment', name: 'Equipment', component: () => import('../views/equipment/EquipmentList.vue'), meta: { requiresAuth: true, group: '设备管理', title: '设备管理' } },

      { path: 'monitor-point', name: 'MonitorPoint', component: () => import('../views/config/MonitorPoint.vue'), meta: { requiresAuth: true, group: '监测配置', title: '设备监测点管理' } },
      { path: 'environment-point', name: 'EnvironmentPoint', component: () => import('../views/config/EnvironmentPoint.vue'), meta: { requiresAuth: true, group: '监测配置', title: '环境监测管理' } }
    ]
  },
  { path: '/:pathMatch(.*)*', redirect: '/login' }
]

const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  routes
})

router.beforeEach((to, from, next) => {
  const token = store.state.token || localStorage.getItem('token')
  if (to.meta.requiresAuth && !token) {
    next('/login')
  } else if (to.path === '/login' && token) {
    next('/home/dashboard')
  } else {
    next()
  }
})

export default router
