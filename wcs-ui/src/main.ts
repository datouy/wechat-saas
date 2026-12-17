import { createApp } from 'vue'
import { createPinia } from 'pinia'
import ElementPlus from 'element-plus'
import zhCn from 'element-plus/es/locale/lang/zh-cn'
import 'element-plus/dist/index.css'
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
app.use(ElementPlus, { locale: zhCn })
app.directive('tilt', tiltDirective)
window.addEventListener('wechat-saas:session-expired', () => {
  auth.clear()
  void router.replace({ name: 'login' })
})
app.mount('#app')

