<script setup lang="ts">
import { useRouter } from 'vue-router'
import { ChatDotRound, Collection, Connection, Cpu } from '@element-plus/icons-vue'

const router = useRouter()

const modules = [
  {
    eyebrow: '01 · ORCHESTRATION',
    title: 'Agent 智能体编排',
    desc: '可视化配置系统提示词、大模型厂商与参数（温度、Top P、深度思考），挂载 MCP 工具与 Skill 并在编辑页实时试聊调试。',
    icon: Cpu,
    tone: 'indigo',
    path: '/agents',
    action: '进入 Agent 管理',
  },
  {
    eyebrow: '02 · WORKSPACE',
    title: '对话管理工作台',
    desc: '按 Agent 分组管理多会话，支持 SSE 流式输出、停止生成、消息点赞/点踩，右侧独立面板透明呈现 Skill 与 MCP 调用轨迹。',
    icon: ChatDotRound,
    tone: 'blue',
    path: '/conversation',
    action: '进入对话工作台',
  },
  {
    eyebrow: '03 · PROTOCOL',
    title: 'MCP 服务管理',
    desc: '支持 STDIO、SSE 与 Streamable HTTP 协议接入与连接测试，一键同步工具清单并按工具粒度向 Agent 精细授权。',
    icon: Connection,
    tone: 'amber',
    path: '/mcp',
    action: '进入 MCP 管理',
  },
  {
    eyebrow: '04 · SKILLS',
    title: 'Skills 技能管理',
    desc: '支持在线编写与标准 ZIP 技能包导入解析，管理公开/私密与启停状态，在对话时按序动态注入系统提示词。',
    icon: Collection,
    tone: 'emerald',
    path: '/skill',
    action: '进入 Skills 管理',
  },
]

const stackItems = [
  { label: '前端架构', value: 'Vue 3 + TypeScript + Vite + Pinia + Element Plus' },
  { label: '后端架构', value: 'Spring Boot 3 + Spring AI + MyBatis-Plus + MySQL 9' },
  { label: '工具协议', value: 'Model Context Protocol (MCP Java SDK 0.17 · STDIO / SSE / HTTP)' },
  { label: '模型接入', value: 'DeepSeek / OpenAI-Compatible 流式对话与工具调用闭环' },
]
</script>

<template>
  <div class="about-page">
    <section class="panel about-hero">
      <div class="hero-copy">
        <div class="hero-badge">Agent Studio Platform</div>
        <h1>智能体开发与工具集成平台</h1>
        <p>
          面向教学与团队研发场景打造的轻量级 AI 智能体工作台，打通「智能体编排 → MCP 工具接入 → Skill 规则注入 → 流式对话与调用追踪」完整闭环。
        </p>
      </div>
      <div class="hero-actions">
        <el-button type="primary" size="large" @click="router.push('/agents')">
          进入 Agent 管理
        </el-button>
        <el-button size="large" @click="router.push('/conversation')">
          打开对话工作台
        </el-button>
      </div>
    </section>

    <section class="module-grid">
      <article v-for="item in modules" :key="item.title" class="panel module-card">
        <div class="module-card-head">
          <div class="module-icon" :class="item.tone">
            <el-icon><component :is="item.icon" /></el-icon>
          </div>
          <span class="module-eyebrow">{{ item.eyebrow }}</span>
        </div>
        <h3>{{ item.title }}</h3>
        <p>{{ item.desc }}</p>
        <el-button text type="primary" class="module-link" @click="router.push(item.path)">
          {{ item.action }} →
        </el-button>
      </article>
    </section>

    <section class="panel stack-card">
      <h2>技术架构一览</h2>
      <div class="stack-grid">
        <div v-for="row in stackItems" :key="row.label" class="stack-item">
          <span class="stack-label">{{ row.label }}</span>
          <span class="stack-value">{{ row.value }}</span>
        </div>
      </div>
    </section>
  </div>
