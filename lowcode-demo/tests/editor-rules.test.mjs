// 【新增 2026-10-30】真实 Pinia 编辑规则回归测试；不调用后端。
import { test } from 'node:test'
import assert from 'node:assert/strict'
import fs from 'node:fs'
import vm from 'node:vm'
import { createRequire } from 'node:module'
const require = createRequire(import.meta.url)
const ts = require('typescript')
const pinia = require('pinia')
const copy = value => JSON.parse(JSON.stringify(value))
function setup() {
  pinia.setActivePinia(pinia.createPinia())
  const context = { exports: {}, window: { setTimeout, clearTimeout }, require: key => key === 'pinia' ? pinia : key === '../utils/deepClone' ? { deepClone: copy } : require(key) }
  const source = fs.readFileSync(new URL('../src/store/editor.ts', import.meta.url), 'utf8')
  vm.runInNewContext(ts.transpileModule(source, { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2020 } }).outputText, context)
  return context.exports.useEditorStore()
}
const text = id => ({ id, type: 'text', props: { text: id }, children: [] })
test('防抖尚未结束也能立即撤销并重做', () => {
  const s = setup()
  s.addComponent(text('a'))
  s.undo()
  assert.equal(s.components.length, 0)
  s.redo()
  assert.equal(s.components[0].id, 'a')
})
test('无变化快照不破坏重做，新增编辑才截断分支', () => {
  const s = setup()
  s.addComponent(text('a')); s.flushHistory()
  s.addComponent(text('b')); s.flushHistory()
  s.undo(); s.saveHistory(); s.flushHistory(); s.redo()
  assert.equal(s.components.length, 2)
  s.undo(); s.addComponent(text('c')); s.flushHistory(); s.redo()
  assert.equal(s.components[1].id, 'c')
})
test('普通组件不能作为粘贴容器，回退根节点且生成新ID', () => {
  const s = setup()
  s.loadDocument([text('a')])
  s.pasteComponent(text('b'), 'a'); s.flushHistory()
  assert.equal(s.components.length, 2)
  assert.equal(s.components[0].children.length, 0)
  assert.notEqual(s.components[1].id, 'b')
})
test('容器可接收粘贴，所有后代ID重新生成', () => {
  const s = setup()
  s.loadDocument([{ id: 'row', type: 'row', props: {}, children: [] }])
  s.pasteComponent({ id: 'col', type: 'col', props: {}, children: [text('child')] }, 'row')
  s.flushHistory()
  assert.equal(s.components.length, 1)
  const pasted = s.components[0].children[0]
  assert.notEqual(pasted.id, 'col')
  assert.notEqual(pasted.children[0].id, 'child')
})
test('删除容器清除后代选择，撤销恢复完整子树', () => {
  const s = setup()
  s.loadDocument([{ id: 'row', type: 'row', props: {}, children: [text('a')] }])
  s.selectComponent('a'); s.deleteComponent('row')
  assert.equal(s.selectedId, '')
  s.undo()
  assert.equal(s.components[0].children[0].id, 'a')
})
