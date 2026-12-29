<template>
  <div class="skill-edit-page">
    <div class="header">
      <div class="left">
        <el-button @click="goBack">返回</el-button>
        <h2>{{ isEdit ? '编辑 Skill' : '新建 Skill' }}</h2>
      </div>
      <div class="actions">
        <el-button :loading="saving" @click="handleSave">保存</el-button>
      </div>
    </div>

    <el-form ref="formRef" :model="form" :rules="rules" label-width="120px" class="form">
      <el-form-item label="名称" prop="name">
        <el-input v-model="form.name" placeholder="技能名称" maxlength="100" show-word-limit />
      </el-form-item>

      <el-form-item label="描述" prop="description">
        <el-input
          v-model="form.description"
          type="textarea"
          :rows="3"
          placeholder="功能说明 + 触发条件（必填）"
          maxlength="500"
          show-word-limit
        />
      </el-form-item>

      <el-form-item label="版本" prop="version">
        <el-input v-model="form.version" placeholder="如 1.0.0" />
      </el-form-item>

      <el-form-item label="技能内容" prop="content">
        <el-input
          v-model="form.content"
          type="textarea"
          :rows="14"
          placeholder="Skill.md 内容（Markdown）"
        />
      </el-form-item>

      <el-form-item label="环境要求" prop="compatibility">
        <el-input
          v-model="form.compatibility"
          placeholder='如 {"runtime":"python","version":">=3.9"}'
        />
      </el-form-item>

      <el-form-item label="自定义元数据" prop="metadata">
        <el-input
          v-model="form.metadata"
          type="textarea"
          :rows="3"
          placeholder='JSON 格式，如 {"tags":["demo"]}'
        />
      </el-form-item>

      <el-form-item label="示例" prop="example">
        <el-input
          v-model="form.example"
          type="textarea"
          :rows="4"
          placeholder="复制或通过选择工具名称，告诉 Agent 这个工具该如何使用"
        />
      </el-form-item>

      <el-form-item label="公开" prop="is_public">
        <el-switch v-model="form.is_public" />
      </el-form-item>
    </el-form>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, computed, onMounted, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import { createSkill, updateSkill, getSkillDetail } from '@/api/skill'
import { validateSkillMetadata } from '@/utils/skill'

const route = useRoute()
const router = useRouter()
const formRef = ref<FormInstance>()
const saving = ref(false)

const isEdit = computed(() => !!route.params.id)

const form = reactive({
  name: '',
  description: '',
  content: '',
  source_type: 'INTERNAL',
  package_path: null as string | null,
  version: '1.0.0',
  compatibility: '',
  metadata: '',
  example: '',
  is_public: false
})

const rules: FormRules = {
  name: [{ required: true, message: '请输入技能名称', trigger: 'blur' }],
  description: [{ required: true, message: '请输入描述', trigger: 'blur' }],
  version: [{ required: true, message: '请输入版本号', trigger: 'blur' }]
}

function resetForm() {
  form.name = ''
  form.description = ''
  form.content = ''
  form.source_type = 'INTERNAL'
  form.package_path = null
  form.version = '1.0.0'
  form.compatibility = ''
  form.metadata = ''
  form.example = ''
  form.is_public = false
}

async function loadDetail() {
  try {
    const data: any = await getSkillDetail(String(route.params.id))
    if (!data) return

    form.name = data.name ?? ''
    form.description = data.description ?? ''
    form.content = data.content ?? ''
    form.source_type = data.source_type ?? 'INTERNAL'
    form.package_path = data.package_path ?? null
    form.version = data.version ?? '1.0.0'
    form.compatibility = data.compatibility ?? ''
    form.metadata = data.metadata ?? ''
    form.example = data.example ?? ''
    form.is_public = Boolean(data.isPublic ?? data.is_public)
  } catch (e) {
    console.error('加载详情失败:', e)
  }
}

function goBack() {
  router.push('/skill')
}

async function handleSave() {
  const metadataError = validateSkillMetadata(form.metadata)
  if (metadataError) {
    ElMessage.warning(metadataError)
    return
  }
  try {
    await formRef.value?.validate()
  } catch {
    return
  }

  saving.value = true
  try {
    const payload = { ...form }
    if (isEdit.value) {
      await updateSkill(String(route.params.id), payload)
    } else {
      await createSkill(payload)
    }
    ElMessage.success('保存成功')
    router.push('/skill')
  } catch (e) {
    console.error('保存失败:', e)
    ElMessage.error('保存失败')
  } finally {
    saving.value = false
  }
}

function initPage() {
  if (isEdit.value) {
    loadDetail()
  } else {
    resetForm()
    if (route.query.from_import === '1') {
      form.content = sessionStorage.getItem('import_skill_md') || ''
      form.package_path = sessionStorage.getItem('import_package_path') || null
      form.source_type = 'EXTERNAL'
      sessionStorage.removeItem('import_skill_md')
      sessionStorage.removeItem('import_package_path')
    }
  }
}

onMounted(initPage)

watch(
  () => route.params.id,
  () => {
    initPage()
  }
)
</script>

<style scoped>
.skill-edit-page {
  max-width: 980px;
  margin: 0 auto;
}

.header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
  margin-bottom: 18px;
}

.left {
  display: flex;
  align-items: center;
  gap: 12px;
}

.left h2 {
  margin: 0;
  font-size: 22px;
  font-weight: 700;
  color: var(--text-primary);
  letter-spacing: -0.02em;
}

.actions {
  display: flex;
  gap: 8px;
}

.form {
  background: var(--surface-card);
  backdrop-filter: var(--glass-blur);
  -webkit-backdrop-filter: var(--glass-blur);
  border: 1px solid var(--glass-border);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-sm);
  padding: 24px 28px 14px;
}
</style>
