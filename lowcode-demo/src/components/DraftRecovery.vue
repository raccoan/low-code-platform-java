<!-- 本地草稿恢复面板：展示状态、恢复与删除入口。 -->
<script setup lang="ts">
import { computed, ref } from 'vue'
import type { LocalDraft } from '../drafts/schema'

const props = defineProps<{
  drafts: LocalDraft[]
  loading: boolean
  busy: boolean
  status: string
  savedAt: number | null
  error: string
  notice: string
  unsupportedCount: number
}>()

const emit = defineEmits<{
  recover: [id: string]
  remove: [id: string]
  clear: []
  refresh: []
  retry: []
  download: []
}>()

const open = ref(false)
const statusLabel = computed(() => {
  if (props.error) return '本地备份暂不可用'
  if (props.status === 'pending') return '正在等待保存草稿…'
  if (props.status === 'saving') return '正在保存本地草稿…'
  if (props.status === 'saved' && props.savedAt) return `草稿已保存在此浏览器 · ${formatTime(props.savedAt)}`
  return '编辑后自动备份到此浏览器'
})
const columns = [
  { title: '页面', key: 'page' },
  { title: '编辑基线', key: 'version', width: 100 },
  { title: '备份时间', key: 'time', width: 180 },
  { title: '操作', key: 'action', width: 150 },
]
const formatTime = (value: number) => new Date(value).toLocaleString('zh-CN')

function recover(id: string) {
  open.value = false
  emit('recover', id)
}
</script>

<template>
  <section class="draft-bar" aria-label="本地草稿" aria-live="polite">
    <span role="status">{{ statusLabel }}</span>
    <a-button size="small" :disabled="busy" @click="open = true; emit('refresh')">
      本地草稿<span v-if="drafts.length">（{{ drafts.length }} 份可恢复）</span>
    </a-button>
    <a-button v-if="error" size="small" :disabled="busy" @click="emit('retry')">重试本地备份</a-button>
    <a-button v-if="error" size="small" @click="emit('download')">下载当前草稿</a-button>
  </section>
  <a-alert v-if="error" class="draft-feedback" type="warning" show-icon :message="error" />
  <a-alert v-if="notice" class="draft-feedback" type="info" show-icon :message="notice" />
  <a-alert v-if="drafts.length" class="draft-feedback" type="info" show-icon
    :message="`发现 ${drafts.length} 份本地草稿，可在“本地草稿”中选择恢复。`" />

  <a-modal v-model:open="open" title="本地草稿" :footer="null" width="760px"
    :closable="!busy" :mask-closable="!busy">
    <p>恢复只替换当前画布，不会自动保存到服务器。不同标签页的草稿分别保留。</p>
    <p class="draft-hint">草稿保存在当前浏览器；清除站点数据会删除本地备份。</p>
    <a-alert v-if="unsupportedCount" type="warning" show-icon
      :message="`${unsupportedCount} 份草稿格式暂不支持，已保留原数据。`" />
    <a-space>
      <a-button :loading="loading" :disabled="busy" @click="emit('refresh')">刷新草稿列表</a-button>
      <a-button danger :disabled="busy || loading || !drafts.length" @click="emit('clear')">清空草稿列表</a-button>
    </a-space>
    <a-table :columns="columns" :data-source="drafts" row-key="id" :loading="loading"
      :pagination="{ pageSize: 6 }" style="margin-top:12px">
      <template #bodyCell="{ column, record }">
        <template v-if="column.key === 'page'">{{ record.snapshot.page?.name || '未命名页面' }}</template>
        <template v-else-if="column.key === 'version'">{{ record.snapshot.page ? 'v' + record.snapshot.page.version : '本地新页面' }}</template>
        <template v-else-if="column.key === 'time'">{{ formatTime(record.updatedAt) }}</template>
        <template v-else-if="column.key === 'action'">
          <a-space>
            <a-button type="link" :disabled="busy" @click="recover(record.id)">恢复</a-button>
            <a-popconfirm title="删除这份本地草稿？此操作不会修改服务器页面。" :disabled="busy" @confirm="emit('remove', record.id)">
              <a-button type="link" danger :disabled="busy">删除</a-button>
            </a-popconfirm>
          </a-space>
        </template>
      </template>
    </a-table>
  </a-modal>
</template>

<style scoped>
.draft-bar{display:flex;align-items:center;flex-wrap:wrap;gap:10px;padding:8px 24px;background:#faf9fd;border-bottom:1px solid #ece8f3;font-size:12px;color:#777084}
.draft-bar>span{flex:1;min-width:220px}
.draft-feedback{margin:8px 24px}
.draft-hint{font-size:12px;color:#85808d}
</style>
