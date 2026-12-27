<!-- 输入框物料：显示当前值并向父组件发送输入变化。 -->
<template>
  <a-input
    :placeholder="placeholder"
    :disabled="disabled"
  />
</template>

<script setup lang="ts">
export interface InputWidgetProps {
  placeholder?: string
  disabled?: boolean
}

withDefaults(defineProps<InputWidgetProps>(), {
  placeholder: '请输入',
  disabled: false
})
</script>