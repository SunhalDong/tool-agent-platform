<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ArrowLeft, ChatDotRound } from '@element-plus/icons-vue'
import { getAgentDetail } from '@/api/agent'
import type { AgentDetailVO } from '@/api/agent'
import {
  AGENT_STATUS,
  agentStatusLabel,
  agentStatusTagType,
  agentTypeLabel,
} from '@/constants/agent'
import { formatAgentDate } from '@/utils/agent'

const route = useRoute()
const router = useRouter()
const loading = ref(false)
const errorMessage = ref('')
const detail = ref<AgentDetailVO | null>(null)
const draftInput = ref('')

const agentId = computed<number | null>(() => {
  const raw = route.query.agentId
  if (typeof raw !== 'string' || !raw.trim()) return null
  const parsed = Number(raw)
  return Number.isFinite(parsed) ? parsed : null
})

async function loadDetail() {
  if (agentId.value == null) return
  loading.value = true
  errorMessage.value = ''
  try {
    detail.value = await getAgentDetail(agentId.value)
  } catch {
    detail.value = null
    errorMessage.value = '无法读取该 Agent，可能不存在或当前用户无权访问。'
  } finally {
    loading.value = false
  }
}

function useSuggestedQuestion(question: string) {
  draftInput.value = question
}

function goAgents() {
  router.push('/agents')
}

onMounted(loadDetail)
</script>

<template>
  <div class="chat-entry-page">
    <div class="page-heading">
      <div>
        <h1>对话</h1>
        <p>Agent 管理模块的对话入口已打通：从 Agent 列表点击“对话”或编辑页点击“进入对话”会带 agentId 跳转到这里。</p>
      </div>
      <el-button :icon="ArrowLeft" @click="goAgents">返回 Agent 管理</el-button>
    </div>

    <div v-if="agentId == null" class="panel empty-state">
      <el-empty description="未指定 Agent">
        <el-button type="primary" @click="goAgents">去 Agent 管理选择</el-button>
      </el-empty>
    </div>

    <div v-else v-loading="loading" class="chat-entry-body">
      <div v-if="errorMessage" class="panel empty-state">
        <el-empty :description="errorMessage">
          <el-button type="primary" @click="goAgents">返回 Agent 管理</el-button>
        </el-empty>
      </div>

      <template v-else-if="detail">
        <section class="panel chat-preview-card">
          <div class="agent-summary">
            <img v-if="detail.avatar" :src="detail.avatar" :alt="detail.name" class="summary-avatar-img" />
            <span v-else class="summary-avatar">{{ (detail.name || 'A').slice(0, 1) }}</span>
            <div class="summary-main">
              <div class="summary-title">
                <h2>{{ detail.name }}</h2>
                <el-tag :type="agentStatusTagType(detail.status)" effect="light" round>
                  {{ agentStatusLabel(detail.status) }}
                </el-tag>
                <el-tag v-if="detail.publishedVersion" type="success" effect="plain">
                  {{ detail.publishedVersion }}
                </el-tag>
              </div>
              <p>{{ detail.description || '暂无简介' }}</p>
              <div class="summary-meta">
                <span>{{ agentTypeLabel(detail.agentType) }}</span>
                <span>拥有人：{{ detail.ownerName || '-' }}</span>
                <span v-if="detail.publishedAt">发布于 {{ formatAgentDate(detail.publishedAt) }}</span>
              </div>
            </div>
          </div>

          <div v-if="detail.status !== AGENT_STATUS.PUBLISHED" class="unpublished-alert">
            这个 Agent 当前还是{{ agentStatusLabel(detail.status) }}状态，发布后才能正式用于对话。请先返回编辑页点击“发布版本”。
          </div>

          <div class="preview-area">
            <div class="preview-opening">
              <div class="preview-small-label">开场白</div>
              <div class="preview-bubble-large">
                {{ detail.openingMessage || '该 Agent 暂无开场白。' }}
              </div>
            </div>
            <div v-if="detail.suggestedQuestions && detail.suggestedQuestions.length" class="preview-suggestions">
              <div class="preview-small-label">推荐问题</div>
              <div class="suggestion-list">
                <button
                  v-for="(question, index) in detail.suggestedQuestions"
                  :key="index"
                  type="button"
                  class="suggestion-chip"
                  @click="useSuggestedQuestion(question)"
                >
                  {{ question }}
                </button>
              </div>
            </div>
            <div class="chat-input-demo">
              <el-input
                v-model="draftInput"
                type="textarea"
                :rows="3"
                placeholder="对话输入框（对话模块接入后可用）"
              />
              <el-button type="primary" disabled :icon="ChatDotRound">发送（待对话模块接入）</el-button>
            </div>
          </div>

          <div class="binding-summary">
            <div>
              <span class="summary-label">已挂载 MCP 服务</span>
              <div class="summary-tags">
                <el-tag v-for="server in detail.mcpServers" :key="server.id" size="small" effect="plain">
                  {{ server.name }}
                </el-tag>
                <span v-if="detail.mcpServers.length === 0" class="muted">暂无</span>
              </div>
            </div>
            <div>
              <span class="summary-label">已挂载 Skill</span>
              <div class="summary-tags">
                <el-tag v-for="skill in detail.skills" :key="skill.skillId" size="small" effect="plain" type="info">
                  {{ skill.name }}
                </el-tag>
                <span v-if="detail.skills.length === 0" class="muted">暂无</span>
              </div>
            </div>
            <div>
              <span class="summary-label">已授权工具</span>
              <div class="summary-tags">
                <el-tag v-for="tool in detail.tools" :key="tool.toolId" size="small" effect="plain" type="success">
                  {{ tool.name }}
                </el-tag>
                <span v-if="detail.tools.length === 0" class="muted">暂无</span>
              </div>
            </div>
          </div>
        </section>

        <section class="panel notice-panel">
          <el-alert
            title="对话页占位说明"
            type="info"
            :closable="false"
            show-icon
          >
            <p>Agent 管理模块的 P0“对话入口”已经完成：路由为 <code>/chat?agentId={{ detail.id }}</code>，目标 Agent 已正确选中并展示配置。</p>
            <p>实际发送消息、模型调用及工具/技能调用展示由对话模块负责人接入；接入时替换本页面组件即可，无需改动 Agent 列表和编辑页的“对话/进入对话”按钮。</p>
          </el-alert>
          <el-button @click="goAgents" :icon="ArrowLeft" style="margin-top: 16px">返回 Agent 管理</el-button>
        </section>
      </template>
    </div>
  </div>
