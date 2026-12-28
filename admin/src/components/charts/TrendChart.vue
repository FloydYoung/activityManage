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

    <div v-else-if="!showTable" class="trend-wrap">
      <svg
        class="trend-svg"
        :viewBox="`0 0 ${WIDTH} ${HEIGHT}`"
        role="img"
        :aria-label="title"
      >
        <!-- 网格线：细实线，仅作参考 -->
        <g>
          <line
            v-for="tick in yTicks"
            :key="`grid-${tick}`"
            :x1="PAD.left"
            :x2="WIDTH - PAD.right"
            :y1="yOf(tick)"
            :y2="yOf(tick)"
            stroke="#e1e0d9"
            stroke-width="1"
          />
          <text
            v-for="tick in yTicks"
            :key="`tick-${tick}`"
            :x="PAD.left - 8"
            :y="yOf(tick) + 4"
            text-anchor="end"
            font-size="11"
            fill="#898781"
          >
            {{ tick }}
          </text>
        </g>

        <!-- 面积 + 折线 -->
        <path :d="areaPath" fill="#2a78d6" fill-opacity="0.1" />
        <path
          :d="linePath"
          fill="none"
          stroke="#2a78d6"
          stroke-width="2"
          stroke-linejoin="round"
          stroke-linecap="round"
        />

        <!-- 数据点：可见点 + 扩大后的透明命中区 -->
        <g v-for="(point, index) in points" :key="`point-${point.label}-${index}`">
          <circle
            :cx="point.x"
            :cy="point.y"
            r="3.5"
            fill="#2a78d6"
            stroke="#ffffff"
            stroke-width="2"
          />
          <circle :cx="point.x" :cy="point.y" r="12" fill="transparent">
            <title>{{ point.label }}：{{ point.value }} {{ unit }}</title>
          </circle>
        </g>

        <!-- 仅标注最后一个点，避免每个点都堆数字 -->
        <text
          v-if="lastPoint"
          :x="lastPoint.x"
          :y="lastPoint.y - 12"
          text-anchor="end"
          font-size="12"
          fill="#0b0b0b"
        >
          {{ lastPoint.value }}
        </text>

        <!-- X 轴 -->
        <line
          :x1="PAD.left"
          :x2="WIDTH - PAD.right"
          :y1="BASE_Y"
          :y2="BASE_Y"
          stroke="#c3c2b7"
          stroke-width="1"
        />
        <text
          v-for="(point, index) in points"
          :key="`x-${point.label}-${index}`"
          :x="point.x"
          :y="BASE_Y + 18"
          text-anchor="middle"
          font-size="11"
          fill="#898781"
        >
          {{ point.label }}
        </text>
      </svg>
    </div>

    <table v-else class="viz-table">
      <caption class="sr-only">{{ title }}数据表</caption>
      <thead>
        <tr>
          <th scope="col">月份</th>
          <th scope="col" class="num">{{ unit || '数量' }}</th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="item in items" :key="item.label">
          <td>{{ item.label }}</td>
          <td class="num">{{ item.value.toLocaleString('zh-CN') }}</td>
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
  items: { type: Array, default: () => [] },
  unit: { type: String, default: '' },
  emptyText: { type: String, default: '所选时间范围内暂无数据' }
})

const showTable = ref(false)

const WIDTH = 620
const HEIGHT = 220
const PAD = { left: 44, right: 24, top: 18, bottom: 30 }
const BASE_Y = HEIGHT - PAD.bottom

const normalized = computed(() =>
  (props.items || []).map((item) => ({
    label: item.label ?? item.month ?? '',
    value: Number(item.value) || 0
  }))
)

const hasData = computed(() => normalized.value.some((item) => item.value > 0))

const yMax = computed(() => {
  const max = normalized.value.reduce((m, item) => Math.max(m, item.value), 0)
  return niceMax(max)
})

const yTicks = computed(() => {
  const max = yMax.value
  return [0, Math.round(max / 2), max].filter((tick, index, arr) => arr.indexOf(tick) === index)
})

const points = computed(() => {
  const list = normalized.value
  const plotWidth = WIDTH - PAD.left - PAD.right
  const plotHeight = HEIGHT - PAD.top - PAD.bottom
  return list.map((item, index) => ({
    ...item,
    x: list.length <= 1
      ? PAD.left + plotWidth / 2
      : PAD.left + (plotWidth * index) / (list.length - 1),
    y: PAD.top + plotHeight - (item.value / yMax.value) * plotHeight
  }))
})

const linePath = computed(() => {
  if (!points.value.length) return ''
  return points.value
    .map((point, index) => `${index === 0 ? 'M' : 'L'}${point.x},${point.y}`)
    .join(' ')
})

const areaPath = computed(() => {
  if (!points.value.length) return ''
  const first = points.value[0]
  const last = points.value[points.value.length - 1]
  return `${linePath.value} L${last.x},${BASE_Y} L${first.x},${BASE_Y} Z`
})

const lastPoint = computed(() => points.value[points.value.length - 1] || null)

function yOf(value) {
  const plotHeight = HEIGHT - PAD.top - PAD.bottom
  return PAD.top + plotHeight - (value / yMax.value) * plotHeight
}

/** 取整到易读刻度（1/2/5/10 × 10^n） */
function niceMax(value) {
  if (value <= 0) return 1
  const pow = Math.pow(10, Math.floor(Math.log10(value)))
  const normalizedValue = value / pow
  let step
  if (normalizedValue <= 1) step = 1
  else if (normalizedValue <= 2) step = 2
  else if (normalizedValue <= 5) step = 5
  else step = 10
  return step * pow
}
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
.trend-svg {
  display: block;
  width: 100%;
  height: auto;
  overflow: visible;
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
