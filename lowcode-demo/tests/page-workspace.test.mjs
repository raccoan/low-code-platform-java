// 【新增 2026-10-30】Node 内置测试 + TypeScript 转译；不访问数据库或真实后端。
import { test } from 'node:test'
import assert from 'node:assert/strict'
import fs from 'node:fs'
import vm from 'node:vm'
import { createRequire } from 'node:module'
const localRequire = createRequire(new URL('../package.json', import.meta.url))
const ts = localRequire('typescript')
const vue = localRequire('vue')
const root = new URL('../src/', import.meta.url)
function evaluate(file, imports) {
  const source = fs.readFileSync(new URL(file, root), 'utf8').replace('import.meta.env.VITE_API_BASE_URL', 'undefined')
  const context = { exports: {}, require: key => {
    if (key in imports) return imports[key]
    return localRequire(key)
  }, console, setTimeout, clearTimeout }
  const code = ts.transpileModule(source, { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2020 } }).outputText
  vm.runInNewContext(code, context)
  return context.exports
}
class MockApiError extends Error { constructor(message, status) { super(message); this.status = status } }
const document = text => [{ id: 'a', type: 'text', props: { text }, children: [] }]
const copy = x => JSON.parse(JSON.stringify(x))
function page(version = 1, text = 'old', id = 'p1') {
  return { id, name: id, description: '', createdAt: '2026-10-30T00:00:00Z', updatedAt: '2026-10-30T00:00:00Z', version, schema: document(text) }
}
const ok = data => ({ success: true, data })
function setup() {
  const calls = []
  let resolvePut
  const api = {
    pages: {
      list: async () => ok([page()]),
      get: async id => ok(page(1, 'old', id)),
      create: async payload => { calls.push(['create', copy(payload)]); return ok({ ...page(), schema: copy(payload.schema) }) },
      update: async (id, payload) => { calls.push(['update', id, copy(payload)]); return ok({ ...page(2), schema: copy(payload.schema) }) },
      delete: async (id, expected) => { calls.push(['delete', id, expected]); return { success: true } },
    },
    versions: {
      list: async () => ok([{ id: 'v1', version: 1, createdAt: '' }]),
      get: async (id, version) => ok({ id: 'v1', pageId: id, version, createdAt: '', schema: document('history') }),
      restore: async (id, version, expected) => { calls.push(['restore', id, version, expected]); return ok(page(3, 'restored', id)) },
    },
  }
  const editor = vue.reactive({
    components: [], history: [[]], selectedId: '',
    loadDocument(schema) { this.components = copy(schema); this.history = [copy(schema)]; this.selectedId = '' },
  })
  let allow = true
  const controller = evaluate('composables/usePageWorkspace.ts', { vue, '../api/client': { api, ApiError: MockApiError } })
  const w = controller.usePageWorkspace(editor, () => allow)
  return { w, editor, api, calls, deny: () => { allow = false }, deferPut: () => {
    api.pages.update = async (id, payload) => { calls.push(['update', id, copy(payload)]); return new Promise(resolve => { resolvePut = resolve }) }
  }, finishPut: data => resolvePut(ok(data)) }
}

