<template>
  <div class="page-header">
    <div class="page-header-main">
      <div class="page-title-row">
        <el-button
          v-if="back"
          class="page-back"
          text
          :icon="ArrowLeft"
          aria-label="返回"
          @click="$emit('back')"
        />
        <h1 class="page-title">{{ title }}</h1>
        <slot />
      </div>
      <p v-if="description" class="page-description">{{ description }}</p>
    </div>
    <div v-if="$slots.actions" class="page-header-actions">
      <slot name="actions" />
    </div>
  </div>
</template>

<script setup>
import { ArrowLeft } from '@element-plus/icons-vue'

defineProps({
  title: { type: String, required: true },
  description: { type: String, default: '' },
  back: { type: Boolean, default: false }
})

defineEmits(['back'])
</script>

<style scoped>
.page-back {
  margin-left: -6px;
  font-size: 18px;
  color: var(--app-text-secondary, #64746c);
}
</style>
