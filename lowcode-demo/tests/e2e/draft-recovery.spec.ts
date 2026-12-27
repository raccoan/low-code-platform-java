import { expect, test, type Page } from '@playwright/test'
import type { PageDetail } from '../../src/api/client'

/** 使用真实浏览器 IndexedDB；只替代 HTTP 后端，测试不接触实际页面或数据库。 */
async function mockBackend(page: Page) {
  const pages = new Map<string, PageDetail>()
  const headers = { 'access-control-allow-origin': '*', 'access-control-allow-headers': 'Content-Type' }
  await page.route(url => url.pathname.startsWith('/api/'), async route => {
    const request = route.request()
    const path = new URL(request.url()).pathname
    // 【独立认证页面】模拟已登录用户，草稿测试直接进入工作台。
    if (path === '/api/auth/me') {
      await route.fulfill({ status: 200, json: { success: true, data: { id: 1, username: 'alice' } } })
      return
    }
    // 【页面归属】模拟后端发出的 CSRF Token，验证创建请求提交该请求头。
    if (path === '/api/auth/csrf') {
      await route.fulfill({ status: 200, json: { headerName: 'X-CSRF-TOKEN', token: 'draft-test-token' } })
      return
    }
    if (request.method() === 'OPTIONS') {
      await route.fulfill({ status: 204, headers: { ...headers, 'access-control-allow-methods': 'GET,POST,PUT,PATCH,DELETE,OPTIONS' } })
      return
    }
    let data: unknown
    let status = 200
    let message = ''
    if (path === '/api/pages' && request.method() === 'POST') {
      if (request.headers()['x-csrf-token'] !== 'draft-test-token') {
        await route.fulfill({ status: 403, json: { success: false, message: '缺少 CSRF Token' } })
        return
      }
      const body = request.postDataJSON()
      const record: PageDetail = { ...body, id: 'page-1', version: 1, createdAt: new Date().toISOString(), updatedAt: new Date().toISOString() }
      pages.set(record.id, record)
      data = record
    } else if (request.method() === 'PATCH' && path.endsWith('/name')) {
      // 【页面权限】模拟改名接口校验 CSRF Token。
      if (request.headers()['x-csrf-token'] !== 'draft-test-token') {
        await route.fulfill({ status: 403, json: { success: false, message: '缺少 CSRF Token' } })
        return
      }
      const record = pages.get(path.split('/').at(-2)!)
      const { name } = request.postDataJSON()
      if (!record) status = 404
      else if ([...pages.values()].some(other => other.id !== record.id && other.name === name)) {
        status = 409
        message = '页面名称已存在'
      } else {
        record.name = name
        data = record.name
      }
    } else if (path === '/api/pages') {
      data = Array.from(pages.values())
    } else {
      const record = pages.get(path.split('/').pop()!)
      if (!record) status = 404
      else if (request.method() === 'PUT') {
        // 【写入权限】模拟后端校验保存修改请求携带的 CSRF Token。
        if (request.headers()['x-csrf-token'] !== 'draft-test-token') {
          await route.fulfill({ status: 403, json: { success: false, message: '缺少 CSRF Token' } })
          return
        }
        const body = request.postDataJSON()
        if (body.expectedVersion !== record.version) status = 409
        else {
          Object.assign(record, { schema: body.schema, version: record.version + 1 })
          data = record
        }
      } else data = record
    }
    await route.fulfill({
      status, headers, contentType: 'application/json',
      body: JSON.stringify(status === 200 ? { success: true, data } : { success: false, message: message || (status === 409 ? '页面版本冲突' : '页面不存在') }),
    })
  })
  return pages
}

test('编辑后刷新，恢复真实 IndexedDB 草稿并保留撤销基线', async ({ page }) => {
  await mockBackend(page)
  await page.goto('./')
  await expect(page.getByRole('button', { name: /新建$/ })).toBeEnabled()
  await page.locator('[data-material="text"]').click()
  await page.locator('.props-panel textarea').fill('刷新后恢复的内容')
  await expect(page.getByRole('status')).toContainText('草稿已保存在此浏览器')
  page.on('dialog', dialog => dialog.accept())
  await page.reload()
  await expect(page.getByText('发现 1 份本地草稿')).toBeVisible()
  await expect(page.locator('[data-component-id]')).toHaveCount(0)
  await page.getByRole('button', { name: /本地草稿/ }).click()
  await page.getByRole('button', { name: '恢复', exact: true }).click()
  await expect(page.locator('[data-component-id]')).toContainText('刷新后恢复的内容')
  await expect(page.getByText('草稿已恢复到画布，尚未保存到服务器。')).toBeVisible()
  await expect(page.getByText('有未保存更改')).toBeVisible()
  await page.screenshot({ path: 'test-results/draft-recovered.png', fullPage: true })
})

