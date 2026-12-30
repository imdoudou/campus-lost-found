<template>
  <div class="layout">
    <el-header class="header">
      <div class="header-inner">
        <div class="logo" @click="router.push('/')">
          <el-icon class="logo-icon"><Search /></el-icon>
          <div>
            <div class="logo-title">校园失物招领平台</div>
            <div class="logo-sub">基于物品特征匹配</div>
          </div>
        </div>

        <el-menu :default-active="activeMenu" mode="horizontal" class="nav" :ellipsis="false"
                 @select="onSelect">
          <el-menu-item index="/">首页</el-menu-item>
          <el-menu-item index="/publish">发布信息</el-menu-item>
          <el-menu-item v-if="userStore.isLogin" index="/center">个人中心</el-menu-item>
          <el-menu-item v-if="userStore.isAdmin" index="/admin">后台管理</el-menu-item>
        </el-menu>

        <div class="right">
          <template v-if="userStore.isLogin">
            <el-badge :value="userStore.unreadCount" :hidden="!userStore.unreadCount" class="badge">
              <el-button link @click="goCenter('notification')">
                <el-icon :size="18"><Bell /></el-icon>
              </el-button>
            </el-badge>
            <el-dropdown @command="onCommand">
              <span class="user">
                <el-avatar :size="28" class="avatar">{{ userStore.displayName.charAt(0) }}</el-avatar>
                <span class="name">{{ userStore.displayName }}</span>
                <el-tag v-if="userStore.isAdmin" size="small" type="danger" effect="plain">管理员</el-tag>
                <el-icon><ArrowDown /></el-icon>
              </span>
              <template #dropdown>
                <el-dropdown-menu>
                  <el-dropdown-item command="profile">个人资料</el-dropdown-item>
                  <el-dropdown-item command="myPosts">我的发布</el-dropdown-item>
                  <el-dropdown-item command="myClaims">我的认领</el-dropdown-item>
                  <el-dropdown-item command="logout" divided>退出登录</el-dropdown-item>
                </el-dropdown-menu>
              </template>
            </el-dropdown>
          </template>
          <template v-else>
            <el-button type="primary" @click="router.push('/login')">登录 / 注册</el-button>
          </template>
        </div>
      </div>
    </el-header>

    <main class="main">
      <router-view />
    </main>

    <footer class="footer">
      <div class="muted">
        《JavaWeb 程序设计》课程设计 · 基于物品特征匹配的校园失物招领平台 ·
        技术栈：Spring Boot 3 + Vue 3 + MySQL 8
      </div>
      <div class="muted">组长：吴宗宇　成员：王文杰　蔡沈奇</div>
    </footer>
  </div>
</template>

<script setup>
import { computed, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { useUserStore } from '@/store/user'

const router = useRouter()
const route = useRoute()
const userStore = useUserStore()

const activeMenu = computed(() => {
  if (route.path.startsWith('/admin')) {
    return '/admin'
  }
  if (route.path.startsWith('/post') || route.path.startsWith('/publish')) {
    return route.path.startsWith('/publish') ? '/publish' : '/'
  }
  if (route.path.startsWith('/center')) {
    return '/center'
  }
  return '/'
})

function onSelect(index) {
  router.push(index)
}

function goCenter(tab) {
  router.push({ name: 'center', query: { tab } })
}

async function onCommand(command) {
  if (command === 'logout') {
    await ElMessageBox.confirm('确定要退出登录吗？', '提示', { type: 'warning' })
    userStore.clear()
    ElMessage.success('已退出登录')
    router.push('/')
    return
  }
  if (command === 'profile') {
    goCenter('profile')
    return
  }
  goCenter(command)
}

onMounted(() => {
  if (userStore.isLogin) {
    userStore.loadProfile()
    userStore.refreshUnread()
  }
})
</script>

<style scoped>
.layout {
  min-height: 100vh;
  display: flex;
  flex-direction: column;
}

.header {
  background: rgba(255, 255, 255, 0.78);
  -webkit-backdrop-filter: blur(18px) saturate(1.2);
  backdrop-filter: blur(18px) saturate(1.2);
  border-bottom: 1px solid rgba(255, 255, 255, 0.6);
  padding: 0;
  height: 62px;
  position: sticky;
  top: 0;
  z-index: 100;
  box-shadow: 0 2px 14px rgba(28, 48, 74, 0.07);
}

.header-inner {
  max-width: 1200px;
  height: 62px;
  margin: 0 auto;
  padding: 0 16px;
  display: flex;
  align-items: center;
  gap: 24px;
}

.logo {
  display: flex;
  align-items: center;
  gap: 8px;
  cursor: pointer;
  flex: 0 0 auto;
}

.logo-icon {
  font-size: 26px;
  color: #409eff;
}

.logo-title {
  font-size: 17px;
  font-weight: 700;
  line-height: 1.15;
}

.logo-sub {
  font-size: 11px;
  color: #9aa4b2;
}

.nav {
  flex: 1;
  border-bottom: none !important;
  --el-menu-bg-color: transparent;
  --el-menu-hover-bg-color: rgba(64, 158, 255, 0.09);
}

.right {
  display: flex;
  align-items: center;
  gap: 12px;
  flex: 0 0 auto;
}

.badge {
  display: flex;
  align-items: center;
}

.user {
  display: flex;
  align-items: center;
  gap: 6px;
  cursor: pointer;
  outline: none;
}

.avatar {
  background: #409eff;
}

.name {
  font-size: 14px;
  color: #1f2d3d;
}

.main {
  flex: 1;
}

.footer {
  text-align: center;
  padding: 18px 16px 26px;
  background: rgba(255, 255, 255, 0.6);
  -webkit-backdrop-filter: blur(12px);
  backdrop-filter: blur(12px);
  border-top: 1px solid rgba(255, 255, 255, 0.55);
  line-height: 1.9;
}
</style>
