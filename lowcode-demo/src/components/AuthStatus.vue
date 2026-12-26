<!-- 【独立认证页面】已登录工作台展示身份和退出入口。 -->
<template>
  <div class="auth-status">
    <span :title="`用户 ID：${user.id}`">{{ user.username }}</span>
    <a-button size="small" :loading="busy" :disabled="disabled" @click="logout">退出</a-button>
  </div>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { message } from 'ant-design-vue'
import { api, type CurrentUser } from '../api/client'

const props = defineProps<{ user: CurrentUser; beforeLogout: () => Promise<boolean>; disabled: boolean }>()
const emit = defineEmits<{ 'signed-out': [] }>()
const busy = ref(false)

// 先保存草稿，再请求后端注销 Session，成功后通知入口切回登录页。
async function logout() {
  if (busy.value || props.disabled) return
  busy.value = true
  try {
    if (!await props.beforeLogout()) { message.error('请先保存当前编辑内容'); return }
    await api.auth.logout()
    emit('signed-out')
  } catch (cause) { message.error(cause instanceof Error ? cause.message : '退出登录失败') }
  finally { busy.value = false }
}
</script>

<style scoped>
.auth-status { display:flex; align-items:center; gap:8px; white-space:nowrap; }
.auth-status > span { max-width:112px; overflow:hidden; text-overflow:ellipsis; }
</style>
