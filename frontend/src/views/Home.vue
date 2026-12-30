<template>
  <div class="page">
    <!-- 公告 -->
    <el-card v-if="announcements.length" class="card" shadow="never">
      <div class="section-title">
        <el-icon><Bell /></el-icon> 平台公告
      </div>

      <!-- 广告位：只展示上传了配图的公告，可用于商业推广 -->
      <el-carousel v-if="ads.length" class="ad-carousel" height="180px" :interval="6000"
                   arrow="hover" indicator-position="none">
        <el-carousel-item v-for="item in ads" :key="'ad-' + item.id">
          <div class="ad" :style="{ backgroundImage: `url(${resolveFileUrl(item.imageUrl)})` }"
               @click="clickAd(item)">
            <img :src="resolveFileUrl(item.imageUrl)" :alt="item.title" />
            <span v-if="item.linkUrl" class="ad-link">了解详情 ›</span>
          </div>
        </el-carousel-item>
      </el-carousel>

      <el-carousel v-if="textAnnouncements.length > 1" height="42px" direction="vertical" :interval="5000"
                   indicator-position="none">
        <el-carousel-item v-for="item in textAnnouncements" :key="item.id">
          <div class="notice" @click="showAnnouncement(item)">
            <el-tag size="small" type="warning" effect="plain">公告</el-tag>
            <span class="notice-title">{{ item.title }}</span>
            <span class="muted">{{ String(item.createTime).slice(0, 10) }}</span>
          </div>
        </el-carousel-item>
      </el-carousel>
      <div v-else-if="textAnnouncements.length === 1" class="notice" @click="showAnnouncement(textAnnouncements[0])">
        <el-tag size="small" type="warning" effect="plain">公告</el-tag>
        <span class="notice-title">{{ textAnnouncements[0].title }}</span>
        <span class="muted">{{ String(textAnnouncements[0].createTime).slice(0, 10) }}</span>
      </div>
    </el-card>

    <!-- 公告详情（含配图） -->
    <el-dialog v-model="annVisible" :title="current.title" width="620px">
      <img v-if="current.imageUrl" :src="resolveFileUrl(current.imageUrl)" alt="公告配图" class="ann-image" />
      <div class="ann-content">{{ current.content }}</div>
      <template #footer>
        <el-link v-if="current.linkUrl" type="primary" :href="current.linkUrl" target="_blank" class="ann-link">
          查看详情
        </el-link>
        <el-button @click="annVisible = false">知道了</el-button>
      </template>
    </el-dialog>

    <!-- 检索区 -->
    <el-card class="card" shadow="never">
      <div class="section-title">
        <el-icon><Filter /></el-icon> 信息检索
      </div>
      <el-form :model="query" label-width="72px" class="filter-form">
        <el-row :gutter="12">
          <el-col :span="8">
            <el-form-item label="信息类型">
              <el-select v-model="query.postType" clearable placeholder="全部" style="width: 100%">
                <el-option label="寻物启事（失物）" value="LOST" />
                <el-option label="失物招领（招领）" value="FOUND" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="物品分类">
              <el-select v-model="query.categoryId" clearable placeholder="全部" style="width: 100%">
                <el-option v-for="c in categories" :key="c.id" :label="c.name" :value="c.id" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="标签">
              <el-select v-model="query.tagId" clearable filterable placeholder="按标签筛选" style="width: 100%">
                <el-option v-for="t in tags" :key="t.id" :label="t.name" :value="t.id" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="关键词">
              <el-input v-model="query.keyword" clearable placeholder="物品名称 / 描述 / 品牌 / 颜色"
                        @keyup.enter="search" />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="地点">
              <el-input v-model="query.place" clearable placeholder="如：图书馆、第二食堂" @keyup.enter="search" />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="发生时间">
              <el-date-picker v-model="dateRange" type="daterange" value-format="YYYY-MM-DD" start-placeholder="开始"
                              end-placeholder="结束" style="width: 100%" />
            </el-form-item>
          </el-col>
        </el-row>
        <div class="filter-actions">
          <el-radio-group v-model="query.orderBy" @change="search">
            <el-radio-button value="newest">最新发布</el-radio-button>
            <el-radio-button value="occur">按发生时间</el-radio-button>
            <el-radio-button value="hot">按热度</el-radio-button>
          </el-radio-group>
          <el-space>
            <el-button type="primary" @click="search">
              <el-icon><Search /></el-icon> 搜索
            </el-button>
            <el-button @click="reset">重置</el-button>
          </el-space>
        </div>
      </el-form>
    </el-card>

    <!-- 列表 -->
    <div class="flex-between list-head">
      <div class="section-title" style="margin: 0">
        <el-icon><List /></el-icon> 信息列表
        <span class="muted">（共 {{ total }} 条）</span>
      </div>
      <el-button type="primary" plain @click="router.push('/publish')">
        <el-icon><Plus /></el-icon> 我要发布
      </el-button>
    </div>

    <div v-loading="loading">
      <el-empty v-if="!loading && !list.length" description="没有找到符合条件的记录，换个条件试试" />
      <PostCard v-for="post in list" :key="post.id" :post="post" />
    </div>

    <el-pagination v-if="total > 0" class="pager" background layout="prev, pager, next, jumper, total"
                   :total="total" :current-page="query.page" :page-size="query.size"
                   @current-change="onPageChange" />
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { announcementApi, categoryApi, postApi, tagApi } from '@/api'
import PostCard from '@/components/PostCard.vue'
import { resolveFileUrl } from '@/utils/file'

