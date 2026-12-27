<!-- 【认证入口】统一维护后端确认的身份；匿名用户只挂载登录/注册页面。 -->
<template>
  <main v-if="loading || error" class="auth-loading">
    <a-spin v-if="loading" tip="正在确认登录状态" />
    <template v-else>
      <a-alert type="error" show-icon :message="error" />
      <a-button @click="initialize">重试</a-button>
    </template>
  </main>
  <App v-else-if="user" :key="user.id" :user="user" @signed-out="signedOut" />
  <AuthPage v-else :mode="mode" @navigate="navigate" @authenticated="authenticated" />
</template>

<script setup lang="ts">
import { onMounted, onUnmounted, ref } from 'vue'
import App from './App.vue'
import AuthPage from './components/AuthPage.vue'
import { api, type CurrentUser } from './api/client'

const user = ref<CurrentUser | null>(null)
const mode = ref<'login' | 'register'>('login')
const loading = ref(true)
const error = ref('')

// URL hash 提供独立页面地址，Docker Nginx 无需增加 SPA 路径回退规则。
function syncRoute() {
  if (user.value) {
    if (location.hash !== '#/workspace') history.replaceState(null, '', '#/workspace')
    return
  }
  mode.value = location.hash === '#/register' ? 'register' : 'login'
  if (location.hash !== `#/${mode.value}`) history.replaceState(null, '', `#/${mode.value}`)
}

// 切换登录或注册页面，并同步 URL hash。
function navigate(next: 'login' | 'register') {
  mode.value = next
  location.hash = `/${next}`
}

// 刷新或直接访问工作台地址时，先从后端获取 Session 对应的用户。
async function initialize() {
  loading.value = true
  error.value = ''
  try { user.value = await api.auth.me(); syncRoute() }
  catch { error.value = '暂时无法连接认证服务，请稍后重试。' }
  finally { loading.value = false }
}

// 接收后端确认的身份，进入工作台。
function authenticated(identity: CurrentUser) {
  user.value = identity
  syncRoute()
}

// 清空当前身份并回到登录页。
function signedOut() {
  user.value = null
  navigate('login')
}

onMounted(() => { window.addEventListener('hashchange', syncRoute); void initialize() })
onUnmounted(() => window.removeEventListener('hashchange', syncRoute))
</script>

<style scoped>
.auth-loading { min-height: 100dvh; display: grid; place-content: center; justify-items: center; gap: 16px; padding: 24px; }
</style>
