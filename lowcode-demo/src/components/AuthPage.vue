<!-- 【独立认证页面】通过 mode 切换登录和注册；密码仅保存在当前表单内存中。 -->
<template>
  <main class="auth-page">
    <section class="auth-brand">
      <div class="auth-brand-name"><span>▱</span> Canvas</div>
      <div class="auth-intro">
        <h1>把想法，<br>放到画布上。</h1>
        <p>低代码工作台</p>
        <div class="canvas-preview" aria-hidden="true">
          <div class="preview-bar"><i></i><i></i><i></i></div>
          <div class="preview-body"><div class="preview-side"><i></i><i></i><i></i><i></i></div><div class="preview-canvas"><div class="preview-cover"></div><div class="preview-line"></div><div class="preview-line short"></div><div class="preview-grid"><i></i><i></i></div></div></div>
        </div>
      </div>
    </section>
    <section class="auth-main">
      <div class="auth-card">
        <h2>{{ registering ? '创建账号' : '欢迎回来' }}</h2>
        <p>{{ registering ? '注册后即可登录你的低代码工作台。' : '登录后继续编辑你的页面。' }}</p>
        <a-alert v-if="error" type="error" :message="error" show-icon class="auth-alert" />
        <a-alert v-if="notice" type="success" :message="notice" show-icon class="auth-alert" />
        <a-form :model="form" layout="vertical" @finish="submit">
          <a-form-item label="用户名" name="username">
            <a-input v-model:value="form.username" size="large" autocomplete="username" :maxlength="64" :disabled="busy" placeholder="请输入用户名" />
          </a-form-item>
          <a-form-item label="密码" name="password">
            <a-input-password v-model:value="form.password" size="large" :autocomplete="registering ? 'new-password' : 'current-password'" :disabled="busy" placeholder="请输入密码" />
          </a-form-item>
          <a-form-item v-if="registering" label="确认密码" name="confirmation">
            <a-input-password v-model:value="form.confirmation" size="large" autocomplete="new-password" :disabled="busy" placeholder="再次输入密码" />
          </a-form-item>
          <p v-if="registering" class="password-hint">用户名 3–64 位字母、数字或下划线，密码至少 8 个字符。</p>
          <a-button type="primary" html-type="submit" size="large" block :loading="busy" :disabled="!form.username.trim() || !form.password">{{ registering ? '注册账号' : '登录工作台' }}</a-button>
        </a-form>
        <p class="auth-switch">{{ registering ? '已有账号？' : '还没有账号？' }} <a :href="registering ? '#/login' : '#/register'" @click.prevent="switchPage">{{ registering ? '立即登录' : '立即注册' }}</a></p>
      </div>
    </section>
  </main>
</template>

<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { api, type CurrentUser } from '../api/client'

const props = defineProps<{ mode: 'login' | 'register' }>()
const emit = defineEmits<{ navigate: [mode: 'login' | 'register']; authenticated: [user: CurrentUser] }>()
const registering = computed(() => props.mode === 'register')
const form = reactive({ username: '', password: '', confirmation: '' })
const busy = ref(false)
const error = ref('')
const notice = ref('')

// 切换页面时清除密码和旧错误，注册成功允许保留用户名以便登录。
watch(() => props.mode, () => { form.password = ''; form.confirmation = ''; error.value = '' })
function switchPage() {
  if (busy.value) return
  notice.value = ''
  emit('navigate', registering.value ? 'login' : 'register')
}

// 注册时先检查表单，再将用户名及密码交给后端；登录结果由 Gate 统一处理。
async function submit() {
  if (busy.value) return
  const username = form.username.trim()
  const password = form.password
  error.value = ''
  notice.value = ''
  if (registering.value) {
    if (!/^[a-zA-Z0-9_]{3,64}$/.test(username)) { error.value = '用户名须为 3–64 位字母、数字或下划线'; return }
    if (password.length < 8 || new TextEncoder().encode(password).length > 72) { error.value = '密码至少 8 个字符，且最多 72 字节'; return }
    if (password !== form.confirmation) { error.value = '两次输入的密码不一致'; return }
  }
  busy.value = true
  try {
    if (registering.value) {
      await api.auth.register(username, password)
      notice.value = '注册成功，请登录。'
      emit('navigate', 'login')
    } else emit('authenticated', await api.auth.login(username, password))
  } catch (cause) { error.value = cause instanceof Error ? cause.message : '操作失败，请重试' }
  finally { busy.value = false; form.password = ''; form.confirmation = '' }
}
</script>

<style scoped>
.auth-page { min-height:100dvh; display:grid; grid-template-columns: minmax(340px, 44%) 1fr; background:#faf9fc; overflow:auto; height:100dvh; }
.auth-brand { background:#28243d; color:#f9f7ff; padding:clamp(30px,5vw,75px); display:flex; flex-direction:column; justify-content:space-between; gap:48px; }
.auth-brand-name { font-size:24px; font-weight:700; display:flex; align-items:center; gap:12px; }
.auth-brand-name span { color:#d9ceff; display:grid; place-items:center; background:#41395d; border-radius:12px; width:42px; height:42px; }
.auth-intro { max-width:480px; margin:auto 0; }.auth-intro h1 { font-size:clamp(30px,4vw,54px); line-height:1.25; margin:0 0 16px; letter-spacing:-1px; }.auth-intro p { color:#c0b5d9; font-size:16px; }
.canvas-preview { margin-top:40px; background:#f8f6ff; border:1px solid #9b8ac4; border-radius:12px; overflow:hidden; box-shadow:0 22px 60px #14102166; transform:rotate(-3deg); }
.preview-bar { height:34px; background:#e5def4; display:flex; gap:5px; align-items:center; padding-left:14px; }.preview-bar i { width:7px; height:7px; background:#9c8abf; border-radius:50%; }
.preview-body { display:grid; grid-template-columns:25% 1fr; min-height:188px; }.preview-side { background:#eeebf6; padding:16px 10px; display:grid; align-content:start; gap:10px; }.preview-side i { height:16px; background:#d9d0ed; border-radius:4px; }
.preview-canvas { padding:20px; }.preview-cover { height:55px; background:#b3a0e8; border-radius:5px; }.preview-line { height:8px; margin-top:12px; background:#d5cbe8; border-radius:4px; }.preview-line.short { width:58%; }.preview-grid { display:flex; gap:10px; margin-top:14px; }.preview-grid i { flex:1; height:38px; border:1px solid #c9bde3; border-radius:5px; background:#ede8f7; }
.auth-main { display:grid; place-items:center; padding:40px 24px; }.auth-card { width:min(100%,400px); background:#fff; padding:36px; border:1px solid #e8e3ef; border-radius:18px; box-shadow:0 18px 55px #38304912; }
.auth-card h2 { font-size:28px; margin:0 0 10px; color:#28243d; }.auth-card > p { color:#716b82; margin:0 0 30px; }.auth-alert { margin-bottom:16px; }.password-hint { font-size:12px; color:#716b82; margin:-8px 0 18px; }.auth-card :deep(.ant-btn-primary) { background:#7563bd; border-color:#7563bd; }.auth-card .auth-switch { text-align:center; margin:22px 0 0; }.auth-switch a { color:#6957b2; font-weight:600; }
@media(max-width:720px){.auth-page{grid-template-columns:1fr}.auth-brand{padding:20px 24px;gap:0}.auth-intro{display:none}.auth-main{padding:24px;align-items:start}.auth-card{padding:28px 22px}}
</style>
