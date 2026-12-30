<template>
  <div>
    <div class="section-title">
      <el-icon><CircleCheck /></el-icon> 认领管理
    </div>

    <el-card shadow="never" class="toolbar">
      <el-space wrap>
        <el-radio-group v-model="query.status" @change="reload">
          <el-radio-button value="">全部</el-radio-button>
          <el-radio-button value="PENDING">待审核</el-radio-button>
          <el-radio-button value="APPROVED">已通过</el-radio-button>
          <el-radio-button value="FINISHED">已归还</el-radio-button>
          <el-radio-button value="REJECTED">已拒绝</el-radio-button>
        </el-radio-group>
        <el-input v-model="query.keyword" placeholder="按招领记录标题搜索" clearable style="width: 220px"
                  @keyup.enter="reload" />
        <el-button type="primary" @click="reload">查询</el-button>
      </el-space>
    </el-card>

    <el-card shadow="never">
      <el-table :data="list" v-loading="loading">
        <el-table-column prop="id" label="ID" width="52" />
        <el-table-column prop="postTitle" label="招领记录" min-width="150" show-overflow-tooltip />
        <el-table-column prop="applicantName" label="申请人" width="80" />
        <el-table-column prop="verifyDesc" label="核验描述" min-width="170" show-overflow-tooltip />
        <el-table-column prop="contact" label="联系方式" width="104" />
        <el-table-column label="状态" width="78">
          <template #default="{ row }">
            <el-tag size="small" :type="statusType(row.status)">{{ statusText(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="createTime" label="申请时间" width="136" />
        <el-table-column label="操作" width="148" fixed="right">
          <template #default="{ row }">
            <template v-if="row.status === 'PENDING'">
              <el-button link type="success" @click="handle(row, 'APPROVED')">通过</el-button>
              <el-button link type="danger" @click="handle(row, 'REJECTED')">拒绝</el-button>
            </template>
            <el-button v-else-if="row.status === 'APPROVED'" link type="primary"
                       @click="handle(row, 'FINISHED')">确认归还</el-button>
            <span v-else class="muted">已处理</span>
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
import { claimApi } from '@/api'

const list = ref([])
const total = ref(0)
const loading = ref(false)

const query = reactive({ page: 1, size: 10, status: '', keyword: '' })

async function load() {
  loading.value = true
  try {
    const params = { ...query }
    if (!params.status) {
      delete params.status
    }
    if (!params.keyword) {
      delete params.keyword
    }
    const data = await claimApi.list(params)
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

async function handle(row, status) {
  let opinion = ''
  if (status === 'REJECTED') {
    const { value } = await ElMessageBox.prompt('请填写拒绝原因，将通知申请人', '拒绝认领申请',
      { inputPlaceholder: '核验信息与保留特征不一致' })
    opinion = value || ''
  } else if (status === 'FINISHED') {
    const { value } = await ElMessageBox.prompt('请填写交接说明', '确认归还完成',
      { inputPlaceholder: '已完成物品交接' })
    opinion = value || ''
    await ElMessageBox.confirm('确认后该记录将标记为已归还，并退出有效匹配范围。', '确认归还', { type: 'warning' })
  }
  await claimApi.audit({ id: row.id, status, auditOpinion: opinion })
  ElMessage.success('处理完成')
  load()
}

function statusText(s) {
  const map = { PENDING: '待审核', APPROVED: '已通过', REJECTED: '已拒绝', FINISHED: '已完成', CANCELED: '已撤销' }
  return map[s] || s
}
function statusType(s) {
  const map = { PENDING: 'warning', APPROVED: 'success', REJECTED: 'danger', FINISHED: 'info', CANCELED: 'info' }
  return map[s] || 'info'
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
