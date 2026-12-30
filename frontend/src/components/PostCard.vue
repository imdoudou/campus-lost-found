<template>
  <el-card class="post-card" shadow="hover" @click="goDetail">
    <div class="card-body">
      <div class="info">
        <div class="head">
          <el-tag :class="post.postType === 'LOST' ? 'type-lost' : 'type-found'" effect="plain" size="small">
            {{ post.postType === 'LOST' ? '寻物启事' : '失物招领' }}
          </el-tag>
          <span class="title">{{ post.title }}</span>
          <el-tag v-if="post.status !== 'APPROVED'" size="small" type="warning" effect="plain">
            {{ statusText(post.status) }}
          </el-tag>
          <el-tag v-if="post.claimStatus === 'CLAIMED'" size="small" type="success" effect="plain">认领中</el-tag>
          <el-tag v-if="post.claimStatus === 'FINISHED'" size="small" type="info" effect="plain">已归还</el-tag>
        </div>

        <div class="desc">{{ post.description }}</div>

        <div class="meta">
          <span><el-icon><Collection /></el-icon> {{ post.categoryName }}</span>
          <span><el-icon><Location /></el-icon> {{ post.place }}</span>
          <span><el-icon><Clock /></el-icon> {{ formatTime(post.occurTime) }}</span>
          <span><el-icon><User /></el-icon> {{ post.publisherName || post.publisherUsername }}</span>
          <span><el-icon><View /></el-icon> {{ post.viewCount }}</span>
        </div>

        <div class="tags">
          <span v-for="tag in post.tags" :key="tag.id" class="tag-plain">{{ tag.name }}</span>
        </div>
      </div>

      <!-- 图片放在卡片右侧并放大，卡片整体尺寸保持不变 -->
      <div v-if="post.images && post.images.length" class="images">
        <img :src="resolveFileUrl(post.images[0])" alt="物品图片" />
        <span v-if="post.images.length > 1" class="more">+{{ post.images.length - 1 }}</span>
      </div>
    </div>
  </el-card>
</template>

<script setup>
import { useRouter } from 'vue-router'
import { resolveFileUrl } from '@/utils/file'

const props = defineProps({
  post: { type: Object, required: true }
})

const router = useRouter()

function goDetail() {
  router.push({ name: 'postDetail', params: { id: props.post.id } })
}

function formatTime(value) {
  if (!value) {
    return '未填写'
  }
  return String(value).replace('T', ' ').slice(0, 16)
}

function statusText(status) {
  const map = {
    PENDING: '待审核',
    REJECTED: '已驳回',
    WITHDRAWN: '已撤回',
    CLOSED: '已关闭'
  }
  return map[status] || status
}
</script>

<style scoped>
/* 玻璃卡片：与页面背景融合，但内容区保持高对比度 */
.el-card.post-card {
  cursor: pointer;
  margin-bottom: 14px;
  background: rgba(255, 255, 255, 0.84);
  -webkit-backdrop-filter: blur(14px) saturate(1.15);
  backdrop-filter: blur(14px) saturate(1.15);
  border: 1px solid rgba(255, 255, 255, 0.72);
  border-radius: 12px;
  box-shadow: 0 6px 22px rgba(28, 48, 74, 0.09);
  transition: box-shadow 0.2s ease, transform 0.2s ease;
}

.el-card.post-card:hover {
  box-shadow: 0 12px 30px rgba(28, 48, 74, 0.16);
  transform: translateY(-1px);
}

.post-card:hover .title {
  color: #409eff;
}

.card-body {
  display: flex;
  align-items: stretch;
  gap: 16px;
  min-height: 138px;
}

.info {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
}

.head {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.title {
  font-size: 16px;
  font-weight: 700;
  color: #1f2d3d;
}

.desc {
  margin: 10px 0;
  color: #5a6472;
  font-size: 13px;
  line-height: 1.7;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.meta {
  display: flex;
  flex-wrap: wrap;
  gap: 16px;
  color: #8a94a6;
  font-size: 12.5px;
  margin-bottom: 8px;
}

.meta span {
  display: inline-flex;
  align-items: center;
  gap: 4px;
}

.tags {
  margin-top: auto;
  /* 只占一行，避免标签换行把卡片撑高 */
  max-height: 22px;
  overflow: hidden;
}

.images {
  position: relative;
  flex: 0 0 172px;
  border-radius: 8px;
  overflow: hidden;
  background: #f5f7fa;
  border: 1px solid #eef0f4;
}

.images img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
}

.more {
  position: absolute;
  right: 6px;
  bottom: 6px;
  padding: 1px 8px;
  border-radius: 10px;
  background: rgba(0, 0, 0, 0.55);
  color: #fff;
  font-size: 12px;
  line-height: 18px;
}

@media (max-width: 640px) {
  .images {
    flex: 0 0 120px;
  }

  .card-body {
    min-height: 120px;
  }
}
</style>
