<template>
  <div class="forbidden-page">
    <el-card class="forbidden-card">
      <div class="code">403</div>
      <h2>没有访问权限</h2>
      <p v-if="student">学生请使用微信小程序。</p>
      <p v-else>当前工作空间无法访问此页面。请返回工作台切换身份，或检查组织授权是否已到期。</p>
      <el-button v-if="student" @click="leave">退出登录</el-button>
      <div v-else class="actions">
        <el-button type="primary" @click="router.replace('/dashboard')">返回工作台</el-button>
        <el-button @click="router.replace('/workspace')">查看工作组织</el-button>
      </div>
    </el-card>
  </div>
</template>

<script setup>
import { useRouter } from 'vue-router'

import { useUserStore } from '@/stores/user'
const store = useUserStore()
const student = store.roles.includes('STUDENT')
const router = useRouter()
async function leave() {
  await store.logout()
  router.replace('/login')
}
</script>

<style scoped>
.forbidden-page {
  min-height: calc(100vh - 140px);
  display: flex;
  align-items: center;
  justify-content: center;
}
.forbidden-card {
  width: 420px;
  max-width: 100%;
  text-align: center;
  padding: 18px 10px;
}
.code {
  font-size: 54px;
  line-height: 1;
  font-weight: 700;
  color: var(--brand-700);
  letter-spacing: 2px;
}
h2 {
  margin: 18px 0 8px;
  font-size: 20px;
  color: var(--app-text);
}
p {
  margin: 0 auto 22px;
  max-width: 320px;
  color: var(--app-text-secondary);
  font-size: 13px;
  line-height: 1.7;
}
.actions {
  display: flex;
  justify-content: center;
  gap: 10px;
}
</style>
