<template>
  <div class="image-uploader">
    <div class="grid">
      <div v-for="(path, index) in list" :key="path" class="thumb">
        <img :src="path" alt="物品图片" />
        <el-icon class="remove" @click="removeAt(index)"><Delete /></el-icon>
      </div>
      <el-upload
        v-if="list.length < limit"
        :show-file-list="false"
        :http-request="doUpload"
        accept="image/jpeg,image/png,image/gif,image/webp"
      >
        <div class="add">
          <el-icon><Plus /></el-icon>
          <span>上传图片</span>
        </div>
      </el-upload>
    </div>
    <div class="muted tip">
      最多 {{ limit }} 张，支持 JPG / PNG / GIF / WEBP，单张不超过 5MB。服务端会校验文件真实类型并生成安全文件名。
    </div>
  </div>
</template>

<script setup>
import { computed, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { fileApi } from '@/api'

const props = defineProps({
  modelValue: { type: Array, default: () => [] },
  limit: { type: Number, default: 5 }
})
const emit = defineEmits(['update:modelValue'])

const uploading = ref(false)
const list = computed(() => props.modelValue || [])

async function doUpload(options) {
  if (uploading.value) {
    return
  }
  uploading.value = true
  try {
    const data = await fileApi.upload(options.file)
    emit('update:modelValue', [...list.value, data.path])
    ElMessage.success('图片上传成功')
    options.onSuccess(data)
  } catch (error) {
    ElMessage.error(error?.message || '图片上传失败')
    options.onError(error)
  } finally {
    uploading.value = false
  }
}

function removeAt(index) {
  const next = [...list.value]
  next.splice(index, 1)
  emit('update:modelValue', next)
}
</script>

<style scoped>
.grid {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
}

.thumb {
  position: relative;
  width: 100px;
  height: 100px;
  border-radius: 8px;
  overflow: hidden;
  border: 1px solid #e4e7ed;
}

.thumb img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
}

.remove {
  position: absolute;
  top: 2px;
  right: 2px;
  padding: 3px;
  border-radius: 50%;
  background: rgba(0, 0, 0, 0.55);
  color: #fff;
  cursor: pointer;
  font-size: 13px;
}

.add {
  width: 100px;
  height: 100px;
  border: 1px dashed #c8cdd6;
  border-radius: 8px;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 4px;
  color: #8a94a6;
  font-size: 12px;
  cursor: pointer;
  background: #fafbfd;
}

.add:hover {
  border-color: #409eff;
  color: #409eff;
}

.tip {
  margin-top: 8px;
}
</style>
