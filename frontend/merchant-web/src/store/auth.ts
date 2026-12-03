import { reactive } from 'vue'

const state = reactive({
  token: localStorage.getItem('mc_token') || '',
  account: JSON.parse(localStorage.getItem('mc_account') || 'null') as any
})
const shopScope = reactive({
  token: sessionStorage.getItem('mc_shop_token') || '',
  account: JSON.parse(sessionStorage.getItem('mc_shop_account') || 'null') as any
})

function clearShopScope() {
  shopScope.token = ''
  shopScope.account = null
  sessionStorage.removeItem('mc_shop_token')
  sessionStorage.removeItem('mc_shop_account')
}

export const auth = {
  get token() { return state.token && (shopScope.token || state.token) },
  get account() { return state.token && shopScope.token ? shopScope.account : state.account },
  get isLogin() { return !!state.token },
  get merchantId() { return this.account?.merchant_id },
  get supportOnly() { return this.account?.role === 'support' },
  get platformAdmin() { return this.account?.role === 'platform_admin' },
  get canManageShop() { return !this.inShopScope && ['admin', 'platform_admin'].includes(this.account?.role) },
  get inShopScope() { return !!(state.token && shopScope.token) },

  setSession(token: string, account: any) {
    clearShopScope()
    state.token = token
    state.account = account
    localStorage.setItem('mc_token', token)
    localStorage.setItem('mc_account', JSON.stringify(account))
  },

  setShopScope(token: string, account: any) {
    shopScope.token = token
    shopScope.account = account
    sessionStorage.setItem('mc_shop_token', token)
    sessionStorage.setItem('mc_shop_account', JSON.stringify(account))
  },

  clearShopScope,

  logout() {
    clearShopScope()
    state.token = ''
    state.account = null
    localStorage.removeItem('mc_token')
    localStorage.removeItem('mc_account')
  }
}
