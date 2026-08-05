import { createRouter, createWebHistory } from 'vue-router'
import PlatformApp from './PlatformApp.vue'
import AuthPage from './components/AuthPage.vue'
import HomePage from './components/HomePage.vue'
import ImmersiveLearningPage from './components/ImmersiveLearningPage.vue'
import PublicVideoPage from './components/PublicVideoPage.vue'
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
      path: '/about/video',
      name: 'about-video',
      component: PublicVideoPage
    },
    {
      path: '/learn/video/:resourceId',
      name: 'immersive-video',
      component: ImmersiveLearningPage,
      props: (route) => ({
        resourceId: Number(route.params.resourceId),
        resourceType: 'VIDEO'
      })
    },
    {
      path: '/learn/game/:resourceId',
      name: 'immersive-game',
      component: ImmersiveLearningPage,
      props: (route) => ({
        resourceId: Number(route.params.resourceId),
        resourceType: 'GAME'
      })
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
