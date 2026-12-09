<!-- 【新增】文本配置转换为选项；不执行表达式或动态脚本。 -->
<template><div class="radio-widget"><div v-if="label" class="radio-label">{{ label }}</div><a-radio-group v-if="options.length" :value="value" :options="options" :disabled="disabled" :option-type="optionType" @update:value="emit('update:value', $event)" /><span v-else class="radio-empty">请在属性面板配置选项</span><small v-if="value && !options.some(item => item.value === value)" class="radio-empty">默认值不在当前选项中，请调整默认值</small></div></template>
<script setup lang="ts">
import { computed } from 'vue'
import { parseRadioOptions } from '../../utils/parseRadioOptions'
const props = withDefaults(defineProps<{ label?: string; value?: string; optionsText?: string; disabled?: boolean; optionType?: 'default' | 'button' }>(), { label: '请选择', value: '', optionsText: '', disabled: false, optionType: 'default' })
const emit = defineEmits<{ (e: 'update:value', value: string): void }>()
const options = computed(() => parseRadioOptions(props.optionsText))
</script>
<style scoped>.radio-widget{width:100%;min-width:0}.radio-label{margin-bottom:8px;font-size:13px}.radio-empty{display:block;color:#999;font-size:12px;margin-top:6px}:deep(.ant-radio-wrapper){margin-bottom:6px}</style>
