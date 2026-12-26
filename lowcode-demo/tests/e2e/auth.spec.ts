import { expect, test } from '@playwright/test'

// 【登录接入】真实浏览器验收 Vue 登录流程，模拟后端的 Session 与 CSRF 生命周期。
test('独立注册登录页面、错误密码、刷新恢复身份和退出', async ({ page }) => {
  let signedIn = false
  let csrfToken = ''
  let tokenVersion = 0
  const users = new Set(['alice'])
  // 仅匹配真正的 API 路径，避免拦截 Vite 加载的 src/api/client.ts 模块。
  await page.route(url => url.pathname.startsWith('/api/'), async route => {
    const request = route.request()
    const path = new URL(request.url()).pathname
    const reply = (status: number, data: unknown) => route.fulfill({ status, json: data })
    if (path === '/api/auth/csrf') {
      csrfToken = `token-${++tokenVersion}`
      return reply(200, { headerName: 'X-CSRF-TOKEN', token: csrfToken })
    }
    if (path === '/api/auth/me') {
      return signedIn ? reply(200, { success: true, data: { id: 1, username: 'alice' } }) : reply(401, {})
    }
    if (path === '/api/auth/register') {
      if (!csrfToken || request.headers()['x-csrf-token'] !== csrfToken) return reply(403, {})
      const data = request.postDataJSON()
      if (users.has(data.username)) return reply(409, { success: false, message: '用户名已存在' })
      users.add(data.username)
      return reply(201, { success: true })
    }
    if (path === '/api/auth/login' || path === '/api/auth/logout') {
      if (!csrfToken || request.headers()['x-csrf-token'] !== csrfToken) return reply(403, {})
      csrfToken = ''
      if (path.endsWith('/login')) {
        const form = new URLSearchParams(request.postData() || '')
        if (form.get('username') !== 'alice' || form.get('password') !== 'test123456') return reply(401, { success: false })
        signedIn = true
      } else signedIn = false
      return reply(200, { success: true })
    }
    return reply(200, { success: true, data: [] })
  })

  await page.goto('./')
  await expect(page).toHaveURL(/#\/login$/)
  await expect(page.locator('.editor-app')).toHaveCount(0)
  await page.getByRole('link', { name: '立即注册' }).click()
  await expect(page).toHaveURL(/#\/register$/)
  const dialog = page.locator('.auth-card')
  await dialog.locator('input[autocomplete="username"]').fill('bob')
  await dialog.locator('input[autocomplete="new-password"]').nth(0).fill('test123456')
  await dialog.locator('input[autocomplete="new-password"]').nth(1).fill('test123456')
  await dialog.getByRole('button', { name: '注册账号' }).click()
  await expect(page).toHaveURL(/#\/login$/)
  await expect(dialog.getByText('注册成功，请登录。')).toBeVisible()
  await dialog.locator('input[autocomplete="username"]').fill('alice')
  await dialog.locator('input[autocomplete="current-password"]').fill('wrong')
  await dialog.getByRole('button', { name: '登录工作台' }).click()
  await expect(dialog.getByText('用户名或密码错误')).toBeVisible()
  await dialog.locator('input[autocomplete="current-password"]').fill('test123456')
  await dialog.getByRole('button', { name: '登录工作台' }).click()
  await expect(page.locator('.auth-status')).toContainText('alice')

  await page.reload()
  await expect(page.locator('.auth-status')).toContainText('alice')
  await page.getByRole('button', { name: /^退\s*出$/ }).click()
  await expect(page.getByRole('button', { name: '登录工作台' })).toBeVisible()
  await expect(page.locator('.auth-status')).toHaveCount(0)
  await expect(page).toHaveURL(/#\/login$/)
})
