import { computed, getCurrentScope, onScopeDispose, ref, watch } from 'vue'
import { useDebounceFn, useEventListener } from '@vueuse/core'
import { nanoid } from 'nanoid'
import { api, ApiError, BASE_URL } from '../api/client'
import { createDraftRepository } from '../drafts/repository'
import type { DraftRepository, LocalDraft } from '../drafts/schema'
import type { useEditorStore } from '../store/editor'
import type { WorkspaceSnapshot } from '../types/workspace'
import { deepClone } from '../utils/deepClone'
import type { usePageWorkspace } from './usePageWorkspace'

type Workspace = ReturnType<typeof usePageWorkspace>
type DraftStatus = 'idle' | 'pending' | 'saving' | 'saved' | 'error'

interface DraftOptions {
  repository?: DraftRepository
  /** 草稿作用域，登录工作台使用后端地址和当前用户 ID。 */
  scope?: string
  debounceMs?: number
  confirmLeave?: (message: string) => boolean
}

/**
 * 为页面工作区增加本地恢复能力，不让 IndexedDB 逻辑进入画布组件或服务端 API。
 * 每个标签页/编辑会话使用独立 ID，因此保存或清理本页不会覆盖其他标签页的草稿。
 */
export function useDraftWorkspace(
  editor: ReturnType<typeof useEditorStore>,
  workspace: Workspace,
  options: DraftOptions = {},
) {
  const repository = options.repository ?? createDraftRepository()
  const scope = options.scope ?? `anonymous:${BASE_URL}`
  const confirmLeave = options.confirmLeave ?? ((message: string) => window.confirm(message))
  const records = ref<LocalDraft[]>([])
  const initialized = ref(false)
  const operation = ref(false)
  const draftsLoading = ref(false)
  const draftStatus = ref<DraftStatus>('idle')
  const draftError = ref('')
  const recoveryNotice = ref('')
  const unsupportedDrafts = ref(0)
  const lastDraftSavedAt = ref<number | null>(null)
  const activeId = ref(nanoid())
  let createdAt = Date.now()
  let lastFingerprint = ''
  let writeSequence = 0
  let pendingWrites = 0
  let listSequence = 0
  let disposed = false
  let writeTail: Promise<void> = Promise.resolve()

  const busy = computed(() => workspace.busy.value || operation.value || !initialized.value)
  const drafts = computed(() => records.value.filter(record => record.id !== activeId.value))
  const snapshot = (): WorkspaceSnapshot => deepClone({
    page: workspace.currentPage.value,
    baseline: workspace.baseline.value,
    schema: editor.components,
  })

  // 按当前作用域查询本地草稿列表。
  async function refreshDrafts() {
    const ticket = ++listSequence
    draftsLoading.value = true
    try {
      const result = await repository.list(scope)
      if (!disposed && ticket === listSequence) {
        records.value = result.drafts
        unsupportedDrafts.value = result.unsupportedCount
      }
      return true
    } catch {
      if (!disposed && ticket === listSequence) {
        draftError.value = '无法读取本地草稿。请检查浏览器存储权限或可用空间后重试。'
      }
      return false
    } finally {
      if (ticket === listSequence) draftsLoading.value = false
    }
  }

  // 比较当前画布与保存基线，按顺序保存或清除本地草稿。
  async function flushDraft() {
    const current = snapshot()
    const fingerprint = JSON.stringify(current)
    const changed = JSON.stringify(current.schema) !== current.baseline
    if (fingerprint === lastFingerprint && pendingWrites === 0 && draftStatus.value !== 'error') {
      draftStatus.value = changed ? 'saved' : 'idle'
      return true
    }
    const id = activeId.value
    const sequence = ++writeSequence
    const record: LocalDraft = {
      formatVersion: 1, id, scope, snapshot: current, createdAt, updatedAt: Date.now(),
    }
    draftStatus.value = 'saving'
    pendingWrites++

    // 同一会话的写入和删除按顺序执行，避免慢写入在“保存成功后的清理”之后复活旧草稿。
    const task = writeTail.then(() => changed ? repository.put(record) : repository.remove(id, scope))
    writeTail = task.then(() => undefined, () => undefined)
    try {
      await task
      if (!disposed && id === activeId.value && sequence === writeSequence) {
        lastFingerprint = fingerprint
        lastDraftSavedAt.value = changed ? record.updatedAt : null
        draftError.value = ''
        draftStatus.value = fingerprint === JSON.stringify(snapshot()) ? (changed ? 'saved' : 'idle') : 'pending'
      }
      await refreshDrafts()
      return true
    } catch {
      if (!disposed && id === activeId.value && sequence === writeSequence) {
        draftStatus.value = 'error'
        draftError.value = '本地草稿保存失败。当前编辑仍保留在画布，可重试、下载或保存到服务器。'
      }
      return false
    } finally { pendingWrites-- }
  }

  const debouncedSave = useDebounceFn(() => {
    if (!disposed && initialized.value && !operation.value) return flushDraft()
  }, options.debounceMs ?? 500, { maxWait: 2000 })

  // 将草稿保存安排到防抖任务，减少频繁写入。
  function scheduleSave() {
    if (!initialized.value || operation.value || disposed) return
    draftStatus.value = 'pending'
    void debouncedSave()
  }

  const stopWatch = watch(
    [() => editor.components, workspace.currentPage, workspace.baseline],
    scheduleSave,
    { deep: true, flush: 'post' },
  )

  // 创建独立草稿会话 ID，重置此会话的保存状态。
  function startSession() {
    activeId.value = nanoid()
    createdAt = Date.now()
    lastFingerprint = ''
    lastDraftSavedAt.value = null
    draftStatus.value = 'idle'
  }

  type Action = 'navigate' | 'save' | 'create' | 'delete' | 'restore' | 'rename' | 'clearHistory'
  // 在服务器操作前后保存本地草稿，并根据操作结果更新会话。
  async function runAction(action: () => boolean | Promise<boolean>, kind: Action) {
    if (busy.value) return false
    operation.value = true
    const previousId = activeId.value
    const previousPage = workspace.currentPage.value?.id
    try {
      await flushDraft()
      const succeeded = await action()
      if (!succeeded) return false
      recoveryNotice.value = ''
      if (kind === 'navigate' || kind === 'restore') {
        // 切页或明确恢复历史时保留旧草稿，它仍可从草稿列表找回。
        startSession()
      } else if (kind === 'create' || (kind === 'delete' && previousPage !== workspace.currentPage.value?.id)) {
        // 先完成同会话的待写任务，再清理；其他标签页的草稿有不同 ID。
        await writeTail
        try { await repository.remove(previousId, scope) }
        catch { draftError.value = '服务器操作已完成，但旧草稿未清理，可稍后在本地草稿中删除。' }
        startSession()
      }
      return true
    } finally {
      // 保存期间若仍有新编辑，用新基线保存这些编辑，不能直接清空整页草稿。
      await flushDraft()
      operation.value = false
    }
  }

  // 读取当前作用域的草稿，并核对原页面版本后恢复到画布。
  async function recoverDraft(id: string) {
    if (busy.value) return false
    if (workspace.dirty.value && !confirmLeave('恢复草稿将替换当前画布。当前修改会先尝试保存为本地草稿，是否继续？')) return false
    operation.value = true
    try {
      if (!await flushDraft() && workspace.dirty.value) {
        draftError.value = '当前修改未能备份，已取消恢复。请先下载草稿或保存到服务器。'
        return false
      }
      const record = await repository.get(id, scope)
      if (!record) throw new Error('这份草稿已被删除，请刷新列表。')
      const recovered = deepClone(record.snapshot)
      let notice = '草稿已恢复到画布，尚未保存到服务器。'
      let conflict = false
      if (recovered.page) {
        try {
          const response = await api.pages.get(recovered.page.id)
          if (!response.data) throw new Error('服务器未返回页面')
          if (response.data.version !== recovered.page.version) {
            conflict = true
            notice = `草稿基于 v${recovered.page.version}，服务器当前为 v${response.data.version}。请另存为新页面，或保留草稿后重新加载服务器内容。`
          }
        } catch (cause) {
          if (cause instanceof ApiError && cause.status === 404) {
            recovered.page = null
            recovered.baseline = '[]'
            notice = '原页面已不存在，草稿已恢复为未命名页面，可另存为新页面。'
          } else {
            // 离线也能恢复，但保留旧 expectedVersion，绝不猜测服务器的新版本。
            notice = '暂时无法核对服务器版本。草稿已按原版本恢复，联网后请核对或另存。'
          }
        }
      }
      workspace.loadLocalSnapshot(recovered)
      workspace.conflict.value = conflict
      recoveryNotice.value = notice
      startSession()
      // 先备份再消费来源；若原标签页在恢复期间又有编辑，条件删除会保留其新内容。
      if (await flushDraft()) {
        try { await repository.remove(record.id, scope, JSON.stringify(record.snapshot)) }
        catch { draftError.value = '草稿已恢复，但旧备份未能清理，可在列表中稍后删除。' }
      }
      await refreshDrafts()
      return true
    } catch (cause) {
      draftError.value = cause instanceof Error ? cause.message : '草稿恢复失败，请重试。'
      return false
    } finally { operation.value = false }
  }

  // 删除当前账号选中的非活动草稿并刷新列表。
  async function deleteDraft(id: string) {
    if (busy.value || id === activeId.value) return false
    try {
      await repository.remove(id, scope)
      return await refreshDrafts()
    } catch {
      draftError.value = '草稿删除失败，请重试。'
      return false
    }
  }

  // 批量删除已确认的本地草稿，保留正在编辑的会话。
  async function clearDrafts() {
    if (busy.value || draftsLoading.value) return false
    // drafts 已排除当前编辑会话。确认和删除使用同一份列表快照。
    const targets = drafts.value.slice()
    if (!targets.length || !confirmLeave(`删除列表中的 ${targets.length} 份本地草稿？当前画布的未保存编辑会保留。此操作不可撤销。`)) return false
    operation.value = true
    try {
      await flushDraft()
      const removed = await repository.removeMany(scope, targets)
      const refreshed = await refreshDrafts()
      recoveryNotice.value = removed === targets.length
        ? `已删除 ${removed} 份本地草稿。`
        : `已删除 ${removed} 份本地草稿，已变化或已消失的记录已跳过。`
      return refreshed
    } catch {
      draftError.value = '清空本地草稿失败，请重试。'
      return false
    } finally { operation.value = false }
  }

  const initializeDrafts = async () => {
    await refreshDrafts()
    initialized.value = true // 本地存储失败不能阻止服务端功能。
  }

  if (typeof window !== 'undefined') {
    useEventListener(window, 'pagehide', () => { if (!operation.value) void flushDraft() })
    useEventListener(document, 'visibilitychange', () => {
      if (document.visibilityState === 'hidden' && !operation.value) void flushDraft()
    })
  }
  if (getCurrentScope()) onScopeDispose(() => {
    stopWatch()
    void flushDraft()
    disposed = true
  })

  return {
    ...workspace, busy, drafts, draftsLoading, draftStatus, draftError, recoveryNotice,
    unsupportedDrafts, lastDraftSavedAt, initializeDrafts, refreshDrafts, flushDraft, recoverDraft, deleteDraft, clearDrafts,
    openPage: (id: string) => runAction(() => workspace.openPage(id), 'navigate'),
    newPage: () => runAction(() => workspace.newPage(), 'navigate'),
    createPage: (name: string, description: string) => runAction(() => workspace.createPage(name, description), 'create'),
    savePage: () => runAction(() => workspace.savePage(), 'save'),
    // 复用草稿操作包装，改名前后都能持久化同一个工作会话的草稿。
    renamePage: (name: string) => runAction(() => workspace.renamePage(name), 'rename'),
    removePage: (record: Parameters<Workspace['removePage']>[0]) => runAction(() => workspace.removePage(record), 'delete'),
    clearOldVersions: () => runAction(() => workspace.clearOldVersions(), 'clearHistory'),
    restoreVersion: (version: number) => runAction(() => workspace.restoreVersion(version), 'restore'),
  }
}
