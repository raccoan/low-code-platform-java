<!-- 【新增】装饰型物料，无业务事件，标题与线型通过 Props 配置。 -->
<template><div class="divider-widget"><a-divider :orientation="orientation" :dashed="dashed">{{ text || undefined }}</a-divider></div></template>
<script setup lang="ts">
withDefaults(defineProps<{ text?: string; orientation?: 'left' | 'center' | 'right'; dashed?: boolean }>(), { text: '', orientation: 'center', dashed: false })
</script>
<style scoped>.divider-widget{width:100%;min-width:0}:deep(.ant-divider){margin:12px 0;color:#777;font-size:13px}</style>
