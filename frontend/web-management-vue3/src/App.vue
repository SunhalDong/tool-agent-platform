<script setup lang="ts">
import { computed, ref } from 'vue'
import { RouterView, useRoute } from 'vue-router'
import { ChatDotRound, Connection, MagicStick, User } from '@element-plus/icons-vue'

const route = useRoute()
const activeMenu = computed(() => (route.path.startsWith('/mcp') ? '/mcp' : route.path))
const pageTitle = computed(() => (route.meta.title as string) || 'MCP 服务管理')

// 演示身份（登录模块接入前的过渡方案）：
// id=1 管理员 = 平台账号，其下 MCP 为「平台内置 / 基础 MCP」；
// id=2 小王 = 普通用户，演示「用户 MCP」只能自己看到、自己管理。
// 选择结果写入 localStorage，http.ts 会统一带到请求头 X-User-Id。
const demoUsers = [
  { id: 1, name: '管理员', role: '平台账号 · 平台内置 MCP', initial: '管' },
  { id: 2, name: '小王', role: '普通用户 · 我的 MCP', initial: '王' },
]
const demoUserId = ref<number>(Number(localStorage.getItem('demoUserId') || '1'))
const currentUser = computed(() => demoUsers.find((u) => u.id === demoUserId.value) ?? demoUsers[0]!)

function switchDemoUser(value: number) {
  localStorage.setItem('demoUserId', String(value))
  window.location.reload()
}
</script>

<template>
  <el-container class="app-shell">
    <el-aside width="220px" class="app-aside">
      <div class="brand">
        <div class="brand-logo">A</div>
        <div class="brand-text">
          <strong title="智能体开发与工具集成平台">智能体开发平台</strong>
          <span>Agent · Tool · Skill</span>
        </div>
      </div>

      <div class="menu-label">工作台</div>
      <el-menu
        :default-active="activeMenu"
        router
        class="app-menu"
        background-color="transparent"
        text-color="#b8c4dc"
        active-text-color="#ffffff"
      >
        <el-menu-item index="/mcp">
          <el-icon><Connection /></el-icon>
          <span>MCP 服务</span>
          <span class="menu-badge">A3 · 李奕乐</span>
        </el-menu-item>
        <el-menu-item index="/agents" disabled>
          <el-icon><User /></el-icon>
          <span>Agent 管理</span>
          <span class="menu-soon">开发中</span>
        </el-menu-item>
        <el-menu-item index="/skills" disabled>
          <el-icon><MagicStick /></el-icon>
          <span>Skill 管理</span>
          <span class="menu-soon">开发中</span>
        </el-menu-item>
        <el-menu-item index="/chat" disabled>
          <el-icon><ChatDotRound /></el-icon>
          <span>对话</span>
          <span class="menu-soon">开发中</span>
        </el-menu-item>
      </el-menu>

      <div class="aside-footer">
        <div class="aside-dot"></div>
        <span>演示环境 · 本地 MySQL</span>
      </div>
    </el-aside>

    <el-container class="app-body">
      <el-header class="app-header">
        <div>
          <div class="header-title">{{ pageTitle }}</div>
          <div class="header-sub">智能体开发与工具集成平台 / {{ pageTitle }}</div>
        </div>
        <div class="header-right">
          <div class="header-identity" title="登录模块接入前用于演示「平台内置 MCP」与「用户自己的 MCP」的权限隔离">
            <span class="identity-label">演示身份</span>
            <el-select :model-value="demoUserId" size="small" style="width: 116px" @change="switchDemoUser">
              <el-option v-for="user in demoUsers" :key="user.id" :label="user.name" :value="user.id" />
            </el-select>
          </div>
          <div class="header-user">
            <el-avatar :size="30" class="header-avatar">{{ currentUser.initial }}</el-avatar>
            <div class="header-user-info">
              <span class="header-user-name">{{ currentUser.name }}</span>
              <span class="header-user-role">{{ currentUser.role }}</span>
            </div>
          </div>
        </div>
      </el-header>

      <el-main class="app-main">
        <RouterView />
      </el-main>
    </el-container>
  </el-container>
</template>

<style scoped>
.app-shell {
  height: 100vh;
  overflow: hidden;
}

