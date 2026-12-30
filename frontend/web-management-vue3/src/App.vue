<script setup lang="ts">
import { computed, ref } from 'vue'
import { RouterLink, RouterView, useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import {
  ChatDotRound,
  Collection,
  Connection,
  Cpu,
  DArrowLeft,
  DArrowRight,
  InfoFilled,
  SwitchButton,
} from '@element-plus/icons-vue'
import { useAuthStore } from '@/stores/auth'
import ThemeSwitcher from '@/components/ThemeSwitcher.vue'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()

const isLoginPage = computed(() => route.path === '/login')
const isFullBleedPage = computed(
  () => route.path.startsWith('/conversation') || route.path.startsWith('/chat'),
)

const SIDEBAR_KEY = 'appSidebarCollapsed'
const collapsed = ref(
  (() => {
    try {
      return window.localStorage.getItem(SIDEBAR_KEY) === '1'
    } catch {
      return false
    }
  })(),
)

function toggleSidebar() {
  collapsed.value = !collapsed.value
  try {
    window.localStorage.setItem(SIDEBAR_KEY, collapsed.value ? '1' : '0')
  } catch {
    // ignore storage errors
  }
}

const navGroups = [
  {
    label: '工作空间',
    items: [
      {
        to: '/agents',
        label: 'Agent 管理',
        icon: Cpu,
        match: (p: string) => p.startsWith('/agents'),
      },
      {
        to: '/conversation',
        label: '对话工作台',
        icon: ChatDotRound,
        match: (p: string) => p.startsWith('/conversation') || p.startsWith('/chat'),
      },
    ],
  },
  {
    label: '能力生态',
    items: [
      {
        to: '/mcp',
        label: 'MCP 服务',
        icon: Connection,
        match: (p: string) => p.startsWith('/mcp'),
      },
      {
        to: '/skill',
        label: 'Skills 技能',
        icon: Collection,
        match: (p: string) => p.startsWith('/skill'),
      },
    ],
  },
  {
    label: '系统',
    items: [
      {
        to: '/about',
        label: '关于平台',
        icon: InfoFilled,
        match: (p: string) => p.startsWith('/about'),
      },
    ],
  },
]

const flatNavItems = navGroups.flatMap((g) => g.items)

async function handleLogout() {
  await auth.logout()
  ElMessage.success('已退出登录')
  router.replace('/login')
}
</script>

<template>
  <RouterView v-if="isLoginPage" />
  <div v-else class="app-shell" :class="{ 'is-collapsed': collapsed }">
    <!-- 桌面端：macOS / Linear 风格左侧悬浮磨砂导航轨 -->
    <aside class="app-sidebar" aria-label="主导航侧边栏">
      <div class="sidebar-brand-row">
        <RouterLink to="/agents" class="brand" :title="collapsed ? 'Agent Studio' : undefined">
          <span class="brand-mark">AI</span>
          <div v-if="!collapsed" class="brand-info">
            <span class="brand-text">Agent Studio</span>
            <span class="brand-sub">智能体与工具集成平台</span>
          </div>
        </RouterLink>
        <button
          type="button"
          class="sidebar-collapse-btn"
          :title="collapsed ? '展开侧边栏' : '收起侧边栏'"
          :aria-label="collapsed ? '展开侧边栏' : '收起侧边栏'"
          @click="toggleSidebar"
        >
          <el-icon>
            <DArrowRight v-if="collapsed" />
            <DArrowLeft v-else />
          </el-icon>
        </button>
      </div>

      <nav class="sidebar-nav" aria-label="功能导航">
        <div v-for="group in navGroups" :key="group.label" class="nav-group">
          <div v-if="!collapsed" class="nav-group-label">{{ group.label }}</div>
          <div v-else class="nav-group-divider" />
          <RouterLink
            v-for="item in group.items"
            :key="item.to"
            :to="item.to"
            class="nav-item"
            :class="{ active: item.match(route.path) }"
            :title="collapsed ? item.label : undefined"
          >
            <span class="nav-active-bar" aria-hidden="true" />
            <el-icon class="nav-icon"><component :is="item.icon" /></el-icon>
            <span v-if="!collapsed" class="nav-label">{{ item.label }}</span>
          </RouterLink>
        </div>
      </nav>

      <div class="sidebar-footer">
        <div class="sidebar-theme-row">
          <ThemeSwitcher :compact="collapsed" placement="top-left" />
        </div>
        <div class="sidebar-user-card" :class="{ compact: collapsed }">
          <div class="sidebar-user-info" :title="auth.displayName">
            <span class="user-avatar">{{ auth.avatarText }}</span>
            <div v-if="!collapsed" class="user-meta">
              <span class="user-name">{{ auth.displayName }}</span>
              <span class="user-role">Workspace Ready</span>
            </div>
          </div>
          <button
            type="button"
            class="icon-logout-btn"
            title="退出登录"
            aria-label="退出登录"
            @click="handleLogout"
          >
            <el-icon><SwitchButton /></el-icon>
          </button>
        </div>
      </div>
    </aside>

    <!-- 移动端 / 窄屏回退顶部导航 -->
    <header class="mobile-header">
      <RouterLink to="/agents" class="brand">
        <span class="brand-mark">AI</span>
        <span class="brand-text">Agent Studio</span>
      </RouterLink>
      <nav class="mobile-nav" aria-label="移动导航">
        <RouterLink
          v-for="item in flatNavItems"
          :key="item.to"
          :to="item.to"
          class="mobile-nav-item"
          :class="{ active: item.match(route.path) }"
        >
          <el-icon><component :is="item.icon" /></el-icon>
          <span>{{ item.label }}</span>
        </RouterLink>
      </nav>
      <div class="mobile-actions">
        <ThemeSwitcher compact placement="bottom-right" />
        <button
          type="button"
          class="icon-logout-btn"
          title="退出登录"
          aria-label="退出登录"
          @click="handleLogout"
        >
          <el-icon><SwitchButton /></el-icon>
        </button>
      </div>
    </header>

    <main class="app-main" :class="{ 'is-fullbleed': isFullBleedPage }">
      <div class="app-main-inner">
        <RouterView />
      </div>
    </main>
  </div>
</template>
