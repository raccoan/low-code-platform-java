<!-- 物料面板：展示可创建组件，支持拖拽和点击添加。 -->
<template>
  <section class="materials-panel">
    <header class="panel-heading"><div><small>BUILD YOUR PAGE</small><h2>组件资源</h2></div><span class="count">{{ materials.length }}</span></header>
    <label class="search-box"><span aria-hidden="true">⌕</span><input v-model="search" aria-label="搜索组件" placeholder="搜索组件…" /><kbd>/</kbd></label>
    <p class="section-label">基础组件 <span>COMPONENTS</span></p>
    <div class="material-grid">
      <button v-for="item in filtered" :key="item.type" type="button" class="material-card" :data-material="item.type" draggable="true"
        @click="addMaterial(item.type)" @dragstart="handleDragStart($event, item.type)" @dragend="onDragEnd">
        <span class="material-symbol" :class="'symbol-' + item.type" aria-hidden="true">{{ item.symbol }}</span>
        <span>{{ item.label }}</span><small>{{ item.english }}</small>
      </button>
    </div>
    <div v-if="!filtered.length" class="empty-search">没有找到这个组件<br><small>试试“文本”或“容器”</small></div>
    <div class="material-tip"><b>从一个组件开始</b><p>点击添加，或拖入画布。选中后，在右侧调整内容与样式。</p><span>✦  所有更改均可手动保存</span></div>
  </section>
</template>
<script setup lang="ts">
import { computed, ref } from 'vue'
import type { ComponentType } from '../schema/components'
import { useDragDrop } from '../composables/useDragDrop'
import { useEditorStore } from '../store/editor'
import { createComponent } from '../utils/createComponent'
const search = ref('')
const editor = useEditorStore()
const { onDragStart, onDragEnd } = useDragDrop()
const materials: { type: ComponentType; label: string; english: string; symbol: string }[] = [
  { type:'text', label:'文本', english:'Text', symbol:'T' }, { type:'button', label:'按钮', english:'Button', symbol:'▰' },
  { type:'input', label:'输入框', english:'Input', symbol:'▭' }, { type:'image', label:'图片', english:'Image', symbol:'▧' },
  { type:'select', label:'下拉选择', english:'Select', symbol:'⌄' }, { type:'datePicker', label:'日期选择', english:'Date', symbol:'▦' },
  { type:'row', label:'行容器', english:'Row', symbol:'▥' }, { type:'col', label:'列容器', english:'Column', symbol:'▤' },
  // 【新增】基础表单及分区物料。
  { type:'textarea', label:'多行文本', english:'Textarea', symbol:'☷' },
  { type:'switch', label:'开关', english:'Switch', symbol:'◉' },
  { type:'radio', label:'单选组', english:'Radio', symbol:'⊙' },
  { type:'divider', label:'分割线', english:'Divider', symbol:'—' },
  { type:'chart', label:'图表', english:'Chart', symbol:'▥' },
]
const filtered = computed(() => materials.filter(item => (item.label + item.english + item.type).toLowerCase().includes(search.value.trim().toLowerCase())))
// 设置物料拖拽数据，供画布或容器接收。
function handleDragStart(event: DragEvent, type: ComponentType) { onDragStart(type).setData(event) }
// 【新增 2026-10-30】点击/键盘也能添加，降低必须拖拽的操作门槛。
function addMaterial(type: ComponentType) {
  const item = createComponent(type)
  editor.addComponent(item)
  editor.selectComponent(item.id)
}
</script>
<style scoped>
.materials-panel{height:100%;display:flex;flex-direction:column;padding:22px 16px;overflow-y:auto;background:#fff}.panel-heading{display:flex;justify-content:space-between;align-items:center;margin-bottom:20px}.panel-heading small{font-size:9px;letter-spacing:1.5px;color:#a0a3b1}.panel-heading h2{margin:5px 0 0;font-size:15px;color:#35384b}.count{color:#9691b5;font-size:11px;background:#f3f1fb;border-radius:6px;padding:3px 7px}.search-box{display:flex;align-items:center;gap:8px;background:#f7f8fb;border:1px solid #ededf3;border-radius:9px;padding:8px 10px}.search-box:focus-within{border-color:#b8adea;box-shadow:0 0 0 3px #7565d70c}.search-box>span{font-size:20px;color:#989bad;line-height:1}.search-box input{border:0;background:transparent;outline:0;min-width:0;width:100%;font-size:12px;color:#4c5065}.search-box kbd{font-size:11px;color:#b0b2bf}.section-label{font-size:11px;color:#777b90;margin:23px 0 12px;display:flex;justify-content:space-between}.section-label span{font-size:8px;letter-spacing:.7px;color:#b5b7c4}.material-grid{display:grid;grid-template-columns:1fr 1fr;gap:8px}.material-card{display:flex;flex-direction:column;align-items:center;justify-content:center;min-height:91px;border:1px solid #eeeef5;border-radius:10px;background:#fff;cursor:grab;padding:10px 5px;color:#606479;transition:transform .18s,box-shadow .18s,border-color .18s,background .18s;user-select:none;font-size:11px}.material-card:hover{transform:translateY(-2px);border-color:#c7bff0;background:#fbfaff;box-shadow:0 5px 13px #4d3b8a0b}.material-card:active{cursor:grabbing;transform:scale(.97)}.material-symbol{font-size:22px;color:#8e83c3;height:29px;line-height:25px;font-weight:500}.symbol-text{font-family:Georgia,serif}.material-card small{font-size:9px;color:#a9adbd;margin-top:3px}.material-tip{margin-top:26px;border:1px solid #eeebf8;background:#faf9fe;padding:13px;border-radius:10px;font-size:11px;color:#9191aa}.material-tip b{color:#716c96;font-size:11px;font-weight:500}.material-tip p{margin:6px 0 12px;line-height:1.8}.material-tip span{font-size:9px;color:#a8a2c1}.empty-search{padding:30px 0;text-align:center;color:#999;font-size:12px;line-height:2}
</style>
