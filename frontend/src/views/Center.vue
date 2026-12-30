<template>
  <div class="page">
    <div class="section-title">
      <el-icon><UserFilled /></el-icon> 个人中心
    </div>

    <el-card class="card user-card" shadow="never">
      <div class="user-head">
        <el-avatar :size="56" class="avatar">{{ userStore.displayName.charAt(0) }}</el-avatar>
        <div class="user-info">
          <div class="user-name">
            {{ userStore.displayName }}
            <el-tag v-if="userStore.isAdmin" size="small" type="danger" effect="plain">管理员</el-tag>
            <el-tag v-else size="small" type="primary" effect="plain">普通用户</el-tag>
          </div>
          <div class="muted">
            用户名：{{ userStore.user?.username }}　·　手机号：{{ userStore.user?.phone || '未填写' }}　·　
            注册时间：{{ formatTime(userStore.user?.createTime) }}
          </div>
        </div>
        <el-button type="primary" plain @click="router.push('/publish')">
          <el-icon><Plus /></el-icon> 发布新信息
        </el-button>
      </div>
    </el-card>

    <el-card class="card" shadow="never">
      <el-tabs v-model="activeTab" @tab-change="onTabChange">
        <!-- 我的发布 -->
        <el-tab-pane label="我的发布" name="myPosts">
          <el-table :data="myPosts" v-loading="loading.posts" size="default">
            <el-table-column label="类型" width="96">
              <template #default="{ row }">
                <el-tag size="small" :class="row.postType === 'LOST' ? 'type-lost' : 'type-found'" effect="plain">
                  {{ row.postType === 'LOST' ? '寻物' : '招领' }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="title" label="物品名称" min-width="160" show-overflow-tooltip />
            <el-table-column label="标签" min-width="170">
              <template #default="{ row }">
                <span v-for="t in row.tags" :key="t.id" class="tag-plain">{{ t.name }}</span>
              </template>
            </el-table-column>
            <el-table-column prop="place" label="地点" width="140" show-overflow-tooltip />
            <el-table-column label="状态" width="170">
              <template #default="{ row }">
                <el-tag size="small" :type="postStatusType(row.status)">{{ postStatusText(row.status) }}</el-tag>
                <el-tag v-if="row.claimStatus === 'PENDING'" size="small" type="warning" effect="plain">认领审核中</el-tag>
                <el-tag v-if="row.claimStatus === 'CLAIMED'" size="small" type="success" effect="plain">待交接</el-tag>
                <el-tag v-if="row.claimStatus === 'FINISHED'" size="small" type="info" effect="plain">已归还</el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="viewCount" label="浏览" width="80" />
            <el-table-column label="操作" width="230" fixed="right">
              <template #default="{ row }">
                <el-button link type="primary" @click="router.push({ name: 'postDetail', params: { id: row.id } })">
                  详情
                </el-button>
                <el-button v-if="canEdit(row)" link type="primary"
                           @click="router.push({ name: 'publishEdit', params: { id: row.id } })">修改</el-button>
                <el-button v-if="canWithdraw(row)" link type="warning" @click="withdraw(row)">撤回</el-button>
                <el-button v-if="canDelete(row)" link type="danger" @click="removePost(row)">删除</el-button>
              </template>
            </el-table-column>
          </el-table>
          <el-pagination v-if="postsTotal > 0" class="pager" background layout="prev, pager, next, total"
                         :total="postsTotal" :current-page="postsPage" :page-size="10"
                         @current-change="(p) => { postsPage = p; loadMyPosts() }" />
        </el-tab-pane>

        <!-- 我的认领申请 -->
        <el-tab-pane label="我的认领申请" name="myClaims">
          <el-table :data="myClaims" v-loading="loading.claims">
            <el-table-column prop="postTitle" label="招领记录" min-width="180" show-overflow-tooltip />
            <el-table-column prop="verifyDesc" label="核验描述" min-width="240" show-overflow-tooltip />
            <el-table-column label="状态" width="100">
              <template #default="{ row }">
                <el-tag size="small" :type="claimStatusType(row.status)">{{ claimStatusText(row.status) }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="auditOpinion" label="审核意见" min-width="180" show-overflow-tooltip />
            <el-table-column prop="createTime" label="申请时间" width="160" />
            <el-table-column label="操作" width="150" fixed="right">
              <template #default="{ row }">
                <el-button link type="primary"
                           @click="router.push({ name: 'postDetail', params: { id: row.postId } })">查看记录</el-button>
                <el-button v-if="row.status === 'PENDING'" link type="warning" @click="cancelClaim(row)">撤销</el-button>
              </template>
            </el-table-column>
          </el-table>
          <el-pagination v-if="claimsTotal > 0" class="pager" background layout="prev, pager, next, total"
                         :total="claimsTotal" :current-page="claimsPage" :page-size="10"
                         @current-change="(p) => { claimsPage = p; loadMyClaims() }" />
        </el-tab-pane>

        <!-- 我提供的线索 -->
        <el-tab-pane label="我提供的线索" name="myClues">
          <el-empty v-if="!myClues.length" description="你还没有提供过线索" />
          <el-table v-else :data="myClues" v-loading="loading.clues">
            <el-table-column prop="postTitle" label="关联失物记录" min-width="180" show-overflow-tooltip />
            <el-table-column prop="content" label="线索内容" min-width="300" show-overflow-tooltip />
            <el-table-column prop="createTime" label="提交时间" width="160" />
            <el-table-column label="操作" width="90">
              <template #default="{ row }">
                <el-button link type="primary"
                           @click="router.push({ name: 'postDetail', params: { id: row.postId } })">查看</el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>

        <!-- 我的通知 -->
        <el-tab-pane name="notification">
          <template #label>
            <el-badge :value="userStore.unreadCount" :hidden="!userStore.unreadCount" type="danger">我的通知</el-badge>
          </template>
          <div class="flex-between" style="margin-bottom: 12px">
            <el-radio-group v-model="notifyFilter" @change="loadNotifications">
              <el-radio-button :value="''">全部</el-radio-button>
              <el-radio-button :value="0">未读</el-radio-button>
              <el-radio-button :value="1">已读</el-radio-button>
            </el-radio-group>
            <el-button @click="readAll" :disabled="!userStore.unreadCount">全部标记为已读</el-button>
          </div>
          <el-empty v-if="!notifications.length" description="暂无通知" />
          <div v-for="item in notifications" :key="item.id" class="notify" :class="{ unread: !item.isRead }">
            <div class="flex-between">
              <div class="notify-title">
                <el-tag size="small" :type="notifyTagType(item.type)" effect="plain">{{ notifyTypeText(item.type) }}</el-tag>
                <b>{{ item.title }}</b>
              </div>
              <span class="muted">{{ item.createTime }}</span>
            </div>
            <div class="notify-content">{{ item.content }}</div>
            <div class="notify-actions">
              <el-button v-if="item.bizId" link type="primary"
                         @click="router.push({ name: 'postDetail', params: { id: item.bizId } })">查看详情</el-button>
              <el-button v-if="!item.isRead" link type="success" @click="markRead(item)">标记已读</el-button>
              <el-button link type="danger" @click="removeNotify(item)">删除</el-button>
            </div>
          </div>
        </el-tab-pane>

        <!-- 个人资料 -->
        <el-tab-pane label="个人资料" name="profile">
          <el-row :gutter="24">
            <el-col :span="12">
              <div class="section-title">基本资料</div>
              <el-form ref="profileRef" :model="profileForm" :rules="profileRules" label-width="90px">
                <el-form-item label="用户名">
                  <el-input :model-value="userStore.user?.username" disabled />
                </el-form-item>
                <el-form-item label="真实姓名" prop="realName">
                  <el-input v-model="profileForm.realName" />
                </el-form-item>
                <el-form-item label="手机号" prop="phone">
                  <el-input v-model="profileForm.phone" />
                </el-form-item>
                <el-form-item label="邮箱" prop="email">
                  <el-input v-model="profileForm.email" />
                </el-form-item>
                <el-form-item>
                  <el-button type="primary" :loading="savingProfile" @click="saveProfile">保存资料</el-button>
                </el-form-item>
              </el-form>
            </el-col>
            <el-col :span="12">
              <div class="section-title">修改密码</div>
              <el-form ref="pwdRef" :model="pwdForm" :rules="pwdRules" label-width="90px">
                <el-form-item label="原密码" prop="oldPassword">
                  <el-input v-model="pwdForm.oldPassword" type="password" show-password />
                </el-form-item>
                <el-form-item label="新密码" prop="newPassword">
                  <el-input v-model="pwdForm.newPassword" type="password" show-password placeholder="6-32 位" />
                </el-form-item>
                <el-form-item label="确认密码" prop="confirmPassword">
                  <el-input v-model="pwdForm.confirmPassword" type="password" show-password />
                </el-form-item>
                <el-form-item>
                  <el-button type="primary" :loading="savingPwd" @click="savePassword">修改密码</el-button>
                </el-form-item>
              </el-form>
            </el-col>
          </el-row>
        </el-tab-pane>
      </el-tabs>
    </el-card>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { claimApi, clueApi, notificationApi, postApi, userApi } from '@/api'
import { useUserStore } from '@/store/user'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()

const activeTab = ref(route.query.tab || 'myPosts')
const loading = reactive({ posts: false, claims: false, clues: false })

const myPosts = ref([])
const postsTotal = ref(0)
const postsPage = ref(1)

const myClaims = ref([])
const claimsTotal = ref(0)
const claimsPage = ref(1)

const myClues = ref([])

const notifications = ref([])
const notifyFilter = ref('')

const profileRef = ref()
const pwdRef = ref()
const savingProfile = ref(false)
const savingPwd = ref(false)

const profileForm = reactive({ realName: '', phone: '', email: '' })
const pwdForm = reactive({ oldPassword: '', newPassword: '', confirmPassword: '' })

const profileRules = {
  realName: [{ required: true, message: '请输入真实姓名', trigger: 'blur' }],
  phone: [{ pattern: /^$|^1[3-9]\d{9}$/, message: '手机号格式不正确', trigger: 'blur' }],
  email: [{ type: 'email', message: '邮箱格式不正确', trigger: 'blur' }]
}
const pwdRules = {
  oldPassword: [{ required: true, message: '请输入原密码', trigger: 'blur' }],
  newPassword: [
    { required: true, message: '请输入新密码', trigger: 'blur' },
    { min: 6, max: 32, message: '密码长度需为 6-32 位', trigger: 'blur' }
  ],
  confirmPassword: [{ required: true, message: '请再次输入新密码', trigger: 'blur' }]
}

const isAdmin = computed(() => userStore.isAdmin)

function canEdit(row) {
  return ['PENDING', 'APPROVED', 'REJECTED'].includes(row.status) && row.claimStatus !== 'FINISHED'
}
function canWithdraw(row) {
  return ['PENDING', 'APPROVED', 'REJECTED'].includes(row.status) && row.claimStatus !== 'CLAIMED'
}
function canDelete(row) {
  return isAdmin.value || ['WITHDRAWN', 'REJECTED'].includes(row.status)
}

async function loadMyPosts() {
  loading.posts = true
  try {
    const data = await postApi.my({ page: postsPage.value, size: 10, orderBy: 'newest' })
    myPosts.value = data.records
    postsTotal.value = data.total
  } finally {
    loading.posts = false
  }
}

async function loadMyClaims() {
  loading.claims = true
  try {
    const data = await claimApi.list({ page: claimsPage.value, size: 10, applicantId: userStore.user.id })
    myClaims.value = data.records
    claimsTotal.value = data.total
  } finally {
    loading.claims = false
  }
}

async function loadMyClues() {
  loading.clues = true
  try {
    myClues.value = await clueApi.my()
  } finally {
    loading.clues = false
  }
}

async function loadNotifications() {
  const params = { page: 1, size: 30 }
  if (notifyFilter.value !== '') {
    params.isRead = notifyFilter.value
  }
  const data = await notificationApi.list(params)
  notifications.value = data.records
  await userStore.refreshUnread()
}

async function withdraw(row) {
  await ElMessageBox.confirm('撤回后该信息不再公开展示，也不再参与候选匹配。确定撤回吗？', '提示', { type: 'warning' })
  await postApi.withdraw(row.id)
  ElMessage.success('已撤回')
  loadMyPosts()
}

async function removePost(row) {
  await ElMessageBox.confirm('删除后不可恢复，确定删除这条信息吗？', '警告', { type: 'warning' })
  await postApi.remove(row.id)
  ElMessage.success('已删除')
  loadMyPosts()
}

async function cancelClaim(row) {
  await ElMessageBox.confirm('确定撤销这条认领申请吗？', '提示', { type: 'warning' })
  await claimApi.cancel(row.id)
  ElMessage.success('已撤销')
  loadMyClaims()
}

async function markRead(item) {
  await notificationApi.markRead(item.id)
  item.isRead = 1
  await userStore.refreshUnread()
}

async function readAll() {
  await notificationApi.markAllRead()
  ElMessage.success('已全部标记为已读')
  loadNotifications()
}

async function removeNotify(item) {
  await notificationApi.remove(item.id)
  loadNotifications()
}

async function saveProfile() {
  await profileRef.value.validate()
  savingProfile.value = true
  try {
    await userApi.updateProfile({ ...profileForm })
    await userStore.loadProfile()
    ElMessage.success('资料已更新')
  } finally {
    savingProfile.value = false
  }
}

async function savePassword() {
  await pwdRef.value.validate()
  if (pwdForm.newPassword !== pwdForm.confirmPassword) {
    ElMessage.error('两次输入的新密码不一致')
    return
  }
  savingPwd.value = true
  try {
    await userApi.changePassword({ ...pwdForm })
    ElMessage.success('密码修改成功，请重新登录')
    setTimeout(() => {
      userStore.clear()
      router.push('/login')
    }, 800)
  } finally {
    savingPwd.value = false
  }
}

function onTabChange(name) {
  if (name === 'myClaims') {
    loadMyClaims()
  } else if (name === 'myClues') {
    loadMyClues()
  } else if (name === 'notification') {
    loadNotifications()
  }
}

function postStatusText(status) {
  const map = { PENDING: '待审核', APPROVED: '已通过', REJECTED: '已驳回', WITHDRAWN: '已撤回', CLOSED: '已关闭' }
  return map[status] || status
}
function postStatusType(status) {
  const map = { PENDING: 'warning', APPROVED: 'success', REJECTED: 'danger', WITHDRAWN: 'info', CLOSED: 'info' }
  return map[status] || 'info'
}
function claimStatusText(status) {
  const map = { PENDING: '待审核', APPROVED: '已通过', REJECTED: '已拒绝', FINISHED: '已归还', CANCELED: '已撤销' }
  return map[status] || status
}
function claimStatusType(status) {
  const map = { PENDING: 'warning', APPROVED: 'success', REJECTED: 'danger', FINISHED: 'info', CANCELED: 'info' }
  return map[status] || 'info'
}
function notifyTypeText(type) {
  const map = { AUDIT: '审核', MATCH: '匹配', CLAIM: '认领', SYSTEM: '系统' }
  return map[type] || type
}
function notifyTagType(type) {
  const map = { AUDIT: 'warning', MATCH: 'danger', CLAIM: 'success', SYSTEM: 'primary' }
  return map[type] || 'info'
}
function formatTime(value) {
  return value ? String(value).replace('T', ' ').slice(0, 16) : '—'
}

onMounted(async () => {
  const me = await userStore.loadProfile()
  profileForm.realName = me.realName || ''
  profileForm.phone = me.phone || ''
  profileForm.email = me.email || ''
  loadMyPosts()
  await userStore.refreshUnread()
  if (activeTab.value === 'notification') {
    loadNotifications()
  } else if (activeTab.value === 'myClaims') {
    loadMyClaims()
  } else if (activeTab.value === 'myClues') {
    loadMyClues()
  }
})
</script>

<style scoped>
.user-card {
  padding: 14px 20px;
}

.user-head {
  display: flex;
  align-items: center;
  gap: 16px;
}

.avatar {
  background: #409eff;
  font-size: 22px;
}

.user-info {
  flex: 1;
}

.user-name {
  font-size: 17px;
  font-weight: 700;
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 4px;
}

.pager {
  justify-content: center;
  margin-top: 14px;
}

.notify {
  padding: 12px 14px;
  border: 1px solid #eef1f6;
  border-radius: 8px;
  margin-bottom: 10px;
  background: #fbfcfe;
}

.notify.unread {
  border-color: #f3d9a6;
  background: #fffbf2;
}

.notify-title {
  display: flex;
  align-items: center;
  gap: 8px;
}

.notify-content {
  color: #5a6472;
  font-size: 13px;
  line-height: 1.7;
  margin: 6px 0;
}

.notify-actions {
  display: flex;
  gap: 8px;
}
</style>
