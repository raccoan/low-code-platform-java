// 直接在文件内定义类型，无需导入外部文件
// src/config/componentMeta.ts
// PropEditorConfig 定义了属性编辑器的配置，包括属性的 key、显示标签、编辑器类型和可选项
export interface PropEditorConfig {
  key: string
  label: string
  type: 'input' | 'select' | 'switch' | 'number' | 'textarea'
  options?: { label: string; value: any }[]
}
// ComponentMeta 定义了组件的元信息，包括显示标签、属性编辑器配置和默认样式
export interface ComponentMeta {
  label: string
  propsEditors: PropEditorConfig[]
  defaultStyle?: Record<string, string>
}
// componentMetaMap 是一个记录组件元信息的对象，键是组件类型，值是对应的 ComponentMeta
export const componentMetaMap: Record<string, ComponentMeta> = {
  // 【新增】通过原有配置驱动属性面板，不增加组件专用面板分支。
  textarea: { label: '多行文本', propsEditors: [
    { key: 'value', label: '默认内容', type: 'textarea' },
    { key: 'placeholder', label: '占位文字', type: 'input' },
    { key: 'disabled', label: '禁用', type: 'switch' },
    { key: 'showCount', label: '显示字数', type: 'switch' },
  ] },
  switch: { label: '开关', propsEditors: [
    { key: 'label', label: '标签文字', type: 'input' },
    { key: 'value', label: '默认开启', type: 'switch' },
    { key: 'disabled', label: '禁用', type: 'switch' },
    { key: 'checkedChildren', label: '开启文字', type: 'input' },
    { key: 'unCheckedChildren', label: '关闭文字', type: 'input' },
  ] },
  radio: { label: '单选组', propsEditors: [
    { key: 'label', label: '标签文字', type: 'input' },
    { key: 'optionsText', label: '每行一个选项：显示文字|值（值不能重复）', type: 'textarea' },
    { key: 'value', label: '默认值（需与选项值一致）', type: 'input' },
    { key: 'disabled', label: '禁用', type: 'switch' },
    { key: 'optionType', label: '展示方式', type: 'select', options: [{ label: '圆点', value: 'default' }, { label: '按钮', value: 'button' }] },
  ] },
  divider: { label: '分割线', propsEditors: [
    { key: 'text', label: '标题（留空为纯线条）', type: 'input' },
    { key: 'dashed', label: '虚线', type: 'switch' },
    { key: 'orientation', label: '标题位置', type: 'select', options: [{ label: '左侧', value: 'left' }, { label: '居中', value: 'center' }, { label: '右侧', value: 'right' }] },
  ] },
  button: {
    label: '按钮',
    propsEditors: [
      { key: 'text', label: '按钮文字', type: 'input' },
      {
        key: 'type',
        label: '按钮类型',
        type: 'select',
        options: [
          { label: '默认', value: 'default' },
          { label: '主要', value: 'primary' },
          { label: '虚线', value: 'dashed' },
          { label: '文字', value: 'text' },
          { label: '链接', value: 'link' }
        ]
      },
      { key: 'danger', label: '危险按钮', type: 'switch' },
      { key: 'disabled', label: '禁用', type: 'switch' }
    ]
  },
  input: {
    label: '输入框',
    propsEditors: [
      { key: 'placeholder', label: '占位文字', type: 'input' },
      { key: 'disabled', label: '禁用', type: 'switch' }
    ]
  },
  row: {
    label: '行容器',
    propsEditors: []
  },
  col: {
    label: '列容器',
    propsEditors: []
  },
  // src/config/componentMeta.ts
  chart: {
    label: '图表',
    propsEditors: [
      {
        key: 'type', label: '图表类型', type: 'select', options: [
          { label: '折线图', value: 'line' },
          { label: '柱状图', value: 'bar' },
          { label: '饼图', value: 'pie' }
        ]
      },
      { key: 'xAxisData', label: 'X轴数据 (JSON数组)', type: 'textarea' },
      { key: 'seriesData', label: '系列数据 (JSON数组)', type: 'textarea' },
      { key: 'pieData', label: '饼图数据 (JSON数组，格式 [{\"name\":\"A\",\"value\":10}])', type: 'textarea' }
    ]
  },
  text: {
    label: '文本',
    propsEditors: [
      { key: 'text', label: '文本内容', type: 'textarea' }
    ]
  },
  datePicker: {
    label: '日期选择器',
    propsEditors: [
      { key: 'showTime', label: '显示时间', type: 'switch' },
      {
        key: 'picker', label: '选择器类型', type: 'select', options: [
          { label: '日期', value: 'date' },
          { label: '周', value: 'week' },
          { label: '月', value: 'month' },
          { label: '年', value: 'year' }
        ]
      }
    ]
  },
  select: {
    label: '下拉选择器',
    propsEditors: [
      { key: 'label', label: '标签文字', type: 'input' },
      {
        key: 'value', label: '默认值', type: 'select', options: [
          { label: '选项1', value: 'option1' },
          { label: '选项2', value: 'option2' },
          { label: '选项3', value: 'option3' }
        ]
      }
    ]
  },
  image: {
    label: '图片',
    propsEditors: [
      { key: 'src', label: '图片地址', type: 'input' },
      { key: 'alt', label: '替代文本', type: 'input' }
    ]
  }
}