test('加载详情记录版本并建立画布基线', async () => {
  const { w, editor } = setup()
  await w.openPage('p1')
  assert.equal(w.currentPage.value.version, 1)
  assert.equal(w.dirty.value, false)
  assert.equal(editor.history[0][0].props.text, 'old')
})
test('保存使用加载时版本，而不是刷新列表的最新版本', async () => {
  const { w, api, editor, calls } = setup()
  await w.openPage('p1')
  api.pages.list = async () => ok([page(9)])
  await w.refreshPages()
  editor.components = document('local')
  await w.savePage()
  assert.equal(calls[0][2].expectedVersion, 1)
  assert.equal(w.currentPage.value.version, 2)
  assert.equal(w.dirty.value, false)
})
test('409保留本地画布和旧版本，显示冲突且不自动重试', async () => {
  const { w, api, editor } = setup()
  await w.openPage('p1')
  editor.components = document('unsaved')
  let count = 0
  api.pages.update = async () => { count++; throw new MockApiError('版本冲突', 409) }
  assert.equal(await w.savePage(), false)
  assert.equal(editor.components[0].props.text, 'unsaved')
  assert.equal(w.currentPage.value.version, 1)
  assert.equal(w.conflict.value, true)
  assert.equal(w.dirty.value, true)
  assert.equal(count, 1)
})
test('普通网络失败同样保留本地编辑，不假报成功', async () => {
  const { w, api, editor } = setup()
  await w.openPage('p1')
  editor.components = document('unsaved')
  api.pages.update = async () => { throw new Error('network') }
  assert.equal(await w.savePage(), false)
  assert.equal(w.dirty.value, true)
  assert.equal(w.success.value, '')
})
test('保存请求期间的新编辑不被标记成已保存', async () => {
  const s = setup()
  await s.w.openPage('p1')
  s.editor.components = document('submitted')
  s.deferPut()
  const task = s.w.savePage()
  s.editor.components = document('edited while pending')
  s.finishPut(page(2, 'submitted'))
  await task
  assert.equal(s.w.currentPage.value.version, 2)
  assert.equal(s.w.dirty.value, true)
  assert.equal(s.editor.components[0].props.text, 'edited while pending')
})
test('保存中重复调用不会发送第二个请求', async () => {
  const s = setup()
  await s.w.openPage('p1')
  s.deferPut()
  const first = s.w.savePage()
  assert.equal(await s.w.savePage(), false)
  assert.equal(s.calls.length, 1)
  s.finishPut(page(2)); await first
})
test('恢复使用当前读取版本，载入返回Schema并重建本地历史', async () => {
  const { w, editor, calls } = setup()
  await w.openPage('p1')
  editor.components = document('local')
  await w.restoreVersion(1)
  assert.deepEqual(calls[0], ['restore', 'p1', 1, 1])
  assert.equal(w.currentPage.value.version, 3)
  assert.equal(editor.components[0].props.text, 'restored')
  assert.equal(editor.history.length, 1)
  assert.equal(w.dirty.value, false)
})
test('取消恢复时不发请求、不改画布', async () => {
  const { w, deny, calls, editor } = setup()
  await w.openPage('p1'); deny()
  assert.equal(await w.restoreVersion(1), false)
  assert.equal(calls.length, 0)
  assert.equal(editor.components[0].props.text, 'old')
})
test('取消放弃修改时不切换页面', async () => {
  const { w, editor, deny } = setup()
  await w.openPage('p1'); editor.components = document('local'); deny()
  assert.equal(await w.openPage('p2'), false)
  assert.equal(w.currentPage.value.id, 'p1')
  assert.equal(editor.components[0].props.text, 'local')
})
test('只读查看历史不修改当前画布和版本', async () => {
  const { w, editor } = setup()
  await w.openPage('p1')
  await w.previewVersion(1)
  assert.equal(w.versionDetail.value.schema[0].props.text, 'history')
  assert.equal(editor.components[0].props.text, 'old')
  assert.equal(w.currentPage.value.version, 1)
})
test('迟到历史详情不串入新页面', async () => {
  const { w, api } = setup()
  await w.openPage('p1')
  let finish
  api.versions.get = async () => new Promise(resolve => { finish = resolve })
  const task = w.previewVersion(1)
  await w.openPage('p2')
  finish(ok({ pageId: 'p1', version: 1, schema: [] }))
  await task
  assert.equal(w.versionDetail.value, null)
})
test('列表已更新时旧画布必须重新打开，才能删除当前页面', async () => {
  const { w, api, editor, calls } = setup()
  await w.openPage('p1')
  api.pages.list = async () => ok([page(9)])
  await w.refreshPages()
  assert.equal(await w.removePage(w.pageList.value[0]), false)
  assert.equal(w.currentPage.value.version, 1)
  assert.equal(editor.components[0].props.text, 'old')
  assert.deepEqual(calls, [])
  assert.match(w.error.value, /v1.*v9.*重新加载/)

  api.pages.get = async () => ok(page(9, 'latest'))
  await w.openPage('p1')
  assert.equal(w.currentPage.value.version, 9)
  assert.equal(await w.removePage(w.pageList.value[0]), true)
  assert.deepEqual(calls, [['delete', 'p1', 9]])
  assert.equal(w.currentPage.value, null)
})

test('删除未打开的页面使用对应列表行的版本', async () => {
  const { w, calls } = setup()
  await w.openPage('p1')
  assert.equal(await w.removePage(page(9, 'other', 'p2')), true)
  assert.deepEqual(calls, [['delete', 'p2', 9]])
  assert.equal(w.currentPage.value.id, 'p1')
})

