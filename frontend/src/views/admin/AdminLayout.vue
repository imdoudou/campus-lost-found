<template>
  <el-container class="admin">
    <el-aside width="200px" class="aside">
      <div class="aside-title">
        <el-icon><Setting /></el-icon> 后台管理
      </div>
      <el-menu :default-active="active" router class="menu">
        <el-menu-item index="/admin/audit">
          <el-icon><DocumentChecked /></el-icon>
          <span>信息审核</span>
          <el-badge v-if="todo.pendingPosts" :value="todo.pendingPosts" :max="99" class="menu-badge" />
        </el-menu-item>
        <el-menu-item index="/admin/claims">
          <el-icon><CircleCheck /></el-icon>
          <span>认领管理</span>
          <el-badge v-if="todo.pendingClaims" :value="todo.pendingClaims" :max="99" class="menu-badge" />
        </el-menu-item>
        <el-menu-item index="/admin/users">
          <el-icon><User /></el-icon><span>用户管理</span>
        </el-menu-item>
        <el-menu-item index="/admin/base">
          <el-icon><Collection /></el-icon><span>分类与标签</span>
        </el-menu-item>
        <el-menu-item index="/admin/announcements">
          <el-icon><Bell /></el-icon><span>公告维护</span>
        </el-menu-item>
        <el-menu-item index="/admin/stats">
          <el-icon><TrendCharts /></el-icon><span>数据统计</span>
        </el-menu-item>
        <el-menu-item index="/admin/evaluation">
          <el-icon><DataAnalysis /></el-icon><span>匹配效果评估</span>
        </el-menu-item>
        <el-menu-item index="/admin/logs">
          <el-icon><Tickets /></el-icon><span>操作日志</span>
        </el-menu-item>
      </el-menu>

      <div class="aside-tip muted">
        <el-icon><BellFilled /></el-icon>
        <span>有新的寻物 / 招领提交时，这里会自动出现红点提醒。</span>
      </div>
    </el-aside>

    <el-main class="main">
      <router-view />
    </el-main>
  </el-container>
</template>

<script setup>
import { computed, onMounted, onUnmounted, reactive, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElNotification } from 'element-plus'
import { adminApi } from '@/api'
import { useUserStore } from '@/store/user'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()

const active = computed(() => route.path)

/** 待办数量：待审核信息 + 待处理认领 */
const todo = reactive({ pendingPosts: 0, pendingClaims: 0 })

let timer = null
let firstLoaded = false

async function loadTodo(notify) {
  if (!userStore.isAdmin) {
    return
  }
  try {
    const data = await adminApi.todoCount()
    const prevPosts = todo.pendingPosts
    todo.pendingPosts = Number(data.pendingPosts) || 0
    todo.pendingClaims = Number(data.pendingClaims) || 0

    // 首轮不弹窗，避免一进后台就打扰；之后只要数量增加就提醒
    if (notify && firstLoaded && todo.pendingPosts > prevPosts) {
      ElNotification({
        title: '有新的信息待审核',
        message: `当前共有 ${todo.pendingPosts} 条寻物 / 招领信息等待审核，点击立即处理`,
        type: 'warning',
        duration: 8000,
        onClick: () => router.push('/admin/audit')
      })
    }
    firstLoaded = true
  } catch (e) {
    // 提醒接口失败不影响后台正常使用，静默处理
  }
}

onMounted(() => {
  loadTodo(false)
  // 每 30 秒轮询一次，兼顾提醒及时性与接口压力
  timer = setInterval(() => loadTodo(true), 30000)
})

onUnmounted(() => {
  if (timer) {
    clearInterval(timer)
    timer = null
  }
})

// 审核完返回列表时立即刷新，红点不必等下一次轮询
watch(() => route.path, () => loadTodo(false))
</script>

<style scoped>
.admin {
  max-width: 1200px;
  margin: 0 auto;
  padding: 20px 16px 48px;
  align-items: flex-start;
}

.aside {
  background: rgba(255, 255, 255, 0.82);
  -webkit-backdrop-filter: blur(14px) saturate(1.15);
  backdrop-filter: blur(14px) saturate(1.15);
  border: 1px solid rgba(255, 255, 255, 0.7);
  border-radius: 12px;
  box-shadow: 0 8px 26px rgba(28, 48, 74, 0.1);
  overflow: hidden;
  margin-right: 18px;
}

.aside-title {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 16px 18px;
  font-weight: 700;
  border-bottom: 1px solid rgba(255, 255, 255, 0.9);
  color: #1f2d3d;
}

.menu {
  border-right: none;
  background: transparent;
  --el-menu-bg-color: transparent;
  --el-menu-hover-bg-color: rgba(64, 158, 255, 0.09);
}

.menu :deep(.el-menu-item) {
  display: flex;
  align-items: center;
}

.menu-badge {
  margin-left: auto;
  line-height: 1;
}

.menu-badge :deep(.el-badge__content) {
  transform: translateX(-4px);
}

.aside-tip {
  display: flex;
  gap: 6px;
  align-items: flex-start;
  padding: 12px 16px 16px;
  font-size: 12px;
  line-height: 1.6;
  border-top: 1px solid #f2f4f8;
}

.main {
  padding: 0;
  flex: 1;
  min-width: 0;
}
</style>
