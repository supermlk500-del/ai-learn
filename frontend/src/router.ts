import { createRouter, createWebHistory } from 'vue-router'
import PlatformApp from './PlatformApp.vue'
import AuthPage from './components/AuthPage.vue'
import HomePage from './components/HomePage.vue'
import { getAccessToken } from './authStorage'

const router = createRouter({
  history: createWebHistory(),
  routes: [
    {
      path: '/',
      name: 'website-home',
      component: HomePage
    },
    {
      path: '/learn',
      name: 'student-platform',
      component: PlatformApp,
      props: { area: 'student' }
    },
    {
      path: '/login',
      name: 'student-login',
      component: AuthPage,
      props: { pageType: 'login', accountType: 'student' }
    },
    {
      path: '/register',
      name: 'student-register',
      component: AuthPage,
      props: { pageType: 'register', accountType: 'student' }
    },
    {
      path: '/admin/login',
      name: 'admin-login',
      component: AuthPage,
      props: { pageType: 'login', accountType: 'admin' }
    },
    {
      path: '/admin',
      name: 'admin-platform',
      component: PlatformApp,
      props: { area: 'admin' },
      meta: { requiresAdmin: true }
    },
    { path: '/:pathMatch(.*)*', redirect: '/' }
  ],
  scrollBehavior: () => ({ top: 0 })
})

router.beforeEach((to) => {
  if (to.meta.requiresAdmin && !getAccessToken('admin')) {
    return { name: 'admin-login', query: { redirect: to.fullPath } }
  }
})

export default router
