<!-- 按钮物料：根据 Schema 属性渲染按钮。 -->
<template>
  <a-button
    :type="type"
    :danger="danger"
    :disabled="disabled"
    
    
  >
    {{ text }}
  </a-button>
</template>

<script setup lang="ts">
export interface ButtonWidgetProps {
  text?: string
  type?: 'default' | 'primary' | 'dashed' | 'text' | 'link'
  danger?: boolean
  disabled?: boolean
}

withDefaults(defineProps<ButtonWidgetProps>(), {
  text: '按钮',
  type: 'default',
  danger: false,
  disabled: false
})
</script>