const router = useRouter()

const announcements = ref([])
const categories = ref([])
const tags = ref([])
const list = ref([])
const total = ref(0)
const loading = ref(false)
const dateRange = ref([])
const annVisible = ref(false)
const current = ref({})

const query = reactive({
  page: 1,
  size: 5,
  postType: '',
  categoryId: null,
  tagId: null,
  keyword: '',
  place: '',
  orderBy: 'newest'
})

async function loadList() {
  loading.value = true
  try {
    const params = { ...query }
    if (dateRange.value && dateRange.value.length === 2) {
      params.startTime = `${dateRange.value[0]} 00:00:00`
      params.endTime = `${dateRange.value[1]} 23:59:59`
    }
    const data = await postApi.list(params)
    list.value = data.records
    total.value = data.total
  } finally {
    loading.value = false
  }
}

function search() {
  query.page = 1
  loadList()
}

function reset() {
  Object.assign(query, {
    page: 1,
    postType: '',
    categoryId: null,
    tagId: null,
    keyword: '',
    place: '',
    orderBy: 'newest'
  })
  dateRange.value = []
  loadList()
}

function onPageChange(page) {
  query.page = page
  loadList()
}

function showAnnouncement(item) {
  current.value = item || {}
  annVisible.value = true
}

/** 有配图的公告进广告位轮播，其余只显示文字条 */
const ads = computed(() => announcements.value.filter((a) => !!a.imageUrl))
const textAnnouncements = computed(() => announcements.value.filter((a) => !a.imageUrl))

/** 广告图点击：有跳转链接就开新窗口，没有则打开公告详情 */
function clickAd(item) {
  if (item.linkUrl) {
    window.open(item.linkUrl, '_blank', 'noopener')
    return
  }
  showAnnouncement(item)
}

watch(() => [query.postType, query.categoryId, query.tagId], search)

onMounted(async () => {
  const [anns, cats, tagList] = await Promise.all([
    announcementApi.list(3),
    categoryApi.list(true),
    tagApi.list({ onlyEnabled: true })
  ])
  announcements.value = anns
  categories.value = cats
  tags.value = tagList
  loadList()
})
</script>

<style scoped>
.ad-carousel {
  margin-bottom: 10px;
  border-radius: 8px;
  overflow: hidden;
  background: #eef4ff;
}

.ad {
  position: relative;
  width: 100%;
  height: 100%;
  cursor: pointer;
  background-position: center;
  background-size: cover;
  background-repeat: no-repeat;
}

/* 两侧用同一张图模糊铺底，图片本身按原比例完整显示，不裁掉文案 */
.ad::before {
  content: '';
  position: absolute;
  inset: 0;
  background: rgba(255, 255, 255, 0.34);
  -webkit-backdrop-filter: blur(18px);
  backdrop-filter: blur(18px);
}

.ad img {
  position: relative;
  z-index: 1;
  width: 100%;
  height: 100%;
  object-fit: contain;
  display: block;
}

.ad-link {
  position: absolute;
  z-index: 2;
  right: 10px;
  bottom: 10px;
  padding: 2px 12px;
  border-radius: 12px;
  color: #fff;
  font-size: 12px;
  line-height: 20px;
  background: rgba(0, 0, 0, 0.45);
  -webkit-backdrop-filter: blur(4px);
  backdrop-filter: blur(4px);
}

.ann-image {
  width: 100%;
  border-radius: 8px;
  margin-bottom: 12px;
  display: block;
}

.ann-content {
  color: #5a6472;
  font-size: 14px;
  line-height: 1.9;
  white-space: pre-wrap;
}

.ann-link {
  margin-right: 12px;
}

.notice {
  display: flex;
  align-items: center;
  gap: 10px;
  cursor: pointer;
  line-height: 42px;
  overflow: hidden;
}

.notice-title {
  flex: 1;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  color: #5a6472;
}

.notice-title:hover {
  color: #409eff;
}

.filter-actions {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 12px;
}

.list-head {
  margin: 4px 0 14px;
}

.pager {
  justify-content: center;
  margin-top: 18px;
}

:deep(.el-form-item) {
  margin-bottom: 14px;
}
</style>
