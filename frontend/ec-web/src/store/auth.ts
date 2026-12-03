import { reactive } from 'vue'

export interface UserInfo {
  id: number
  username: string
  nickname: string
  phone: string
  city: string
  member_level: string
  status: string
}

const state = reactive({
  token: localStorage.getItem('ec_token') || '',
  user: JSON.parse(localStorage.getItem('ec_user') || 'null') as UserInfo | null,
  cartCount: 0
})

export const auth = {
  get token() { return state.token },
  get user() { return state.user },
  get cartCount() { return state.cartCount },
  get isLogin() { return !!state.token },

  setSession(token: string, user: UserInfo) {
    state.token = token
    state.user = user
    localStorage.setItem('ec_token', token)
    localStorage.setItem('ec_user', JSON.stringify(user))
  },

  setCartCount(n: number) { state.cartCount = n },

  logout() {
    state.token = ''
    state.user = null
    state.cartCount = 0
    localStorage.removeItem('ec_token')
    localStorage.removeItem('ec_user')
  }
}
