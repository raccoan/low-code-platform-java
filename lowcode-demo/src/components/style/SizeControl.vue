<!-- 【新增】数值步进与单位分离；复杂CSS原值不被静默覆盖。 -->
<template>
  <div class="size-control">
    <div v-if="complex" class="existing-value"><code :title="String(value)">{{ value }}</code><button type="button" @click="emit('change','0px')">改为数值</button></div>
    <div v-else class="size-row">
      <button type="button" :aria-label="label+'减少'" :disabled="numeric <= min" @click="step(-1)">−</button>
      <input type="number" :aria-label="label+'数值'" :value="parsed?.number ?? ''" :min="min" step="1" placeholder="自动" @change="inputValue" />
      <button type="button" :aria-label="label+'增加'" @click="step(1)">+</button>
      <select :aria-label="label+'单位'" :value="parsed?.unit || 'px'" @change="unitChange"><option v-for="unit in units" :key="unit" :value="unit">{{ unit }}</option></select>
    </div>
    <button v-if="value !== undefined && value !== ''" class="reset-value" type="button" :aria-label="label+'重置'" @click="emit('change',undefined)">重置</button>
  </div>
</template>
<script setup lang="ts">
import { computed } from 'vue'
const props = withDefaults(defineProps<{ value?: string | number; label: string; min?: number; units?: string[] }>(), { min: 0, units: () => ['px','%','rem','em','vw','vh'] })
const emit = defineEmits<{ (e:'change', value: string | undefined):void }>()
const parsed = computed(() => {
  const match = String(props.value ?? '').trim().match(/^(-?(?:\d+(?:\.\d*)?|\.\d+))(px|%|rem|em|vw|vh)?$/)
  return match ? { number: Number(match[1]), unit: match[2] || 'px' } : null
})
const complex = computed(() => props.value !== undefined && props.value !== '' && props.value !== 'auto' && !parsed.value)
const numeric = computed(() => parsed.value?.number ?? 0)
function update(value: number, unit = parsed.value?.unit || 'px') { if (Number.isFinite(value)) emit('change', String(Math.max(props.min, Math.round(value * 100) / 100)) + unit) }
function step(direction: number) { update(numeric.value + direction) }
function inputValue(event: Event) { const input = event.target as HTMLInputElement; if (input.value === '') emit('change', undefined); else update(input.valueAsNumber) }
function unitChange(event: Event) { update(numeric.value, (event.target as HTMLSelectElement).value) }
</script>
<style scoped>
.size-control{position:relative}.size-row{display:flex;align-items:center;border:1px solid #e5e2ef;border-radius:7px;overflow:hidden;background:white;height:32px}.size-row:focus-within{border-color:#9f8bd5}.size-row button{border:0;background:#f7f5fc;width:26px;height:30px;color:#7563bd;cursor:pointer;flex-shrink:0}.size-row button:disabled{opacity:.35;cursor:default}.size-row input{min-width:0;width:100%;border:0;outline:0;text-align:center;font-size:12px;color:#56536a;appearance:textfield;-moz-appearance:textfield}.size-row input::-webkit-inner-spin-button{appearance:none}.size-row select{max-width:51px;border:0;border-left:1px solid #eee;background:#fff;font-size:10px;outline:0;height:30px;color:#7c798c}.reset-value{display:block;margin:3px 0 0 auto;padding:0;border:0;background:none;color:#9a94ae;font-size:10px;cursor:pointer}.existing-value{display:flex;align-items:center;gap:5px}.existing-value code{min-width:0;overflow:hidden;text-overflow:ellipsis;font-size:11px}.existing-value button{border:1px solid #e5e2ef;background:white;font-size:10px;white-space:nowrap;border-radius:4px}
</style>
