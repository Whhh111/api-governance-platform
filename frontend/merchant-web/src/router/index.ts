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
        { path: 'shop', component: () => import('../views/ShopSettings.vue'), meta: { title: '店铺管理' } },
        { path: 'shops/:shopId(\\d+)', name: 'shop-workspace', component: () => import('../views/ShopWorkspace.vue'), meta: { title: '店铺后台' } },
        { path: 'products', component: () => import('../views/Products.vue') },
        { path: 'flash-sale', component: () => import('../views/FlashSale.vue'), meta: { title: '限时抢购' } },
        { path: 'orders', component: () => import('../views/Orders.vue') },
        { path: 'notices', component: () => import('../views/Notices.vue') },
        { path: 'logistics', component: () => import('../views/Logistics.vue') },
        { path: 'support/commerce', component: () => import('../views/SupportDesk.vue'), props: { queue: 'commerce' }, meta: { title: '电商客服' } },
        { path: 'support/logistics', component: () => import('../views/SupportDesk.vue'), props: { queue: 'logistics' }, meta: { title: '物流客服' } },
        { path: 'logs', component: () => import('../views/Logs.vue') }
      ]
    }
  ]
})

router.beforeEach((to) => {
  const enteringShop = to.name === 'shop-workspace'
  if (!auth.isLogin && enteringShop) return { path: '/login', query: { shopId: String(to.params.shopId) } }
  if (!to.meta.public && !auth.isLogin) return '/login'
  if (auth.isLogin && auth.supportOnly && !enteringShop && to.path !== '/support/commerce') return '/support/commerce'
  if (auth.inShopScope && !enteringShop && !['/orders', '/notices', '/support/commerce'].includes(to.path)) {
    return { name: 'shop-workspace', params: { shopId: auth.merchantId } }
  }
  if (to.path === '/login' && auth.isLogin) return '/'
})

export default router