test('服务端在列表刷新后又更新时，409 保留画布并提示重新打开', async () => {
  const { w, api, editor, calls } = setup()
  await w.openPage('p1')
  api.pages.delete = async (id, expected) => {
    calls.push(['delete', id, expected])
    throw new MockApiError('页面已被修改，请刷新后删除', 409)
  }
  assert.equal(await w.removePage(page(1)), false)
  assert.deepEqual(calls, [['delete', 'p1', 1]])
  assert.equal(w.currentPage.value.id, 'p1')
  assert.equal(editor.components[0].props.text, 'old')
  assert.equal(w.conflict.value, true)
  assert.match(w.error.value, /重新加载/)
})
test('旧Node响应缺少version时拒绝载入', async () => {
  const { w, api } = setup()
  api.pages.get = async () => ok({ ...page(), version: undefined })
  assert.equal(await w.openPage('p1'), false)
  assert.equal(w.currentPage.value, null)
  assert.match(w.error.value, /version 和 schema/)
})

// 【新增】直接执行真实client.ts，验证PUT/restore/DELETE参数和HTTP错误状态。
function clientSetup(status = 200, result = ok({})) {
  const calls = []
  const source = fs.readFileSync(new URL('api/client.ts', root), 'utf8').replace('import.meta.env.VITE_API_BASE_URL', 'undefined')
  const context = { exports: {}, fetch: async (url, options) => {
    calls.push({ url, options })
    if (url.endsWith('/auth/csrf')) return { ok: true, status: 200, json: async () => ({ headerName: 'X-CSRF-TOKEN', token: 'test-token' }) }
    return { ok: status < 400, status, json: async () => result }
  } }
  vm.runInNewContext(ts.transpileModule(source, { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2020 } }).outputText, context)
  return { ...context.exports, calls }
}
test('API保存、恢复、删除、改名和清理历史准确传入参数与CSRF Token', async () => {
  const { api, calls } = clientSetup()
  await api.pages.update('p/1', { schema: [], expectedVersion: 3 })
  await api.versions.restore('p/1', 1, 3)
  await api.pages.delete('p/1', 3)
  await api.pages.rename('p/1', 'new-name')
  await api.versions.clearOlder('p/1', 3)
  // 【写入权限】五项写请求均获取 Token，需要版本保护的操作保留 expectedVersion。
  const writes = calls.filter(call => !call.url.endsWith('/auth/csrf'))
  assert.equal(calls.filter(call => call.url.endsWith('/auth/csrf')).length, 5)
  assert.equal(writes[0].options.headers['X-CSRF-TOKEN'], 'test-token')
  assert.equal(writes[1].options.headers['X-CSRF-TOKEN'], 'test-token')
  assert.equal(writes[2].options.headers['X-CSRF-TOKEN'], 'test-token')
  assert.equal(writes[3].options.headers['X-CSRF-TOKEN'], 'test-token')
  assert.equal(writes[4].options.headers['X-CSRF-TOKEN'], 'test-token')
  assert.equal(JSON.parse(writes[0].options.body).expectedVersion, 3)
  assert.equal(JSON.parse(writes[1].options.body).expectedVersion, 3)
  assert.match(writes[0].url, /p%2F1$/)
  assert.match(writes[2].url, /expectedVersion=3$/)
  assert.match(writes[3].url, /p%2F1\/name$/)
  assert.equal(JSON.parse(writes[3].options.body).name, 'new-name')
  assert.match(writes[4].url, /\/versions\/page\/p%2F1\?expectedVersion=3$/)
  assert.equal(writes[4].options.method, 'DELETE')
  assert.equal(writes[4].options.credentials, 'same-origin')
})
test('API将409保留成有状态码的异常', async () => {
  const { api } = clientSetup(409, { success: false, message: '页面已被修改' })
  await assert.rejects(api.pages.get('x'), error => error.status === 409 && /修改/.test(error.message))
})

test('真实Pinia加载页面会取消待执行快照，撤销基线不是空画布', async () => {
  const pinia = localRequire('pinia')
  pinia.setActivePinia(pinia.createPinia())
  const source = fs.readFileSync(new URL('store/editor.ts', root), 'utf8')
  const context = {
    exports: {}, window: { setTimeout, clearTimeout }, setTimeout, clearTimeout,
    require: key => key === 'pinia' ? pinia : key === '../utils/deepClone' ? { deepClone: copy } : localRequire(key),
  }
  vm.runInNewContext(ts.transpileModule(source, { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2020 } }).outputText, context)
  const store = context.exports.useEditorStore()
  store.loadDocument(document('loaded'))
  store.components = document('pending old edit')
  store.saveHistory()
  store.loadDocument(document('restored'))
  await new Promise(resolve => setTimeout(resolve, 150))
  assert.equal(store.history.length, 1)
  assert.equal(store.history[0][0].props.text, 'restored')
  store.undo()
  assert.equal(store.components[0].props.text, 'restored')
})
