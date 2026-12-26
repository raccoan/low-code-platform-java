import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

export default defineConfig({
  plugins: [vue()],
  base: '/lowcodeDemo/',
  // 【登录接入】开发环境也使用同源 /api，浏览器可以自动管理 Session Cookie。
  server: {
    proxy: { '/api': 'http://127.0.0.1:8080' },
  },
  build: {
    outDir: 'docs'   // 直接输出到 docs
  }
})