test('旧版本草稿恢复后显示冲突且不会覆盖服务器新版', async ({ page }) => {
  const pages = await mockBackend(page)
  await page.goto('./')
  await expect(page.getByRole('button', { name: /新建$/ })).toBeEnabled()
  await page.locator('[data-material="text"]').click()
  await page.getByRole('button', { name: /保存页面$/ }).click()
  const dialog = page.getByRole('dialog')
  await dialog.locator('input').first().fill('版本恢复测试')
  await dialog.getByRole('button', { name: 'OK', exact: true }).click()
  await expect(page.getByRole('button', { name: /保存修改$/ })).toBeVisible()
  await page.locator('.props-panel textarea').fill('不能被丢弃的本地编辑')
  await expect(page.getByRole('status')).toContainText('草稿已保存在此浏览器')
  const server = pages.get('page-1')!
  server.version = 2
  server.schema = [{ id: 'remote', type: 'text', props: { text: '服务器新版' }, children: [] }]
  page.on('dialog', dialog => dialog.accept())
  await page.reload()
  // 刷新先打开同一张服务器页面，未保存的旧草稿仍由用户确认后恢复。
  await expect(page.locator('.page-identity b')).toHaveText('版本恢复测试')
  await expect(page.locator('[data-component-id]')).toContainText('服务器新版')
  await page.getByRole('button', { name: /本地草稿/ }).click()
  await page.getByRole('button', { name: '恢复', exact: true }).click()
  await expect(page.getByText(/草稿基于 v1，服务器当前为 v2/)).toBeVisible()
  await expect(page.locator('[data-component-id]')).toContainText('不能被丢弃的本地编辑')
  await page.getByRole('button', { name: /保存修改$/ }).click()
  await expect(page.getByText('页面版本冲突', { exact: true })).toBeVisible()
  expect(server.schema[0]!.props.text).toBe('服务器新版')
  await expect(page.locator('[data-component-id]')).toContainText('不能被丢弃的本地编辑')
})

test('改名重名时保留输入，改名成功后保留未保存的画布', async ({ page }) => {
  const pages = await mockBackend(page)
  await page.goto('./')
  await expect(page.getByRole('button', { name: /新建$/ })).toBeEnabled()
  await page.locator('[data-material="text"]').click()
  await page.getByRole('button', { name: /保存页面$/ }).click()
  const createDialog = page.getByRole('dialog')
  await createDialog.locator('input').first().fill('改名前的页面')
  await createDialog.getByRole('button', { name: 'OK', exact: true }).click()
  await expect(page.getByRole('button', { name: '改名前的页面', exact: true })).toBeVisible()

  const original = pages.get('page-1')!
  pages.set('page-2', { ...original, id: 'page-2', name: '已有名称' })
  const savedCanvas = structuredClone(original.schema)
  await page.locator('.props-panel textarea').fill('改名后仍在的本地编辑')

  await page.getByRole('button', { name: '改名前的页面', exact: true }).click()
  const renameDialog = page.getByRole('dialog', { name: '修改页面名称' })
  const nameInput = renameDialog.getByRole('textbox', { name: '新名称' })
  await expect(nameInput).toHaveValue('改名前的页面')
  await nameInput.fill('已有名称')
  await renameDialog.getByRole('button', { name: /^保\s*存$/ }).click()
  await expect(renameDialog.getByRole('alert')).toContainText('页面名称已存在')
  await expect(nameInput).toHaveValue('已有名称')

  await nameInput.fill('改名后的页面')
  const request = page.waitForRequest(req => req.method() === 'PATCH' && req.url().endsWith('/api/pages/page-1/name'))
  await renameDialog.getByRole('button', { name: /^保\s*存$/ }).click()
  expect((await request).postDataJSON()).toEqual({ name: '改名后的页面' })
  await expect(renameDialog).toBeHidden()
  await expect(page.getByRole('button', { name: '改名后的页面', exact: true })).toBeVisible()
  await expect(page.getByText('有未保存更改')).toBeVisible()
  await expect(page.locator('[data-component-id]')).toContainText('改名后仍在的本地编辑')
  expect(original.version).toBe(1)
  expect(original.schema).toEqual(savedCanvas)
  await page.getByRole('button', { name: /打开页面$/ }).click()
  await expect(page.getByRole('dialog').getByText('改名后的页面', { exact: true })).toBeVisible()
})
