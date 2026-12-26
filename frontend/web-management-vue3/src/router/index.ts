import { createRouter, createWebHistory } from 'vue-router'

const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  routes: [
    {
      path: '/',
      redirect: '/agents',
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
      path: '/chat',
      name: 'agent-chat-entry',
      component: () => import('../views/agent/AgentChatEntryView.vue'),
      meta: { title: '对话' },
    },
    {
      path: '/:pathMatch(.*)*',
      redirect: '/agents',
    },
  ],
})

export default router
