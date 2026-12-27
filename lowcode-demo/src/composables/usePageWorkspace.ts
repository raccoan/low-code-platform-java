// 服务端页面工作区：管理页面读写、历史版本和编辑基线。
import { computed, ref } from 'vue'
import type { useEditorStore } from '../store/editor'
import type { WorkspaceSnapshot } from '../types/workspace'
import { api, ApiError, type ApiResponse, type PageDetail, type PageMeta, type VersionDetail, type VersionMeta } from '../api/client'

type Editor = ReturnType<typeof useEditorStore>
const clone = <T>(value: T): T => JSON.parse(JSON.stringify(value))
// 页面接口约定将成功响应的业务数据放在 data 字段。
function dataOf<T>(response: ApiResponse<T>): T {
  if (response.data === undefined) throw new Error('后端未返回数据')
  return response.data
}
// 校验后端页面数据的版本号和画布结构，防止无效响应进入编辑器。
function validPage(page: PageDetail) {
  if (!Number.isInteger(page.version) || page.version < 1 || !Array.isArray(page.schema)) {
    throw new Error('页面响应缺少有效版本号或画布数据，请检查后端返回的 version 和 schema')
  }
  return page
}

// 集中管理服务器页面状态、历史版本和编辑基线。
export function usePageWorkspace(editor: Editor, confirmLeave: (text: string) => boolean = text => window.confirm(text)) {
  const currentPage = ref<PageMeta | null>(null)
  const baseline = ref('[]')
  const pageList = ref<PageMeta[]>([])
  const versions = ref<VersionMeta[]>([])
  const versionDetail = ref<VersionDetail | null>(null)
  const busy = ref(false)
  const listLoading = ref(false)
  const versionsLoading = ref(false)
  const previewLoading = ref(false)
  const error = ref('')
  const success = ref('')
  const conflict = ref(false)
  const fingerprint = () => JSON.stringify(editor.components)
  const dirty = computed(() => fingerprint() !== baseline.value)
  let listRequest = 0, historyRequest = 0, previewRequest = 0

  // 清除上一次请求的提示和冲突状态。
  function clearFeedback() { error.value = ''; success.value = ''; conflict.value = false }
  // 记录请求失败原因，识别需重新加载的版本冲突。
  function fail(cause: unknown, mayConflict = false) {
    error.value = cause instanceof Error ? cause.message : '请求失败，请重试'
    conflict.value = mayConflict && cause instanceof ApiError && cause.status === 409
  }
  // 记录服务器页面摘要与本次已保存画布，作为后续修改的比较基线。
  function setMeta(page: PageDetail, savedSchema = page.schema) {
    currentPage.value = { id: page.id, name: page.name, description: page.description, version: page.version, createdAt: page.createdAt, updatedAt: page.updatedAt }
    baseline.value = JSON.stringify(savedSchema)
  }
  // 加载服务器画布并重置历史预览，使旧请求结果失效。
  function applyPage(page: PageDetail) {
    validPage(page)
    editor.loadDocument(page.schema)
    setMeta(page)
    versions.value = []; versionDetail.value = null
    historyRequest++; previewRequest++
    versionsLoading.value = false; previewLoading.value = false
  }

  /** 本地恢复沿用草稿的原始基线，不能用服务器最新版本号冒充编辑基线。 */
  function loadLocalSnapshot(snapshot: WorkspaceSnapshot) {
    editor.loadDocument(snapshot.schema)
    currentPage.value = snapshot.page
    baseline.value = snapshot.baseline
    versions.value = []
    versionDetail.value = null
    historyRequest++
    previewRequest++
    versionsLoading.value = false
    previewLoading.value = false
    clearFeedback()
  }
  const allowDiscard = () => !dirty.value || confirmLeave('当前画布有未保存内容。继续将放弃这些内容，是否继续？')

  // 向后端读取当前账号的页面列表，仅应用最近一次请求。
  async function refreshPages() {
    const ticket = ++listRequest
    listLoading.value = true
    try {
      const pages = dataOf(await api.pages.list())
      if (ticket === listRequest) pageList.value = pages
      return true
    } catch (cause) {
      if (ticket === listRequest) fail(cause)
      return false
    } finally { if (ticket === listRequest) listLoading.value = false }
  }

  // 只更新当前页的名称元数据，画布和草稿的保存基线继续沿用。
  async function renamePage(name: string) {
    const page = currentPage.value
    if (busy.value || !page) return false

    busy.value = true
    clearFeedback()
    try {
      const savedName = dataOf(await api.pages.rename(page.id, name))
      currentPage.value = { ...page, name: savedName }
      success.value = '页面名称已修改'
      await refreshPages()
      return true
    } catch (cause) {
      // 重名 409 只显示接口消息，沿用弹窗让用户重新输入。
      fail(cause)
      return false
    } finally {
      busy.value = false
    }
  }

  // 读取指定页面完整画布，先确认是否丢弃未保存修改。
  async function openPage(id: string) {
    if (busy.value || !allowDiscard()) return false
    const before = fingerprint()
    busy.value = true; clearFeedback()
    try {
      const page = validPage(dataOf(await api.pages.get(id)))
      // 【新增】读取期间仍出现编辑时，再次询问，避免迟到响应覆盖刚输入的数据。
      if (before !== fingerprint() && !confirmLeave('读取期间画布发生了修改，仍然加载服务器内容吗？')) return false
      applyPage(page); success.value = '页面已加载，当前版本 v' + page.version
      return true
    } catch (cause) { fail(cause); return false } finally { busy.value = false }
  }

  // 初始化空白画布和编辑基线。
  function newPage() {
    if (busy.value || !allowDiscard()) return false
    editor.loadDocument([])
    currentPage.value = null; baseline.value = '[]'
    versions.value = []; versionDetail.value = null
    historyRequest++; previewRequest++
    versionsLoading.value = false; previewLoading.value = false
    clearFeedback(); success.value = '已创建空白页面'
    return true
  }

  // 提交当前画布快照，在服务器创建新页面和初始版本。
  async function createPage(name: string, description: string) {
    if (busy.value) return false
    if (!name.trim()) { error.value = '请输入页面名称'; return false }
    busy.value = true; clearFeedback()
    const submitted = clone(editor.components)
    try {
      const page = validPage(dataOf(await api.pages.create({ name: name.trim(), description: description.trim(), schema: submitted })))
      // 【新增】以本次提交快照为已保存基线，不吞掉请求期间出现的新编辑。
      setMeta(page, submitted)
      versions.value = []; versionDetail.value = null
      historyRequest++; previewRequest++
      versionsLoading.value = false; previewLoading.value = false
      success.value = '新页面已保存，版本 v' + page.version
      await refreshPages()
      return true
    } catch (cause) { fail(cause); return false } finally { busy.value = false }
  }

  // 提交页面 ID、画布和编辑基线版本，成功后更新版本与列表。
  async function savePage() {
    if (busy.value || !currentPage.value) return false
    busy.value = true; clearFeedback()
    const id = currentPage.value.id
    const expectedVersion = currentPage.value.version
    const submitted = clone(editor.components)
    try {
      const page = validPage(dataOf(await api.pages.update(id, { schema: submitted, expectedVersion })))
      setMeta(page, submitted)
      success.value = '保存成功，当前版本 v' + page.version
      await refreshPages()
      return true
    } catch (cause) { fail(cause, true); return false } finally { busy.value = false }
  }

  // 根据已加载或列表中的版本删除页面，成功后刷新列表。
  async function removePage(record: PageMeta) {
    if (busy.value) return false
    const openedPage = currentPage.value?.id === record.id ? currentPage.value : null
    // 列表刷新只更新摘要。列表已看到新版时，必须先打开新版画布再删除当前页。
    if (openedPage && record.version > openedPage.version) {
      clearFeedback()
      error.value = `当前画布是 v${openedPage.version}，列表已更新到 v${record.version}。请点击这一行的「打开」，重新加载页面后再删除。`
      return false
    }
    if (openedPage && !allowDiscard()) return false
    // 当前页使用实际打开的版本。未打开的其他页面使用列表里的版本，后端仍会比较。
    const expectedVersion = openedPage?.version ?? record.version
    if (!Number.isInteger(expectedVersion) || expectedVersion < 1) { error.value = '页面缺少有效版本号，请刷新列表后再删除'; return false }
    busy.value = true; clearFeedback()
    try {
      await api.pages.delete(record.id, expectedVersion)
      if (openedPage) {
        editor.loadDocument([]); currentPage.value = null; baseline.value = '[]'
        versions.value = []; versionDetail.value = null; historyRequest++; previewRequest++
      }
      success.value = '页面及历史版本已删除'
      await refreshPages()
      return true
    } catch (cause) {
      fail(cause, openedPage !== null)
      // 列表和画布都可能在确认后的下一刻过期，最终由服务端的 409 拦截。
      if (openedPage && conflict.value) {
        error.value = '页面已被其他地方修改。请点击这一行的「打开」，重新加载页面后再删除。'
      }
      return false
    } finally { busy.value = false }
  }

  // 读取当前页面历史列表，忽略切页后返回的旧请求。
  async function loadVersions() {
    if (!currentPage.value) return
    const id = currentPage.value.id, ticket = ++historyRequest
    versionsLoading.value = true
    try {
      const rows = dataOf(await api.versions.list(id))
      if (ticket === historyRequest && currentPage.value?.id === id) versions.value = rows
    } catch (cause) { if (ticket === historyRequest) fail(cause) }
    finally { if (ticket === historyRequest) versionsLoading.value = false }
  }

  // 提交当前页版本清理历史；成功后刷新列表并使旧预览请求失效。
  async function clearOldVersions() {
    const page = currentPage.value
    if (!page || busy.value || versionsLoading.value) return false
    busy.value = true; clearFeedback()
    try {
      const deleted = dataOf(await api.versions.clearOlder(page.id, page.version))
      versions.value = versions.value.filter(row => row.version >= page.version)
      previewRequest++; previewLoading.value = false
      if (versionDetail.value && versionDetail.value.version < page.version) versionDetail.value = null
      await loadVersions()
      success.value = deleted ? `已清理 ${deleted} 条旧版本` : '没有需要清理的旧版本'
      return true
    } catch (cause) { fail(cause, true); return false } finally { busy.value = false }
  }

  // 读取指定历史快照供预览，不改变当前编辑画布。
  async function previewVersion(version: number) {
    if (!currentPage.value) return
    const id = currentPage.value.id, ticket = ++previewRequest
    previewLoading.value = true; versionDetail.value = null
    try {
      const detail = dataOf(await api.versions.get(id, version))
      if (ticket === previewRequest && currentPage.value?.id === id) versionDetail.value = detail
    } catch (cause) { if (ticket === previewRequest) fail(cause) }
    finally { if (ticket === previewRequest) previewLoading.value = false }
  }

  // 请求将旧快照保存为新版本，再同步服务器画布与编辑基线。
  async function restoreVersion(version: number) {
    if (busy.value || !currentPage.value) return false
    if (!confirmLeave('恢复会替换当前画布（包括未保存编辑），但保留服务器历史并生成一个新版本。是否继续？')) return false
    const id = currentPage.value.id, expected = currentPage.value.version, before = fingerprint()
    busy.value = true; clearFeedback()
    try {
      const page = validPage(dataOf(await api.versions.restore(id, version, expected)))
      if (before === fingerprint()) {
        applyPage(page)
        success.value = '已恢复版本 v' + version + '，生成新版本 v' + page.version
      } else {
        // 极端情况下恢复请求期间仍有本地写入：保留本地编辑，但记录服务器的新基线。
        setMeta(page)
        success.value = '服务器已恢复；请求期间的新本地编辑仍保留在画布，请核对后保存'
      }
      await refreshPages()
      await loadVersions()
      return true
    } catch (cause) { fail(cause, true); return false } finally { busy.value = false }
  }

  return {
    baseline, loadLocalSnapshot,
    currentPage, pageList, versions, versionDetail, busy, listLoading, versionsLoading, previewLoading,
    error, success, conflict, dirty, refreshPages, openPage, newPage, createPage, savePage, removePage, loadVersions, previewVersion, restoreVersion, renamePage, clearOldVersions,
  }
}
