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
      path: '/about',
      name: 'about',
      component: () => import('../views/AboutView.vue'),
      meta: { title: '关于' },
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