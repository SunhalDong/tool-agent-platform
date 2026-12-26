<script setup lang="ts">
import { RouterLink, RouterView } from 'vue-router'
</script>

<template>
  <div class="app-shell">
    <header class="app-header">
      <div class="app-brand">智能体平台</div>
      <nav class="app-nav">
        <RouterLink to="/conversation">对话管理</RouterLink>
        <RouterLink to="/about">关于</RouterLink>
      </nav>
    </header>
    <main class="app-main">
      <RouterView />
    </main>
  </div>
</template>

<style scoped>
.app-shell {
  min-height: 100vh;
  display: flex;
  flex-direction: column;
  background: #f2f3f5;
}

.app-header {
  height: 48px;
  padding: 0 20px;
  background: #1d1e1f;
  color: #fff;
  display: flex;
  align-items: center;
  gap: 24px;
}

.app-brand {
  font-size: 16px;
  font-weight: 600;
}

.app-nav {
  display: flex;
  gap: 16px;
}

.app-nav a {
  color: rgba(255, 255, 255, 0.78);
  text-decoration: none;
  font-size: 14px;
}

.app-nav a.router-link-active {
  color: #409eff;
  font-weight: 500;
}

.app-main {
  flex: 1;
  padding: 12px 16px;
  box-sizing: border-box;
}
</style>
