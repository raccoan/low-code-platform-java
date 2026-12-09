import 'fake-indexeddb/auto'
import { openDB } from 'idb'
import { describe, expect, it } from 'vitest'
import { createDraftRepository } from '../src/drafts/repository'
import type { LocalDraft } from '../src/drafts/schema'

const draft = (id: string, scope = 'api:user-1'): LocalDraft => ({
  formatVersion: 1, id, scope, createdAt: 1, updatedAt: 2,
  snapshot: {
    page: null, baseline: '[]',
    schema: [{ id: 'text-1', type: 'text', props: { text: '未保存内容' }, children: [] }],
  },
})

describe('IndexedDB 草稿仓库', () => {
  it('重新创建仓库后仍能读到真实 IndexedDB 数据', async () => {
    const name = `drafts-${crypto.randomUUID()}`
    const first = createDraftRepository(name)
    await first.put(draft('one'))
    const reloaded = createDraftRepository(name)
    expect(await reloaded.get('one', 'api:user-1')).toEqual(draft('one'))
  })

  it('作用域隔离查询和删除，清理一份草稿不影响另一标签页', async () => {
    const repository = createDraftRepository(`drafts-${crypto.randomUUID()}`)
    await repository.put(draft('tab-a'))
    await repository.put(draft('tab-b'))
    await repository.put(draft('other-user', 'api:user-2'))
    await repository.remove('other-user', 'api:user-1')
    await repository.remove('tab-a', 'api:user-1')
    expect((await repository.list('api:user-1')).drafts.map(item => item.id)).toEqual(['tab-b'])
    expect(await repository.get('other-user', 'api:user-1')).toBeUndefined()
    expect(await repository.get('other-user', 'api:user-2')).toBeDefined()
  })

  it('跳过但不删除不兼容格式，避免旧程序破坏未来版本', async () => {
    const name = `drafts-${crypto.randomUUID()}`
    const repository = createDraftRepository(name)
    await repository.put(draft('supported'))
    const database = await openDB(name, 1)
    await database.put('drafts', { ...draft('future'), formatVersion: 2 })
    const result = await repository.list('api:user-1')
    expect(result.drafts.map(item => item.id)).toEqual(['supported'])
    expect(result.unsupportedCount).toBe(1)
    expect(await database.get('drafts', 'future')).toBeDefined()
    database.close()
  })

  it('恢复后的条件删除不会移除原标签页刚写入的新内容', async () => {
    const repository = createDraftRepository(`drafts-${crypto.randomUUID()}`)
    const previous = draft('live-tab')
    await repository.put(previous)
    const changed = draft('live-tab')
    changed.snapshot.schema[0]!.props.text = 'another edit'
    await repository.put(changed)
    await repository.remove('live-tab', previous.scope, JSON.stringify(previous.snapshot))
    expect((await repository.get('live-tab', previous.scope))?.snapshot.schema[0]!.props.text).toBe('another edit')
  })

  it('拒绝不合法基线和重复节点 ID，而不是将损坏数据恢复进编辑器', async () => {
    const repository = createDraftRepository(`drafts-${crypto.randomUUID()}`)
    const invalid = draft('invalid')
    invalid.snapshot.baseline = '{invalid json'
    await expect(repository.put(invalid)).rejects.toThrow()
    const duplicate = draft('duplicate')
    duplicate.snapshot.schema.push(duplicate.snapshot.schema[0]!)
    await expect(repository.put(duplicate)).rejects.toThrow()
  })
})
