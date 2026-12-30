<template>
  <div>
    <div class="section-title">
      <el-icon><Collection /></el-icon> 分类与标签管理
    </div>

    <el-row :gutter="18">
      <!-- 物品分类 -->
      <el-col :span="12">
        <el-card shadow="never">
          <div class="flex-between" style="margin-bottom: 12px">
            <b>物品分类</b>
            <el-button type="primary" size="small" @click="openCategory()">
              <el-icon><Plus /></el-icon> 新增分类
            </el-button>
          </div>
          <el-table :data="categories" v-loading="loading.categories" size="small">
            <el-table-column prop="id" label="ID" width="60" />
            <el-table-column prop="name" label="分类名称" min-width="110" />
            <el-table-column prop="sort" label="排序" width="70" />
            <el-table-column label="状态" width="80">
              <template #default="{ row }">
                <el-tag size="small" :type="row.status === 1 ? 'success' : 'info'">
                  {{ row.status === 1 ? '启用' : '停用' }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="120">
              <template #default="{ row }">
                <el-button link type="primary" @click="openCategory(row)">编辑</el-button>
                <el-button link type="danger" @click="removeCategory(row)">删除</el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-card>
      </el-col>

      <!-- 标签库 -->
      <el-col :span="12">
        <el-card shadow="never">
          <div class="flex-between" style="margin-bottom: 12px">
            <b>标签库（匹配核心依据）</b>
            <el-button type="primary" size="small" @click="openTag()">
              <el-icon><Plus /></el-icon> 新增标签
            </el-button>
          </div>
          <el-table :data="tags" v-loading="loading.tags" size="small">
            <el-table-column prop="id" label="ID" width="60" />
            <el-table-column prop="name" label="标签名称" min-width="100" />
            <el-table-column label="分组" width="90">
              <template #default="{ row }">
                <el-tag size="small" effect="plain">{{ groupText(row.tagGroup) }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="状态" width="80">
              <template #default="{ row }">
                <el-tag size="small" :type="row.status === 1 ? 'success' : 'info'">
                  {{ row.status === 1 ? '启用' : '停用' }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="120">
              <template #default="{ row }">
                <el-button link type="primary" @click="openTag(row)">编辑</el-button>
                <el-button link type="danger" @click="removeTag(row)">删除</el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-card>
      </el-col>
    </el-row>

    <el-dialog v-model="categoryDialog" :title="categoryForm.id ? '编辑分类' : '新增分类'" width="440px">
      <el-form :model="categoryForm" label-width="90px">
        <el-form-item label="分类名称">
          <el-input v-model="categoryForm.name" placeholder="例如：电子产品" />
        </el-form-item>
        <el-form-item label="排序号">
          <el-input-number v-model="categoryForm.sort" :min="0" :max="999" />
        </el-form-item>
        <el-form-item label="状态">
          <el-switch v-model="categoryForm.status" :active-value="1" :inactive-value="0" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="categoryDialog = false">取消</el-button>
        <el-button type="primary" @click="saveCategory">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="tagDialog" :title="tagForm.id ? '编辑标签' : '新增标签'" width="440px">
      <el-form :model="tagForm" label-width="90px">
        <el-form-item label="标签名称">
          <el-input v-model="tagForm.name" placeholder="例如：黑色 / 小米 / 图书馆" />
        </el-form-item>
        <el-form-item label="标签分组">
          <el-select v-model="tagForm.tagGroup" style="width: 100%">
            <el-option label="颜色" value="COLOR" />
            <el-option label="品牌" value="BRAND" />
            <el-option label="场景" value="SCENE" />
            <el-option label="特征" value="FEATURE" />
          </el-select>
        </el-form-item>
        <el-form-item label="排序号">
          <el-input-number v-model="tagForm.sort" :min="0" :max="999" />
        </el-form-item>
        <el-form-item label="状态">
          <el-switch v-model="tagForm.status" :active-value="1" :inactive-value="0" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="tagDialog = false">取消</el-button>
        <el-button type="primary" @click="saveTag">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { categoryApi, tagApi } from '@/api'

const categories = ref([])
const tags = ref([])
const loading = reactive({ categories: false, tags: false })

const categoryDialog = ref(false)
const tagDialog = ref(false)

const categoryForm = reactive({ id: null, name: '', sort: 0, status: 1 })
const tagForm = reactive({ id: null, name: '', tagGroup: 'FEATURE', sort: 0, status: 1 })

async function loadCategories() {
  loading.categories = true
  try {
    categories.value = await categoryApi.list(false)
  } finally {
    loading.categories = false
  }
}

async function loadTags() {
  loading.tags = true
  try {
    tags.value = await tagApi.list({ onlyEnabled: false })
  } finally {
    loading.tags = false
  }
}

function openCategory(row) {
  Object.assign(categoryForm, row ? { ...row } : { id: null, name: '', sort: 0, status: 1 })
  categoryDialog.value = true
}

function openTag(row) {
  Object.assign(tagForm, row ? { ...row } : { id: null, name: '', tagGroup: 'FEATURE', sort: 0, status: 1 })
  tagDialog.value = true
}

async function saveCategory() {
  if (!categoryForm.name || !categoryForm.name.trim()) {
    ElMessage.warning('请填写分类名称')
    return
  }
  await categoryApi.save({ ...categoryForm })
  ElMessage.success('保存成功')
  categoryDialog.value = false
  loadCategories()
}

async function saveTag() {
  if (!tagForm.name || !tagForm.name.trim()) {
    ElMessage.warning('请填写标签名称')
    return
  }
  await tagApi.save({ ...tagForm })
  ElMessage.success('保存成功')
  tagDialog.value = false
  loadTags()
}

async function removeCategory(row) {
  await ElMessageBox.confirm(`确定删除分类「${row.name}」吗？若该分类下仍有物品记录将无法删除。`, '提示',
    { type: 'warning' })
  await categoryApi.remove(row.id)
  ElMessage.success('删除成功')
  loadCategories()
}

async function removeTag(row) {
  await ElMessageBox.confirm(
    `确定删除标签「${row.name}」吗？删除后会同时解除它与所有物品记录的关联，可能影响已有匹配结果。`,
    '警告',
    { type: 'warning' }
  )
  await tagApi.remove(row.id)
  ElMessage.success('删除成功')
  loadTags()
}

function groupText(group) {
  const map = { COLOR: '颜色', BRAND: '品牌', SCENE: '场景', FEATURE: '特征' }
  return map[group] || group
}

onMounted(() => {
  loadCategories()
  loadTags()
})
</script>
