<!-- 属性面板：根据选中组件的元数据展示属性与样式编辑器。 -->
<template>
  <div class="props-panel">
    <header class="property-heading"><div><small>MAKE IT YOURS</small><h2>属性检查器</h2></div><span class="property-dot"></span></header>
    <!-- 面包屑导航：始终显示当前选中组件的层级路径 -->
    <div class="breadcrumb-wrapper">
      <Breadcrumb />
    </div>

    <!-- 使用 Ant Design Tabs 切换属性编辑和组件树 -->
    <a-tabs v-model:activeKey="activeTab" type="card" class="panel-tabs">
      <!-- 标签页1：属性编辑 -->
      <a-tab-pane key="props" tab="属性">
        <div v-if="currentComponent" class="props-editor">
          <div class="selected-summary"><span>{{ componentMetaMap[currentComponent.type]?.label || currentComponent.type }}</span><small>已选中</small></div><h3>内容与行为</h3>
          <a-divider />

          <!-- 动态生成当前组件类型的特有属性编辑器（配置驱动） -->
          <template v-for="editor in filteredPropsEditors" :key="editor.key">
            <div class="form-item">
              <span>{{ editor.label }}</span>
              <a-input
                v-if="editor.type === 'input'"
                v-model:value="currentComponent.props[editor.key]"
                allow-clear
                @change="editorStore.saveHistory()"
                @blur="editorStore.saveHistory"
              />

              <a-textarea
                v-else-if="editor.type === 'textarea'"
                v-model:value="currentComponent.props[editor.key]"
                :rows="3"
                allow-clear
                @change="editorStore.saveHistory()"
              />

              <a-select
                v-else-if="editor.type === 'select'"
                v-model:value="currentComponent.props[editor.key]"
                :options="editor.options"
                @change="editorStore.saveHistory()"
                style="width:100%"
              />
              <a-switch
                v-else-if="editor.type === 'switch'"
                v-model:checked="currentComponent.props[editor.key]"
                @change="editorStore.saveHistory()"
              />
            </div>
          </template>

          <a-divider />
          <h3>样式</h3>
          <!-- 通用样式编辑器：抽离公共样式属性（Padding, Margin, BorderRadius） -->
          <StyleEditor
  :style="currentComponent?.style ?? {}"
  @update:style="val => { if (currentComponent) { currentComponent.style = val; editorStore.saveHistory() } }"
/>
        </div>
        <div v-else class="empty-tab">
          <div class="empty-property-icon">⌖</div><b>选择一个组件</b><p>点击画布上的组件，<br>在这里编辑内容与样式。</p>
        </div>
      </a-tab-pane>

      <!-- 标签页2：组件树导航 -->
      <a-tab-pane key="tree" tab="组件树">
        <div class="tree-wrapper">
          <ComponentTree />
        </div>
      </a-tab-pane>
    </a-tabs>
  </div>
</template>

<script setup lang="ts">
import { ref, computed } from 'vue'
import { useEditorStore } from '../store/editor'
import { componentMetaMap } from '../config/componentMeta'
import Breadcrumb from './Breadcrumb.vue'
import ComponentTree from './ComponentTree.vue'
import StyleEditor from './StyleEditor.vue'

// 获取全局编辑器 store
const editorStore = useEditorStore()
// 当前选中的组件（响应式）
const currentComponent = computed(() => editorStore.currentComponent)

// 当前激活的 Tab（'props' 或 'tree'）
const activeTab = ref('props')

// 根据当前组件类型，获取其属性编辑器配置（从 componentMetaMap 读取）
const propsEditors = computed(() => {
  if (!currentComponent.value) return []
  const meta = componentMetaMap[currentComponent.value.type]
  return meta?.propsEditors || []
})

// 新增：根据图表类型过滤后的编辑器列表
const filteredPropsEditors = computed(() => {
  const editors = propsEditors.value
  // 非图表组件，不过滤
  if (currentComponent.value?.type !== 'chart') {
    return editors
  }
  const chartType = currentComponent.value.props?.type || 'line'
  return editors.filter(editor => {
    if (editor.key === 'xAxisData' || editor.key === 'seriesData') {
      return chartType !== 'pie'   // 饼图时隐藏这两个
    }
    if (editor.key === 'pieData') {
      return chartType === 'pie'    // 非饼图时隐藏这个
    }
    return true
  })
})
</script>

<style scoped>
/* 【调整】统一属性面板明亮配色，保留所有原属性绑定。 */
.props-panel{height:100%;display:flex;flex-direction:column;background:#fff;color:#45485e;overflow:hidden}.property-heading{display:flex;justify-content:space-between;align-items:center;padding:22px 19px 15px}.property-heading small{font-size:9px;letter-spacing:1.5px;color:#a0a3b1}.property-heading h2{margin:5px 0 0;font-size:15px}.property-dot{width:7px;height:7px;border-radius:50%;background:#d0c8ed}.breadcrumb-wrapper{padding:0 7px;border-bottom:1px solid #f0f0f6;min-height:32px}.panel-tabs{flex:1;min-height:0;overflow-y:auto;padding:8px 18px 22px}.props-editor h3{font-size:11px;font-weight:500;color:#9497a9;margin:0 0 14px}.selected-summary{display:flex;justify-content:space-between;align-items:center;padding:11px 12px;border:1px solid #e9e3f8;border-radius:8px;margin:3px 0 20px;background:#faf8ff;font-size:12px;color:#77649e}.selected-summary small{font-size:9px;color:#b3a9c9}.form-item{display:flex;flex-direction:column;gap:7px;margin-bottom:16px}.form-item>span{font-size:11px;color:#85899b}.empty-tab{padding:80px 10px;text-align:center;color:#b0b2c0}.empty-tab b{display:block;color:#8c8fa2;font-size:12px;font-weight:500}.empty-tab p{font-size:11px;line-height:1.9;margin-top:9px}.empty-property-icon{margin-bottom:17px;font-size:34px;font-weight:200;color:#c5b9de}.tree-wrapper{padding-top:5px}
:deep(.ant-tabs-nav){margin-bottom:16px}:deep(.ant-tabs-card>.ant-tabs-nav .ant-tabs-tab){background:#f8f8fc;border-color:#ececf4;border-radius:7px 7px 0 0;padding:7px 20px;font-size:11px;color:#9295a8}:deep(.ant-tabs-card>.ant-tabs-nav .ant-tabs-tab-active){background:#fff;border-bottom-color:#fff}:deep(.ant-divider){border-color:#f0f0f5;margin:18px 0}:deep(.ant-input),:deep(.ant-select-selector){font-size:12px!important}:deep(.ant-tree){background:transparent;color:#62667c}:deep(.ant-tree-node-content-wrapper){color:inherit!important;border-radius:6px}:deep(.ant-tree .ant-tree-node-content-wrapper:hover){background:#f6f3fd!important}:deep(.ant-tree .ant-tree-node-selected){background:#eee8fc!important;color:#7160b7!important}:deep(.ant-breadcrumb){font-size:10px}
</style>
