<!-- 组件树：把画布 Schema 转换为树形导航，与编辑器选中状态联动。 -->

<template>
  <div class="component-tree">
    <a-tree v-if="treeData.length > 0" :tree-data="treeData" :selected-keys="selectedKeys" @select="onSelect"
      :expanded-keys="expandedKeys" @expand="onExpand" />
    <div v-else class="empty-tree">
      暂无组件，请从左侧拖拽添加
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useEditorStore } from '../store/editor'
import type { ComponentSchema } from '../schema/components'

const editorStore = useEditorStore()

// 转换组件树为 a-tree 需要的格式
const toTreeData = (components: ComponentSchema[]): any[] => {
  return components.map(comp => ({
    key: comp.id,
    title: getComponentLabel(comp),
    children: comp.children?.length ? toTreeData(comp.children) : undefined
  }))
}

const getComponentLabel = (comp: ComponentSchema) => {
  const typeMap: Record<string, string> = {
    button: '按钮',
    input: '输入框',
    row: '行容器',
    col: '列容器',
    chart: '图表',
    text: '文本',
    datePicker: '日期选择器',
    select: '下拉选择器',
    image: '图片'
  }
  return typeMap[comp.type] || comp.type
}

const treeData = computed(() => toTreeData(editorStore.components))

const selectedKeys = computed(() => {
  return editorStore.selectedId ? [editorStore.selectedId] : []
})
// 点击组件树节点时触发 选中组件 并更新选中组件的 id 到 store 中 实现选中组件的高亮显示
const onSelect = (keys: any[]) => {
  if (keys.length) {
    editorStore.selectComponent(keys[0])
  }
}

// 内置自动展开 只需传入需要展开的值 即可自动展开到该节点
const expandedKeys = ref<string[]>([])
const onExpand = (keys: string[]) => {
  expandedKeys.value = keys
}

// 自动展开当前选中组件的父级路径
watch(selectedKeys, (newKeys) => {
  if (newKeys.length) {
    const id = newKeys[0]
    const path = editorStore.getComponentPath(id)
    const keysToExpand = path.slice(0, -1).map(p => p.id)
    expandedKeys.value = [...new Set([...expandedKeys.value, ...keysToExpand])]
  }
}, { immediate: true })
</script>

<style scoped>
.component-tree{padding:3px;min-height:180px}.empty-tree{text-align:center;color:#a5a7b8;padding:45px 10px;font-size:11px}:deep(.ant-tree){background:transparent;color:#74788e;font-size:11px}:deep(.ant-tree .ant-tree-node-content-wrapper){color:inherit;border-radius:6px}:deep(.ant-tree .ant-tree-node-content-wrapper:hover){background:#f6f3fc}:deep(.ant-tree .ant-tree-node-selected){background:#eee8fa;color:#7862ac}:deep(.ant-tree .ant-tree-switcher){color:#aaa6bd}
</style>
