<script setup lang="ts">
import { computed } from 'vue'
import { RouterLink, RouterView, useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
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
      <div class="brand">
        <span class="brand-mark">AI</span>
        <span class="brand-text">智能体开发与工具集成平台</span>
      </div>
      <nav class="top-nav" aria-label="主导航">
        <RouterLink
          to="/agents"
          class="nav-item"
          :class="{ active: route.path.startsWith('/agents') }"
        >
          Agent 管理
        </RouterLink>
        <RouterLink
          to="/conversation"
          class="nav-item"
          :class="{ active: route.path.startsWith('/conversation') || route.path.startsWith('/chat') }"
        >
          对话管理
        </RouterLink>
        <RouterLink
          to="/mcp"
          class="nav-item"
          :class="{ active: route.path.startsWith('/mcp') }"
        >
          MCP 服务管理
        </RouterLink>
        <RouterLink
          to="/skill"
          class="nav-item"
          :class="{ active: route.path.startsWith('/skill') }"
        >
          Skills 管理
        </RouterLink>
        <RouterLink
          to="/about"
          class="nav-item"
          :class="{ active: route.path.startsWith('/about') }"
        >
          关于
        </RouterLink>
      </nav>
      <div class="header-user">
        <span class="user-avatar">{{ auth.avatarText }}</span>
        <span>{{ auth.displayName }}</span>
        <el-button text size="small" @click="handleLogout">退出登录</el-button>
      </div>
    </header>
    <main class="app-main">
      <RouterView />
    </main>
  </div>
</template>
