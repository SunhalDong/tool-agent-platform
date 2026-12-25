import { createRouter, createWebHistory } from 'vue-router'

const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  routes: [
    {
      path: '/',
      redirect: '/mcp',
    },
    {
      path: '/mcp',
      name: 'mcp-list',
      component: () => import('@/views/mcp/McpListView.vue'),
      meta: { title: 'MCP 服务管理' },
    },
    {
      path: '/mcp/new',
      name: 'mcp-create',
      component: () => import('@/views/mcp/McpEditView.vue'),
      meta: { title: '新建 MCP 服务' },
    },
    {
      path: '/mcp/:id/edit',
      name: 'mcp-edit',
      component: () => import('@/views/mcp/McpEditView.vue'),
      meta: { title: '编辑 MCP 服务' },
    },
    {
      path: '/:pathMatch(.*)*',
      redirect: '/mcp',
    },
  ],
})

export default router
