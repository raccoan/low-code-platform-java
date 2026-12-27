<!-- 工作台：组合编辑器、页面管理、历史版本与本地草稿功能。 -->
<template>
  <a-config-provider :theme="editorTheme">
  <a-layout class="editor-app">
    <a-layout-header class="editor-topbar">
      <div class="topbar-inner">
        <div class="brand-group"><div class="brand-mark" aria-hidden="true">▱</div><div class="brand-copy"><strong>Canvas<span style="font-weight:400;color:#a9a4bd"> / </span>低代码工作台</strong><small>VISUAL PAGE BUILDER</small></div></div>
        <div class="file-actions">
          <span class="topbar-divider"></span>
          <a-button type="text" :disabled="w.busy" @click="w.newPage"><template #icon><FileAddOutlined /></template>新建</a-button>
          <a-button type="text" :disabled="w.busy" @click="openList"><template #icon><FolderOpenOutlined /></template>打开页面</a-button>
          <a-button type="text" :disabled="w.busy" @click="showSaveModal = true"><template #icon><PlusOutlined /></template>{{w.currentPage?'另存为':'保存页面'}}</a-button>
        </div>
        <div class="page-actions">
          <div class="page-identity">
            <!-- 只有已经保存到服务器的页面才有可改名的 ID。 -->
            <a-button v-if="w.currentPage" type="link" size="small" :disabled="w.busy"
              title="点击修改页面名称" @click="openRename">
              <b>{{ w.currentPage.name }}</b>
            </a-button>
            <b v-else>未命名页面</b>
            <span><i class="save-dot" :class="{dirty:w.dirty}"></i>{{w.currentPage?'v'+w.currentPage.version+' · ':''}}{{w.dirty?'有未保存更改':w.currentPage?'已保存到服务器':'开始搭建你的页面'}}</span>
          </div>
          <a-button v-if="w.currentPage" :disabled="w.busy" @click="openVersions">历史版本</a-button>
          <a-button type="primary" :loading="w.busy" @click="saveCurrentPage"><template #icon><SaveOutlined /></template>{{w.currentPage?'保存修改':'保存'}}</a-button>
          <!-- 【登录接入】当前用户身份与登录/退出入口。 -->
          <AuthStatus :user="user" :before-logout="prepareLogout" :disabled="w.busy" @signed-out="emit('signed-out')" />
        </div>
      </div>
    </a-layout-header>

    <!-- 【新增 2026-10-30】失败/冲突不清空画布；重新加载须用户明确确认。 -->
    <a-alert class="feedback" v-if="w.error" :type="w.conflict ? 'warning' : 'error'" show-icon :message="w.error">
      <template v-if="w.conflict" #description>
        本地编辑仍保留，没有自动覆盖或重试。可先下载草稿/另存为新页面，再重新加载服务器版本。
        <a-space style="margin-top:8px">
          <a-button size="small" @click="exportDraft">下载本地草稿</a-button>
          <a-button size="small" :disabled="w.busy" @click="showSaveModal = true">另存为新页面</a-button>
          <a-button size="small" danger :disabled="w.busy" @click="reloadCurrent">重新加载服务器版本</a-button>
        </a-space>
      </template>
    </a-alert>
    <a-alert class="feedback" v-if="w.success" type="success" show-icon :message="w.success" />
    <DraftRecovery
      :drafts="w.drafts" :loading="w.draftsLoading" :busy="w.busy"
      :status="w.draftStatus" :saved-at="w.lastDraftSavedAt" :error="w.draftError"
      :notice="w.recoveryNotice" :unsupported-count="w.unsupportedDrafts"
      @recover="w.recoverDraft" @remove="w.deleteDraft" @refresh="w.refreshDrafts" @clear="w.clearDrafts"
      @retry="w.flushDraft" @download="exportDraft"
    />
    <!-- 【新增】写入/加载期间暂禁用画布操作，避免恢复过程中继续编辑。控制器仍保留迟到写入保护。 -->
    <a-layout class="editor-workspace" :class="{'editor-locked':w.busy}" :inert="w.busy" :aria-busy="w.busy">
      <a-layout-sider class="editor-left" width="228"><MaterialPanel /></a-layout-sider>
      <a-layout-content class="editor-content"><CanvasArea /></a-layout-content>
      <a-layout-sider class="editor-right" width="288"><PropsPanel /></a-layout-sider>
    </a-layout>
    <div :inert="w.busy"><ContextMenu :disabled="w.busy" /></div>

    <a-modal class="editor-dialog" v-model:open="showSaveModal" title="保存为新页面" :confirm-loading="w.busy" :closable="!w.busy" :mask-closable="!w.busy" :cancel-button-props="{ disabled: w.busy }" @ok="handleSave">
      <a-alert v-if="w.error" type="error" show-icon :message="w.error" style="margin-bottom:12px" />
      <a-form :model="saveForm" layout="vertical">
        <a-form-item label="页面名称"><a-input v-model:value="saveForm.name" :maxlength="128" :disabled="w.busy" placeholder="请输入不重复的页面名称" /></a-form-item>
        <a-form-item label="页面描述"><a-textarea v-model:value="saveForm.description" :maxlength="2000" :disabled="w.busy" placeholder="可选" /></a-form-item>
      </a-form>
    </a-modal>

    <!-- 改名失败时保持弹窗打开，保留用户输入。 -->
    <a-modal class="editor-dialog" v-model:open="showRenameModal" title="修改页面名称"
      ok-text="保存" :confirm-loading="w.busy" :closable="!w.busy" :mask-closable="!w.busy"
      :keyboard="!w.busy" :cancel-button-props="{ disabled: w.busy }" @ok="submitRename">
      <a-alert v-if="renameError" type="error" show-icon :message="renameError" style="margin-bottom:12px" />
      <a-form layout="vertical">
        <a-form-item label="新名称">
          <a-input v-model:value="renameName" aria-label="新名称" :maxlength="128" :disabled="w.busy"
            @press-enter="submitRename" />
        </a-form-item>
      </a-form>
    </a-modal>

    <a-modal class="editor-dialog" v-model:open="showLoadModal" title="打开页面" :footer="null" width="760px">
      <a-alert v-if="w.error" type="error" show-icon :message="w.error" style="margin-bottom:12px" />
      <a-button :loading="w.listLoading" :disabled="w.busy" style="margin-bottom:12px" @click="w.refreshPages">刷新列表</a-button>
      <a-table :columns="columns" :data-source="w.pageList" :loading="w.listLoading" row-key="id" :pagination="{ pageSize: 10 }">
        <template #bodyCell="{ column, record }">
          <template v-if="column.key === 'updatedAt'">{{ formatTime(record.updatedAt) }}</template>
          <template v-else-if="column.key === 'version'">v{{ record.version }}</template>
          <template v-else-if="column.key === 'action'">
            <a-space>
              <a-button type="link" :disabled="w.busy" @click="handleLoad(record.id)">打开</a-button>
              <a-popconfirm title="永久删除此页面及其全部历史版本？" :disabled="w.busy || w.listLoading" @confirm="w.removePage(record)">
                <a-button type="link" danger :disabled="w.busy || w.listLoading">删除</a-button>
              </a-popconfirm>
            </a-space>
          </template>
        </template>
      </a-table>
    </a-modal>

    <!-- 【新增】服务端历史仅查看，不将查看动作写入画布；明确恢复后才替换。 -->
    <a-modal class="editor-dialog" v-model:open="showVersionsModal" :title="'历史版本 · ' + (w.currentPage?.name || '')" :footer="null" width="800px">
      <a-alert v-if="w.error" type="warning" show-icon :message="w.error" description="若发生冲突，请关闭此窗口，先保留草稿，再决定是否重新加载。" style="margin-bottom:12px" />
      <p>当前编辑基于 v{{ w.currentPage?.version }}。查看不会修改画布；恢复会生成新版本，保留旧快照。</p>
      <a-space style="margin-bottom:12px">
        <a-button :loading="w.versionsLoading" :disabled="w.busy" @click="w.loadVersions">刷新版本</a-button>
        <a-popconfirm
          :title="`清理 ${olderVersionCount} 条旧版本？将保留当前 v${w.currentPage?.version}，旧版本无法恢复。`"
          :disabled="w.busy || w.versionsLoading || !olderVersionCount" @confirm="w.clearOldVersions()">
          <a-button danger :disabled="w.busy || w.versionsLoading || !olderVersionCount">清理旧版本</a-button>
        </a-popconfirm>
      </a-space>
      <a-table :columns="versionColumns" :data-source="w.versions" :loading="w.versionsLoading" row-key="id" :pagination="{ pageSize: 6 }">
        <template #bodyCell="{ column, record }">
          <template v-if="column.key === 'version'">v{{ record.version }}</template>
          <template v-else-if="column.key === 'createdAt'">{{ formatTime(record.createdAt) }}</template>
          <template v-else-if="column.key === 'action'">
            <a-space>
              <a-button type="link" :disabled="w.busy" @click="w.previewVersion(record.version)">查看 Schema</a-button>
              <a-button type="link" :disabled="w.busy" @click="w.restoreVersion(record.version)">恢复此版本</a-button>
            </a-space>
          </template>
        </template>
      </a-table>
      <a-spin :spinning="w.previewLoading">
        <template v-if="w.versionDetail">
          <h4>版本 v{{ w.versionDetail.version }} · 只读 Schema</h4>
          <pre style="max-height:260px;overflow:auto;background:#f5f5f5;padding:12px;white-space:pre-wrap">{{ JSON.stringify(w.versionDetail.schema, null, 2) }}</pre>
        </template>
      </a-spin>
    </a-modal>
    <footer class="editor-footer"><span>✦ &nbsp; 组件化搭建，让想法可视化</span><span class="secondary-hint"><kbd>Ctrl Z</kbd> 撤销 &nbsp; <kbd>Ctrl S</kbd> 保存 &nbsp; · &nbsp; 本地编辑工作台</span></footer>
  </a-layout>
  </a-config-provider>
