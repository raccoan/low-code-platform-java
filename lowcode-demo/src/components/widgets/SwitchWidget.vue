<!-- 【新增】不维护独立副本，属性面板、撤销和服务端加载后值自动同步。 -->
<template><div class="switch-widget"><span v-if="label">{{ label }}</span><a-switch :checked="value" :disabled="disabled" :checked-children="checkedChildren" :un-checked-children="unCheckedChildren" @update:checked="updateValue" /></div></template>
<script setup lang="ts">
withDefaults(defineProps<{ label?: string; value?: boolean; disabled?: boolean; checkedChildren?: string; unCheckedChildren?: string }>(), { label: '启用功能', value: false, disabled: false, checkedChildren: '开', unCheckedChildren: '关' })
const emit = defineEmits<{ (e: 'update:value', value: boolean): void }>()
// Ant Design 的事件允许其他基础类型，这里明确转换为布尔值。
function updateValue(value: boolean | string | number) { emit('update:value', Boolean(value)) }
</script>
<style scoped>.switch-widget{display:flex;gap:12px;align-items:center;justify-content:space-between;width:100%;font-size:13px}</style>
