<template>
  <div class="login-page">
    <el-card class="login-card">
      <img class="brand-mark" src="/assets/branding/campus-activities.svg" alt="高校学生活动管理系统标识" />
      <div class="title">高校学生活动管理系统</div>
      <div class="subtitle">校园活动 · 学生参与 · 组织协作</div>
      <el-form ref="formRef" :model="form" :rules="rules" @keyup.enter="submit">
        <el-form-item prop="username">
          <el-input v-model="form.username" placeholder="用户名" :prefix-icon="User" />
        </el-form-item>
        <el-form-item prop="password">
          <el-input v-model="form.password" type="password" placeholder="密码" show-password :prefix-icon="Lock" />
        </el-form-item>
        <el-button type="primary" class="submit" :loading="loading" @click="submit">登录</el-button>
      </el-form>
    </el-card>
  </div>
</template>

<script setup>
import { ref, reactive } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import { User, Lock } from '@element-plus/icons-vue'
import { useUserStore } from '@/stores/user'

const router = useRouter()
const route = useRoute()
const userStore = useUserStore()

const formRef = ref()
const loading = ref(false)
const form = reactive({ username: '', password: '' })
const rules = {
  username: [{ required: true, message: '请输入用户名', trigger: 'blur' }],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }]
}

async function submit() {
  try {
    await formRef.value.validate()
  } catch (e) {
    return
  }
  loading.value = true
  try {
    await userStore.login(form.username, form.password)
    ElMessage.success('登录成功')
    if (userStore.userInfo?.mustChangePassword) {
      router.push('/password')
      return
    }
    router.push(route.query.redirect || '/')
  } catch (e) {
    // 错误提示已由响应拦截器统一处理
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.login-page {
  min-height: 100vh;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 24px;
  background: #f1f4f7;
  background-image: radial-gradient(circle at 18% 12%, rgba(77, 106, 131, 0.06), transparent 38%),
    radial-gradient(circle at 82% 88%, rgba(77, 106, 131, 0.05), transparent 34%);
}
.login-card {
  width: 400px;
  padding: 32px 28px 28px;
  border-radius: 16px;
  box-shadow: 0 18px 50px rgba(24, 52, 39, 0.1);
}
.brand-mark {
  width: 56px;
  height: 56px;
  margin: 0 auto 14px;
  border-radius: 12px;
  display: block;
}
.title {
  text-align: center;
  font-size: 20px;
  font-weight: 650;
  color: var(--app-text);
}
.subtitle {
  text-align: center;
  margin: 6px 0 26px;
  font-size: 12px;
  color: var(--app-text-muted);
  letter-spacing: 0.4px;
}
.submit {
  width: 100%;
}
</style>
