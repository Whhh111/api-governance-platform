import { createRouter, createWebHistory } from 'vue-router'
import Layout from '../layout/index.vue'

const router = createRouter({
  history: createWebHistory(),
  routes: [
    {
      path: '/',
      component: Layout,
      redirect: '/dashboard',
      children: [
        { path: 'dashboard', component: () => import('../views/dashboard/index.vue'), meta: { title: '仪表盘' } },
        { path: 'services', component: () => import('../views/service/index.vue'), meta: { title: '服务管理' } },
        { path: 'apis', component: () => import('../views/api/index.vue'), meta: { title: '接口目录' } },
        { path: 'routes', component: () => import('../views/route/index.vue'), meta: { title: '路由管理' } },
        { path: 'tools', component: () => import('../views/tool/index.vue'), meta: { title: 'MCP 工具' } },
        { path: 'knowledge', component: () => import('../views/knowledge/index.vue'), meta: { title: '知识库' } },
        { path: 'consumers', component: () => import('../views/consumer/index.vue'), meta: { title: '消费者管理' } },
        { path: 'audit', component: () => import('../views/audit/index.vue'), meta: { title: '审计日志' } },
        { path: 'commerce/shops', component: () => import('../views/commerce/Shops.vue'), meta: { title: '店铺管理' } },
        { path: 'commerce/home-carousel', component: () => import('../views/commerce/HomeCarousel.vue'), meta: { title: '首页轮播' } },
        { path: 'commerce/flash-sale', component: () => import('../views/commerce/FlashSaleSettings.vue'), meta: { title: '抢购活动' } },
        { path: 'commerce/orders', component: () => import('../views/commerce/OrderList.vue'), meta: { title: '订单管理' } },
        { path: 'commerce/orders/:orderNo', component: () => import('../views/commerce/OrderDetail.vue'), meta: { title: '订单详情' } },
        { path: 'commerce/inventory', component: () => import('../views/commerce/Inventory.vue'), meta: { title: '库存总览' } },
        { path: 'commerce/fulfillments', component: () => import('../views/commerce/Fulfillment.vue'), meta: { title: '履约与运单' } },
        { path: 'commerce/reconcile', component: () => import('../views/commerce/Reconcile.vue'), meta: { title: '对账与事件' } }
      ]
    }
  ]
})

export default router
