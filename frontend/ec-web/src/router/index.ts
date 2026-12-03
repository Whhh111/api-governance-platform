import { createRouter, createWebHashHistory } from 'vue-router'
import { auth } from '../store/auth'

const router = createRouter({
  history: createWebHashHistory(),
  routes: [
    { path: '/login', component: () => import('../views/Login.vue'), meta: { public: true } },
    {
      path: '/',
      component: () => import('../views/ShopLayout.vue'),
      children: [
        { path: '', component: () => import('../views/Home.vue') },
        { path: 'shops/:id?', component: () => import('../views/Shops.vue') },
        { path: 'flash-sale', component: () => import('../views/FlashSale.vue') },
        { path: 'product/:id', component: () => import('../views/ProductDetail.vue') },
        { path: 'cart', component: () => import('../views/Cart.vue') },
        { path: 'checkout', component: () => import('../views/Checkout.vue') },
        { path: 'orders', component: () => import('../views/Orders.vue') },
        { path: 'order/:id', component: () => import('../views/OrderDetail.vue') },
        { path: 'logistics', component: () => import('../views/Logistics.vue') },
        { path: 'interests', component: () => import('../views/Interests.vue') },
        { path: 'profile', component: () => import('../views/Profile.vue') }
      ]
    }
  ]
})

router.beforeEach((to) => {
  if (!to.meta.public && !auth.isLogin) return '/login'
  if (to.path === '/login' && auth.isLogin) return '/'
})

export default router
