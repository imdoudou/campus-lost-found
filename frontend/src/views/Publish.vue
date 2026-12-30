<template>
  <div class="page">
    <el-page-header :content="isEdit ? '修改信息' : '发布信息'" @back="router.back()" class="back" />

    <el-card class="card" shadow="never" v-loading="loading">
      <el-alert type="info" :closable="false" class="tip">
        请尽量完整填写物品类别、颜色、品牌、地点、时间与<b>标签</b>。标签是本平台匹配推荐的核心依据，
        标签越完整，系统推荐的候选记录越准确。信息提交后需等待管理员审核。
      </el-alert>

      <el-form ref="formRef" :model="form" :rules="rules" label-width="110px" class="form">
        <el-form-item label="信息类型" prop="postType">
          <el-radio-group v-model="form.postType" :disabled="isEdit">
            <el-radio-button value="LOST">寻物启事（我丢了东西）</el-radio-button>
            <el-radio-button value="FOUND">失物招领（我捡到东西）</el-radio-button>
          </el-radio-group>
          <div class="muted hint">
            失物记录用于发布寻物信息并接收线索；招领记录用于接收认领申请，两者在系统中的处理方式不同。
          </div>
        </el-form-item>

        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="物品分类" prop="categoryId">
              <el-select v-model="form.categoryId" placeholder="请选择分类" style="width: 100%">
                <el-option v-for="c in categories" :key="c.id" :label="c.name" :value="c.id" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="物品名称" prop="title">
              <el-input v-model="form.title" maxlength="100" placeholder="例如：黑色小米蓝牙耳机" />
            </el-form-item>
          </el-col>
        </el-row>

        <el-form-item :label="isLost ? '丢失地点' : '拾获地点'" prop="place">
          <el-input v-model="form.place" maxlength="100" placeholder="例如：图书馆三楼自习区（粒度越细越利于匹配）" />
        </el-form-item>

        <el-form-item :label="isLost ? '丢失时间' : '拾获时间'" prop="occurTime">
          <el-date-picker v-model="form.occurTime" type="datetime" value-format="YYYY-MM-DD HH:mm:ss"
                          placeholder="请选择时间" style="width: 320px" />
        </el-form-item>

        <el-row :gutter="16">
          <el-col :span="8">
            <el-form-item label="颜色" prop="color">
              <el-input v-model="form.color" clearable maxlength="30" placeholder="可直接输入，如：藏青色" />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="品牌" prop="brand">
              <el-input v-model="form.brand" clearable maxlength="30" placeholder="可直接输入，如：小米（选填）" />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="型号" prop="modelNo">
              <el-input v-model="form.modelNo" clearable maxlength="30" placeholder="选填" />
            </el-form-item>
          </el-col>
        </el-row>
        <div class="muted hint" style="margin: -6px 0 14px 110px">
          颜色与品牌可直接输入文字，不受标签库限制；下方「物品标签」里没有的选项，点「自填」补充后会自动加入标签库。
        </div>

        <el-form-item label="外观描述" prop="description">
          <el-input v-model="form.description" type="textarea" :rows="4" maxlength="1000" show-word-limit
                    placeholder="请描述物品的外观特征、使用痕迹、附件等，描述越具体越便于匹配与核验" />
        </el-form-item>

        <el-form-item label="物品标签" prop="tagIds">
          <TagPicker v-model="form.tagIds" />
        </el-form-item>

        <el-form-item label="物品图片">
          <ImageUploader v-model="form.images" />
        </el-form-item>

        <el-form-item label="联系方式" prop="contact">
          <el-input v-model="form.contact" maxlength="100" placeholder="手机号 / 微信 / 邮箱，仅对本人与管理员可见"
                    style="max-width: 420px" />
        </el-form-item>

        <el-form-item label="核验特征" prop="secretFeature">
          <el-input v-model="form.secretFeature" type="textarea" :rows="3" maxlength="500" show-word-limit
                    placeholder="仅用于认领核验的不公开特征，例如：右耳塞贴有卡通贴纸、杯底刻有姓名首字母。该内容不会出现在公开列表与匹配结果中。" />
        </el-form-item>

        <el-form-item>
          <el-space>
            <el-button type="primary" :loading="submitting" @click="submit">
              {{ isEdit ? '保存修改' : '提交信息' }}
            </el-button>
            <el-button @click="router.back()">取消</el-button>
          </el-space>
        </el-form-item>
      </el-form>
    </el-card>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { categoryApi, postApi } from '@/api'
import TagPicker from '@/components/TagPicker.vue'
import ImageUploader from '@/components/ImageUploader.vue'

const route = useRoute()
const router = useRouter()

const formRef = ref()
const categories = ref([])
const loading = ref(false)
const submitting = ref(false)

const form = reactive({
  id: null,
  postType: 'LOST',
  categoryId: null,
  title: '',
  description: '',
  color: '',
  brand: '',
  modelNo: '',
  place: '',
  occurTime: '',
  contact: '',
  secretFeature: '',
  tagIds: [],
  images: []
})

const isEdit = computed(() => !!route.params.id)
const isLost = computed(() => form.postType === 'LOST')

const rules = {
  postType: [{ required: true, message: '请选择信息类型', trigger: 'change' }],
  categoryId: [{ required: true, message: '请选择物品分类', trigger: 'change' }],
  title: [{ required: true, message: '请填写物品名称', trigger: 'blur' }],
  place: [{ required: true, message: '请填写地点', trigger: 'blur' }],
  occurTime: [{ required: true, message: '请选择时间', trigger: 'change' }],
  description: [{ required: true, message: '请填写外观描述', trigger: 'blur' }],
  tagIds: [{
    required: true,
    validator: (rule, value, callback) => {
      if (!value || value.length === 0) {
        callback(new Error('请至少选择 1 个物品标签'))
      } else {
        callback()
      }
    },
    trigger: 'change'
  }]
}

async function submit() {
  await formRef.value.validate()
  submitting.value = true
  try {
    const payload = { ...form }
    if (isEdit.value) {
      await postApi.update(payload)
      ElMessage.success('修改已提交，需重新审核')
    } else {
      await postApi.create(payload)
      ElMessage.success('信息已提交，请等待管理员审核')
    }
    router.push({ name: 'center', query: { tab: 'myPosts' } })
  } finally {
    submitting.value = false
  }
}

onMounted(async () => {
  categories.value = await categoryApi.list(true)
  if (isEdit.value) {
    loading.value = true
    try {
      const detail = await postApi.detail(Number(route.params.id))
      Object.assign(form, {
        id: detail.id,
        postType: detail.postType,
        categoryId: detail.categoryId,
        title: detail.title,
        description: detail.description,
        color: detail.color || '',
        brand: detail.brand || '',
        modelNo: detail.modelNo || '',
        place: detail.place,
        occurTime: String(detail.occurTime || '').replace('T', ' ').slice(0, 19),
        contact: detail.contact || '',
        secretFeature: detail.secretFeature || '',
        tagIds: (detail.tags || []).map((t) => t.id),
        images: detail.images || []
      })
    } finally {
      loading.value = false
    }
  }
})
</script>

<style scoped>
.back {
  margin-bottom: 16px;
}

.tip {
  margin-bottom: 18px;
}

.form {
  max-width: 940px;
}

.hint {
  margin-top: 4px;
}
</style>
