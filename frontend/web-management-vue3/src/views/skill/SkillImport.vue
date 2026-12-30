<template>
  <div class="skill-import-page">
    <div class="page-header">
      <div class="left">
        <el-button @click="goBack">返回</el-button>
        <h2>导入 Skill 包</h2>
      </div>
      <div class="right">
        <el-button :loading="saving" @click="handleSave(false)">保存 Skill</el-button>
        <el-button type="primary" :loading="saving" @click="handleSave(true)">
          保存并发布
        </el-button>
      </div>
    </div>

    <div class="tip-bar">导入并编辑 Skill，供对话 Agent 挂载使用。</div>

    <div class="layout">
      <!-- 左侧：上传 + 文件树 -->
      <div class="left-panel">
        <div class="panel-title">上传的Skill工具包名称</div>

        <el-upload
          drag
          :auto-upload="false"
          :show-file-list="false"
          accept=".zip"
          :on-change="handleFileChange"
          class="upload-box"
        >
          <el-icon class="el-icon--upload"><UploadFilled /></el-icon>
          <div class="el-upload__text">拖拽 zip 到此处，或<em>点击上传</em></div>
        </el-upload>

        <div v-if="uploading" class="uploading">
          <el-icon class="is-loading"><Loading /></el-icon>
          <span>解压解析中...</span>
        </div>

        <div class="pkg-name" v-if="pkgName">
          <el-icon><FolderOpened /></el-icon>
          <span>{{ pkgName }}</span>
        </div>

        <div class="tree-toolbar">
          <el-input
            v-model="treeKeyword"
            placeholder="请输入关键词"
            clearable
            size="small"
          />
        </div>

        <div class="tree-wrapper">
          <el-tree
            v-if="treeData.length"
            ref="treeRef"
            :data="treeData"
            :props="treeProps"
            node-key="path"
            default-expand-all
            :filter-node-method="filterNode"
            :expand-on-click-node="false"
            @node-click="handleNodeClick"
          >
            <template #default="{ data }">
              <span class="tree-node" :class="{ active: data.path === skillMdPath }">
                <el-icon>
                  <Folder v-if="data.isDir" />
                  <Document v-else />
                </el-icon>
                <span class="node-name">{{ data.name }}</span>
              </span>
            </template>
          </el-tree>
          <el-empty v-else description="请先上传 Skill 包" :image-size="70" />
        </div>
      </div>

      <!-- 右侧：编辑 Skill.md 表单 -->
      <div class="right-panel">
        <div class="panel-title-row">
          <span class="panel-title">编辑Skill.md</span>
          <el-button size="small" type="primary" plain @click="reparseContent">
            从 Skill.md 重新解析
          </el-button>
        </div>

        <el-form
          ref="formRef"
          :model="form"
          :rules="rules"
          label-position="top"
          class="skill-form"
        >
          <el-form-item label="名称(name)" prop="name">
            <el-input v-model="form.name" placeholder="Skill名称" />
          </el-form-item>

          <el-form-item label="描述(description)" prop="description">
            <el-input
              v-model="form.description"
              type="textarea"
              :rows="4"
              placeholder="Skill描述，告诉Agent什么时候使用这个Skill（必须包含功能说明与触发条件）"
            />
          </el-form-item>

          <el-form-item label="环境要求(compatibility)" prop="compatibility">
            <el-input
              v-model="form.compatibility"
              placeholder="Skill中脚本运行所需要的环境要求"
            />
          </el-form-item>

          <el-form-item label="自定义元数据(metadata)" prop="metadata">
            <el-input
              v-model="form.metadata"
              placeholder="Skill中作者、版本等数据"
            />
          </el-form-item>

          <el-form-item label="示例(example)" prop="example">
            <el-input
              v-model="form.example"
              type="textarea"
              :rows="4"
              placeholder="告诉 Agent 这个 Skill 该如何使用"
            />
          </el-form-item>

          <el-form-item label="版本(version)" prop="version">
            <el-input v-model="form.version" placeholder="1.0.0" />
          </el-form-item>

          <el-form-item label="Skill.md 原始内容" prop="content">
            <el-input
              v-model="form.content"
              type="textarea"
              :rows="10"
              placeholder="上传后自动显示 Skill.md 内容，可继续编辑"
            />
          </el-form-item>

          <el-form-item label="公开" prop="is_public">
            <el-switch v-model="form.is_public" />
          </el-form-item>
        </el-form>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { nextTick, reactive, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import {
  UploadFilled,
  Loading,
  Folder,
  FolderOpened,
  Document
} from '@element-plus/icons-vue'
import { createSkill, publishSkill, uploadZip } from '@/api/skill'
import { validateSkillMetadata } from '@/utils/skill'

const router = useRouter()

const uploading = ref(false)
const saving = ref(false)
const pkgName = ref('')
const packagePath = ref('')
const skillMdPath = ref('')
const treeData = ref<any[]>([])
const treeKeyword = ref('')
const treeRef = ref()

const treeProps = {
  children: 'children',
  label: 'name'
}

const formRef = ref<FormInstance>()

const form = reactive({
  name: '',
  description: '',
  content: '',
  source_type: 'EXTERNAL',
  package_path: '' as string | null,
  version: '1.0.0',
  compatibility: '',
  metadata: '',
  example: '',
  is_public: false
})

const rules: FormRules = {
  name: [{ required: true, message: '请输入 Skill 名称', trigger: 'blur' }],
  description: [{ required: true, message: '请输入 Skill 描述', trigger: 'blur' }],
  version: [{ required: true, message: '请输入版本号', trigger: 'blur' }]
}

watch(treeKeyword, (val) => {
  treeRef.value?.filter(val)
})

function filterNode(value: string, data: any) {
  if (!value) return true
  const kw = value.toLowerCase()
  return (
    String(data.name || '').toLowerCase().includes(kw) ||
    String(data.path || '').toLowerCase().includes(kw)
  )
}

function parseSkillMdContent(md: string, fallbackName = '') {
  const res = {
    name: '',
    description: '',
    version: '1.0.0',
    compatibility: '',
    metadata: '',
    example: ''
  }
  if (!md || !md.trim()) return res

  let text = md.replace(/^\uFEFF/, '').replace(/\r\n/g, '\n').replace(/\r/g, '\n').trim()
  if (!text.includes('\n') && text.includes('\\n')) {
    text = text.replace(/\\n/g, '\n')
  }

  const lines = text.split('\n')
  let firstHeading = ''
  const scanLimit = Math.min(lines.length, 40)

  for (let i = 0; i < scanLimit; i++) {
    const raw = (lines[i] ?? '').trim()
    if (!raw) continue
    if (/^\\*-{3,}$/.test(raw)) continue

    if (raw.startsWith('#')) {
      if (!firstHeading) {
        firstHeading = raw.replace(/^#+\s*/, '').trim()
      }
      break
    }

    const idx = raw.indexOf(':')
    if (idx <= 0) continue
    const key = raw.slice(0, idx).trim().toLowerCase()
    let val = raw.slice(idx + 1).trim()
    if ((val.startsWith('"') && val.endsWith('"')) || (val.startsWith("'") && val.endsWith("'"))) {
      val = val.slice(1, -1)
    }

    if (key === 'name' || key === 'title') res.name = val
    else if (key === 'description') res.description = val
    else if (key === 'version') res.version = val
    else if (key === 'compatibility') res.compatibility = val
    else if (key === 'metadata') res.metadata = val
    else if (key === 'example') res.example = val
  }

  if (!res.name && firstHeading) res.name = firstHeading
  if (!res.name) {
    const m = text.match(/^#\s+(.+)$/m)
    if (m && m[1]) res.name = m[1].trim()
  }

  if (!res.description) {
    for (const raw of text.split('\n')) {
      const t = raw.trim()
      if (!t) continue
      if (/^\\*-{3,}$/.test(t)) continue
      if (t.startsWith('#')) continue
      if (t.startsWith('```')) continue
      if (/^(name|title|version|description|compatibility|metadata|example)\s*:/i.test(t)) continue
      res.description = t
      break
    }
  }

  if (!res.name) res.name = fallbackName || '外部导入 Skill'
  if (!res.description) res.description = res.name + ' 技能'
  return res
}

function fillFormFromResult(data: any) {
  const parsed = data?.parsed || data || {}
  form.name = parsed.name || ''
  form.description = parsed.description || ''
  form.version = parsed.version || '1.0.0'
  form.compatibility = parsed.compatibility || ''
  form.metadata = parsed.metadata || ''
  form.example = parsed.example || ''
  form.content = data?.skillMdContent || ''
  form.source_type = 'EXTERNAL'
  form.package_path = data?.package_path || null
  packagePath.value = data?.package_path || ''
  skillMdPath.value = data?.skillMdPath || ''
}

function reparseContent() {
  if (!form.content || !form.content.trim()) {
    ElMessage.warning('Skill.md 内容为空')
    return
  }
  const parsed = parseSkillMdContent(form.content, pkgName.value)
  form.name = parsed.name
  form.description = parsed.description
  form.version = parsed.version || '1.0.0'
  form.compatibility = parsed.compatibility
  form.metadata = parsed.metadata
  form.example = parsed.example
  ElMessage.success('已根据 Skill.md 重新解析')
}

async function handleFileChange(uploadFile: any) {
  const raw: File | undefined = uploadFile?.raw
  if (!raw) return
  if (!raw.name.toLowerCase().endsWith('.zip')) {
    ElMessage.warning('请上传 .zip 格式的 Skill 包')
    return
  }

  uploading.value = true
  treeData.value = []
  try {
    const data: any = await uploadZip(raw)
    pkgName.value = raw.name.replace(/\.zip$/i, '')
    treeData.value = data?.tree || []
    fillFormFromResult(data)
    await nextTick()
    treeRef.value?.filter(treeKeyword.value)
    ElMessage.success('上传并解析成功')
  } catch (e) {
    console.error('上传失败:', e)
  } finally {
    uploading.value = false
  }
}

function handleNodeClick(data: any) {
  if (data.isDir) return
  if (String(data.name || '').toLowerCase() === 'skill.md') {
    ElMessage.success('当前已展示 Skill.md 内容')
  } else {
    ElMessage.info('简化版仅回填 Skill.md，其他文件已随包保存')
  }
}

async function handleSave(publish: boolean) {
  if (!packagePath.value && !form.content) {
    ElMessage.warning('请先上传 Skill 包')
    return
  }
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
  let id: number
  try {
    const payload = {
      ...form,
      source_type: 'EXTERNAL',
      package_path: packagePath.value || form.package_path || null
    }
    id = await createSkill(payload)
  } catch (e) {
    console.error('保存失败:', e)
    saving.value = false
    return
  }

  if (!publish) {
    ElMessage.success('导入保存成功')
    router.push('/skill')
    saving.value = false
    return
  }

  try {
    await publishSkill(id)
    ElMessage.success('导入并发布成功')
    router.push('/skill')
  } catch (e) {
    console.error('发布失败:', e)
    ElMessage.warning('已保存，但发布失败，即将进入编辑页重试发布')
    router.replace(`/skill/${id}/edit`)
  } finally {
    saving.value = false
  }
}

function goBack() {
  router.push('/skill')
}
</script>

<style scoped>
.skill-import-page {
  padding: 20px;
  max-width: 1400px;
  margin: 0 auto;
}
.page-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 12px;
}
.page-header .left {
  display: flex;
  align-items: center;
  gap: 12px;
}

.page-header h2 {
  margin: 0;
  font-size: 22px;
  font-weight: 700;
  color: var(--text-primary);
  letter-spacing: -0.02em;
}

.tip-bar {
  background: var(--brand-soft);
  border: 1px solid var(--brand-border);
  border-radius: 10px;
  padding: 10px 14px;
  font-size: 13px;
  color: var(--brand-deep);
  margin-bottom: 16px;
}

.layout {
  display: grid;
  grid-template-columns: 340px 1fr;
  gap: 16px;
}

.left-panel,
.right-panel {
  background: var(--surface-card);
  backdrop-filter: var(--glass-blur);
  -webkit-backdrop-filter: var(--glass-blur);
  border: 1px solid var(--glass-border);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-sm);
  padding: 18px 20px;
}

.panel-title {
  font-size: 15px;
  font-weight: 600;
  color: var(--text-primary);
  margin-bottom: 12px;
}

.panel-title-row {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 14px;
  padding-bottom: 12px;
  border-bottom: 1px solid #f1f5f9;
}

.panel-title-row .panel-title {
  margin-bottom: 0;
}

.upload-box {
  margin-bottom: 12px;
}

.uploading {
  display: flex;
  align-items: center;
  gap: 6px;
  color: var(--brand);
  font-size: 13px;
  margin-bottom: 8px;
}

.pkg-name {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 13px;
  font-weight: 500;
  color: var(--text-primary);
  margin-bottom: 10px;
}

.tree-toolbar {
  margin-bottom: 10px;
}

.tree-wrapper {
  border: 1px solid var(--app-border);
  background: var(--surface-subtle);
  border-radius: 10px;
  padding: 8px;
  min-height: 420px;
  max-height: 620px;
  overflow: auto;
}

.tree-node {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  font-size: 13px;
  color: var(--text-body);
}

.tree-node.active {
  color: var(--brand);
  font-weight: 600;
}

.node-name {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  max-width: 220px;
}

.skill-form :deep(.el-form-item__label) {
  font-weight: 500;
  color: var(--text-body);
}
</style>
