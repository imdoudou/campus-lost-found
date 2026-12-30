<template>
  <div v-loading="loading">
    <div class="section-title">
      <el-icon><TrendCharts /></el-icon> 数据统计
    </div>

    <!-- 数字卡片 -->
    <el-row :gutter="14" class="cards">
      <el-col v-for="card in cards" :key="card.label" :span="6">
        <el-card shadow="never" class="stat-card">
          <div class="stat-value" :style="{ color: card.color }">{{ card.value }}</div>
          <div class="stat-label">{{ card.label }}</div>
        </el-card>
      </el-col>
    </el-row>

    <el-row :gutter="18">
      <el-col :span="12">
        <el-card shadow="never">
          <div class="section-title">各类别物品发布数量</div>
          <ChartBox :option="categoryOption" />
        </el-card>
      </el-col>
      <el-col :span="12">
        <el-card shadow="never">
          <div class="section-title">失物 / 招领信息占比</div>
          <ChartBox :option="typeOption" />
        </el-card>
      </el-col>
      <el-col :span="12">
        <el-card shadow="never">
          <div class="section-title">地点分布（前 10）</div>
          <ChartBox :option="placeOption" />
        </el-card>
      </el-col>
      <el-col :span="12">
        <el-card shadow="never">
          <div class="section-title">标签使用 Top 10</div>
          <ChartBox :option="tagOption" />
        </el-card>
      </el-col>
      <el-col :span="12">
        <el-card shadow="never">
          <div class="section-title">近 30 天信息发布趋势</div>
          <ChartBox :option="trendOption" />
        </el-card>
      </el-col>
      <el-col :span="12">
        <el-card shadow="never">
          <div class="section-title">认领申请处理情况</div>
          <ChartBox :option="claimOption" />
        </el-card>
      </el-col>
    </el-row>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { adminApi, categoryApi } from '@/api'
import ChartBox from '@/components/ChartBox.vue'

const loading = ref(false)
const overview = ref({})
const charts = ref({})
const categoryCount = ref(0)

const cards = computed(() => [
  { label: '信息总数', value: overview.value.totalPosts ?? 0, color: '#409eff' },
  { label: '寻物启事', value: overview.value.lostCount ?? 0, color: '#d9803f' },
  { label: '失物招领', value: overview.value.foundCount ?? 0, color: '#3f9e63' },
  { label: '已通过审核', value: overview.value.approvedCount ?? 0, color: '#5a6472' },
  { label: '待审核信息', value: overview.value.pendingCount ?? 0, color: '#e6a23c' },
  { label: '认领申请总数', value: overview.value.claimTotal ?? 0, color: '#9b7fe0' },
  { label: '待处理申请', value: overview.value.claimPending ?? 0, color: '#f56c6c' },
  { label: '已完成归还', value: overview.value.finishedCount ?? 0, color: '#52b3a3' },
  { label: '注册用户', value: overview.value.userCount ?? 0, color: '#409eff' },
  { label: '标签总数', value: overview.value.tagCount ?? 0, color: '#e4606d' },
  { label: '匹配记录数', value: overview.value.matchCount ?? 0, color: '#52b3a3' },
  { label: '已发布公告', value: overview.value.announcementCount ?? 0, color: '#e6a23c' },
  { label: '分类总数', value: categoryCount.value, color: '#8a94a6' }
])

const categoryOption = computed(() => ({
  tooltip: { trigger: 'axis' },
  grid: { left: 60, right: 20, top: 30, bottom: 60 },
  xAxis: {
    type: 'category',
    data: (charts.value.byCategory || []).map((i) => i.name),
    axisLabel: { rotate: 35, fontSize: 11 }
  },
  yAxis: { type: 'value', minInterval: 1 },
  series: [{
    type: 'bar',
    data: (charts.value.byCategory || []).map((i) => i.value),
    barMaxWidth: 34,
    itemStyle: { color: '#409eff', borderRadius: [4, 4, 0, 0] }
  }]
}))