</template>

<style scoped>
.about-page {
  max-width: 1120px;
  margin: 0 auto;
  display: flex;
  flex-direction: column;
  gap: 18px;
}

.about-hero {
  padding: 28px 30px;
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 20px;
  background:
    radial-gradient(circle at 92% 18%, var(--orb-1), transparent 44%),
    var(--surface-card);
}

.hero-copy {
  min-width: 0;
  flex: 1;
}

.hero-actions {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 10px;
  flex-shrink: 0;
}

.module-card-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
}

.module-eyebrow {
  font-size: 11px;
  font-weight: 700;
  letter-spacing: 0.06em;
  color: var(--text-faint);
}

.hero-badge {
  display: inline-flex;
  align-items: center;
  padding: 4px 10px;
  border-radius: 999px;
  background: var(--brand-soft);
  color: var(--brand);
  font-size: 12px;
  font-weight: 600;
  margin-bottom: 12px;
}

.about-hero h1 {
  font-size: 24px;
  font-weight: 700;
  color: var(--text-primary);
  letter-spacing: -0.02em;
}

.about-hero p {
  margin-top: 10px;
  max-width: 760px;
  font-size: 14px;
  line-height: 1.7;
  color: var(--text-secondary);
}

.module-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 16px;
}

.module-card {
  padding: 20px 22px;
  display: flex;
  flex-direction: column;
  gap: 10px;
  animation: about-card-enter 260ms var(--ease-out) both;
  transition:
    transform 180ms var(--ease-out),
    box-shadow 180ms var(--ease-out),
    border-color var(--duration-fast) ease;
}

.module-card:nth-child(2) { animation-delay: 45ms; }
.module-card:nth-child(3) { animation-delay: 85ms; }
.module-card:nth-child(4) { animation-delay: 120ms; }

@keyframes about-card-enter {
  from {
    opacity: 0;
    transform: translateY(8px);
  }
  to {
    opacity: 1;
    transform: translateY(0);
  }
}

@media (hover: hover) and (pointer: fine) {
  .module-card:hover {
    transform: translateY(-2px);
    border-color: var(--brand-border);
    box-shadow: var(--shadow-md);
  }
}

@media (prefers-reduced-motion: reduce) {
  .module-card {
    animation: none;
  }

  .module-card:hover {
    transform: none;
  }
}

.module-icon {
  width: 38px;
  height: 38px;
  flex-shrink: 0;
  border-radius: 10px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-size: 18px;
}

.module-icon.indigo {
  background: var(--brand-soft);
  color: var(--brand);
}

.module-icon.blue {
  background: rgba(6, 182, 212, 0.14);
  color: #0891b2;
}

.module-icon.amber {
  background: rgba(245, 158, 11, 0.14);
  color: #d97706;
}

.module-icon.emerald {
  background: rgba(16, 185, 129, 0.14);
  color: #059669;
}

.module-card h3 {
  font-size: 15px;
  font-weight: 600;
  color: var(--text-primary);
}

.module-card p {
  font-size: 13px;
  line-height: 1.65;
  color: var(--text-secondary);
  flex: 1;
}

.module-link {
  align-self: flex-start;
  padding-left: 0;
  font-size: 13px;
}

.stack-card {
  padding: 22px 24px;
}

.stack-card h2 {
  font-size: 16px;
  font-weight: 600;
  color: var(--text-primary);
  margin-bottom: 14px;
}

.stack-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
}

.stack-item {
  padding: 12px 14px;
  border-radius: 10px;
  background: var(--surface-subtle);
  border: 1px solid #edf1f7;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.stack-label {
  font-size: 12px;
  font-weight: 600;
  color: var(--app-muted);
}

.stack-value {
  font-size: 13px;
  color: var(--text-primary);
}

@media (max-width: 760px) {
  .module-grid,
  .stack-grid {
    grid-template-columns: 1fr;
  }
}
</style>
