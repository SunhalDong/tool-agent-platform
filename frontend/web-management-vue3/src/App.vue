<script setup lang="ts">
import { computed } from 'vue'
import { RouterLink, RouterView, useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import {
  ChatDotRound,
  Collection,
  Connection,
  Cpu,
  InfoFilled,
  SwitchButton,
} from '@element-plus/icons-vue'
import { useAuthStore } from '@/stores/auth'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const isLoginPage = computed(() => route.path === '/login')

async function handleLogout() {
  await auth.logout()
  ElMessage.success('已退出登录')
  router.replace('/login')
}
</script>

<template>
  <RouterView v-if="isLoginPage" />
  <div v-else class="app-shell">
    <header class="app-header">
      <RouterLink to="/agents" class="brand">
        <span class="brand-mark">AI</span>
        <div class="brand-info">
          <span class="brand-text">智能体开发与工具集成平台</span>
          <span class="brand-sub">Agent Studio · MCP &amp; Skills</span>
        </div>
      </RouterLink>
      <nav class="top-nav" aria-label="主导航">
        <RouterLink
          to="/agents"
          class="nav-item"
          :class="{ active: route.path.startsWith('/agents') }"
        >
          <el-icon><Cpu /></el-icon>
          <span>Agent 管理</span>
        </RouterLink>
        <RouterLink
          to="/conversation"
          class="nav-item"
          :class="{ active: route.path.startsWith('/conversation') || route.path.startsWith('/chat') }"
        >
          <el-icon><ChatDotRound /></el-icon>
          <span>对话管理</span>
        </RouterLink>
        <RouterLink
          to="/mcp"
          class="nav-item"
          :class="{ active: route.path.startsWith('/mcp') }"
        >
          <el-icon><Connection /></el-icon>
          <span>MCP 服务管理</span>
        </RouterLink>
        <RouterLink
          to="/skill"
          class="nav-item"
          :class="{ active: route.path.startsWith('/skill') }"
        >
          <el-icon><Collection /></el-icon>
          <span>Skills 管理</span>
        </RouterLink>
        <RouterLink
          to="/about"
          class="nav-item"
          :class="{ active: route.path.startsWith('/about') }"
        >
          <el-icon><InfoFilled /></el-icon>
          <span>关于</span>
        </RouterLink>
      </nav>
      <div class="header-user">
        <div class="user-pill">
          <span class="user-avatar">{{ auth.avatarText }}</span>
          <span>{{ auth.displayName }}</span>
        </div>
        <el-button text size="small" class="logout-btn" :icon="SwitchButton" @click="handleLogout">
          退出
        </el-button>
      </div>
    </header>
    <main class="app-main">
      <RouterView />
    </main>
  </div>
</template>
