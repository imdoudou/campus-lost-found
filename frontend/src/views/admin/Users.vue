<template>
  <div>
    <div class="section-title">
      <el-icon><User /></el-icon> 用户管理
    </div>

    <el-card shadow="never" class="toolbar">
      <el-space wrap>
        <el-input v-model="query.keyword" placeholder="用户名 / 姓名 / 手机号" clearable style="width: 220px"
                  @keyup.enter="reload" />
        <el-select v-model="query.role" clearable placeholder="角色" style="width: 130px" @change="reload">
          <el-option label="普通用户" value="USER" />
          <el-option label="管理员" value="ADMIN" />
        </el-select>
        <el-select v-model="query.status" clearable placeholder="账号状态" style="width: 130px" @change="reload">
          <el-option label="正常" :value="1" />
          <el-option label="禁用" :value="0" />
        </el-select>
        <el-button type="primary" @click="reload">查询</el-button>
      </el-space>
    </el-card>

    <el-card shadow="never">
      <el-table :data="list" v-loading="loading">
        <el-table-column prop="id" label="ID" width="52" />
        <el-table-column prop="username" label="用户名" width="100" />
        <el-table-column prop="realName" label="真实姓名" width="92" />
        <el-table-column prop="phone" label="手机号" width="120" />
        <el-table-column prop="email" label="邮箱" min-width="130" show-overflow-tooltip />
        <el-table-column label="角色" width="92">
          <template #default="{ row }">
            <el-tag size="small" :type="row.role === 'ADMIN' ? 'danger' : 'primary'" effect="plain">
              {{ row.role === 'ADMIN' ? '管理员' : '普通用户' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="82">
          <template #default="{ row }">
            <el-tag size="small" :type="row.status === 1 ? 'success' : 'info'">
              {{ row.status === 1 ? '正常' : '已禁用' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="236" fixed="right">
          <template #default="{ row }">
            <el-button link :type="row.status === 1 ? 'danger' : 'success'"
                       :disabled="row.id === userStore.user?.id" @click="toggleStatus(row)">
              {{ row.status === 1 ? '禁用' : '启用' }}
            </el-button>
            <el-button link type="primary" :disabled="row.id === userStore.user?.id"
                       @click="changeRole(row)">
              {{ row.role === 'ADMIN' ? '降为普通用户' : '设为管理员' }}
            </el-button>
            <el-button link type="warning" @click="resetPwd(row)">重置密码</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-pagination v-if="total > 0" class="pager" background layout="prev, pager, next, total"
                     :total="total" :current-page="query.page" :page-size="10" @current-change="onPage" />
    </el-card>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { adminApi } from '@/api'
import { useUserStore } from '@/store/user'

const userStore = useUserStore()

const list = ref([])
const total = ref(0)
const loading = ref(false)
const query = reactive({ page: 1, size: 10, keyword: '', role: '', status: null })

async function load() {
  loading.value = true
  try {
    const params = { page: query.page, size: query.size }
    if (query.keyword) params.keyword = query.keyword
    if (query.role) params.role = query.role
    if (query.status !== null && query.status !== '') params.status = query.status
    const data = await adminApi.users(params)
    list.value = data.records
    total.value = data.total
  } finally {
    loading.value = false
  }
}

function reload() {
  query.page = 1
  load()
}

function onPage(p) {
  query.page = p
  load()
}

async function toggleStatus(row) {
  const target = row.status === 1 ? 0 : 1
  await ElMessageBox.confirm(
    target === 0 ? '禁用后该用户将无法登录，确认禁用吗？' : '确认恢复该账号的正常使用吗？',
    '提示',
    { type: 'warning' }
  )
  await adminApi.updateUserStatus(row.id, target)
  ElMessage.success('账号状态已更新')
  load()
}

async function changeRole(row) {
  const target = row.role === 'ADMIN' ? 'USER' : 'ADMIN'
  await ElMessageBox.confirm(
    target === 'ADMIN' ? '确认将该用户设为管理员？管理员可审核信息与处理认领。' : '确认将该管理员降为普通用户？',
    '提示',
    { type: 'warning' }
  )
  await adminApi.updateUserRole(row.id, target)
  ElMessage.success('角色已更新')
  load()
}

async function resetPwd(row) {
  await ElMessageBox.confirm(`确认将 ${row.realName || row.username} 的密码重置为 123456 吗？`, '重置密码',
    { type: 'warning' })
  await adminApi.resetPassword(row.id)
  ElMessage.success('密码已重置为 123456')
}

onMounted(load)
</script>

<style scoped>
.toolbar {
  margin-bottom: 14px;
  padding: 12px 16px;
}

.toolbar :deep(.el-card__body) {
  padding: 0;
}

.pager {
  justify-content: center;
  margin-top: 14px;
}
</style>