const typeOption = computed(() => ({
  tooltip: { trigger: 'item' },
  legend: { bottom: 0 },
  series: [{
    type: 'pie',
    radius: ['42%', '68%'],
    data: [
      { name: '寻物启事（失物）', value: overview.value.lostCount ?? 0, itemStyle: { color: '#f0a061' } },
      { name: '失物招领（招领）', value: overview.value.foundCount ?? 0, itemStyle: { color: '#5fc08a' } }
    ],
    label: { formatter: '{b}\n{d}%' }
  }]
}))

const placeOption = computed(() => ({
  tooltip: { trigger: 'axis' },
  grid: { left: 110, right: 30, top: 20, bottom: 30 },
  xAxis: { type: 'value', minInterval: 1 },
  yAxis: {
    type: 'category',
    data: (charts.value.byPlace || []).map((i) => i.name).reverse(),
    axisLabel: { fontSize: 11 }
  },
  series: [{
    type: 'bar',
    data: (charts.value.byPlace || []).map((i) => i.value).reverse(),
    barMaxWidth: 20,
    itemStyle: { color: '#67c23a', borderRadius: [0, 4, 4, 0] }
  }]
}))

const tagOption = computed(() => ({
  tooltip: { trigger: 'axis' },
  grid: { left: 60, right: 20, top: 30, bottom: 60 },
  xAxis: {
    type: 'category',
    data: (charts.value.byTag || []).map((i) => i.name),
    axisLabel: { rotate: 35, fontSize: 11 }
  },
  yAxis: { type: 'value', minInterval: 1 },
  series: [{
    type: 'bar',
    data: (charts.value.byTag || []).map((i) => i.value),
    barMaxWidth: 34,
    itemStyle: { color: '#e4606d', borderRadius: [4, 4, 0, 0] }
  }]
}))

const trendOption = computed(() => {
  const rows = charts.value.trend || []
  const dates = [...new Set(rows.map((r) => r.name))].sort()
  const lost = dates.map((d) => rows.find((r) => r.name === d && r.type === 'LOST')?.value || 0)
  const found = dates.map((d) => rows.find((r) => r.name === d && r.type === 'FOUND')?.value || 0)
  return {
    tooltip: { trigger: 'axis' },
    legend: { data: ['寻物启事', '失物招领'], bottom: 0 },
    grid: { left: 50, right: 20, top: 30, bottom: 50 },
    xAxis: { type: 'category', data: dates, axisLabel: { fontSize: 11 } },
    yAxis: { type: 'value', minInterval: 1 },
    series: [
      { name: '寻物启事', type: 'line', smooth: true, data: lost, itemStyle: { color: '#f0a061' }, areaStyle: { opacity: 0.12 } },
      { name: '失物招领', type: 'line', smooth: true, data: found, itemStyle: { color: '#5fc08a' }, areaStyle: { opacity: 0.12 } }
    ]
  }
})

const claimOption = computed(() => {
  const map = { PENDING: '待审核', APPROVED: '已通过', REJECTED: '已拒绝', FINISHED: '已完成', CANCELED: '已撤销' }
  const colorMap = {
    PENDING: '#e6a23c', APPROVED: '#67c23a', REJECTED: '#f56c6c', FINISHED: '#909399', CANCELED: '#c8cdd6'
  }
  return {
    tooltip: { trigger: 'item' },
    legend: { bottom: 0 },
    series: [{
      type: 'pie',
      radius: '62%',
      data: (charts.value.claimStatus || []).map((i) => ({
        name: map[i.name] || i.name,
        value: i.value,
        itemStyle: { color: colorMap[i.name] || '#409eff' }
      })),
      label: { formatter: '{b}\n{c} 条' }
    }]
  }
})

onMounted(async () => {
  loading.value = true
  try {
    const [ov, ch, cats] = await Promise.all([
      adminApi.overview(),
      adminApi.charts(),
      categoryApi.list()
    ])
    overview.value = ov
    charts.value = ch
    categoryCount.value = (cats || []).length
  } finally {
    loading.value = false
  }
})
</script>

<style scoped>
.cards {
  margin-bottom: 6px;
}

.stat-card {
  margin-bottom: 14px;
  text-align: center;
}

.stat-card :deep(.el-card__body) {
  padding: 14px 10px;
}

.stat-value {
  font-size: 26px;
  font-weight: 700;
  line-height: 1.2;
}

.stat-label {
  color: #8a94a6;
  font-size: 12.5px;
  margin-top: 4px;
}
</style>
