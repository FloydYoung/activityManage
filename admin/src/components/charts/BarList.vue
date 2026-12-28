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

    <div v-else-if="!showTable" class="bar-list" role="img" :aria-label="title">
      <div v-for="item in sortedItems" :key="item.key" class="bar-row">
        <div class="bar-name" :title="item.name">{{ item.name }}</div>
        <div class="bar-track">
          <div
            class="bar-fill"
            :style="{ width: barWidth(item.value) }"
            :title="`${item.name}：${formatNumber(item.value)}${unit}`"
          />
        </div>
        <div class="bar-value">{{ formatNumber(item.value) }}</div>
      </div>
    </div>

    <table v-else class="viz-table">
      <caption class="sr-only">{{ title }}数据表</caption>
      <thead>
        <tr>
          <th scope="col">名称</th>
          <th v-if="showExtra" scope="col">补充信息</th>
          <th scope="col" class="num">{{ valueLabel }}（{{ unit || '数量' }}）</th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="item in sortedItems" :key="item.key">
          <td>{{ item.name }}</td>
          <td v-if="showExtra">{{ item.extra || '—' }}</td>
          <td class="num">{{ formatNumber(item.value) }}</td>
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
  valueLabel: { type: String, default: '数量' },
  emptyText: { type: String, default: '暂无数据' },
  maxItems: { type: Number, default: 15 }
})

const showTable = ref(false)

const normalized = computed(() => {
  const list = (props.items || [])
    .map((item, index) => ({
      key: item.id ?? item.name ?? index,
      name: item.name || '未命名',
      value: Number(item.value) || 0,
      extra: item.extra || ''
    }))
    .filter((item) => item.name)
  return list.sort((a, b) => b.value - a.value).slice(0, props.maxItems)
})

const hasData = computed(() => normalized.value.some((item) => item.value > 0))
const sortedItems = computed(() => normalized.value)
const showExtra = computed(() => sortedItems.value.some((item) => item.extra))

const maxValue = computed(() =>
  normalized.value.reduce((max, item) => Math.max(max, item.value), 0)
)

function barWidth(value) {
  if (!maxValue.value) return '0%'
  return `${Math.max((value / maxValue.value) * 100, 1.5)}%`
}

function formatNumber(value) {
  return Number(value || 0).toLocaleString('zh-CN')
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
.bar-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}
.bar-row {
  display: grid;
  grid-template-columns: minmax(64px, 110px) 1fr 40px;
  align-items: center;
  gap: 10px;
}
.bar-name {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  color: var(--el-text-color-regular);
  font-size: 13px;
}
.bar-track {
  height: 12px;
  background: #f2f4f7;
  border-radius: 0 4px 4px 0;
}
.bar-fill {
  height: 100%;
  min-width: 2px;
  background: #2a78d6;
  border-radius: 0 4px 4px 0;
  transition: width 0.25s ease;
}
.bar-value {
  text-align: right;
  color: var(--el-text-color-primary);
  font-size: 13px;
  font-variant-numeric: tabular-nums;
}
.viz-empty {
  padding: 8px 0;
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
