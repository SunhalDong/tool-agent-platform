<script setup lang="ts">
import { RouterLink, RouterView, useRoute } from 'vue-router'

const route = useRoute()
</script>

<template>
  <div class="app-shell">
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
        <span class="nav-item disabled" title="由其他模块负责">MCP 服务管理</span>
        <span class="nav-item disabled" title="由其他模块负责">Skills 管理</span>
        <RouterLink
          to="/about"
          class="nav-item"
          :class="{ active: route.path.startsWith('/about') }"
        >
          关于
        </RouterLink>
      </nav>
      <div class="header-user">
        <span class="user-avatar">孟</span>
        <span>开发账号</span>
      </div>
    </header>
    <main class="app-main">
      <RouterView />
    </main>
  </div>
</template>
