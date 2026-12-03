import { createRouter, createWebHashHistory } from 'vue-router'
import { auth } from '../store/auth'

const router = createRouter({
  history: createWebHashHistory(),
  routes: [
    { path: '/login', component: () => import('../views/Login.vue'), meta: { public: true } },
    {
      path: '/',
      component: () => import('../views/MerchantLayout.vue'),
      children: [
        { path: '', component: () => import('../views/Dashboard.vue') },
        { path: 'products', component: () => import('../views/Products.vue') },
        { path: 'orders', component: () => import('../views/Orders.vue') },
        { path: 'notices', component: () => import('../views/Notices.vue') },
        { path: 'logistics', component: () => import('../views/Logistics.vue') },
        { path: 'logs', component: () => import('../views/Logs.vue') }
      ]
    }
  ]
})

router.beforeEach((to) => {
  if (!to.meta.public && !auth.isLogin) return '/login'
  if (to.path === '/login' && auth.isLogin) return '/'
})

export default router