</template>

<script setup lang="ts">
import { computed, ref, reactive, watch, onMounted, onUnmounted } from 'vue'
import { PlusOutlined, FolderOpenOutlined, FileAddOutlined, SaveOutlined } from '@ant-design/icons-vue'
import MaterialPanel from './components/MaterialPanel.vue'
import CanvasArea from './components/CanvasArea.vue'
import PropsPanel from './components/PropsPanel.vue'
import ContextMenu from './components/ContextMenu.vue'
import DraftRecovery from './components/DraftRecovery.vue'
// 【登录接入】独立身份组件，避免认证状态与画布草稿逻辑耦合。
import AuthStatus from './components/AuthStatus.vue'
import { useEditorStore } from './store/editor'
import { usePageWorkspace } from './composables/usePageWorkspace'
import { useDraftWorkspace } from './composables/useDraftWorkspace'
import { BASE_URL, type CurrentUser } from './api/client'

// 【独立认证页面】用户身份由应用入口确认后传入工作台。
const props = defineProps<{ user: CurrentUser }>()
const emit = defineEmits<{ 'signed-out': [] }>()

// 【新增】只调整Ant Design视觉令牌，不更改页面/版本接口。
const editorTheme = { token: { colorPrimary:'#7563bd', colorInfo:'#7563bd', colorText:'#45485e', colorBorder:'#e7e7ef', borderRadius:8, fontSize:12, controlHeight:33, fontFamily:'Inter, Segoe UI, Microsoft YaHei, sans-serif' } }
const editorStore = useEditorStore()
// 【新增】请求状态和版本逻辑独立为组合式函数，便于验证冲突不丢本地编辑。
// 切换登录账号时重新初始化画布，草稿按真实用户 ID 设置作用域。
editorStore.loadDocument([])
const w = reactive(useDraftWorkspace(editorStore, usePageWorkspace(editorStore), { scope: `user:${BASE_URL}:${props.user.id}` }))

