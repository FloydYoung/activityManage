<template>
  <el-card shadow="never" class="viz-card">
    <template #header>
      <div class="viz-header">
        <div>
          <span class="viz-title">{{ title }}</span>
          <span class="viz-unit">（单位：{{ unit }}）</span>
          <div v-if="subtitle" class="viz-subtitle">{{ subtitle }}</div>
        </div>
        <el-button
          v-if="hasData"
          link
          type="primary"
          size="small"
          @click="showTable = !showTable"
        >
          {{ showTable ? '看图表' : '看数据表' }}
        </el-button>
      </div>
    </template>

    <div v-if="!hasData" class="viz-empty">
      <el-empty :description="emptyText" :image-size="56" />
    </div>

    <template v-else-if="!showTable">
      <div class="heatmap" role="img" :aria-label="title">
        <div class="heatmap-corner" />
        <div v-for="day in weekdays" :key="`h-${day.value}`" class="heatmap-day">
          {{ day.label }}
        </div>

        <template v-for="slot in slots" :key="`slot-${slot.value}`">
          <div class="heatmap-slot">{{ slot.label }}</div>
          <div
            v-for="day in weekdays"
            :key="`cell-${day.value}-${slot.value}`"
            class="heatmap-cell"
            :style="cellStyle(day.value, slot.value)"
            :title="cellTitle(day.value, slot.value)"
          >
            {{ cellValue(day.value, slot.value) || '' }}
          </div>
        </template>
      </div>

      <div class="heatmap-legend">
        <span>0</span>
        <span class="legend-bar" aria-hidden="true" />
        <span>{{ maxValue }} {{ unit }}</span>
      </div>
    </template>

    <table v-else class="viz-table">
      <caption class="sr-only">{{ title }}数据表</caption>
      <thead>
        <tr>
          <th scope="col">星期</th>
          <th scope="col">时段</th>
          <th scope="col" class="num">报名记录（{{ unit }}）</th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="row in tableRows" :key="`${row.day}-${row.slot}`">
          <td>{{ row.dayLabel }}</td>
          <td>{{ row.slotLabel }}</td>
          <td class="num">{{ row.value }}</td>
        </tr>
      </tbody>
    </table>
  </el-card>
</template>

<script setup>
import { computed, ref } from 'vue'

const props = defineProps({
  title: { type: String, required: true },
  subtitle: { type: String, default: '' },
  unit: { type: String, default: '条' },
  items: { type: Array, default: () => [] },
  emptyText: { type: String, default: '所选时间范围内暂无报名记录' }
})

const showTable = ref(false)

const weekdays = [
  { value: 1, label: '周一' },
  { value: 2, label: '周二' },
  { value: 3, label: '周三' },
  { value: 4, label: '周四' },
  { value: 5, label: '周五' },
  { value: 6, label: '周六' },
  { value: 7, label: '周日' }
]

const slots = [
  { value: 0, label: '上午' },
  { value: 1, label: '下午' },
  { value: 2, label: '晚上' }
]

// 单色顺序色阶（浅 → 深），只用于表达数量大小
const RAMP = ['#cde2fb', '#b7d3f6', '#9ec5f4', '#86b6ef', '#6da7ec', '#5598e7', '#3987e5', '#2a78d6', '#1c5cab']

const valueMap = computed(() => {
  const map = new Map()
  for (const item of props.items || []) {
    const weekday = Number(item.weekday)
    const slot = Number(item.slot)
    if (!weekday || slot === null || slot === undefined) continue
    map.set(`${weekday}-${slot}`, Number(item.value) || 0)
  }
  return map
})

const maxValue = computed(() => {
  let max = 1
  valueMap.value.forEach((value) => {
    if (value > max) max = value
  })
  return max
})

const hasData = computed(() => {
  for (const value of valueMap.value.values()) {
    if (value > 0) return true
  }
  return false
})

function cellValue(weekday, slot) {
  return valueMap.value.get(`${weekday}-${slot}`) || 0
}

function cellTitle(weekday, slot) {
  const day = weekdays.find((item) => item.value === weekday)
  const slotItem = slots.find((item) => item.value === slot)
  return `${day?.label || ''} ${slotItem?.label || ''}：${cellValue(weekday, slot)} ${props.unit}`
}

function cellStyle(weekday, slot) {
  const value = cellValue(weekday, slot)
  if (value <= 0) {
    return { background: '#f7f8fa', color: '#898781' }
  }
  const ratio = Math.min(value / maxValue.value, 1)
  const index = Math.max(
    0,
    Math.min(RAMP.length - 1, Math.ceil(ratio * (RAMP.length - 1)))
  )
  return {
    background: RAMP[index],
    color: index >= 6 ? '#ffffff' : '#0b0b0b'
  }
}

const tableRows = computed(() =>
  slots.flatMap((slot) =>
    weekdays.map((day) => ({
      day: day.value,
      dayLabel: day.label,
      slot: slot.value,
      slotLabel: slot.label,
      value: cellValue(day.value, slot.value)
    }))
  )
)
</script>

<style scoped>
.viz-card {
  height: 100%;
}
.viz-header {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
}
.viz-title {
  font-weight: 600;
  color: var(--el-text-color-primary);
}
.viz-unit {
  color: var(--el-text-color-secondary);
  font-size: 12px;
}
.viz-subtitle {
  margin-top: 4px;
  color: var(--el-text-color-secondary);
  font-size: 12px;
  line-height: 1.5;
}
.viz-empty {
  padding: 8px 0;
}
.heatmap {
  display: grid;
  grid-template-columns: 52px repeat(7, minmax(0, 1fr));
  gap: 4px;
  align-items: stretch;
}
.heatmap-corner {
  min-height: 28px;
}
.heatmap-day {
  display: flex;
  align-items: center;
  justify-content: center;
  color: var(--el-text-color-secondary);
  font-size: 12px;
}
.heatmap-slot {
  display: flex;
  align-items: center;
  color: var(--el-text-color-secondary);
  font-size: 12px;
}
.heatmap-cell {
  display: flex;
  align-items: center;
  justify-content: center;
  min-height: 42px;
  border-radius: 4px;
  font-size: 12px;
  font-variant-numeric: tabular-nums;
}
.heatmap-legend {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 8px;
  margin-top: 12px;
  color: var(--el-text-color-secondary);
  font-size: 12px;
}
.legend-bar {
  width: 120px;
  height: 8px;
  border-radius: 4px;
  background: linear-gradient(90deg, #cde2fb, #86b6ef, #3987e5, #1c5cab);
}
.viz-table {
  width: 100%;
  border-collapse: collapse;
  font-size: 13px;
}
.viz-table th,
.viz-table td {
  padding: 8px 6px;
  border-bottom: 1px solid #e1e0d9;
  text-align: left;
  color: var(--el-text-color-regular);
}
.viz-table th {
  color: var(--el-text-color-secondary);
  font-weight: 500;
}
.viz-table .num {
  text-align: right;
  font-variant-numeric: tabular-nums;
}
.sr-only {
  position: absolute;
  width: 1px;
  height: 1px;
  padding: 0;
  margin: -1px;
  overflow: hidden;
  clip: rect(0, 0, 0, 0);
  white-space: nowrap;
  border: 0;
}
</style>
