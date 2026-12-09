<!-- 【新增】原生颜色选择器，无新增依赖；不选择颜色就保留原值。 -->
<template>
  <div class="color-control">
    <label class="color-swatch" :style="{background: value || 'transparent'}">
      <input type="color" :aria-label="label+'选择颜色'" :value="hexValue" @input="choose" />
    </label>
    <span class="color-value" :title="value">{{ value || '默认' }}</span>
    <button type="button" :aria-label="label+'透明'" @click="emit('change','transparent')">透明</button>
    <button type="button" :aria-label="label+'重置'" @click="emit('change',undefined)">重置</button>
  </div>
</template>
<script setup lang="ts">
import { computed } from 'vue'
const props = defineProps<{ value?: string; label:string }>()
const emit = defineEmits<{ (e:'change', value: string | undefined):void }>()
// 读取已有 rgb/hsl/命名颜色仅用于色板预览，不改变 Schema 中原颜色或透明度。
const hexValue = computed(() => {
  const canvas = document.createElement('canvas'); canvas.width = canvas.height = 1
  const ctx = canvas.getContext('2d')
  if (!ctx || !props.value || !CSS.supports('color',props.value)) return '#7563bd'
  ctx.fillStyle=props.value; ctx.fillRect(0,0,1,1)
  return '#' + [...ctx.getImageData(0,0,1,1).data].slice(0,3).map(n=>n.toString(16).padStart(2,'0')).join('')
})
function choose(event:Event) { emit('change',(event.target as HTMLInputElement).value) }
</script>
<style scoped>
.color-control{display:flex;gap:6px;align-items:center;border:1px solid #e5e2ef;border-radius:7px;padding:5px;background:#fff;min-width:0}.color-swatch{width:25px;height:23px;border:1px solid #ddd;border-radius:4px;flex-shrink:0;overflow:hidden}.color-swatch input{opacity:0;width:100%;height:100%;cursor:pointer;display:block;padding:0}.color-value{flex:1;min-width:0;overflow:hidden;text-overflow:ellipsis;font-size:10px;white-space:nowrap;color:#858095}.color-control button{font-size:10px;border:0;background:none;padding:1px;color:#8e80ae;cursor:pointer}
</style>
