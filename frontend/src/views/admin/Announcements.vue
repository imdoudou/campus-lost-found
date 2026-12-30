<template>
  <div>
    <div class="section-title">
      <el-icon><Bell /></el-icon> 公告维护
    </div>

    <el-card shadow="never">
      <div class="flex-between" style="margin-bottom: 12px">
        <span class="muted">公告展示在首页顶部；上传广告图后会在首页以横幅广告位轮播，可用于商业推广</span>
        <el-button type="primary" @click="open()">
          <el-icon><Plus /></el-icon> 新增公告
        </el-button>
      </div>
      <el-table :data="list" v-loading="loading">
        <el-table-column prop="id" label="ID" width="52" />
        <el-table-column label="广告图" width="96">
          <template #default="{ row }">
            <el-image v-if="row.imageUrl" :src="resolveFileUrl(row.imageUrl)"
                      :preview-src-list="[resolveFileUrl(row.imageUrl)]" preview-teleported
                      fit="cover" class="thumb" />
            <span v-else class="muted">无</span>
          </template>
        </el-table-column>
        <el-table-column prop="title" label="标题" min-width="170" show-overflow-tooltip />
        <el-table-column prop="content" label="内容" min-width="200" show-overflow-tooltip />
        <el-table-column label="状态" width="80">
          <template #default="{ row }">
            <el-tag size="small" :type="row.status === 1 ? 'success' : 'info'">
              {{ row.status === 1 ? '已发布' : '已下架' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="createTime" label="发布时间" width="130" />
        <el-table-column label="操作" width="168" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="open(row)">编辑</el-button>
            <el-button link :type="row.status === 1 ? 'warning' : 'success'" @click="toggle(row)">
              {{ row.status === 1 ? '下架' : '发布' }}
            </el-button>
            <el-button link type="danger" @click="remove(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-pagination v-if="total > 0" class="pager" background layout="prev, pager, next, total"
                     :total="total" :current-page="page" :page-size="10" @current-change="onPage" />
    </el-card>

    <el-dialog v-model="dialog" :title="form.id ? '编辑公告' : '新增公告'" width="620px">
      <el-form :model="form" label-width="80px">
        <el-form-item label="标题">
          <el-input v-model="form.title" maxlength="100" placeholder="请输入公告标题" />
        </el-form-item>
        <el-form-item label="内容">
          <el-input v-model="form.content" type="textarea" :rows="5" maxlength="2000" show-word-limit
                    placeholder="请输入公告内容" />
        </el-form-item>
        <el-form-item label="广告图">
          <div class="cover">
            <div v-if="form.imageUrl" class="cover-preview">
              <img :src="resolveFileUrl(form.imageUrl)" alt="公告配图" />
              <el-icon class="cover-remove" @click="form.imageUrl = ''"><Delete /></el-icon>
            </div>
            <el-upload v-else :show-file-list="false" :http-request="uploadCover"
                       accept="image/jpeg,image/png,image/gif,image/webp">
              <div class="cover-add">
                <el-icon><Plus /></el-icon>
                <span>上传广告图</span>
              </div>
            </el-upload>
            <div class="muted cover-tip">
              选填。建议使用横幅比例（约 1200×300），会显示在首页顶部广告位；不传则只显示文字公告。
            </div>
          </div>
        </el-form-item>
        <el-form-item label="跳转链接">
          <el-input v-model="form.linkUrl" maxlength="255"
                    placeholder="选填，如 https://example.com（留空则点击广告图打开公告详情）" />
        </el-form-item>
        <el-form-item label="状态">
          <el-switch v-model="form.status" :active-value="1" :inactive-value="0"
                     active-text="发布" inactive-text="下架" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialog = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="save">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { announcementApi, fileApi } from '@/api'
import { resolveFileUrl } from '@/utils/file'

const list = ref([])
const total = ref(0)
const page = ref(1)
const loading = ref(false)
const dialog = ref(false)
const saving = ref(false)
const form = reactive({ id: null, title: '', content: '', imageUrl: '', linkUrl: '', status: 1 })

async function load() {
  loading.value = true
  try {
    const data = await announcementApi.page({ page: page.value, size: 10 })
    list.value = data.records
    total.value = data.total
  } finally {
    loading.value = false
  }
}

function onPage(p) {
  page.value = p
  load()
}

function open(row) {
  Object.assign(form, row
    ? {
        id: row.id,
        title: row.title,
        content: row.content,
        imageUrl: row.imageUrl || '',
        linkUrl: row.linkUrl || '',
        status: row.status
      }
    : { id: null, title: '', content: '', imageUrl: '', linkUrl: '', status: 1 })
  dialog.value = true
}

async function uploadCover(options) {
  try {
    const data = await fileApi.upload(options.file)
    form.imageUrl = data.path
    ElMessage.success('广告图上传成功')
    options.onSuccess(data)
  } catch (error) {
    ElMessage.error(error?.message || '图片上传失败')
    options.onError(error)
  }
}

async function save() {
  if (!form.title || !form.title.trim()) {
    ElMessage.warning('请填写公告标题')
    return
  }
  if (form.linkUrl && !/^https?:\/\//i.test(form.linkUrl.trim())) {
    ElMessage.warning('跳转链接需以 http:// 或 https:// 开头')
    return
  }
  saving.value = true
  try {
    await announcementApi.save({ ...form })
    ElMessage.success('保存成功')
    dialog.value = false
    load()
  } finally {
    saving.value = false
  }
}

async function toggle(row) {
  await announcementApi.updateStatus(row.id, row.status === 1 ? 0 : 1)
  ElMessage.success('状态已更新')
  load()
}

async function remove(row) {
  await ElMessageBox.confirm(`确定删除公告「${row.title}」吗？`, '提示', { type: 'warning' })
  await announcementApi.remove(row.id)
  ElMessage.success('删除成功')
  load()
}

onMounted(load)
</script>

<style scoped>
.pager {
  justify-content: center;
  margin-top: 14px;
}

.thumb {
  width: 84px;
  height: 40px;
  border-radius: 6px;
  border: 1px solid #eef0f4;
}

.cover {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.cover-preview {
  position: relative;
  width: 300px;
  height: 80px;
  border-radius: 8px;
  overflow: hidden;
  border: 1px solid #e4e7ed;
}

.cover-preview img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
}

.cover-remove {
  position: absolute;
  top: 4px;
  right: 4px;
  padding: 4px;
  border-radius: 50%;
  background: rgba(0, 0, 0, 0.55);
  color: #fff;
  cursor: pointer;
  font-size: 13px;
}

.cover-add {
  width: 300px;
  height: 80px;
  border: 1px dashed #c8cdd6;
  border-radius: 8px;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  color: #8a94a6;
  font-size: 13px;
  cursor: pointer;
  background: #fafbfd;
}

.cover-add:hover {
  border-color: #409eff;
  color: #409eff;
}

.cover-tip {
  font-size: 12px;
  line-height: 1.6;
}
</style>
