<template>
  <el-card>
    <template #header>欢迎</template>
    <p>欢迎使用信工学院活动综合管理系统，{{ userStore.realName || userStore.userInfo?.username }}。</p>
    <p>当前角色：{{ userStore.roles.join(' / ') || '无' }}</p>
  </el-card>
</template>

<script setup>
import { useUserStore } from '@/stores/user'
const userStore = useUserStore()
</script>
