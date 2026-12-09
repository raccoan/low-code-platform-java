import 'fake-indexeddb/auto'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { effectScope, nextTick, reactive, type EffectScope } from 'vue'
import { createDraftRepository } from '../src/drafts/repository'
import type { DraftRepository, LocalDraft } from '../src/drafts/schema'
import type { PageDetail } from '../src/api/client'
import { api, ApiError } from '../src/api/client'
import type { ComponentSchema } from '../src/schema/components'
import type { useEditorStore } from '../src/store/editor'
import { usePageWorkspace } from '../src/composables/usePageWorkspace'
import { useDraftWorkspace } from '../src/composables/useDraftWorkspace'

vi.mock('../src/api/client', () => {
  class ApiError extends Error {
    status: number
    constructor(message: string, status: number) { super(message); this.status = status }
  }
  return {
    ApiError, BASE_URL: 'http://test/api',
    api: { pages: { get: vi.fn(), list: vi.fn(), update: vi.fn(), create: vi.fn(), delete: vi.fn() },
      versions: { list: vi.fn(), get: vi.fn(), restore: vi.fn() } },
  }
})

const scopes: EffectScope[] = []
const scope = 'test:anonymous'
const document = (text: string): ComponentSchema[] => [{ id: 'text', type: 'text', props: { text }, children: [] }]
const page = (version = 1, text = 'server', id = 'page-1'): PageDetail => ({
  id, name: id, description: '', version, schema: document(text), createdAt: '2026-11-07', updatedAt: '2026-11-07',
})
const storedDraft = (id = 'previous-session', savedPage: PageDetail | null = null): LocalDraft => ({
  formatVersion: 1, id, scope, createdAt: 1, updatedAt: 2,
  snapshot: {
    page: savedPage, baseline: JSON.stringify(savedPage?.schema ?? []), schema: document('local draft'),
  },
})

function repository() { return createDraftRepository(`workspace-${crypto.randomUUID()}`) }

async function setup(storage: DraftRepository, confirm = () => true) {
  const editor = reactive({
    components: [] as ComponentSchema[],
    history: [[]] as ComponentSchema[][],
    loadDocument(schema: ComponentSchema[]) {
      this.components = JSON.parse(JSON.stringify(schema))
      this.history = [JSON.parse(JSON.stringify(schema))]
    },
  }) as unknown as ReturnType<typeof useEditorStore>
  const owner = effectScope()
  scopes.push(owner)
  const workspace = usePageWorkspace(editor, confirm)
  const w = owner.run(() => useDraftWorkspace(editor, workspace, {
    repository: storage, scope, debounceMs: 10, confirmLeave: confirm,
  }))!
  await w.initializeDrafts()
  return { w, editor, workspace }
}

beforeEach(() => {
  vi.clearAllMocks()
  vi.mocked(api.pages.list).mockResolvedValue({ success: true, data: [] })
  vi.mocked(api.pages.get).mockImplementation(async id => ({ success: true, data: page(1, 'server', id) }))
  vi.mocked(api.pages.update).mockImplementation(async (id, payload) => ({
    success: true, data: { ...page(payload.expectedVersion + 1, '', id), schema: payload.schema! },
  }))
  vi.mocked(api.pages.create).mockImplementation(async payload => ({
    success: true, data: { ...page(), schema: payload.schema },
  }))
})

afterEach(async () => {
  scopes.splice(0).forEach(owner => owner.stop())
  // 让卸载前最后一次 IndexedDB 写入完成，不把异步清理泄漏到下一用例。
  await new Promise(resolve => setTimeout(resolve, 25))
})

