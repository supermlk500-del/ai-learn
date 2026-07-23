import { createApp } from 'vue'
import Antd from 'ant-design-vue'
import 'ant-design-vue/dist/reset.css'
import './styles.css'
import './workspace-redesign.css'
import App from './App.vue'
import router from './router'
import vReveal from './directives/v-reveal'
import vCounter from './directives/v-counter'

const app = createApp(App)
app.use(Antd)
app.use(router)
app.directive('reveal', vReveal)
app.directive('counter', vCounter)
app.mount('#app')
