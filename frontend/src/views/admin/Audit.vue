<template>
  <div>
    <div class="section-title">
      <el-icon><DocumentChecked /></el-icon> 信息审核
    </div>

    <el-card shadow="never" class="toolbar">
      <el-radio-group v-model="status" @change="reload">
        <el-radio-button value="PENDING">待审核</el-radio-button>
        <el-radio-button value="APPROVED">已通过</el-radio-button>
        <el-radio-button value="REJECTED">已驳回</el-radio-button>
        <el-radio-button value="WITHDRAWN">已撤回</el-radio-button>
        <el-radio-button value="">全部</el-radio-button>
      </el-radio-group>
    </el-card>

    <el-card shadow="never">
      <el-table :data="list" v-loading="loading" size="default">
        <el-table-column prop="id" label="ID" width="56" />
        <el-table-column label="类型" width="80">
          <template #default="{ row }">
            <el-tag size="small" :class="row.postType === 'LOST' ? 'type-lost' : 'type-found'" effect="plain">
              {{ row.postType === 'LOST' ? '寻物' : '招领' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="title" label="物品名称" min-width="140" show-overflow-tooltip />
        <el-table-column label="标签" min-width="120">
          <template #default="{ row }">
            <span v-for="t in row.tags" :key="t.id" class="tag-plain">{{ t.name }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="place" label="地点" width="96" show-overflow-tooltip />
        <el-table-column prop="publisherName" label="发布者" width="80" />
        <el-table-column label="状态" width="80">
          <template #default="{ row }">
            <el-tag size="small" :type="statusType(row.status)">{{ statusText(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="createTime" label="发布时间" width="140" />
        <el-table-column label="操作" width="168" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="preview(row)">查看</el-button>
            <template v-if="row.status === 'PENDING'">
              <el-button link type="success" @click="audit(row, 'APPROVED')">通过</el-button>
              <el-button link type="danger" @click="audit(row, 'REJECTED')">驳回</el-button>
            </template>
          </template>
        </el-table-column>
      </el-table>
      <el-pagination v-if="total > 0" class="pager" background layout="prev, pager, next, total"
                     :total="total" :current-page="page" :page-size="10" @current-change="onPage" />
    </el-card>

    <el-dialog v-model="detailVisible" title="信息详情" width="720px">
      <el-descriptions v-if="current" :column="2" border>
        <el-descriptions-item label="信息类型">
          {{ current.postType === 'LOST' ? '寻物启事' : '失物招领' }}
        </el-descriptions-item>
        <el-descriptions-item label="物品分类">{{ current.categoryName }}</el-descriptions-item>
        <el-descriptions-item label="物品名称">{{ current.title }}</el-descriptions-item>
        <el-descriptions-item label="发布者">{{ current.publisherName }}</el-descriptions-item>
        <el-descriptions-item label="地点">{{ current.place }}</el-descriptions-item>
        <el-descriptions-item label="发生时间">{{ current.occurTime }}</el-descriptions-item>
        <el-descriptions-item label="颜色">{{ current.color || '未填写' }}</el-descriptions-item>
        <el-descriptions-item label="品牌">{{ current.brand || '未填写' }}</el-descriptions-item>
        <el-descriptions-item label="联系方式">{{ current.contact || '未填写' }}</el-descriptions-item>
        <el-descriptions-item label="核验特征">{{ current.secretFeature || '未填写' }}</el-descriptions-item>
        <el-descriptions-item label="标签" :span="2">
          <span v-for="t in current.tags" :key="t.id" class="tag-plain">{{ t.name }}</span>
        </el-descriptions-item>
        <el-descriptions-item label="描述" :span="2">{{ current.description }}</el-descriptions-item>
      </el-descriptions>
      <div v-if="current && current.images && current.images.length" class="images">
        <el-image v-for="img in current.images" :key="img" :src="resolveFileUrl(img)"
                  :preview-src-list="resolveFileUrls(current.images)"
                  fit="cover" class="image" />
      </div>
      <template #footer>
        <template v-if="current && current.status === 'PENDING'">
          <el-button type="danger" plain @click="audit(current, 'REJECTED')">驳回</el-button>
          <el-button type="success" @click="audit(current, 'APPROVED')">审核通过</el-button>
        </template>
        <el-button @click="detailVisible = false">关闭</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { postApi } from '@/api'
import { resolveFileUrl, resolveFileUrls } from '@/utils/file'

const list = ref([])
const total = ref(0)
const page = ref(1)
const status = ref('PENDING')
const loading = ref(false)
const detailVisible = ref(false)
const current = ref(null)

async function load() {
  loading.value = true
  try {
    const data = await postApi.list({
      page: page.value,
      size: 10,
      onlyValid: false,
      status: status.value || undefined,
      orderBy: 'newest'
    })
    list.value = data.records
    total.value = data.total
  } finally {
    loading.value = false
  }
}

function reload() {
  page.value = 1
  load()
}

function onPage(p) {
  page.value = p
  load()
}

async function preview(row) {
  current.value = await postApi.detail(row.id)
  detailVisible.value = true
}

async function audit(row, result) {
  let opinion = ''
  if (result === 'REJECTED') {
    const { value } = await ElMessageBox.prompt(
      '请填写驳回原因，该意见会通知发布者',
      '驳回信息',
      { inputPlaceholder: '例如：描述过于简单，无法用于特征匹配', inputValidator: (v) => (v && v.trim().length >= 2) || '请填写驳回原因' }
    )
    opinion = value
  } else {
    await ElMessageBox.confirm('审核通过后该信息将进入公开列表，并立即参与候选匹配。确认通过吗？', '审核通过',
      { type: 'info' })
  }
  await postApi.audit({ id: row.id, status: result, auditOpinion: opinion })
  ElMessage.success('审核完成')
  detailVisible.value = false
  load()
}

function statusText(s) {
  const map = { PENDING: '待审核', APPROVED: '已通过', REJECTED: '已驳回', WITHDRAWN: '已撤回', CLOSED: '已关闭' }
  return map[s] || s
}
function statusType(s) {
  const map = { PENDING: 'warning', APPROVED: 'success', REJECTED: 'danger', WITHDRAWN: 'info', CLOSED: 'info' }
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

.images {
  display: flex;
  gap: 10px;
  flex-wrap: wrap;
  margin-top: 12px;
}

.image {
  width: 110px;
  height: 110px;
  border-radius: 8px;
  border: 1px solid #eef0f4;
}
</style>
