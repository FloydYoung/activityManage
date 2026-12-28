<template>
  <div class="password-page">
    <el-card class="password-card">
      <div class="title">修改密码</div>
      <el-alert
        v-if="mustChange"
        type="warning"
        show-icon
        :closable="false"
        title="当前账号需要先修改初始密码，修改成功后才能继续使用系统。"
        class="tip"
      />
      <el-form ref="formRef" :model="form" :rules="rules" label-width="90px">
        <el-form-item label="原密码" prop="oldPassword">
          <el-input v-model="form.oldPassword" type="password" show-password placeholder="请输入原密码" />
        </el-form-item>
        <el-form-item label="新密码" prop="newPassword">
          <el-input v-model="form.newPassword" type="password" show-password placeholder="6-64位，不能与原密码相同" />
        </el-form-item>
        <el-form-item label="确认新密码" prop="confirmPassword">
          <el-input v-model="form.confirmPassword" type="password" show-password placeholder="再次输入新密码" />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :loading="submitting" @click="submit">确认修改</el-button>
          <el-button v-if="!mustChange" text @click="router.replace('/dashboard')">返回工作台</el-button>
        </el-form-item>
      </el-form>
    </el-card>
  </div>
</template>

<script setup>
import { computed, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { changePassword } from '@/api/auth'
import { useUserStore } from '@/stores/user'

const router = useRouter()
const userStore = useUserStore()
const formRef = ref()
const submitting = ref(false)
const mustChange = computed(() => !!userStore.userInfo?.mustChangePassword)
const form = reactive({ oldPassword: '', newPassword: '', confirmPassword: '' })
const rules = {
  oldPassword: [{ required: true, message: '请输入原密码', trigger: 'blur' }],
  newPassword: [
    { required: true, message: '请输入新密码', trigger: 'blur' },
    { min: 6, max: 64, message: '新密码长度需在6-64位之间', trigger: 'blur' }
  ],
  confirmPassword: [
    { required: true, message: '请再次输入新密码', trigger: 'blur' },
    {
      validator: (_rule, value, callback) => {
        if (value !== form.newPassword) callback(new Error('两次输入的新密码不一致'))
        else callback()
      },
      trigger: 'blur'
    }
  ]
}

async function submit() {
  try {
    await formRef.value.validate()
  } catch (e) {
    return
  }
  submitting.value = true
  try {
    const data = await changePassword({
      oldPassword: form.oldPassword,
      newPassword: form.newPassword
    })
    localStorage.setItem('token', data.token)
    userStore.token = data.token
    await userStore.fetchInfo()
    ElMessage.success('密码修改成功')
    router.replace('/')
  } catch (e) {
    // 错误提示由请求拦截器统一处理
  } finally {
    submitting.value = false
  }
}
</script>

<style scoped>
.password-page {
  min-height: 100vh;
  display: flex;
  align-items: center;
  justify-content: center;
  background: #f1f4f7;
  background-image: radial-gradient(circle at 18% 12%, rgba(77, 106, 131, 0.06), transparent 38%),
    radial-gradient(circle at 82% 88%, rgba(77, 106, 131, 0.05), transparent 34%);
  padding: 20px;
  box-sizing: border-box;
}
.password-card {
  width: 460px;
  border-radius: 16px;
  box-shadow: 0 18px 50px rgba(24, 52, 39, 0.1);
}
.title {
  text-align: center;
  font-size: 20px;
  font-weight: 650;
  color: var(--app-text);
  margin-bottom: 22px;
}
.tip {
  margin-bottom: 18px;
}
</style>
