<!-- 画布右键菜单：提供复制、粘贴、删除、撤销和重做。 -->
<template>
  <Teleport to="body">
    <div v-if="visible && !disabled" class="context-menu" role="menu" :style="{left:x+'px',top:y+'px'}" @click.stop @contextmenu.prevent>
      <button role="menuitem" :disabled="!editor.selectedId" @click="copy">复制组件 <small>Copy</small></button>
      <button role="menuitem" :disabled="!editor.copyCache" @click="paste">粘贴组件 <small>Paste</small></button>
      <div class="menu-divider"></div>
      <button role="menuitem" :disabled="!editor.historyIndex && !editor._historyTimer" @click="undo">撤销 <small>⌘ Z</small></button>
      <button role="menuitem" :disabled="editor.historyIndex >= editor.history.length - 1" @click="redo">重做 <small>⌘ Y</small></button>
      <div class="menu-divider"></div>
      <button role="menuitem" class="delete-action" :disabled="!editor.selectedId" @click="remove">删除组件 <small>Delete</small></button>
    </div>
  </Teleport>
</template>
<script setup lang="ts">
import { ref, watch, onMounted, onUnmounted } from 'vue'
import { Modal } from 'ant-design-vue'
import { useEditorStore } from '../store/editor'
const props = defineProps<{ disabled?: boolean }>()
const editor = useEditorStore()
const visible=ref(false), x=ref(0), y=ref(0)
function hide(){visible.value=false}
watch(()=>props.disabled, value=>{if(value)hide()})
// 【修复】右键菜单限制在窗口内；忙碌时不允许通过Teleport菜单继续改画布。
function show(event:MouseEvent,id?:string){
  if(props.disabled)return
  if(id)editor.selectComponent(id);else editor.clearSelected()
  x.value=Math.max(8,Math.min(event.clientX,window.innerWidth-192))
  y.value=Math.max(8,Math.min(event.clientY,window.innerHeight-220))
  visible.value=true;event.preventDefault();event.stopPropagation()
}
function copy(){if(props.disabled)return;if(editor.selectedId)editor.copyCache=editor.copyComponent(editor.selectedId);hide()}
function paste(){
  if(props.disabled||!editor.copyCache)return
  const parent=editor.currentComponent
  // 【修复】不能以“有children”为容器判断，所有工厂组件都可能含空children。
  const parentId=parent&&(parent.type==='row'||parent.type==='col')?parent.id:undefined
  editor.pasteComponent(editor.copyCache,parentId);hide()
}
function remove(){
  if(props.disabled||!editor.selectedId)return
  const id=editor.selectedId;hide()
  Modal.confirm({title:'删除这个组件？',content:'删除后可通过“撤销”恢复；容器内的组件也会一起删除。',okText:'删除',cancelText:'保留',okButtonProps:{danger:true},onOk:()=>{if(!props.disabled)editor.deleteComponent(id)}})
}
function undo(){if(!props.disabled)editor.undo();hide()}
function redo(){if(!props.disabled)editor.redo();hide()}
function keydown(event:KeyboardEvent){if(event.key==='Escape')hide()}
onMounted(()=>{document.addEventListener('click',hide);document.addEventListener('keydown',keydown);window.addEventListener('resize',hide);(window as any).__contextMenu=show})
onUnmounted(()=>{document.removeEventListener('click',hide);document.removeEventListener('keydown',keydown);window.removeEventListener('resize',hide);delete(window as any).__contextMenu})
</script>
<style scoped>
.context-menu{position:fixed;min-width:184px;padding:6px;background:rgba(255,255,255,.98);border:1px solid #e7e3ef;border-radius:11px;box-shadow:0 9px 35px #33264f20;z-index:1100;backdrop-filter:blur(12px);animation:menu-in .12s ease-out}.context-menu button{display:flex;align-items:center;justify-content:space-between;width:100%;border:0;border-radius:6px;padding:8px 9px;background:none;font-size:11px;color:#68647d;cursor:pointer;text-align:left}.context-menu button:hover:not(:disabled){background:#f3effc;color:#7960b1}.context-menu button:disabled{opacity:.35;cursor:not-allowed}.context-menu button small{font-size:9px;color:#b5afc5}.context-menu .delete-action{color:#b67c87}.menu-divider{height:1px;background:#f0edf5;margin:4px}.context-menu button:focus-visible{outline:2px solid #c3b4ec}@keyframes menu-in{from{opacity:0;transform:translateY(-3px)}to{opacity:1;transform:none}}
</style>
