import { createStore } from 'vuex'

function readUser() {
  try {
    return JSON.parse(localStorage.getItem('user') || 'null')
  } catch (e) {
    return null
  }
}

export default createStore({
  state: () => ({
    token: localStorage.getItem('token') || '',
    user: readUser(),
    roles: []
  }),
  getters: {
    isLogin: (state) => !!state.token,
    userName: (state) => state.user?.realname || state.user?.username || '管理员'
  },
  mutations: {
    SET_TOKEN(state, token) {
      state.token = token || ''
      if (token) {
        localStorage.setItem('token', token)
      } else {
        localStorage.removeItem('token')
      }
    },
    SET_USER(state, user) {
      state.user = user || null
      if (user) {
        localStorage.setItem('user', JSON.stringify(user))
      } else {
        localStorage.removeItem('user')
      }
    },
    CLEAR_AUTH(state) {
      state.token = ''
      state.user = null
      localStorage.removeItem('token')
      localStorage.removeItem('user')
    }
  },
  actions: {
    logout({ commit }) {
      commit('CLEAR_AUTH')
    }
  }
})
