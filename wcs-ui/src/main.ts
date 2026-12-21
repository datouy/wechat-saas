import { createApp } from 'vue'
import { createPinia } from 'pinia'
import 'element-plus/theme-chalk/base.css'
import 'element-plus/theme-chalk/el-message.css'
import 'element-plus/theme-chalk/el-message-box.css'
import 'element-plus/theme-chalk/el-overlay.css'
import './assets/styles/glass.css'
import App from './App.vue'
import router from './router'
import { useAuthStore } from './store/auth'
import { tiltDirective } from './directive/tilt'

const app = createApp(App)
const pinia = createPinia()
app.use(pinia)
const auth = useAuthStore(pinia)
auth.hydrate()
app.use(router)
app.directive('tilt', tiltDirective)
window.addEventListener('wechat-saas:session-expired', () => {
  auth.clear()
  void router.replace({ name: 'login' })
})
window.addEventListener('wechat-saas:tokens-refreshed', event => {
  const detail = (event as CustomEvent<{ token: string; refreshToken: string }>).detail
  if (detail?.token && detail?.refreshToken) auth.syncTokens(detail)
})
app.mount('#app')

