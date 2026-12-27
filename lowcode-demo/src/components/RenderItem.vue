<!-- 组件渲染入口：根据 Schema 渲染物料并将编辑事件写回 Store。 -->
<template>
  <div class="render-item" :class="{ active: isSelected }" :data-component-id="item.id" :data-component-type="item.type" @click.stop="select"
    @contextmenu.prevent.stop="showContextMenu">
    <span v-if="isSelected" class="selection-badge">{{ componentMetaMap[item.type]?.label || item.type }}</span>
    <component :is="registry[item.type]" v-if="isContainer"
      v-model:children="item.children" v-bind="item.props" :style="computedStyle" />
    <component class="node" v-else :is="registry[item.type]" v-bind="item.props" :style="computedStyle"
      @update:value="handleValueUpdate" @update:label="handleLabelUpdate" @update:text="handleTextUpdate" />
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import type { ComponentSchema } from '../schema/components'
import { useEditorStore } from '../store/editor'
import { registry } from '../renderer/registry'
import { componentMetaMap } from '../config/componentMeta'

defineOptions({ name: 'RenderItem' })

const props = defineProps<{ item: ComponentSchema }>()
const editorStore = useEditorStore()

// 计算属性：判断是否为容器组件
const isContainer = computed(() => {
  return props.item.type === 'row' || props.item.type === 'col'
})

// 计算属性：判断是否被选中（缓存选中状态）
const isSelected = computed(() => {
  return editorStore.selectedId === props.item.id
})

// 计算属性：缓存样式计算结果，避免重复计算
const computedStyle = computed(() => {
  const baseStyle = props.item.style || {}
  // 如果是容器组件，确保有必要的布局样式
  if (isContainer.value) {
    return {
      display: 'flex',
      minHeight: '100px',
      ...baseStyle
    }
  }
  return baseStyle
})

// 将该组件设置为编辑器当前选中项。
const select = () => {
  editorStore.selectComponent(props.item.id)
}

// 处理子组件更新事件
// 【新增】开关使用 boolean；表单值继续写回 Schema，支持保存和撤销。
const handleValueUpdate = (val: string | boolean) => {
  props.item.props.value = val
  // 触发响应式更新
  editorStore.components = [...editorStore.components]
  editorStore.saveHistory()
}
// 接收物料标签编辑事件并同步到画布数据。
const handleLabelUpdate = (val: string) => {
  props.item.props.label = val
  // 触发响应式更新
  editorStore.components = [...editorStore.components]
  editorStore.saveHistory()
}
// 接收文本编辑结果并记录本地撤销历史。
const handleTextUpdate = (val: string) => {
  props.item.props.text = val
  // 触发响应式更新
  editorStore.components = [...editorStore.components]
  editorStore.saveHistory()
}

// 显示右键菜单
const showContextMenu = (e: MouseEvent) => {
  if (editorStore.selectedId !== props.item.id) {
    editorStore.selectComponent(props.item.id)
  }
  if ((window as any).__contextMenu) {
    (window as any).__contextMenu(e, props.item.id)
  }
}
</script>

<style scoped>
.render-item{position:relative;margin-bottom:12px;border-radius:5px;outline:1px solid transparent;outline-offset:5px;transition:outline-color .14s,box-shadow .14s}.render-item:hover{outline-color:#dfd8f2}.render-item.active{outline:1.5px solid #8d79cd;box-shadow:0 0 0 4px #8d79cd08}.selection-badge{position:absolute;left:-5px;top:-22px;background:#8d79cd;color:#fff;padding:2px 7px;border-radius:5px 5px 0 0;font-size:9px;line-height:15px;z-index:4;pointer-events:none}.node{display:flex;justify-content:center;align-items:center}.node>*{width:100%}
</style>
