<!-- 图表物料：将 Schema 中的图表配置转换为 ECharts 选项。 -->
<template>
  <div ref="chartRef" class="chart-widget" :style="{ width: '100%', height: '300px' }"></div>
</template>

<script setup lang="ts">
import { ref, onMounted, onBeforeUnmount, watch } from 'vue'
import * as echarts from 'echarts'

const props = defineProps<{
  type?: 'line' | 'bar' | 'pie'
  xAxisData?: string
  seriesData?: string
  pieData?: string
}>()

const chartRef = ref<HTMLElement | null>(null)
let chartInstance: echarts.ECharts | null = null

// 安全解析 JSON
const parseJson = (str?: string, defaultValue: any = []) => {
  if (!str) return defaultValue
  try {
    const parsed = JSON.parse(str)
    return Array.isArray(parsed) ? parsed : defaultValue
  } catch {
    return defaultValue
  }
}

// 饼图数据
const pieDataArray = () => parseJson(props.pieData, [])

// 获取图表配置
const getChartOption = () => {
  const tooltipCommon = {
    show: true,
    renderMode: 'richText',
    backgroundColor: '#fff',
    borderColor: '#ccc',
    borderWidth: 1,
    textStyle: { color: '#0f0303', fontSize: 11 },
    padding: [4, 8],
    extraCssText: 'box-shadow: 0 2px 8px rgba(0,0,0,0.15); max-width: 200px; white-space: normal; word-break: break-word;',
    // 可选：自定义 formatter 控制显示内容
    formatter: (params: any) => {
      if (props.type === 'pie') {
        return `${params.name}: ${params.value} (${params.percent}%)`
      } else {
        return Array.isArray(params) && params[0] ? `${params[0].axisValue}\n${params[0].seriesName}: ${params[0].value}` : ''
      }
    }
  }

  if (props.type === 'pie') {
    return {
      tooltip: { ...tooltipCommon, trigger: 'item' },
      series: [{
        type: 'pie',
        radius: '50%',
        data: pieDataArray(),
        emphasis: { scale: true },
        label: { show: true, formatter: '{b}: {d}%' }
      }]
    }
  } else {
    const xData = parseJson(props.xAxisData, [])
    const sData = parseJson(props.seriesData, [])
    return {
      tooltip: { ...tooltipCommon, trigger: 'axis', axisPointer: { type: 'line' } },
      xAxis: { type: 'category', data: xData },
      yAxis: { type: 'value' },
      series: [{
        type: props.type,
        data: sData,
        smooth: props.type === 'line',
        itemStyle: { borderRadius: [4, 4, 0, 0] }
      }]
    }
  }
}

// 创建 ECharts 实例，并根据组件配置绘制图表。
const initChart = () => {
  // 初始化图表实例 并设置图表配置 作用是：
  // 1. 初始化图表实例
  // 2. 设置图表配置
  // 3. 渲染图表
  // 4. 监听数据变化，更新图表
  // 如果图表实例已存在，先销毁旧实例，再初始化新实例
  if (chartRef.value) {
    if (chartInstance) chartInstance.dispose()
    chartInstance = echarts.init(chartRef.value)
    chartInstance.setOption(getChartOption())
  }
}

// 监听数据变化，更新图表
watch(
  [() => props.type, () => props.xAxisData, () => props.seriesData, () => props.pieData],
  () => {
    if (chartInstance) {
      chartInstance.setOption(getChartOption(), true)
    }
  },
  { deep: true }
)

// 【修复】画布宽度变化时resize；离开/删除图表时释放实例和观察器。
let resizeObserver: ResizeObserver | null = null
onMounted(() => {
  initChart()
  if (chartRef.value) {
    resizeObserver = new ResizeObserver(() => chartInstance?.resize())
    resizeObserver.observe(chartRef.value)
  }
})
onBeforeUnmount(() => {
  resizeObserver?.disconnect()
  chartInstance?.dispose()
  chartInstance = null
})
</script>

<style scoped>
.chart-widget {
  background: #fff;
  border-radius: 8px;
  padding: 8px;
}
</style>