// 退出时先持久化未保存的本地草稿，失败时保留当前编辑状态。
async function prepareLogout() {
  if (w.busy) return false
  return !w.dirty || await w.flushDraft()
}

// 同一个标签页刷新后按 ID 重新加载服务器页面，未保存内容继续由 IndexedDB 草稿管理。
const lastPageKey = `lowcode:last-open-page:${BASE_URL}:${props.user.id}`
function readLastPageId() {
  try { return window.sessionStorage.getItem(lastPageKey) }
  catch { return null }
}
function rememberPageId(id?: string) {
  try {
    if (id) window.sessionStorage.setItem(lastPageKey, id)
    else window.sessionStorage.removeItem(lastPageKey)
  } catch { /* 存储不可用时仍能正常编辑和打开页面。 */ }
}
watch(() => w.currentPage?.id, rememberPageId, { flush: 'sync' })

// 启动时恢复当前账号上次打开的页面，并刷新页面列表。
async function restorePageOnStartup() {
  const lastId = readLastPageId()
  const opened = lastId ? await w.openPage(lastId) : false
  const listed = await w.refreshPages()
  // 列表明确找不到该页时才清理记录，暂时离线时下次仍可尝试加载。
  if (lastId && !opened && listed && readLastPageId() === lastId
      && !w.pageList.some(page => page.id === lastId)) {
    rememberPageId()
  }
}
const showSaveModal = ref(false)
const showRenameModal = ref(false)
const renameName = ref('')
const renameError = ref('')
const showLoadModal = ref(false)
const showVersionsModal = ref(false)
const saveForm = reactive({ name: '', description: '' })
const columns = [
  { title: '页面名称', dataIndex: 'name', key: 'name' },
  { title: '描述', dataIndex: 'description', key: 'description', ellipsis: true },
  { title: '版本', key: 'version', width: 70 },
  { title: '更新时间', key: 'updatedAt' },
  { title: '操作', key: 'action', width: 140 },
]
// 批量入口只统计比当前页面版本更旧的快照。
const olderVersionCount = computed(() => {
  const current = w.currentPage
  return current ? w.versions.filter(row => row.version < current.version).length : 0
})
const versionColumns = [
  { title: '版本', key: 'version' },
  { title: '保存时间', key: 'createdAt' },
  { title: '操作', key: 'action', width: 220 },
]
const formatTime = (value: string) => new Date(value).toLocaleString()
// 打开页面列表并向后端获取最新摘要。
async function openList() { showLoadModal.value = true; await w.refreshPages() }
// 打开历史弹窗并获取当前页面的历史版本。
async function openVersions() { showVersionsModal.value = true; await w.loadVersions() }
// 将当前页名称填入改名表单。
function openRename() {
  if (!w.currentPage || w.busy) return
  renameName.value = w.currentPage.name
  renameError.value = ''
  showRenameModal.value = true
}

