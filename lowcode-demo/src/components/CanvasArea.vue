<!-- 画布区域：承接根级拖拽、组件排序及画布交互。 -->
<template>
  <section class="canvas-workspace">
    <header class="canvas-toolbar">
      <div><span class="canvas-status"></span><b>页面画布</b><small>DESIGN CANVAS</small></div>
      <div class="viewport-tools" role="group" aria-label="画布宽度">
        <button v-for="item in sizes" :key="item.key" :class="{ selected: viewport === item.key }" :aria-pressed="viewport === item.key" @click="viewport = item.key">{{ item.label }}</button>
      </div>
      <div class="undo-tools">
        <button title="撤销 Ctrl+Z" aria-label="撤销" :disabled="!canUndo" @click="editorStore.undo()">↶</button>
        <button title="重做 Ctrl+Y" aria-label="重做" :disabled="!canRedo" @click="editorStore.redo()">↷</button>
      </div>
    </header>
    <div class="canvas-scroll" @click.self="editorStore.clearSelected()">
      <div class="sheet-meta"><span>PAGE / {{ editorStore.components.length }} 个根组件</span><span>{{ viewport === 'desktop' ? '自适应' : viewport === 'tablet' ? '720 px' : '390 px' }}</span></div>
      <div class="canvas-sheet" :class="[{ 'drag-over': isDragging }, viewport]" data-testid="canvas-sheet"
        @click="editorStore.clearSelected()" @dragover="onDragOver" @drop.stop="onRootDrop" @contextmenu.prevent="onCanvasContextMenu">
        <!-- 【修复】内层drop必须实际处理物料，而不是只stopPropagation拦掉外层处理。 -->
        <draggable v-model="editorStore.components" item-key="id" group="components" class="root-draggable" data-testid="root-drop"
          ghost-class="component-ghost" chosen-class="component-chosen"
          @dragover="onDragOver" @drop.stop="onRootDrop" @end="editorStore.saveHistory()" @contextmenu.prevent="onCanvasContextMenu">
          <template #item="{ element }"><RenderItem :item="element" /></template>
        </draggable>
        <div v-if="!editorStore.components.length" class="canvas-empty" aria-live="polite">
          <div class="empty-illustration"><i></i><i></i><i></i><span>＋</span></div>
          <h3>把想法，放到画布上</h3><p>从左侧拖入组件，或点击组件卡片添加</p><small>布局 · 内容 · 样式，逐步搭建你的页面</small>
        </div>
      </div>
      <p class="canvas-footnote">选中组件编辑属性 <span>·</span> 右键查看更多操作 <span>·</span> Ctrl + S 保存</p>
    </div>
  </section>
