import { openDB, type DBSchema, type IDBPDatabase } from 'idb'
import { localDraftSchema, type DraftRepository, type LocalDraft } from './schema'

interface DraftDatabase extends DBSchema {
  drafts: {
    key: string
    value: LocalDraft
    indexes: { 'by-scope': string }
  }
}

/** 延迟打开数据库：存储不可用时仍允许正常编辑和服务端保存。 */
export function createDraftRepository(databaseName = 'canvas-editor-drafts'): DraftRepository {
  let connection: Promise<IDBPDatabase<DraftDatabase>> | undefined

  // 按需打开 IndexedDB，失败后允许再次尝试。
  function database() {
    if (!connection) {
      connection = openDB<DraftDatabase>(databaseName, 1, {
        upgrade(db) {
          db.createObjectStore('drafts', { keyPath: 'id' }).createIndex('by-scope', 'scope')
        },
        blocking() {
          void connection?.then(db => db.close())
          connection = undefined
        },
        terminated() { connection = undefined },
      }).catch(error => {
        connection = undefined // 允许用户授权存储或释放空间后重试。
        throw error
      })
    }
    return connection
  }

  return {
    // 使用 scope 索引查询，并校验草稿格式。
    async list(scope) {
      const records = await (await database()).getAllFromIndex('drafts', 'by-scope', scope)
      const drafts: LocalDraft[] = []
      let unsupportedCount = 0
      for (const record of records) {
        const parsed = localDraftSchema.safeParse(record)
        if (parsed.success) drafts.push(parsed.data)
        else unsupportedCount++ // 不删除未知版本，避免旧程序破坏新版本草稿。
      }
      return { drafts: drafts.sort((a, b) => b.updatedAt - a.updatedAt), unsupportedCount }
    },
    // 按 ID 读取草稿，并核对作用域。
    async get(id, scope) {
      const record = await (await database()).get('drafts', id)
      if (!record || record.scope !== scope) return undefined
      return localDraftSchema.parse(record)
    },
    // 先验证草稿结构，再写入 IndexedDB。
    async put(draft) {
      const record = localDraftSchema.parse(draft)
      const db = await database()
      await db.put('drafts', record)
    },
    // 只删除确认时可见且仍未变化的草稿，整批共用一个事务。
    async removeMany(scope, drafts) {
      const transaction = (await database()).transaction('drafts', 'readwrite')
      let removed = 0
      for (const draft of drafts) {
        const parsed = localDraftSchema.safeParse(await transaction.store.get(draft.id))
        if (!parsed.success || parsed.data.scope !== scope || parsed.data.updatedAt !== draft.updatedAt) continue
        if (JSON.stringify(parsed.data.snapshot) !== JSON.stringify(draft.snapshot)) continue
        await transaction.store.delete(draft.id)
        removed++
      }
      await transaction.done
      return removed
    },
    // 按作用域及可选的快照条件删除指定草稿。
    async remove(id, scope, expectedSnapshot) {
      const transaction = (await database()).transaction('drafts', 'readwrite')
      const record = await transaction.store.get(id)
      // 恢复期间原标签页可能继续编辑；比较与删除必须处于同一个事务。
      const unchanged = expectedSnapshot === undefined || JSON.stringify(record?.snapshot) === expectedSnapshot
      if (record?.scope === scope && unchanged) await transaction.store.delete(id)
      await transaction.done
    },
  }
}
