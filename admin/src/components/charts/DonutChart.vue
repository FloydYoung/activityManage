<template>
  <el-card shadow="never" class="viz-card">
    <template #header>
      <div class="viz-header">
        <div>
          <span class="viz-title">{{ title }}</span>
          <span v-if="unit" class="viz-unit">（单位：{{ unit }}）</span>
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

    <template v-else>
      <div v-show="!showTable" class="donut-body">
        <svg
          class="donut-svg"
          viewBox="0 0 220 220"
          role="img"
          :aria-label="title"
        >
          <circle
            :cx="CENTER"
            :cy="CENTER"
            :r="RADIUS"
            fill="none"
            stroke="#eef0f3"
            :stroke-width="STROKE"
          />
          <g transform="rotate(-90 110 110)">
            <circle
              v-for="(item, index) in slices"
              :key="item.name"
              :cx="CENTER"
              :cy="CENTER"
              :r="RADIUS"
              fill="none"
              :stroke="item.color"
              :stroke-width="STROKE"
              :stroke-dasharray="`${item.len} ${CIRCUMFERENCE}`"
              :stroke-dashoffset="-item.offset"
              stroke-linecap="butt"
            >
              <title>{{ item.name }}：{{ item.value }} {{ unit }}（{{ item.share }}%）</title>
            </circle>
          </g>
          <text
            :x="CENTER"
            :y="CENTER - 4"
            text-anchor="middle"
            font-size="24"
            font-weight="600"
            fill="#0b0b0b"
          >
            {{ total.toLocaleString('zh-CN') }}
          </text>
          <text
            :x="CENTER"
            :y="CENTER + 18"
            text-anchor="middle"
            font-size="12"
            fill="#898781"
          >
            {{ unit || '合计' }}
          </text>
        </svg>

        <ul class="legend">
          <li v-for="item in legend" :key="item.name">
            <span class="swatch" :style="{ background: item.color }"></span>
            <span class="legend-name" :title="item.name">{{ item.name }}</span>
            <span class="legend-value">{{ item.value.toLocaleString('zh-CN') }}</span>
            <span class="legend-share">{{ item.share }}%</span>
          </li>
        </ul>
      </div>

      <table v-if="showTable" class="viz-table">
        <caption class="sr-only">{{ title }}数据表</caption>
        <thead>
          <tr>
            <th scope="col">项目</th>
            <th scope="col" class="num">数量</th>
            <th scope="col" class="num">占比</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="item in legend" :key="item.name">
            <td>
              <span class="swatch" :style="{ background: item.color }"></span>
              {{ item.name }}
            </td>
            <td class="num">{{ item.value.toLocaleString('zh-CN') }}</td>
            <td class="num">{{ item.share }}%</td>
          </tr>
        </tbody>
      </table>
    </template>
  </el-card>
</template>

<script setup>
import { computed, ref } from 'vue'

const props = defineProps({
  title: { type: String, required: true },
  subtitle: { type: String, default: '' },
  items: { type: Array, default: () => [] },
  unit: { type: String, default: '' },
  emptyText: { type: String, default: '暂无数据' }
})

const showTable = ref(false)

const CENTER = 110
const RADIUS = 72
const STROKE = 22
const CIRCUMFERENCE = 2 * Math.PI * RADIUS
const MAX_SLICES = 7
// 固定顺序的分类色（不随排名变化重新上色）；超过 7 类时其余并入「其他」
const COLORS = ['#2a78d6', '#e08a2e', '#3aa675', '#8b5cf6', '#d9534f', '#0e9aa7', '#a05eb5']
const OTHER_COLOR = '#9aa1a9'

const normalized = computed(() =>
  (props.items || [])
    .map((item) => ({ name: item.name ?? '未分类', value: Number(item.value) || 0 }))
    .filter((item) => item.value > 0)
)

const total = computed(() => normalized.value.reduce((sum, item) => sum + item.value, 0))

const hasData = computed(() => total.value > 0)

const folded = computed(() => {
  const list = normalized.value
  if (list.length <= MAX_SLICES + 1) {
    return list
  }
  const head = list.slice(0, MAX_SLICES)
  const rest = list.slice(MAX_SLICES)
  head.push({
    name: `其他（${rest.length} 项）`,
    value: rest.reduce((sum, item) => sum + item.value, 0),
    other: true
  })
  return head
})

const legend = computed(() =>
  folded.value.map((item, index) => ({
    ...item,
    color: item.other ? OTHER_COLOR : COLORS[index % COLORS.length],
    share: total.value > 0 ? Math.round((item.value * 1000) / total.value) / 10 : 0
  }))
)

const slices = computed(() => {
  let cumulative = 0
  return legend.value.map((item) => {
    const length = (item.value / total.value) * CIRCUMFERENCE
    const slice = {
      ...item,
      len: Math.max(length - 2, 0),
      offset: cumulative
    }
    cumulative += length
    return slice
  })
})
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
.donut-body {
  display: flex;
  align-items: center;
  gap: 20px;
  flex-wrap: wrap;
}
.donut-svg {
  width: 200px;
  height: 200px;
  flex: none;
}
.legend {
  flex: 1;
  min-width: 160px;
  margin: 0;
  padding: 0;
  list-style: none;
  font-size: 12px;
}
.legend li {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 3px 0;
  color: var(--el-text-color-regular);
}
.swatch {
  display: inline-block;
  width: 10px;
  height: 10px;
  border-radius: 2px;
  flex: none;
}
.legend-name {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.legend-value {
  font-variant-numeric: tabular-nums;
}
.legend-share {
  width: 52px;
  text-align: right;
  color: var(--el-text-color-secondary);
  font-variant-numeric: tabular-nums;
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
