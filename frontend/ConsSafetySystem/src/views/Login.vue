<template>
  <div class="login-page">
    <div class="blob blob-1"></div>
    <div class="blob blob-2"></div>

    <div class="login-wrapper">
      <div class="mb-8 flex items-center justify-center gap-3">
        <div class="flex h-11 w-11 items-center justify-center rounded-lg bg-blue-600 text-2xl font-black text-white shadow-lg shadow-blue-300">
          S
        </div>
        <div>
          <div class="text-[28px] font-bold tracking-wide text-slate-900">建筑工地安全管理系统</div>
          <div class="mt-1 text-center text-[13px] tracking-[3px] text-slate-500">
            安全第一，预防为主 · 专业管理，智能监控
          </div>
        </div>
      </div>

      <div class="login-card">
        <div class="border-b border-gray-100 pb-4 text-center text-[20px] font-semibold text-slate-800">
          登录系统
        </div>

        <el-form ref="formRef" :model="form" :rules="rules" class="mt-6" @submit.prevent>
          <el-form-item prop="username">
            <label class="mb-2 block text-sm text-slate-600">用户名 / 邮箱</label>
            <el-input v-model="form.username" size="large" placeholder="请输入用户名或邮箱地址" clearable />
          </el-form-item>

          <el-form-item prop="password">
            <label class="mb-2 block text-sm text-slate-600">密码</label>
            <el-input
              v-model="form.password"
              type="password"
              size="large"
              placeholder="请输入密码"
              show-password
              @keyup.enter="submit"
            />
          </el-form-item>

          <div class="mb-5 flex items-center justify-between">
            <el-checkbox v-model="remember">记住用户名</el-checkbox>
            <div class="flex overflow-hidden rounded border border-gray-200 text-xs">
              <span class="bg-blue-600 px-3 py-1 text-white">中文</span>
              <span class="cursor-not-allowed bg-gray-50 px-3 py-1 text-gray-400" title="English 暂未支持">English</span>
            </div>
          </div>

          <el-button type="primary" size="large" class="login-btn" :loading="loading" @click="submit">
            {{ loading ? '登录中...' : '登录系统' }}
          </el-button>

          <div class="mt-4 text-center text-sm text-gray-400">
            <span class="cursor-default">忘记密码？请联系系统管理员</span>
          </div>
        </el-form>
      </div>

      <div class="mt-10 text-center text-xs leading-6 text-gray-500">
        © 2026 建筑工地安全管理系统·版本 3.0<br />
        技术支持：安全科技公司 · 联系电话：400-123-4567
      </div>
    </div>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { useStore } from 'vuex'
import { ElMessage } from 'element-plus'
import { login } from '@/api/auth'

const router = useRouter()
const store = useStore()
const formRef = ref(null)
const loading = ref(false)
const remember = ref(false)
const form = reactive({ username: '', password: '' })

const rules = {
  username: [{ required: true, message: '请输入用户名', trigger: 'blur' }],
  password: [
    { required: true, message: '请输入密码', trigger: 'blur' },
    { min: 6, message: '密码长度不能少于6位', trigger: 'blur' }
  ]
}

onMounted(() => {
  // 兼容旧版本：清除曾经明文保存的密码，只保留用户名
  localStorage.removeItem('rememberedPassword')
  const username = localStorage.getItem('rememberedUsername')
  if (username) {
    form.username = username
    remember.value = true
  }
})

async function submit() {
  if (loading.value) return
  try {
    const valid = await formRef.value.validate().catch(() => false)
    if (!valid) return
    loading.value = true
    const data = await login({ username: form.username, password: form.password })
    store.commit('SET_TOKEN', data.adminToken)
    store.commit('SET_USER', data.user || { username: form.username })
    if (remember.value) {
      localStorage.setItem('rememberedUsername', form.username)
    } else {
      localStorage.removeItem('rememberedUsername')
    }
    localStorage.removeItem('rememberedPassword')
    ElMessage.success('登录成功')
    router.push('/home/dashboard')
  } catch (e) {
    // 错误提示已由请求拦截器统一处理
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.login-page {
  position: relative;
  display: flex;
  min-height: 100vh;
  align-items: center;
  justify-content: center;
  overflow: hidden;
  background: linear-gradient(135deg, #f7fbff 0%, #e8f1fb 50%, #dde9f8 100%);
}

.blob {
  position: absolute;
  border-radius: 9999px;
  filter: blur(2px);
  opacity: 0.55;
}

.blob-1 {
  width: 520px;
  height: 520px;
  right: -160px;
  bottom: -180px;
  background: radial-gradient(circle, #bfdbfe 0%, #e0efff 70%);
}

.blob-2 {
  width: 420px;
  height: 420px;
  left: -180px;
  top: -160px;
  background: radial-gradient(circle, #dbeafe 0%, #f1f7ff 70%);
}

.login-wrapper {
  position: relative;
  z-index: 2;
  width: 640px;
  padding: 24px 0;
}

.login-card {
  padding: 30px 56px 34px;
  background: #ffffff;
  border: 1px solid #eef2f7;
  border-radius: 16px;
  box-shadow: 0 18px 50px rgba(30, 64, 175, 0.1);
}

.login-btn {
  width: 100%;
  height: 46px;
  font-size: 16px;
  letter-spacing: 2px;
  border-radius: 6px;
}

:deep(.el-form-item) {
  display: block;
  margin-bottom: 20px;
}

:deep(.el-form-item__content) {
  display: block;
}

:deep(.el-input__wrapper) {
  border-radius: 6px;
  box-shadow: 0 0 0 1px #e2e8f0 inset;
}

:deep(.el-input__wrapper.is-focus) {
  box-shadow: 0 0 0 1px #2563eb inset;
}
</style>
