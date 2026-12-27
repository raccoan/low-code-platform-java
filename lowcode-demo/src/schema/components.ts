import type { CSSProperties } from 'vue'

// 统一组件类型白名单，供物料创建、渲染与草稿校验使用。
export const COMPONENT_TYPES = ['button', 'input', 'row', 'col', 'chart', 'text', 'image',
  'select', 'datePicker', 'textarea', 'switch', 'radio', 'divider'] as const

export type ComponentType = typeof COMPONENT_TYPES[number]

export interface ComponentStyle extends CSSProperties {
  width?: string
  height?: string
  padding?: string
  margin?: string
  border?: string
  borderRadius?: string
  backgroundColor?: string
  minHeight?: string
}

// 画布的递归数据结构，包含组件 ID、类型、属性、样式和子组件。
export interface ComponentSchema {
  id: string
  type: ComponentType
  props: Record<string, any>
  style?: ComponentStyle   // 可选的组件 CSS 样式
  children?: ComponentSchema[]
}
