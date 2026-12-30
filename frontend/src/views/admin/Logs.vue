<template>
  <div>
    <div class="section-title">
      <el-icon><Tickets /></el-icon> 操作日志
    </div>

    <el-card shadow="never" class="toolbar">
      <el-space wrap>
        <el-select v-model="query.action" clearable placeholder="操作类型" style="width: 190px" @change="reload">
          <el-option v-for="a in actions" :key="a.value" :label="a.label" :value="a.value" />
        </el-select>
        <el-input-number v-model="query.operatorId" :min="0" :controls="false" placeholder="操作者ID"
                         style="width: 140px" />
        <el-button type="primary" @click="reload">查询</el-button>
      </el-space>
    </el-card>

    <el-card shadow="never">
      <el-table :data="list" v-loading="loading" size="default">
        <el-table-column prop="id" label="ID" width="56" />
        <el-table-column prop="operatorName" label="操作者" width="90" />
        <el-table-column label="操作类型" width="130">
          <template #default="{ row }">
            <el-tag size="small" effect="plain">{{ actionText(row.action) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="targetType" label="对象类型" width="92" />
        <el-table-column prop="targetId" label="对象ID" width="72" />
        <el-table-column prop="detail" label="操作说明" min-width="200" show-overflow-tooltip />
        <el-table-column prop="ip" label="来源IP" width="112" />
        <el-table-column prop="createTime" label="操作时间" width="130" />
      </el-table>
      <el-pagination v-if="total > 0" class="pager" background layout="prev, pager, next, total"
                     :total="total" :current-page="query.page" :page-size="10" @current-change="onPage" />
    </el-card>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { adminApi } from '@/api'

const list = ref([])
const total = ref(0)
const loading = ref(false)
const query = reactive({ page: 1, size: 10, action: '', operatorId: null })

const actions = [
  { label: '审核通过', value: 'AUDIT_PASS' },
  { label: '审核驳回', value: 'AUDIT_REJECT' },
  { label: '通过认领申请', value: 'CLAIM_APPROVE' },
  { label: '驳回认领申请', value: 'CLAIM_REJECT' },
  { label: '确认归还完成', value: 'CLAIM_FINISH' },
  { label: '撤回信息', value: 'POST_WITHDRAW' },
  { label: '删除信息', value: 'POST_DELETE' },
  { label: '修改账号状态', value: 'USER_STATUS' },
  { label: '修改用户角色', value: 'USER_ROLE' },
  { label: '重置用户密码', value: 'USER_RESET_PASSWORD' }
]

async function load() {
  loading.value = true
  try {
    const params = { page: query.page, size: query.size }
    if (query.action) params.action = query.action
    if (query.operatorId) params.operatorId = query.operatorId
    const data = await adminApi.logs(params)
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

function actionText(action) {
  const found = actions.find((a) => a.value === action)
  return found ? found.label : action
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