</template>
<script setup lang="ts">
import { computed, ref } from 'vue'
import draggable from 'vuedraggable'
import RenderItem from './RenderItem.vue'
import { useEditorStore } from '../store/editor'
import { createComponent } from '../utils/createComponent'
import { useDragDrop } from '../composables/useDragDrop'
const editorStore = useEditorStore()
const { onDragOver, getDragType, clearDragData, isDragging } = useDragDrop()
const viewport = ref('desktop')
const sizes = [{ key:'desktop',label:'桌面' },{ key:'tablet',label:'平板' },{ key:'mobile',label:'手机' }]
const canUndo = computed(() => editorStore.historyIndex > 0 || JSON.stringify(editorStore.components) !== JSON.stringify(editorStore.history[editorStore.historyIndex]))
const canRedo = computed(() => editorStore.historyIndex < editorStore.history.length - 1)
// 接收根画布拖入的物料，创建新组件并加入编辑器。
function onRootDrop(event: DragEvent) {
  event.preventDefault()
  const type = getDragType(event)
  if (!type) return
  clearDragData()
  const item = createComponent(type)
  editorStore.addComponent(item)
  editorStore.selectComponent(item.id)
}
// 将画布右键事件转交统一菜单。
function onCanvasContextMenu(event: MouseEvent) { (window as any).__contextMenu?.(event) }
</script>
<style scoped>
.canvas-workspace{display:flex;flex-direction:column;height:100%;min-height:0}.canvas-toolbar{height:52px;flex-shrink:0;display:flex;align-items:center;justify-content:space-between;gap:10px;padding:0 22px;border-bottom:1px solid #e5e6ee;background:#f9f9fc}.canvas-toolbar>div:first-child{display:flex;align-items:center;gap:8px}.canvas-toolbar b{font-size:12px;font-weight:500;color:#646a80}.canvas-toolbar small{font-size:8px;letter-spacing:1px;color:#b2b4c3}.canvas-status{width:6px;height:6px;border-radius:50%;background:#b9b0e4}.viewport-tools{display:flex;padding:3px;background:#eeeff5;border:1px solid #e7e8ef;border-radius:8px;gap:3px}.viewport-tools button{border:0;border-radius:5px;padding:4px 10px;cursor:pointer;font-size:10px;background:none;color:#9396a8;transition:all .16s}.viewport-tools button.selected{background:#fff;color:#7464bf;box-shadow:0 1px 4px #3830550e}.undo-tools{display:flex;gap:5px}.undo-tools button{border:1px solid #e6e7ef;background:#fff;width:27px;height:27px;border-radius:6px;color:#77758e;cursor:pointer;font-size:18px;line-height:1}.undo-tools button:disabled{opacity:.35;cursor:not-allowed}.canvas-scroll{flex:1;min-height:0;overflow:auto;padding:25px 27px 18px;background-color:#f2f3f7;background-image:radial-gradient(#d9dce6 .75px,transparent .75px);background-size:17px 17px}.sheet-meta{max-width:960px;margin:0 auto 11px;display:flex;justify-content:space-between;font-size:9px;letter-spacing:1px;color:#a0a4b4}.canvas-sheet{position:relative;width:100%;max-width:960px;min-height:540px;margin:0 auto;background:#fff;border:1px solid #e6e7ef;border-radius:12px;padding:34px 27px;box-shadow:0 4px 24px #3a355808;transition:max-width .22s,border-color .18s,box-shadow .18s}.canvas-sheet.tablet{max-width:720px}.canvas-sheet.mobile{max-width:390px}.canvas-sheet.drag-over{border-color:#a797e7;box-shadow:0 0 0 4px #8069db0b}.root-draggable{min-height:470px}.canvas-empty{position:absolute;inset:0;display:flex;flex-direction:column;align-items:center;justify-content:center;pointer-events:none;padding:20px}.canvas-empty h3{font-size:16px;letter-spacing:1px;font-weight:500;color:#75758f;margin:24px 0 10px}.canvas-empty p{font-size:11px;color:#a1a3b5;margin:0}.canvas-empty small{font-size:9px;color:#bfc0cf;margin-top:12px}.empty-illustration{width:108px;height:86px;position:relative}.empty-illustration i{position:absolute;border:1px solid #e1dbf3;background:#fcfbff;border-radius:9px;width:75px;height:53px;left:14px;top:10px;transform:rotate(-12deg)}.empty-illustration i:nth-child(2){transform:rotate(9deg);top:14px;background:#f7f5ff}.empty-illustration i:nth-child(3){transform:none;top:22px;left:17px;background:#fff;box-shadow:0 5px 18px #8677b81a}.empty-illustration span{position:absolute;z-index:1;left:43px;top:33px;color:#b4a7dd;font-size:26px;font-weight:200}.canvas-footnote{text-align:center;font-size:9px;color:#aaadbd;margin:18px 0 0}.canvas-footnote span{padding:0 8px}.component-ghost{opacity:.3;background:#eae4ff;outline:1px dashed #9b88d6}.component-chosen{cursor:grabbing}
@media(max-width:1100px){.canvas-toolbar{padding:0 12px}.canvas-toolbar small{display:none}.canvas-scroll{padding:20px 16px}.viewport-tools button{padding:4px 6px}}
</style>