// 提交改名请求；失败时保留表单并显示错误。
async function submitRename() {
  if (!showRenameModal.value || w.busy) return
  renameError.value = ''
  if (await w.renamePage(renameName.value)) {
    showRenameModal.value = false
  } else {
    renameError.value = w.error || '暂时无法修改页面名称'
  }
}

// 首次保存时创建新页面，成功后重置表单。
async function handleSave() {
  if (await w.createPage(saveForm.name, saveForm.description)) {
    showSaveModal.value = false
    saveForm.name = ''; saveForm.description = ''
  }
}
// 已有页面直接保存，新页面先输入名称。
async function saveCurrentPage() {
  if (!w.currentPage) { showSaveModal.value = true; return }
  await w.savePage()
}
// 从后端加载选定页面，成功后关闭列表和版本弹窗。
async function handleLoad(id: string) {
  if (await w.openPage(id)) { showLoadModal.value = false; showVersionsModal.value = false }
}
// 重新加载当前页面，获取服务器最新版本。
async function reloadCurrent() {
  if (w.currentPage) await w.openPage(w.currentPage.id)
}
// 将当前画布与原版本号导出为 JSON 文件，便于手动备份。
function exportDraft() {
  const content = JSON.stringify({ name: w.currentPage?.name || '未命名页面', basedOnVersion: w.currentPage?.version, schema: editorStore.components }, null, 2)
  const url = URL.createObjectURL(new Blob([content], { type: 'application/json;charset=utf-8' }))
  const link = document.createElement('a')
  link.href = url; link.download = '低代码本地草稿.json'; link.click()
  window.setTimeout(() => URL.revokeObjectURL(url), 1000)
}
// 处理保存、撤销和重做快捷键，避免干扰输入框编辑。
function handleKeydown(event: KeyboardEvent) {
  if (!event.ctrlKey && !event.metaKey) return
  const key = event.key.toLowerCase()
  if (key === 's') {
    event.preventDefault()
    if (!w.busy && !showSaveModal.value && !showLoadModal.value && !showVersionsModal.value) void saveCurrentPage()
    return
  }
  if (w.busy) return
  const target = event.target as HTMLElement | null
  if (target?.closest('input,textarea,[contenteditable="true"]')) return
  if (key === 'z') { event.preventDefault(); editorStore.undo() }
  else if (key === 'y') { event.preventDefault(); editorStore.redo() }
}
// 【新增】浏览器刷新/关闭前提示未保存内容；不同于服务器已经持久化的版本。
function beforeUnload(event: BeforeUnloadEvent) {
  if (w.dirty) {
    // 浏览器退出不能等待异步事务，所以仍保留原有未保存提醒。
    void w.flushDraft()
    event.preventDefault()
    event.returnValue = ''
  }
}
onMounted(() => {
  document.addEventListener('keydown', handleKeydown)
  window.addEventListener('beforeunload', beforeUnload)
  // 草稿会话初始化期间会锁住打开操作，初始化完成后再加载上一页。
  void w.initializeDrafts().then(restorePageOnStartup)
})
onUnmounted(() => {
  document.removeEventListener('keydown', handleKeydown)
  window.removeEventListener('beforeunload', beforeUnload)
})
</script>
