import type { CSSProperties } from 'vue'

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

export interface ComponentSchema {
  id: string
  type: ComponentType
  props: Record<string, any>
  style?: ComponentStyle   // 注意这里 style 是可选的，但你可以设为必选
  children?: ComponentSchema[]
}
