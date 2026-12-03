import { reactive } from 'vue'

const state = reactive({
  token: localStorage.getItem('mc_token') || '',
  account: JSON.parse(localStorage.getItem('mc_account') || 'null') as any
})

export const auth = {
  get token() { return state.token },
  get account() { return state.account },
  get isLogin() { return !!state.token },
  get merchantId() { return state.account?.merchant_id },

  setSession(token: string, account: any) {
    state.token = token
    state.account = account
    localStorage.setItem('mc_token', token)
    localStorage.setItem('mc_account', JSON.stringify(account))
  },

  logout() {
    state.token = ''
    state.account = null
    localStorage.removeItem('mc_token')
    localStorage.removeItem('mc_account')
  }
}
