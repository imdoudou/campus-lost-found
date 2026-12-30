<template>
  <div class="page" v-loading="loading">
    <el-page-header content="信息详情" @back="router.back()" class="back" />

    <template v-if="post">
      <el-card class="card" shadow="never">
        <div class="head">
          <el-tag :class="post.postType === 'LOST' ? 'type-lost' : 'type-found'" effect="plain">
            {{ post.postType === 'LOST' ? '寻物启事' : '失物招领' }}
          </el-tag>
          <h2 class="title">{{ post.title }}</h2>
          <el-tag v-if="post.status !== 'APPROVED'" type="warning" effect="plain">{{ statusText(post.status) }}</el-tag>
          <el-tag v-if="post.claimStatus === 'PENDING'" type="warning" effect="plain">认领审核中</el-tag>
          <el-tag v-if="post.claimStatus === 'CLAIMED'" type="success" effect="plain">已通过待交接</el-tag>
          <el-tag v-if="post.claimStatus === 'FINISHED'" type="info" effect="plain">已归还</el-tag>
        </div>

        <div class="meta">
          <span><el-icon><Collection /></el-icon> {{ post.categoryName }}</span>
          <span><el-icon><Location /></el-icon> {{ post.place }}</span>
          <span><el-icon><Clock /></el-icon> {{ formatTime(post.occurTime) }}</span>
          <span><el-icon><User /></el-icon> {{ post.publisherName || post.publisherUsername }}</span>
          <span><el-icon><View /></el-icon> {{ post.viewCount }} 次浏览</span>
          <span><el-icon><Calendar /></el-icon> 发布于 {{ formatTime(post.createTime) }}</span>
        </div>

        <div class="tags">
          <span v-for="tag in post.tags" :key="tag.id" class="tag-plain">{{ tag.name }}</span>
        </div>

        <el-descriptions :column="3" border class="info-table">
          <el-descriptions-item label="颜色">{{ post.color || '未填写' }}</el-descriptions-item>
          <el-descriptions-item label="品牌">{{ post.brand || '未填写' }}</el-descriptions-item>
          <el-descriptions-item label="型号">{{ post.modelNo || '未填写' }}</el-descriptions-item>
        </el-descriptions>

        <div class="block">
          <div class="block-label">外观与文字描述</div>
          <div class="block-text">{{ post.description }}</div>
        </div>

        <div v-if="post.images && post.images.length" class="block">
          <div class="block-label">物品图片</div>
          <div class="images">
            <el-image v-for="img in post.images" :key="img" :src="resolveFileUrl(img)"
                      :preview-src-list="resolveFileUrls(post.images)"
                      fit="cover" class="image" />
          </div>
        </div>

        <el-alert v-if="post.ownerView" type="warning" :closable="false" class="owner-alert">
          <template #title>
            以下为仅发布者与管理员可见的私密信息（不参与公开列表展示，也不进入公开匹配流程）
          </template>
          <div class="private-row"><b>联系方式：</b>{{ post.contact || '未填写' }}</div>
          <div class="private-row"><b>核验特征：</b>{{ post.secretFeature || '未填写' }}</div>
          <div v-if="post.auditOpinion" class="private-row"><b>审核意见：</b>{{ post.auditOpinion }}</div>
        </el-alert>
        <div v-else class="muted contact-hint">
          联系方式：{{ post.contact || '未公开' }}（为保护隐私，联系方式仅对发布者与管理员完全公开；
          认领申请通过核验后可与发布者联系）
        </div>

        <div class="actions">
          <!-- 招领记录：申请认领 -->
          <el-button v-if="canApply" type="primary" @click="claimDialog = true">
            <el-icon><CircleCheck /></el-icon> 申请认领
          </el-button>
          <el-tooltip v-if="post.myApplied" content="您已提交过认领申请，请到个人中心查看进度">
            <el-button type="success" plain disabled>已提交认领申请</el-button>
          </el-tooltip>

          <!-- 失物记录：提供线索 -->
          <el-button v-if="canProvideClue" type="primary" plain @click="clueDialog = true">
            <el-icon><Promotion /></el-icon> 我看到了，提供线索
          </el-button>

          <!-- 发布者与管理员操作 -->
          <el-button v-if="isOwner || isAdmin" @click="router.push({ name: 'publishEdit', params: { id: post.id } })">
            <el-icon><Edit /></el-icon> 修改
          </el-button>
          <el-button v-if="(isOwner || isAdmin) && canWithdraw" type="warning" plain @click="doWithdraw">撤回</el-button>
          <template v-if="isAdmin && post.status === 'PENDING'">
            <el-button type="success" @click="doAudit('APPROVED')">审核通过</el-button>
            <el-button type="danger" plain @click="doAudit('REJECTED')">驳回</el-button>
          </template>
        </div>
      </el-card>

      <!-- 候选匹配 -->
      <el-card class="card" shadow="never">
        <div class="flex-between">
          <div class="section-title" style="margin: 0">
            <el-icon><Connection /></el-icon>
            候选匹配结果
            <span class="muted">（多属性加权评分，仅比较类型不同且已审核的有效记录）</span>
          </div>
          <el-button link type="primary" @click="loadMatches">
            <el-icon><Refresh /></el-icon> 重新计算
          </el-button>
        </div>
        <el-alert type="info" :closable="false" class="match-tip">
          匹配结果表示两条记录的特征存在相似性，<b>不能直接作为物品归属的判定依据</b>。
          最终归还需经过认领申请、核验与交接确认。
        </el-alert>
        <div v-loading="matchLoading">
          <MatchPanel :matches="matches" />
        </div>
      </el-card>

      <!-- 线索（失物记录） -->
      <el-card v-if="post.postType === 'LOST'" class="card" shadow="never">
        <div class="section-title">
          <el-icon><ChatDotRound /></el-icon> 寻物线索（{{ clues.length }}）
        </div>
        <el-empty v-if="!clues.length" description="暂时还没有线索" :image-size="70" />
        <div v-for="clue in clues" :key="clue.id" class="clue">
          <div class="flex-between">
            <b>{{ clue.userName }}</b>
            <span class="muted">{{ formatTime(clue.createTime) }}</span>
          </div>
          <div class="clue-content">{{ clue.content }}</div>
          <div v-if="clue.contact" class="muted">联系方式：{{ clue.contact }}</div>
        </div>
      </el-card>

      <!-- 收到的认领申请（招领发布者/管理员） -->
      <el-card v-if="claims.length" class="card" shadow="never">
        <div class="section-title">
          <el-icon><DocumentChecked /></el-icon> 收到的认领申请（{{ claims.length }}）
        </div>
        <el-table :data="claims" size="small">
          <el-table-column prop="applicantId" label="申请人ID" width="90" />
          <el-table-column prop="verifyDesc" label="核验描述" min-width="240" show-overflow-tooltip />
          <el-table-column prop="contact" label="联系方式" width="130" />
          <el-table-column label="状态" width="100">
            <template #default="{ row }">
              <el-tag size="small" :type="claimTagType(row.status)">{{ claimText(row.status) }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="createTime" label="申请时间" width="160" />
          <el-table-column label="操作" width="200" fixed="right">
            <template #default="{ row }">
              <template v-if="row.status === 'PENDING'">
                <el-button link type="success" @click="auditClaim(row.id, 'APPROVED')">通过</el-button>
                <el-button link type="danger" @click="auditClaim(row.id, 'REJECTED')">拒绝</el-button>
              </template>
              <el-button v-else-if="row.status === 'APPROVED'" link type="primary"
                         @click="auditClaim(row.id, 'FINISHED')">确认归还</el-button>
              <span v-else class="muted">已处理</span>
            </template>
          </el-table-column>
        </el-table>
      </el-card>
    </template>

    <!-- 认领申请对话框 -->
    <el-dialog v-model="claimDialog" title="提交认领申请" width="560px">
      <el-alert type="warning" :closable="false" style="margin-bottom: 14px">
        请描述只有物品主人才知道的特征（如划痕位置、贴纸、内部标记等）。
        核验描述仅对您本人、发布者与管理员可见。
      </el-alert>
      <el-form ref="claimRef" :model="claimForm" :rules="claimRules" label-width="90px">
        <el-form-item label="核验描述" prop="verifyDesc">
          <el-input v-model="claimForm.verifyDesc" type="textarea" :rows="4" maxlength="1000" show-word-limit
                    placeholder="请尽量详细描述物品的特殊特征" />
        </el-form-item>
        <el-form-item label="联系方式" prop="contact">
          <el-input v-model="claimForm.contact" placeholder="手机号 / 微信 / 邮箱" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="claimDialog = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitClaim">提交申请</el-button>
      </template>
    </el-dialog>

    <!-- 提供线索对话框 -->
    <el-dialog v-model="clueDialog" title="提供寻物线索" width="560px">
      <el-form ref="clueRef" :model="clueForm" :rules="clueRules" label-width="90px">
        <el-form-item label="线索内容" prop="content">
          <el-input v-model="clueForm.content" type="textarea" :rows="4" maxlength="1000" show-word-limit
                    placeholder="例如：我 10 月 8 日下午在图书馆三楼看到过类似物品" />
        </el-form-item>
        <el-form-item label="联系方式" prop="contact">
          <el-input v-model="clueForm.contact" placeholder="选填，便于失主联系你" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="clueDialog = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitClue">提交线索</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { claimApi, clueApi, postApi } from '@/api'
import MatchPanel from '@/components/MatchPanel.vue'
import { resolveFileUrl, resolveFileUrls } from '@/utils/file'
import { useUserStore } from '@/store/user'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()

const post = ref(null)
const matches = ref([])
const clues = ref([])
const claims = ref([])
const loading = ref(false)
const matchLoading = ref(false)
const submitting = ref(false)
const claimDialog = ref(false)
const clueDialog = ref(false)

const claimRef = ref()
const clueRef = ref()
const claimForm = reactive({ verifyDesc: '', contact: '' })
const clueForm = reactive({ content: '', contact: '' })

const claimRules = {
  verifyDesc: [{ required: true, min: 10, message: '请至少填写 10 个字的核验描述', trigger: 'blur' }]
}
const clueRules = {
  content: [{ required: true, min: 5, message: '请至少填写 5 个字的线索内容', trigger: 'blur' }]
}

const postId = computed(() => Number(route.params.id))
const isOwner = computed(() => userStore.user && post.value && userStore.user.id === post.value.userId)
const isAdmin = computed(() => userStore.isAdmin)
const canApply = computed(() =>
  post.value &&
  post.value.postType === 'FOUND' &&
  post.value.status === 'APPROVED' &&
  !isOwner.value &&
  !post.value.myApplied &&
  post.value.claimStatus !== 'FINISHED'
)
const canProvideClue = computed(() =>
  post.value && post.value.postType === 'LOST' && post.value.status === 'APPROVED' && !isOwner.value
)
const canWithdraw = computed(() =>
  post.value &&
  ['PENDING', 'APPROVED', 'REJECTED'].includes(post.value.status) &&
  post.value.claimStatus !== 'CLAIMED' &&
  post.value.claimStatus !== 'FINISHED'
)

async function load() {
  loading.value = true
  try {
    post.value = await postApi.detail(postId.value)
    if (post.value.postType === 'LOST') {
      clues.value = await postApi.clues(postId.value)
    }
    if ((isOwner.value || isAdmin.value) && post.value.postType === 'FOUND') {
      try {
        claims.value = await claimApi.active(postId.value)
      } catch (e) {
        claims.value = []
      }
    }
    if (post.value.status === 'APPROVED') {
      await loadMatches()
    }
  } finally {
    loading.value = false
  }
}

async function loadMatches() {
  matchLoading.value = true
  try {
    matches.value = await postApi.candidates(postId.value)
  } catch (e) {
    matches.value = []
  } finally {
    matchLoading.value = false
  }
}

async function submitClaim() {
  await claimRef.value.validate()
  submitting.value = true
  try {
    await claimApi.apply({ postId: postId.value, ...claimForm })
    ElMessage.success('认领申请已提交，请等待核验')
    claimDialog.value = false
    claimForm.verifyDesc = ''
    claimForm.contact = ''
    await load()
  } finally {
    submitting.value = false
  }
}

async function submitClue() {
  await clueRef.value.validate()
  submitting.value = true
  try {
    await clueApi.create({ postId: postId.value, ...clueForm })
    ElMessage.success('线索已提交，感谢你的帮助')
    clueDialog.value = false
    clueForm.content = ''
    clueForm.contact = ''
    clues.value = await postApi.clues(postId.value)
  } finally {
    submitting.value = false
  }
}

async function doWithdraw() {
  await ElMessageBox.confirm('撤回后该信息将不再公开展示，也不再参与候选匹配。确定撤回吗？', '提示',
    { type: 'warning' })
  await postApi.withdraw(postId.value)
  ElMessage.success('已撤回')
  load()
}

async function doAudit(status) {
  let opinion = ''
  if (status === 'REJECTED') {
    const { value } = await ElMessageBox.prompt('请填写驳回原因', '驳回信息', {
      inputPlaceholder: '例如：描述过于简单，无法用于匹配',
      inputValidator: (v) => (v && v.trim().length >= 2) || '请填写驳回原因'
    })
    opinion = value
  }
  await postApi.audit({ id: postId.value, status, auditOpinion: opinion })
  ElMessage.success('审核完成')
  load()
}

async function auditClaim(id, status) {
  let opinion = ''
  if (status === 'REJECTED' || status === 'FINISHED') {
    const { value } = await ElMessageBox.prompt(
      status === 'REJECTED' ? '请填写拒绝原因' : '请填写交接说明', 
      status === 'REJECTED' ? '拒绝认领申请' : '确认归还完成',
      { inputPlaceholder: status === 'REJECTED' ? '核验信息不一致' : '已完成物品交接' }
    )
    opinion = value || ''
  }
  await claimApi.audit({ id, status, auditOpinion: opinion })
  ElMessage.success('处理完成')
  load()
}

function claimText(status) {
  const map = { PENDING: '待审核', APPROVED: '已通过', REJECTED: '已拒绝', FINISHED: '已归还', CANCELED: '已撤销' }
  return map[status] || status
}

function claimTagType(status) {
  const map = { PENDING: 'warning', APPROVED: 'success', REJECTED: 'danger', FINISHED: 'info', CANCELED: 'info' }
  return map[status] || 'info'
}

function statusText(status) {
  const map = { PENDING: '待审核', REJECTED: '已驳回', WITHDRAWN: '已撤回', CLOSED: '已关闭' }
  return map[status] || status
}

function formatTime(value) {
  return value ? String(value).replace('T', ' ').slice(0, 16) : '未填写'
}

onMounted(load)
</script>

<style scoped>
.back {
  margin-bottom: 16px;
}

.head {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

.title {
  font-size: 20px;
  margin: 0;
}

.meta {
  display: flex;
  flex-wrap: wrap;
  gap: 18px;
  color: #8a94a6;
  font-size: 13px;
  margin: 12px 0 8px;
}

.meta span {
  display: inline-flex;
  align-items: center;
  gap: 4px;
}

.info-table {
  margin: 14px 0;
}

.block {
  margin-bottom: 14px;
}

.block-label {
  font-weight: 700;
  font-size: 14px;
  margin-bottom: 6px;
  color: #1f2d3d;
}

.block-text {
  background: #f8fafc;
  border: 1px solid #eef1f6;
  border-radius: 8px;
  padding: 12px 14px;
  line-height: 1.85;
  color: #4a5464;
  font-size: 13.5px;
}

.images {
  display: flex;
  gap: 10px;
  flex-wrap: wrap;
}

.image {
  width: 130px;
  height: 130px;
  border-radius: 8px;
  border: 1px solid #eef0f4;
}

.owner-alert {
  margin: 14px 0;
}

.private-row {
  line-height: 1.9;
}

.contact-hint {
  margin: 12px 0;
}

.actions {
  display: flex;
  gap: 10px;
  flex-wrap: wrap;
  margin-top: 16px;
  padding-top: 16px;
  border-top: 1px dashed #e8ebf0;
}

.match-tip {
  margin-bottom: 12px;
}

.clue {
  padding: 12px 0;
  border-bottom: 1px dashed #e8ebf0;
}

.clue:last-child {
  border-bottom: none;
}

.clue-content {
  margin: 6px 0;
  color: #4a5464;
  line-height: 1.7;
}
</style>
