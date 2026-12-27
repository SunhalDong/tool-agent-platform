import { createRouter, createWebHistory } from 'vue-router'
import { useAuthStore } from '@/stores/auth'

const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  routes: [
    {
      path: '/login',
      name: 'login',
      component: () => import('../views/LoginView.vue'),
      meta: { title: '登录', public: true },
    },
    {
      path: '/',
      redirect: '/conversation',
    },
    {
      path: '/agents',
      name: 'agent-list',
      component: () => import('../views/agent/AgentListView.vue'),
      meta: { title: 'Agent管理' },
    },
    {
      path: '/agents/new',
      name: 'agent-new',
      component: () => import('../views/agent/AgentEditView.vue'),
      meta: { title: '新建Agent' },
    },
    {
      path: '/agents/:id/edit',
      name: 'agent-edit',
      component: () => import('../views/agent/AgentEditView.vue'),
      meta: { title: '编辑Agent' },
    },
    {
      path: '/conversation',
      alias: '/chat',
      name: 'conversation',
      component: () => import('../views/ConversationView.vue'),
      meta: { title: '对话管理' },
    },
    {
      path: '/mcp',
      name: 'mcp-list',
      component: () => import('../views/mcp/McpListView.vue'),
      meta: { title: 'MCP 服务管理' },
    },
    {
      path: '/mcp/new',
      name: 'mcp-new',
      component: () => import('../views/mcp/McpEditView.vue'),
      meta: { title: '新建 MCP 服务' },
    },
    {
      path: '/mcp/:id/edit',
      name: 'mcp-edit',
      component: () => import('../views/mcp/McpEditView.vue'),
      meta: { title: '编辑 MCP 服务' },
    },
    {
      path: '/about',
      name: 'about',
      component: () => import('../views/AboutView.vue'),
      meta: { title: '关于' },
    },
    {
      path: '/skill',
      name: 'skill-list',
      component: () => import('../views/skill/SkillList.vue'),
      meta: { title: 'Skills 管理' },
    },
    {
      path: '/skill/create',
      name: 'skill-create',
      component: () => import('../views/skill/SkillEdit.vue'),
      meta: { title: '新建 Skill' },
    },
    {
      path: '/skill/import',
      name: 'skill-import',
      component: () => import('../views/skill/SkillImport.vue'),
      meta: { title: '导入 Skill 包' },
    },
    {
      path: '/skill/:id/edit',
      name: 'skill-edit',
      component: () => import('../views/skill/SkillEdit.vue'),
      meta: { title: '编辑 Skill' },
    },
    {
      path: '/:pathMatch(.*)*',
      redirect: '/agents',
    },
  ],
})

router.beforeEach((to) => {
  const auth = useAuthStore()
  if (to.meta.public) {
    if (to.path === '/login' && auth.isLoggedIn) {
      return { path: '/conversation' }
    }
    return true
  }
  if (!auth.isLoggedIn) {
    return {
      path: '/login',
      query: to.fullPath && to.fullPath !== '/' ? { redirect: to.fullPath } : undefined,
    }
  }
  return true
})

export default router
