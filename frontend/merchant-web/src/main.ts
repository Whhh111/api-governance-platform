import { createApp } from 'vue'
import ElementPlus from 'element-plus'
import 'element-plus/dist/index.css'
import * as Icons from '@element-plus/icons-vue'
import App from './App.vue'
import router from './router'
import './design-tokens.css'
import './styles.css'

const app = createApp(App)
document.body.classList.add('admin-theme') // B 端主题覆盖（主色蓝、紧凑圆角）
for (const [name, comp] of Object.entries(Icons)) app.component(name, comp)
app.use(ElementPlus)
app.use(router)
app.mount('#app')
