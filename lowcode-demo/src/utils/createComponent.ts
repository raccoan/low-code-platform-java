import { nanoid } from 'nanoid'
import type { ComponentSchema, ComponentType } from '../schema/components'

// 根据组件类型生成带唯一 ID 和默认属性的组件 Schema。
export function createComponent(type: ComponentType): ComponentSchema {
  const id = nanoid()

  switch (type) {
    // 【新增】默认值均可 JSON 序列化，沿用页面保存/恢复流程。
    case 'textarea':
      return { id, type, props: { value: '', placeholder: '请输入详细内容', disabled: false, showCount: true }, style: { width: '100%' }, children: [] }
    case 'switch':
      return { id, type, props: { label: '启用功能', value: false, disabled: false, checkedChildren: '开', unCheckedChildren: '关' }, style: {}, children: [] }
    case 'radio':
      return { id, type, props: { label: '请选择', value: 'option1', optionsText: '选项一|option1\n选项二|option2\n选项三|option3', disabled: false, optionType: 'default' }, style: {}, children: [] }
    case 'divider':
      return { id, type, props: { text: '内容分区', orientation: 'center', dashed: false }, style: { width: '100%' }, children: [] }
    case 'button':
      return {
        id,
        type: 'button',
        props: { text: '按钮', type: 'default', danger: false, disabled: false },
        style: { padding: '4px 8px', },
        children: []
      }
    case 'input':
      return {
        id,
        type: 'input',
        props: { placeholder: '请输入内容', disabled: false },
        style: {},
        children: []
      }
    case 'row':
      return {
        id,
        type: 'row',
        props: {},
        style: {
          display: 'flex',
          flexDirection: 'row',   // 强制横向
          gap: '12px',
          padding: '12px',
          border: '1px dashed #ccc',
          backgroundColor: '#fafafa',
          minHeight: '120px'      // 确保容器可见
        },
        children: [
          createComponent('col'),
          createComponent('col'),
          createComponent('col')
        ]
      }
    case 'col':
      return {
        id,
        type: 'col',
        props: {},
        style: {
          flex: 1,
          minWidth: '100px',
          minHeight: '100px',
          padding: '8px',
          border: '1px solid #ddd',
          borderRadius: '6px',
          backgroundColor: '#fff'
        },
        children: []
      }
    case 'chart':
      return {
        id,
        type: 'chart',
        props: {
          type: 'line',
          xAxisData: JSON.stringify(['周一', '周二', '周三', '周四', '周五']),
          seriesData: JSON.stringify([120, 200, 150, 80, 70]),
          pieData: JSON.stringify([
            { name: '类别A', value: 335 },
            { name: '类别B', value: 310 },
            { name: '类别C', value: 234 }
          ])
        },
        style: { padding: '0', backgroundColor: '#fff' },
        children: []
      }
    case 'text':
      return {
        id,
        type: 'text',
        props: { text: '这是一段文本' },
        style: {},
        children: []
      }
    case 'datePicker':
      return {
        id,
        type: 'datePicker',
        props: { showTime: false, picker: 'date' },
        style: { width: '100%' },
        children: []
      }
    case 'select':
      return {
        id,
        type: 'select',
        props: { label: '下拉选择', value: 'option1' },
        style: { margin: '8px 0' },
        children: []
      }
    case 'image':
      return {
        id,
        type: 'image',
        props: { src: 'https://picsum.photos/200/150', alt: '图片' },
        style: { width: '200px' },
        children: []
      }
    default:
      throw new Error(`Unknown type: ${type}`)
  }
}
