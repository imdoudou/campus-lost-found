<template>
  <div>
    <el-empty v-if="!matches.length" description="暂无达到阈值的候选记录（匹配结果仅表示特征相似，不代表同一物品）" />
    <div v-for="item in matches" :key="item.candidate.id" class="match-item">
      <div class="left">
        <div class="score-badge">
          <span class="num">{{ Math.round(item.score) }}</span>
          <span>分</span>
        </div>
        <div class="muted">匹配度</div>
      </div>

      <div class="right">
        <div class="head">
          <el-tag :class="item.candidate.postType === 'LOST' ? 'type-lost' : 'type-found'" size="small" effect="plain">
            {{ item.candidate.postType === 'LOST' ? '寻物启事' : '失物招领' }}
          </el-tag>
          <a class="title" @click="goDetail(item.candidate.id)">{{ item.candidate.title }}</a>
          <el-tag v-if="item.conflict" type="danger" size="small" effect="plain">关键属性冲突</el-tag>
        </div>

        <div class="meta">
          <span>{{ item.candidate.categoryName }}</span>
          <span>{{ item.candidate.place }}</span>
          <span>{{ formatTime(item.candidate.occurTime) }}</span>
        </div>

        <div class="dims">
          <div v-for="dim in dimsOf(item)" :key="dim.label" class="dim">
            <span class="dim-label">{{ dim.label }}</span>
            <el-progress :percentage="Math.round(dim.value)" :stroke-width="8" :show-text="false"
                         :color="dim.color" />
            <span class="dim-value">{{ Math.round(dim.value) }}</span>
          </div>
        </div>

        <div v-if="item.commonTags && item.commonTags.length" class="common-tags">
          <span class="muted">共同标签：</span>
          <span v-for="tag in item.commonTags" :key="tag" class="tag-hit">{{ tag }}</span>
        </div>

        <div class="reasons">
          <el-tag v-for="(reason, index) in item.reasons" :key="index" size="small" type="info" effect="plain"
                  class="reason">
            {{ reason }}
          </el-tag>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { useRouter } from 'vue-router'

defineProps({
  matches: { type: Array, default: () => [] }
})

const router = useRouter()

function dimsOf(item) {
  return [
    { label: '类别', value: item.categoryScore, color: '#409eff' },
    { label: '地点', value: item.placeScore, color: '#67c23a' },
    { label: '时间', value: item.timeScore, color: '#e6a23c' },
    { label: '描述', value: item.descScore, color: '#9b7fe0' },
    { label: '属性', value: item.attrScore, color: '#f56c6c' },
    { label: '标签', value: item.tagScore, color: '#e4606d' }
  ]
}

function goDetail(id) {
  router.push({ name: 'postDetail', params: { id } })
}

function formatTime(value) {
  return value ? String(value).replace('T', ' ').slice(0, 16) : '未填写'
}
</script>

<style scoped>
.match-item {
  display: flex;
  gap: 16px;
  padding: 16px 0;
  border-bottom: 1px dashed #e8ebf0;
}

.match-item:last-child {
  border-bottom: none;
}

.left {
  flex: 0 0 78px;
  text-align: center;
  padding-top: 4px;
}

.right {
  flex: 1;
  min-width: 0;
}

.head {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.title {
  font-size: 15px;
  font-weight: 700;
  color: #1f2d3d;
  cursor: pointer;
}

.title:hover {
  color: #409eff;
}

.meta {
  display: flex;
  gap: 14px;
  color: #8a94a6;
  font-size: 12.5px;
  margin: 6px 0 8px;
}

.dims {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(200px, 1fr));
  gap: 4px 18px;
  margin-bottom: 8px;
}

.dim {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 12px;
  color: #606266;
}

.dim-label {
  flex: 0 0 30px;
}

.dim :deep(.el-progress) {
  flex: 1;
}

.dim-value {
  flex: 0 0 26px;
  text-align: right;
  color: #8a94a6;
}

.common-tags {
  margin-bottom: 6px;
}

.reasons {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.reason {
  max-width: 100%;
  white-space: normal;
  height: auto;
  line-height: 1.5;
  padding: 2px 8px;
}
</style>