.app-aside {
  display: flex;
  flex-direction: column;
  background:
    radial-gradient(circle at 20% 0%, rgba(79, 110, 247, 0.28), transparent 55%),
    linear-gradient(180deg, #1c2541 0%, #151c33 100%);
  color: #fff;
  padding: 18px 12px 16px;
}

.brand {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 4px 8px 22px;
}

.brand-logo {
  width: 36px;
  height: 36px;
  border-radius: 10px;
  background: linear-gradient(135deg, #6f8cff, #4f6ef7);
  display: flex;
  align-items: center;
  justify-content: center;
  font-weight: 700;
  font-size: 18px;
  color: #fff;
  box-shadow: 0 4px 12px rgba(79, 110, 247, 0.4);
  flex-shrink: 0;
}

.brand-text {
  display: flex;
  flex-direction: column;
  gap: 3px;
  min-width: 0;
}

.brand-text strong {
  font-size: 14px;
  font-weight: 600;
  line-height: 1.3;
  letter-spacing: 0.2px;
}

.brand-text span {
  font-size: 11px;
  color: #93a3c4;
  letter-spacing: 0.5px;
}

.menu-label {
  padding: 0 12px 8px;
  font-size: 11px;
  color: #7c8bab;
  letter-spacing: 1px;
}

.app-menu {
  border-right: none;
  background: transparent;
}

.app-menu :deep(.el-menu-item) {
  height: 44px;
  line-height: 44px;
  border-radius: 9px;
  margin-bottom: 4px;
  padding: 0 12px !important;
  font-size: 14px;
}

.app-menu :deep(.el-menu-item:hover) {
  background: rgba(255, 255, 255, 0.08);
}

.app-menu :deep(.el-menu-item.is-active) {
  background: linear-gradient(90deg, rgba(79, 110, 247, 0.95), rgba(79, 110, 247, 0.55));
  box-shadow: 0 6px 16px rgba(79, 110, 247, 0.28);
  font-weight: 600;
}

.app-menu :deep(.el-menu-item.is-disabled) {
  opacity: 0.55;
}

.menu-badge,
.menu-soon {
  margin-left: auto;
  font-size: 10px;
  line-height: 18px;
  padding: 0 6px;
  border-radius: 9px;
  background: rgba(255, 255, 255, 0.14);
  color: #dbe4f7;
}

.menu-soon {
  background: rgba(255, 255, 255, 0.08);
  color: #9aa9c5;
}

.aside-footer {
  margin-top: auto;
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 12px 10px 2px;
  font-size: 11px;
  color: #8494b3;
  border-top: 1px solid rgba(255, 255, 255, 0.08);
}

.aside-dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: #34d399;
  box-shadow: 0 0 0 3px rgba(52, 211, 153, 0.18);
}

.app-body {
  min-width: 0;
  background: var(--app-bg);
}

.app-header {
  height: 64px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  background: rgba(255, 255, 255, 0.86);
  backdrop-filter: blur(8px);
  border-bottom: 1px solid var(--app-border);
  padding: 0 26px;
}

.header-title {
  font-size: 15px;
  font-weight: 600;
  color: #111827;
}

.header-sub {
  font-size: 11px;
  color: #9ca3af;
  margin-top: 2px;
}

.header-user {
  display: flex;
  align-items: center;
  gap: 9px;
}

.header-right {
  display: flex;
  align-items: center;
  gap: 18px;
}

.header-identity {
  display: flex;
  align-items: center;
  gap: 8px;
  padding-right: 16px;
  border-right: 1px solid #e5e7eb;
}

.identity-label {
  font-size: 12px;
  color: #6b7280;
  white-space: nowrap;
}

.header-avatar {
  background: linear-gradient(135deg, #6f8cff, #4f6ef7);
  font-size: 13px;
  font-weight: 600;
}

.header-user-info {
  display: flex;
  flex-direction: column;
  line-height: 1.25;
}

.header-user-name {
  font-size: 13px;
  font-weight: 600;
}

.header-user-role {
  font-size: 11px;
  color: #9ca3af;
}

.app-main {
  padding: 22px 26px 30px;
  overflow-y: auto;
}
</style>
