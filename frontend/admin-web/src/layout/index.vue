<template>
  <el-container class="layout">
    <el-aside width="230px" class="aside">
      <div class="logo">
        <div class="logo-mark">接口</div>
        <div>
          <div class="logo-title">统一 API 治理平台</div>
          <div class="logo-sub">统一接口治理平台</div>
        </div>
      </div>
      <el-menu
        :default-active="$route.path"
        router
        background-color="#141b2d"
        text-color="#9aa7bd"
        active-text-color="#4dabf7"
      >
        <el-menu-item index="/dashboard"><el-icon><DataBoard /></el-icon>仪表盘</el-menu-item>
        <el-menu-item index="/services"><el-icon><Box /></el-icon>服务管理</el-menu-item>
        <el-menu-item index="/apis"><el-icon><Document /></el-icon>接口目录</el-menu-item>
        <el-menu-item index="/routes"><el-icon><Share /></el-icon>路由管理</el-menu-item>
        <el-menu-item index="/tools"><el-icon><SetUp /></el-icon>MCP 工具</el-menu-item>
        <el-menu-item index="/knowledge"><el-icon><Document /></el-icon>知识库</el-menu-item>
        <el-menu-item index="/consumers"><el-icon><User /></el-icon>消费者管理</el-menu-item>
        <el-menu-item index="/audit"><el-icon><List /></el-icon>审计日志</el-menu-item>
        <el-sub-menu index="commerce">
          <template #title><el-icon><ShoppingCart /></el-icon>电商中台</template>
          <el-menu-item index="/commerce/shops">店铺管理</el-menu-item>
          <el-menu-item index="/commerce/home-carousel">首页轮播</el-menu-item>
          <el-menu-item index="/commerce/flash-sale">抢购活动</el-menu-item>
          <el-menu-item index="/commerce/orders">订单管理</el-menu-item>
          <el-menu-item index="/commerce/inventory">库存总览</el-menu-item>
          <el-menu-item index="/commerce/fulfillments">履约与运单</el-menu-item>
          <el-menu-item index="/commerce/reconcile">对账与事件</el-menu-item>
        </el-sub-menu>
      </el-menu>
      <div class="aside-footer">v0.1.0 · 雏形</div>
    </el-aside>
    <el-container>
      <el-header class="header">
        <div class="breadcrumb">{{ $route.meta.title }}</div>
        <div class="header-right">
          <span class="env-tag">● 生产环境</span>
          <span class="user">管理员</span>
        </div>
      </el-header>
      <el-main class="main">
        <router-view />
      </el-main>
    </el-container>
  </el-container>
</template>

<style scoped>
.layout { height: 100vh; }
.aside { background: #141b2d; display: flex; flex-direction: column; }
.logo { display: flex; align-items: center; gap: 12px; padding: 20px 18px; border-bottom: 1px solid #232c40; }
.logo-mark { width: 38px; height: 38px; border-radius: 8px; background: #4dabf7; color: #fff; display: flex; align-items: center; justify-content: center; font-size: 13px; font-weight: 700; }
.logo-title { color: #e8edf5; font-size: 14px; font-weight: 600; white-space: nowrap; }
.logo-sub { color: #6b7a94; font-size: 10px; margin-top: 2px; }
.el-menu { border-right: none; flex: 1; }
.aside-footer { padding: 14px 18px; color: #5c6a82; font-size: 11px; border-top: 1px solid #232c40; }
.header { background: #fff; border-bottom: 1px solid #e8ecf2; display: flex; align-items: center; justify-content: space-between; height: 60px; }
.breadcrumb { font-size: 16px; font-weight: 600; color: #1f2937; }
.header-right { display: flex; align-items: center; gap: 18px; }
.env-tag { color: #37b24d; font-size: 12px; background: #ebfbee; padding: 5px 10px; border-radius: 12px; }
.user { color: #5c6779; font-size: 13px; }
.main { padding: 20px; overflow-y: auto; }
</style>
