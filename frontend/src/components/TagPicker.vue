<template>
  <div class="tag-picker">
    <div v-for="group in groups" :key="group.key" class="tag-group">
      <span class="group-label">{{ group.label }}</span>
      <div class="tag-body">
        <el-checkbox-group :model-value="modelValue" @update:model-value="onChange">
          <el-checkbox-button v-for="tag in group.tags" :key="tag.id" :value="tag.id">
            {{ tag.name }}
          </el-checkbox-button>
        </el-checkbox-group>

        <!-- 自填标签：标签库里没有的颜色 / 品牌 / 场景 / 特征，用户可以自己补充 -->
        <template v-if="editing === group.key">
          <el-input ref="draftInput" v-model="draft" size="small" class="custom-input" maxlength="20"
                    :placeholder="`新增${group.label}`" @keyup.enter="confirmAdd(group.key)"
                    @keyup.esc="cancelAdd" @blur="cancelAdd" />
          <el-button size="small" type="primary" :loading="saving" @mousedown.prevent @click="confirmAdd(group.key)">
            添加
          </el-button>
        </template>
        <el-button v-else size="small" class="custom-btn" @click="startAdd(group.key)">
          <el-icon><Plus /></el-icon> 自填
        </el-button>
      </div>
    </div>

    <div class="muted hint">
      已选择 {{ modelValue.length }} 个标签。标签是本平台匹配推荐的核心依据，建议尽量选全颜色、品牌、场景等特征；
      列表里没有的，点右侧「自填」输入即可，系统会自动加入标签库并选中。
    </div>
  </div>
</template>

<script setup>
import { computed, nextTick, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { tagApi } from '@/api'

const props = defineProps({
  modelValue: { type: Array, default: () => [] }
})
const emit = defineEmits(['update:modelValue'])

const tags = ref([])
const editing = ref('')
const draft = ref('')
const saving = ref(false)
const draftInput = ref()

const GROUP_ORDER = ['COLOR', 'BRAND', 'SCENE', 'FEATURE']
const GROUP_LABELS = {
  COLOR: '颜色',
  BRAND: '品牌',
  SCENE: '场景',
  FEATURE: '特征'
}

/**
 * 四个分组固定展示，即使某个分组暂时没有标签也保留入口，
 * 否则用户无法在空分组下自填。
 */
const groups = computed(() => GROUP_ORDER.map((key) => ({
  key,
  label: GROUP_LABELS[key],
  tags: tags.value.filter((t) => (t.tagGroup || 'FEATURE') === key)
})))

function onChange(value) {
  emit('update:modelValue', value)
}

function startAdd(key) {
  editing.value = key
  draft.value = ''
  nextTick(() => {
    const el = Array.isArray(draftInput.value) ? draftInput.value[0] : draftInput.value
    el?.focus?.()
  })
}

function cancelAdd() {
  if (saving.value) {
    return
  }
  editing.value = ''
  draft.value = ''
}

async function confirmAdd(key) {
  const name = draft.value.trim()
  if (!name) {
    cancelAdd()
    return
  }
  if (saving.value) {
    return
  }
  saving.value = true
  try {
    const tag = await tagApi.createCustom({ name, tagGroup: key })
    const exists = tags.value.find((t) => t.id === tag.id)
    if (!exists) {
      tags.value.push({ id: tag.id, name: tag.name, tagGroup: tag.tagGroup || key })
    }
    if (!props.modelValue.includes(tag.id)) {
      emit('update:modelValue', [...props.modelValue, tag.id])
    }
    ElMessage.success(`已添加标签「${tag.name}」`)
    editing.value = ''
    draft.value = ''
  } finally {
    saving.value = false
  }
}

tagApi.list({ onlyEnabled: true }).then((data) => {
  tags.value = data || []
})
</script>

<style scoped>
.tag-group {
  display: flex;
  align-items: flex-start;
  gap: 12px;
  margin-bottom: 10px;
}

.group-label {
  flex: 0 0 44px;
  line-height: 32px;
  color: #606266;
  font-size: 13px;
}

.tag-body {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  flex: 1;
  min-width: 0;
}

.custom-input {
  width: 128px;
}

.custom-btn {
  border-style: dashed;
  color: #409eff;
}

.hint {
  margin-top: 6px;
}
</style>
