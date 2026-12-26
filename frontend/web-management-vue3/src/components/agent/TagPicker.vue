<script setup lang="ts">
import { computed, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { Plus } from '@element-plus/icons-vue'
import { createAgentTag } from '@/api/agent'
import type { TagVO } from '@/api/agent'

const props = withDefaults(
  defineProps<{
    modelValue: number[]
    tags: TagVO[]
    max?: number
  }>(),
  { max: 5 },
)

const emit = defineEmits<{
  'update:modelValue': [value: number[]]
  'tag-created': [tag: TagVO]
}>()

const selected = computed({
  get: () => props.modelValue,
  set: (value: number[]) => emit('update:modelValue', value),
})

const newTagName = ref('')
const creating = ref(false)

async function createTag() {
  const name = newTagName.value.trim()
  if (!name) {
    ElMessage.warning('请输入标签名称')
    return
  }
  if (name.length > 50) {
    ElMessage.warning('标签名称不能超过50个字符')
    return
  }
  creating.value = true
  try {
    const tag = await createAgentTag(name)
    if (!props.tags.some((item) => item.id === tag.id)) {
      emit('tag-created', tag)
    }
    const next = [...props.modelValue]
    if (!next.includes(tag.id) && next.length < props.max) {
      next.push(tag.id)
      emit('update:modelValue', next)
    }
    newTagName.value = ''
    ElMessage.success('标签已就绪')
  } catch {
    // http 拦截器已经给出错误提示
  } finally {
    creating.value = false
  }
}
</script>

<template>
  <div class="tag-picker">
    <el-select
      v-model="selected"
      multiple
      filterable
      :multiple-limit="max"
      :placeholder="`最多选择 ${max} 个标签`"
      style="width: 100%"
    >
      <el-option v-for="tag in tags" :key="tag.id" :label="tag.name" :value="tag.id" />
    </el-select>
    <div class="tag-create-row">
      <el-input
        v-model="newTagName"
        maxlength="50"
        placeholder="新建标签名称"
        size="small"
        @keyup.enter="createTag"
      />
      <el-button size="small" type="primary" plain :icon="Plus" :loading="creating" @click="createTag">
        新建
      </el-button>
    </div>
  </div>
</template>

<style scoped>
.tag-picker {
  width: 100%;
}

.tag-create-row {
  display: flex;
  gap: 8px;
  margin-top: 8px;
}
</style>
