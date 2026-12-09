<!-- 【新增】受控多行输入：值由 Schema 提供，通过事件写回。 -->
<template><div class="textarea-widget"><a-textarea :value="value" :placeholder="placeholder" :disabled="disabled" :show-count="showCount" :auto-size="{ minRows: 3, maxRows: 8 }" @update:value="emit('update:value', $event)" /></div></template>
<script setup lang="ts">
withDefaults(defineProps<{ value?: string; placeholder?: string; disabled?: boolean; showCount?: boolean }>(), { value: '', placeholder: '请输入详细内容', disabled: false, showCount: true })
const emit = defineEmits<{ (e: 'update:value', value: string): void }>()
</script>
<style scoped>.textarea-widget{width:100%;min-width:0;padding-bottom:20px}</style>
