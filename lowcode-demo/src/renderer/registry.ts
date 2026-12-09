// 【新增】基础物料遵循相同的 Props/事件协议。
import TextareaWidget from '../components/widgets/TextareaWidget.vue'
import SwitchWidget from '../components/widgets/SwitchWidget.vue'
import RadioWidget from '../components/widgets/RadioWidget.vue'
import DividerWidget from '../components/widgets/DividerWidget.vue'
import ButtonWidget from '../components/widgets/ButtonWidget.vue'
import InputWidget from '../components/widgets/InputWidget.vue'
import RowWidget from '../components/widgets/RowWidget.vue'
import ColWidget from '../components/widgets/ColWidget.vue'
import TextWidget from '../components/widgets/TextWidget.vue'
import ImageWidget from '../components/widgets/ImageWidget.vue'
import SelectWidget from '../components/widgets/SelectWidget.vue'
import DatePickerWidget from '../components/widgets/DatePickerWidget.vue'

import ChartWidget from '../components/widgets/ChartWidget.vue'

export const registry = {
  textarea: TextareaWidget, switch: SwitchWidget, radio: RadioWidget, divider: DividerWidget,
  button: ButtonWidget,
  input: InputWidget,
  row: RowWidget,
  col: ColWidget,
  chart: ChartWidget,
  text: TextWidget,
  image: ImageWidget,
  select: SelectWidget,
  datePicker: DatePickerWidget
}