</template>

<style scoped>
.chat-entry-page {
  display: flex;
  flex-direction: column;
  gap: 18px;
}

.page-heading {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 16px;
  padding: 6px 2px 0;
}

.page-heading h1 {
  font-size: 26px;
  font-weight: 700;
  color: #111827;
}

.page-heading p {
  margin-top: 6px;
  color: #6b7280;
  font-size: 13px;
  line-height: 1.6;
}

.panel {
  background: #ffffff;
  border: 1px solid #e9ecf5;
  border-radius: 14px;
  box-shadow: 0 4px 20px rgba(24, 39, 75, 0.035);
}

.empty-state {
  padding: 40px 0;
}

.chat-entry-body {
  display: grid;
  grid-template-columns: minmax(0, 1.3fr) minmax(300px, 0.7fr);
  gap: 18px;
  align-items: start;
}

.chat-preview-card {
  padding: 24px;
}

.agent-summary {
  display: flex;
  gap: 14px;
  align-items: center;
}

.summary-avatar,
.summary-avatar-img {
  width: 56px;
  height: 56px;
  border-radius: 14px;
  flex-shrink: 0;
}

.summary-avatar {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  background: linear-gradient(135deg, #eef2ff, #e9e7ff);
  color: #4f46e5;
  font-size: 21px;
  font-weight: 700;
}

.summary-avatar-img {
  object-fit: cover;
}

.summary-title {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
}

.summary-title h2 {
  font-size: 21px;
  color: #111827;
}

.summary-main p {
  margin-top: 5px;
  color: #5f6b80;
  font-size: 13px;
  line-height: 1.7;
}

.summary-meta {
  display: flex;
  flex-wrap: wrap;
  gap: 14px;
  margin-top: 6px;
  color: #9aa3b5;
  font-size: 12px;
}

.unpublished-alert {
  margin-top: 16px;
  padding: 10px 14px;
  border-radius: 8px;
  background: #fff7e8;
  color: #a56a12;
  font-size: 13px;
  line-height: 1.7;
}

.preview-area {
  margin-top: 22px;
  padding: 18px;
  border-radius: 12px;
  background: #f8f9fd;
  border: 1px solid #edf0f8;
}

.preview-small-label {
  margin-bottom: 8px;
  color: #8e98ab;
  font-size: 12px;
}

.preview-bubble-large {
  padding: 12px 14px;
  border-radius: 4px 12px 12px 12px;
  background: #ffffff;
  color: #3e4a61;
  line-height: 1.75;
  white-space: pre-wrap;
  word-break: break-word;
}

.preview-suggestions {
  margin-top: 16px;
}

.suggestion-list {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.suggestion-chip {
  border: 1px solid #e0e4f1;
  border-radius: 16px;
  background: #fff;
  color: #525f78;
  font-size: 12px;
  padding: 6px 12px;
  cursor: pointer;
  font-family: inherit;
}

.suggestion-chip:hover {
  border-color: #4f46e5;
  color: #4f46e5;
}

.chat-input-demo {
  display: flex;
  gap: 10px;
  align-items: flex-end;
  margin-top: 18px;
}

.chat-input-demo .el-button {
  flex-shrink: 0;
}

.binding-summary {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 14px;
  margin-top: 20px;
  padding-top: 18px;
  border-top: 1px solid #eef0f6;
}

.summary-label {
  display: block;
  margin-bottom: 8px;
  color: #8e98ab;
  font-size: 12px;
}

.summary-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.notice-panel {
  padding: 20px;
}

.notice-panel p {
  margin: 4px 0;
  line-height: 1.7;
  font-size: 13px;
}

.muted {
  color: #a0a8b8;
}

@media (max-width: 1080px) {
  .chat-entry-body {
    grid-template-columns: 1fr;
  }

  .binding-summary {
    grid-template-columns: 1fr;
  }
}
</style>
