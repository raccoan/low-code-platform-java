<!-- 组件路径导航：显示当前组件的祖先路径并支持选中。 -->
<template>
  <div class="breadcrumb">
    <span v-if="!path.length" class="breadcrumb-empty">页面 / 未选择组件</span>
    <a-breadcrumb v-else>
      <a-breadcrumb-item v-for="(comp, index) in path" :key="comp.id"
        :class="{ 'current': index === path.length - 1 }">
        <button type="button" @click="select(comp.id)">{{ getComponentLabel(comp) }}</button>
      </a-breadcrumb-item>
    </a-breadcrumb>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { useEditorStore } from '../store/editor'

const editorStore = useEditorStore()

const path = computed(() => {
  const id = editorStore.selectedId
  if (!id) return []
  return editorStore.getComponentPath(id)
})

// 通过面包屑选择祖先组件，联动属性面板。
const select = (id: string) => {
  editorStore.selectComponent(id)
}

const getComponentLabel = (comp: any) => {
  // 可以根据组件类型返回可读名称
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
</script>

<style scoped>
.breadcrumb{padding:5px 10px;min-height:29px}.breadcrumb-empty{font-size:10px;color:#b3b1c2}.breadcrumb button{border:0;background:none;color:#9b95af;padding:0;cursor:pointer;font-size:10px}.breadcrumb button:hover{color:#7c60b4}.current button{color:#7c60b4}.breadcrumb button:focus-visible{outline:2px solid #bca8e4;border-radius:3px}
</style>
