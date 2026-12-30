<template>
  <div class="login-page">
    <div class="login-card">
      <div class="brand">
        <h1>校园失物招领平台</h1>
        <p class="muted">基于物品特征匹配 · 让每一件失物都能找到主人</p>
      </div>

      <el-tabs v-model="tab">
        <el-tab-pane label="登录" name="login">
          <el-form ref="loginRef" :model="loginForm" :rules="loginRules" label-position="top">
            <el-form-item label="用户名" prop="username">
              <el-input v-model="loginForm.username" placeholder="请输入用户名" size="large" />
            </el-form-item>
            <el-form-item label="密码" prop="password">
              <el-input v-model="loginForm.password" type="password" show-password placeholder="请输入密码"
                        size="large" @keyup.enter="doLogin" />
            </el-form-item>
            <el-button type="primary" size="large" style="width: 100%" :loading="loading" @click="doLogin">
              登录
            </el-button>
          </el-form>

          <div class="demo-accounts">
            <div class="muted">演示账号（点击自动填充）：</div>
            <el-space wrap>
              <el-tag class="account" @click="fill('admin', 'admin123')">管理员 admin / admin123</el-tag>
              <el-tag class="account" type="success" @click="fill('wuzongyu', '123456')">吴宗宇 / 123456</el-tag>
              <el-tag class="account" type="success" @click="fill('wenwenjie', '123456')">王文杰 / 123456</el-tag>
            </el-space>
          </div>
        </el-tab-pane>

        <el-tab-pane label="注册" name="register">
          <el-form ref="registerRef" :model="registerForm" :rules="registerRules" label-position="top">
            <el-form-item label="用户名" prop="username">
              <el-input v-model="registerForm.username" placeholder="4-20 位字母、数字或下划线" />
            </el-form-item>
            <el-form-item label="真实姓名" prop="realName">
              <el-input v-model="registerForm.realName" placeholder="请填写真实姓名" />
            </el-form-item>
            <el-form-item label="手机号" prop="phone">
              <el-input v-model="registerForm.phone" placeholder="选填，用于物品交接联系" />
            </el-form-item>
            <el-form-item label="密码" prop="password">
              <el-input v-model="registerForm.password" type="password" show-password placeholder="6-32 位" />
            </el-form-item>
            <el-form-item label="确认密码" prop="confirmPassword">
              <el-input v-model="registerForm.confirmPassword" type="password" show-password
                        placeholder="请再次输入密码" />
            </el-form-item>
            <el-button type="primary" size="large" style="width: 100%" :loading="loading" @click="doRegister">
              注册
            </el-button>
          </el-form>
        </el-tab-pane>
      </el-tabs>

      <div class="back">
        <el-button link type="primary" @click="router.push('/')">先随便看看 →</el-button>
      </div>
    </div>
  </div>
</template>

<script setup>
import { reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { authApi } from '@/api'
import { useUserStore } from '@/store/user'

const router = useRouter()
const route = useRoute()
const userStore = useUserStore()

const tab = ref('login')
const loading = ref(false)

const loginRef = ref()
const registerRef = ref()

const loginForm = reactive({ username: '', password: '' })
const registerForm = reactive({
  username: '',
  realName: '',
  phone: '',
  password: '',
  confirmPassword: ''
})

const loginRules = {
  username: [{ required: true, message: '请输入用户名', trigger: 'blur' }],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }]
}

const registerRules = {
  username: [
    { required: true, message: '请输入用户名', trigger: 'blur' },
    { min: 4, max: 20, message: '用户名长度需为 4-20 位', trigger: 'blur' },
    { pattern: /^[a-zA-Z0-9_]+$/, message: '只能包含字母、数字和下划线', trigger: 'blur' }
  ],
  realName: [{ required: true, message: '请输入真实姓名', trigger: 'blur' }],
  phone: [{ pattern: /^$|^1[3-9]\d{9}$/, message: '手机号格式不正确', trigger: 'blur' }],
  password: [
    { required: true, message: '请输入密码', trigger: 'blur' },
    { min: 6, max: 32, message: '密码长度需为 6-32 位', trigger: 'blur' }
  ],
  confirmPassword: [{ required: true, message: '请再次输入密码', trigger: 'blur' }]
}

function fill(username, password) {
  loginForm.username = username
  loginForm.password = password
}

async function doLogin() {
  await loginRef.value.validate()
  loading.value = true
  try {
    await userStore.login({ ...loginForm })
    ElMessage.success('登录成功')
    const redirect = route.query.redirect || '/'
    router.push(redirect)
  } finally {
    loading.value = false
  }
}

async function doRegister() {
  await registerRef.value.validate()
  if (registerForm.password !== registerForm.confirmPassword) {
    ElMessage.error('两次输入的密码不一致')
    return
  }
  loading.value = true
  try {
    await authApi.register({ ...registerForm })
    ElMessage.success('注册成功，请登录')
    loginForm.username = registerForm.username
    loginForm.password = ''
    tab.value = 'login'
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
  /* 背景由全局校园背景统一提供，这里只叠一层柔光，让登录卡更突出 */
  background:
    radial-gradient(circle at 50% 42%,
      rgba(255, 255, 255, 0.3) 0%,
      rgba(255, 255, 255, 0.08) 55%,
      rgba(222, 233, 244, 0.38) 100%);
  padding: 24px;
}

.login-card {
  width: 100%;
  max-width: 440px;
  background: rgba(255, 255, 255, 0.86);
  -webkit-backdrop-filter: blur(20px) saturate(1.2);
  backdrop-filter: blur(20px) saturate(1.2);
  border: 1px solid rgba(255, 255, 255, 0.75);
  border-radius: 16px;
  padding: 28px 30px 20px;
  box-shadow: 0 20px 50px rgba(12, 32, 60, 0.18);
}

.brand h1 {
  font-size: 22px;
  margin: 0 0 6px;
  color: #1f2d3d;
}

.brand {
  text-align: center;
  margin-bottom: 12px;
}

.demo-accounts {
  margin-top: 14px;
  border-top: 1px dashed #e8ebf0;
  padding-top: 12px;
}

.account {
  cursor: pointer;
}

.back {
  text-align: center;
  margin-top: 8px;
}
</style>
