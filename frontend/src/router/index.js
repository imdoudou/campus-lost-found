import { createRouter, createWebHashHistory } from 'vue-router'
import { ElMessage } from 'element-plus'

const routes = [
  {
    path: '/login',
    name: 'login',
    component: () => import('@/views/Login.vue'),
    meta: { title: '登录 / 注册' }
  },
  {
    path: '/',
    component: () => import('@/views/Layout.vue'),
    children: [
      { path: '', name: 'home', component: () => import('@/views/Home.vue'), meta: { title: '首页' } },
      { path: 'post/:id', name: 'postDetail', component: () => import('@/views/PostDetail.vue'), meta: { title: '信息详情' } },
      {
        path: 'publish',
        name: 'publish',
        component: () => import('@/views/Publish.vue'),
        meta: { title: '发布信息', requiresAuth: true }
      },
      {
        path: 'publish/:id',
        name: 'publishEdit',
        component: () => import('@/views/Publish.vue'),
        meta: { title: '修改信息', requiresAuth: true }
      },
      {
        path: 'center',
        name: 'center',
        component: () => import('@/views/Center.vue'),
        meta: { title: '个人中心', requiresAuth: true }
      },
      {
        path: 'admin',
        component: () => import('@/views/admin/AdminLayout.vue'),
        meta: { requiresAuth: true, requiresAdmin: true },
        children: [
          { path: '', redirect: '/admin/audit' },
          { path: 'audit', name: 'adminAudit', component: () => import('@/views/admin/Audit.vue'), meta: { title: '信息审核' } },
          { path: 'claims', name: 'adminClaims', component: () => import('@/views/admin/Claims.vue'), meta: { title: '认领管理' } },
          { path: 'users', name: 'adminUsers', component: () => import('@/views/admin/Users.vue'), meta: { title: '用户管理' } },
          { path: 'base', name: 'adminBase', component: () => import('@/views/admin/BaseData.vue'), meta: { title: '分类与标签' } },
          { path: 'announcements', name: 'adminAnnouncements', component: () => import('@/views/admin/Announcements.vue'), meta: { title: '公告维护' } },
          { path: 'stats', name: 'adminStats', component: () => import('@/views/admin/Stats.vue'), meta: { title: '数据统计' } },
          { path: 'evaluation', name: 'adminEvaluation', component: () => import('@/views/admin/Evaluation.vue'), meta: { title: '匹配效果评估' } },
          { path: 'logs', name: 'adminLogs', component: () => import('@/views/admin/Logs.vue'), meta: { title: '操作日志' } }
        ]
      }
    ]
  },
  { path: '/:pathMatch(.*)*', redirect: '/' }
]

const router = createRouter({
  history: createWebHashHistory(),
  routes,
  scrollBehavior: () => ({ top: 0 })
})

router.beforeEach((to) => {
  const token = localStorage.getItem('token')
  const user = JSON.parse(localStorage.getItem('user') || 'null')

  if (to.meta.requiresAuth && !token) {
    ElMessage.warning('请先登录后再操作')
    return { name: 'login', query: { redirect: to.fullPath } }
  }
  if (to.meta.requiresAdmin && user?.role !== 'ADMIN') {
    ElMessage.error('该页面仅管理员可访问')
    return { name: 'home' }
  }
  return true
})

router.afterEach((to) => {
  document.title = to.meta.title ? `${to.meta.title} - 校园失物招领平台` : '校园失物招领平台'
})

export default router
