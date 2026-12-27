<!-- 列容器：渲染子组件并处理容器内部的拖拽。 -->
<template>
  <div class="col-widget" @dragover="handleDragOver" @drop="onDrop">
    <draggable
      v-model="localChildren"
      item-key="id"
      :group="{ name: 'components', pull: true, put: true }"
      class="col-drag-area"
      @end="() => editorStore.saveHistory()"
    >
      <template #item="{ element }">
        <RenderItem :item="element" />
      </template>
    </draggable>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import draggable from 'vuedraggable'
import type { ComponentSchema } from '../../schema/components'
import RenderItem from '../RenderItem.vue'
import { createComponent } from '../../utils/createComponent'
import { useEditorStore } from '../../store/editor'
import { useDragDrop } from '../../composables/useDragDrop'

const props = defineProps<{
  style?: Record<string, any>
  children?: ComponentSchema[]
}>()

const emit = defineEmits<{
  (e: 'update:children', value: ComponentSchema[]): void
}>()

const editorStore = useEditorStore()
const { onDragOver, getDragType, clearDragData } = useDragDrop()

const localChildren = computed({
  get: () => props.children || [],
  set: (val) => emit('update:children', val)
})

const handleDragOver = (e: DragEvent) => {
  onDragOver(e)
}

const onDrop = (e: DragEvent) => {
  e.stopPropagation()
  const type = getDragType(e)
  if (!type) return
  clearDragData()
  const component = createComponent(type as any)
  localChildren.value = [...localChildren.value, component]
  // 【修复】新增嵌套组件也记录历史，不能只记录排序。
  editorStore.selectComponent(component.id)
  editorStore.saveHistory()
  setTimeout(() => editorStore.refreshSelectedId(), 0)
}
</script>

<style scoped>
.col-widget {
  width: 100%;
  height: 100%;
}
.col-drag-area {
  min-height: 100px;
  background: #ffffff;
  border: 1px solid #ddd;
  border-radius: 6px;
  padding: 8px;
}
</style>
