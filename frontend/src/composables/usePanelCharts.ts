import { onBeforeUnmount } from 'vue'
import * as echarts from '@/utils/echarts'

// 侧栏开合、页签切换与容器换行都可能改变画布尺寸。
export function usePanelCharts() {
  const instances = new Map<HTMLElement, echarts.ECharts>()
  const observer = new ResizeObserver(entries => {
    for (const entry of entries) {
      const el = entry.target as HTMLElement
      if (el.clientWidth && el.clientHeight) instances.get(el)?.resize()
    }
  })

  function createChart(el: HTMLElement) {
    const current = instances.get(el)
    if (current) return current
    const chart = echarts.init(el)
    instances.set(el, chart)
    observer.observe(el)
    return chart
  }

  function disposeCharts() {
    observer.disconnect()
    instances.forEach(chart => chart.dispose())
    instances.clear()
  }

  onBeforeUnmount(disposeCharts)
  return { createChart, disposeCharts }
}
