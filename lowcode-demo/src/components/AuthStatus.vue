<!-- 【登录接入】工作台身份入口：显示当前用户，提供登录表单与退出登录。 -->
<template>
  <div class="auth-status">
    <span v-if="loading" role="status">正在确认身份</span>
    <template v-else-if="user">
      <span :title="`用户 ID：${user.id}`">{{ user.username }}</span>
      <a-button size="small" :loading="busy" @click="logout">退出</a-button>
    </template>
    <a-button v-else size="small" @click="openLogin">登录</a-button>
    <a-modal v-model:open="visible" title="登录低代码工作台" :footer="null"
      :closable="!busy" :mask-closable="!busy" :keyboard="!busy" @cancel="clearPassword">
      <a-alert v-if="error" type="error" show-icon :message="error" style="margin-bottom:16px" />
      <a-form :model="form" layout="vertical" @finish="login">
        <a-form-item label="用户名" name="username">
          <a-input v-model:value="form.username" autocomplete="username" :maxlength="64" :disabled="busy" />
        </a-form-item>
        <a-form-item label="密码" name="password">
          <a-input-password v-model:value="form.password" autocomplete="current-password" :disabled="busy" />
        </a-form-item>
        <a-button type="primary" html-type="submit" block :loading="busy" :disabled="!form.username.trim() || !form.password">登录</a-button>
      </a-form>
    </a-modal>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { message } from 'ant-design-vue'
import { api, type CurrentUser } from '../api/client'

// 用户信息来自后端 /me；密码仅保存在本次表单的内存状态中。
const user = ref<CurrentUser | null>(null)
// Ant Design Form 通过同一个 model 收集表单字段，并在提交时触发 finish。
const form = reactive({ username: '', password: '' })
const loading = ref(true)
const visible = ref(false)
const busy = ref(false)
const error = ref('')

// 刷新页面后重新确认 Session，使界面显示实际登录状态。
async function refreshIdentity() {
  try { user.value = await api.auth.me() }
  catch { message.error('暂时无法确认登录状态') }
  finally { loading.value = false }
}

// 打开表单前清空旧密码及错误提示。
function openLogin() {
  error.value = ''
  clearPassword()
  visible.value = true
}

function clearPassword() { form.password = '' }

// 提交账号密码，接口返回后端确认的用户信息后更新顶部身份。
async function login() {
  if (busy.value || !form.username.trim() || !form.password) return
  busy.value = true
  error.value = ''
  try {
    user.value = await api.auth.login(form.username.trim(), form.password)
    visible.value = false
    message.success('登录成功')
  } catch (err) {
    error.value = err instanceof Error ? err.message : '登录失败'
  } finally {
    clearPassword()
    busy.value = false
  }
}

// 请求后端注销 Session，成功后才清除界面的当前用户。
async function logout() {
  if (busy.value) return
  busy.value = true
  try {
    await api.auth.logout()
    user.value = null
    message.success('已退出登录')
  } catch (err) {
    message.error(err instanceof Error ? err.message : '退出登录失败')
  } finally { busy.value = false }
}

onMounted(refreshIdentity)
</script>

<style scoped>
.auth-status {
  display: flex;
  align-items: center;
  gap: 8px;
  white-space: nowrap;
}
.auth-status > span {
  max-width: 112px;
  overflow: hidden;
  text-overflow: ellipsis;
}
</style>