describe('草稿自动备份与恢复', () => {
  it('首次进入仅提示旧草稿，明确恢复后重建撤销基线且不提交服务器', async () => {
    const storage = repository()
    await storage.put(storedDraft())
    const { w, editor } = await setup(storage)
    expect(editor.components).toEqual([])
    expect(w.drafts.value).toHaveLength(1)
    expect(await w.recoverDraft('previous-session')).toBe(true)
    expect(editor.components).toEqual(document('local draft'))
    expect(editor.history).toEqual([document('local draft')])
    expect(w.dirty.value).toBe(true)
    expect(api.pages.create).not.toHaveBeenCalled()
    expect(api.pages.update).not.toHaveBeenCalled()
    const records = (await storage.list(scope)).drafts
    expect(records).toHaveLength(1)
    expect(records[0]!.id).not.toBe('previous-session')
  })

  it('深层属性编辑经防抖落库，刷新后的新工作区可以恢复', async () => {
    const storage = repository()
    const first = await setup(storage)
    first.editor.components = document('first')
    await nextTick()
    first.editor.components[0]!.props.text = 'latest'
    await vi.waitFor(async () => {
      expect((await storage.list(scope)).drafts[0]?.snapshot.schema[0]?.props.text).toBe('latest')
    })
    const reloaded = await setup(storage)
    expect(reloaded.w.drafts.value).toHaveLength(1)
    await reloaded.w.recoverDraft(reloaded.w.drafts.value[0]!.id)
    expect(reloaded.editor.components[0]!.props.text).toBe('latest')
  })

  it('即使尚未到防抖时间，切页前也保存原页面内容和版本', async () => {
    const storage = repository()
    const { w, editor } = await setup(storage)
    await w.openPage('first')
    editor.components = document('unsaved first')
    await w.openPage('second')
    const records = (await storage.list(scope)).drafts
    expect(records).toHaveLength(1)
    expect(records[0]!.snapshot.page?.id).toBe('first')
    expect(records[0]!.snapshot.page?.version).toBe(1)
    expect(records[0]!.snapshot.schema[0]!.props.text).toBe('unsaved first')
    expect(w.currentPage.value?.id).toBe('second')
    expect(w.dirty.value).toBe(false)
  })

  it('服务器已有新版时保留草稿原版本，后续 409 不吞掉草稿', async () => {
    const storage = repository()
    await storage.put(storedDraft('old', page(2)))
    vi.mocked(api.pages.get).mockResolvedValue({ success: true, data: page(5) })
    const { w, editor } = await setup(storage)
    await w.recoverDraft('old')
    expect(w.currentPage.value?.version).toBe(2)
    expect(w.conflict.value).toBe(true)
    expect(w.recoveryNotice.value).toContain('v5')
    vi.mocked(api.pages.update).mockRejectedValue(new ApiError('版本冲突', 409))
    expect(await w.savePage()).toBe(false)
    expect(api.pages.update).toHaveBeenCalledWith('page-1', expect.objectContaining({ expectedVersion: 2 }))
    expect(editor.components[0]!.props.text).toBe('local draft')
    expect((await storage.list(scope)).drafts).toHaveLength(1)
  })

  it('已删除页面恢复为新页面；网络中断则仍保留原基线', async () => {
    const storage = repository()
    await storage.put(storedDraft('deleted', page(3)))
    vi.mocked(api.pages.get).mockRejectedValue(new ApiError('页面不存在', 404))
    const first = await setup(storage)
    await first.w.recoverDraft('deleted')
    expect(first.w.currentPage.value).toBeNull()
    expect(first.w.baseline.value).toBe('[]')
    await storage.put(storedDraft('offline', page(4)))
    vi.mocked(api.pages.get).mockRejectedValue(new Error('offline'))
    const second = await setup(storage)
    await second.w.recoverDraft('offline')
    expect(second.w.currentPage.value?.version).toBe(4)
    expect(second.w.recoveryNotice.value).toContain('无法核对')
  })

  it('同页两个标签页独立备份，保存一方不删除另一方', async () => {
    const storage = repository()
    const a = await setup(storage)
    const b = await setup(storage)
    await a.w.openPage('page-1')
    await b.w.openPage('page-1')
    a.editor.components = document('tab a')
    b.editor.components = document('tab b')
    await Promise.all([a.w.flushDraft(), b.w.flushDraft()])
    expect((await storage.list(scope)).drafts).toHaveLength(2)
    await a.w.savePage()
    const records = (await storage.list(scope)).drafts
    expect(records).toHaveLength(1)
    expect(records[0]!.snapshot.schema[0]!.props.text).toBe('tab b')
  })

  it('保存期间的新修改按新版本继续备份，不能清掉整个草稿', async () => {
    const storage = repository()
    const { w, editor } = await setup(storage)
    await w.openPage('page-1')
    editor.components = document('submitted')
    let finish!: (value: { success: boolean; data: PageDetail }) => void
    vi.mocked(api.pages.update).mockImplementation(() => new Promise(resolve => { finish = resolve }))
    const saving = w.savePage()
    await vi.waitFor(() => expect(api.pages.update).toHaveBeenCalled())
    editor.components = document('new edits during save')
    finish({ success: true, data: page(2, 'submitted') })
    expect(await saving).toBe(true)
    expect(w.dirty.value).toBe(true)
    const saved = (await storage.list(scope)).drafts[0]!
    expect(saved.snapshot.page?.version).toBe(2)
    expect(JSON.parse(saved.snapshot.baseline)).toEqual(document('submitted'))
    expect(saved.snapshot.schema).toEqual(document('new edits during save'))
  })

  it('另存成功清理原会话草稿，失败则继续保留', async () => {
    const storage = repository()
    const { w, editor } = await setup(storage)
    editor.components = document('new page')
    await w.flushDraft()
    vi.mocked(api.pages.create).mockRejectedValueOnce(new Error('network'))
    expect(await w.createPage('new', '')).toBe(false)
    expect((await storage.list(scope)).drafts).toHaveLength(1)
    expect(await w.createPage('new', '')).toBe(true)
    expect((await storage.list(scope)).drafts).toHaveLength(0)
  })

  it('慢写入期间撤销回上次已备份内容，最终仍以撤销后的内容落库', async () => {
    const storage = repository()
    const { w, editor } = await setup(storage)
    editor.components = document('A')
    await w.flushDraft()
    const put = storage.put.bind(storage)
    let release!: () => void
    const gate = new Promise<void>(resolve => { release = resolve })
    vi.spyOn(storage, 'put').mockImplementation(async draft => {
      if (draft.snapshot.schema[0]!.props.text === 'B') await gate
      await put(draft)
    })
    editor.components = document('B')
    const writingB = w.flushDraft()
    editor.components = document('A')
    const writingA = w.flushDraft()
    release()
    await Promise.all([writingB, writingA])
    expect((await storage.list(scope)).drafts[0]!.snapshot.schema).toEqual(document('A'))
    await nextTick()
    await w.flushDraft()
    expect(w.draftStatus.value).toBe('saved')
  })

  it('取消恢复不改变当前画布，也不消费恢复来源', async () => {
    const storage = repository()
    await storage.put(storedDraft())
    const { w, editor } = await setup(storage, () => false)
    editor.components = document('keep this')
    expect(await w.recoverDraft('previous-session')).toBe(false)
    expect(editor.components).toEqual(document('keep this'))
    expect(await storage.get('previous-session', scope)).toBeDefined()
  })

  it('当前修改备份失败时取消覆盖画布，保留双方内容', async () => {
    const storage = repository()
    await storage.put(storedDraft())
    const failing: DraftRepository = { ...storage, put: async () => { throw new Error('quota') } }
    const { w, editor } = await setup(failing)
    editor.components = document('current unsaved content')
    expect(await w.recoverDraft('previous-session')).toBe(false)
    expect(editor.components).toEqual(document('current unsaved content'))
    expect(await storage.get('previous-session', scope)).toBeDefined()
  })

  it('存储失败有反馈且不阻止服务端保存，恢复来源在备份失败时不删除', async () => {
    const storage = repository()
    await storage.put(storedDraft())
    const failing: DraftRepository = { ...storage, put: async () => { throw new Error('quota') } }
    const { w, editor } = await setup(failing)
    expect(await w.recoverDraft('previous-session')).toBe(true)
    expect(w.draftStatus.value).toBe('error')
    expect(await storage.get('previous-session', scope)).toBeDefined()
    expect(editor.components).toEqual(document('local draft'))
    expect(await w.createPage('saved remotely', '')).toBe(true)
    expect(w.currentPage.value).not.toBeNull()
  })
})
