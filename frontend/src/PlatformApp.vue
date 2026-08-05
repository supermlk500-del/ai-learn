<template>
  <a-layout
    class="app-shell"
    :class="[
      `mode-${mode}`,
      { 'course-learning-mode': mode === 'student' && page === 'courseDetail' }
    ]"
  >
    <a-layout-header v-if="mode !== 'student' || page !== 'courseDetail'" class="topbar">
      <a-button class="mobile-menu-button" type="text" aria-label="打开导航菜单" @click="mobileMenuOpen = true">
        <MenuOutlined />
      </a-button>

      <div class="brand">
        <div class="logo"><img src="/images/logo.png" alt="领域大模型" /></div>
        <div class="brand-copy">
          <div class="brand-title">领域大模型</div>
          <div class="brand-subtitle">课程主线 · 配套视频 · 题目练习 · Notebook 实验 · 游戏化成长</div>
        </div>
      </div>

      <a-input-search
        v-if="mode === 'student'"
        v-model:value="keyword"
        class="search"
        placeholder="搜索课程、章节、视频、题目、Notebook"
        @search="runGlobalSearch"
      />
      <div v-else class="admin-topbar-title">
        <span>管理控制台</span>
        <strong>{{ currentAdminTitle }}</strong>
      </div>

      <div class="topbar-actions">
        <span v-if="mode === 'student' && !isAuthenticated" class="guest-label">游客浏览</span>
        <a-button v-if="mode === 'student' && !isAuthenticated" class="login-button" @click="router.push('/login')">登录</a-button>
        <a-button v-if="mode === 'student' && !isAuthenticated" type="primary" @click="router.push('/register')">注册</a-button>

        <a-popover
          v-if="mode === 'student' && page !== 'profile'"
          placement="bottomRight"
          trigger="hover"
          overlay-class-name="account-level-popover"
        >
          <template #content>
            <div class="topbar-level-detail">
              <div class="topbar-level-heading">
                <span>当前学习等级</span>
                <strong>Lv.{{ user.level }}</strong>
              </div>
              <h3>{{ user.levelName }}</h3>
              <div class="topbar-level-progress-label">
                <span>升级进度</span>
                <b>{{ levelProgress }}%</b>
              </div>
              <a-progress :percent="levelProgress" :show-info="false" size="small" />
              <div class="topbar-level-exp">
                <span>累计经验</span>
                <strong>{{ user.experience }} / {{ nextLevelExperience }}</strong>
              </div>
              <div v-if="isAuthenticated" class="topbar-level-actions">
                <a-button type="text" @click="openAccount">
                  查看个人中心
                  <ArrowRightOutlined />
                </a-button>
                <a-button type="text" danger @click="logout">
                  <LogoutOutlined />
                  退出登录
                </a-button>
              </div>
              <p v-else>登录后可保存经验、等级和学习进度。</p>
            </div>
          </template>
          <button class="account-entry" type="button" @click="openAccount">
            <span class="account-copy">
              <strong>{{ user.nickname || '游客' }}</strong>
              <small>{{ isAuthenticated ? `Lv.${user.level} ${user.levelName}` : '公开内容体验' }}</small>
            </span>
            <a-avatar class="avatar">{{ avatarText }}</a-avatar>
          </button>
        </a-popover>

        <button v-else-if="mode === 'student'" class="account-entry" type="button" @click="openAccount">
          <span class="account-copy">
            <strong>{{ user.nickname || '游客' }}</strong>
            <small>{{ isAuthenticated ? `Lv.${user.level} ${user.levelName}` : '公开内容体验' }}</small>
          </span>
          <a-avatar class="avatar">{{ avatarText }}</a-avatar>
        </button>

        <a-popover v-else placement="bottomRight" trigger="hover" overlay-class-name="admin-account-popover">
          <template #content>
            <div class="topbar-admin-detail">
              <span>管理员账号</span>
              <strong>{{ user.nickname || '管理员' }}</strong>
              <a-button type="text" danger block @click="logout">
                <LogoutOutlined />
                退出登录
              </a-button>
            </div>
          </template>
          <button class="account-entry" type="button">
            <span class="account-copy">
              <strong>{{ user.nickname || '管理员' }}</strong>
              <small>平台管理员</small>
            </span>
            <a-avatar class="avatar">{{ avatarText }}</a-avatar>
          </button>
        </a-popover>
      </div>
    </a-layout-header>

    <a-layout class="workspace-body">
      <a-layout-sider
        v-if="mode !== 'student' || page !== 'courseDetail'"
        :width="mode === 'admin' ? 264 : 250"
        class="sidebar desktop-sidebar"
      >
        <div class="sidebar-scroll">
          <div class="menu-caption">{{ mode === 'student' ? '学生学习空间' : '平台运营管理' }}</div>
          <nav class="sidebar-menu" aria-label="主要导航">
            <button
              v-for="item in activeMenus"
              :key="item.key"
              class="side-item"
              :class="{ active: isMenuActive(item.key) }"
              type="button"
              @click="navigateTo(item.key)"
            >
              <component :is="item.icon" />
              <b>{{ item.label }}</b>
            </button>
          </nav>
        </div>

        <button v-if="mode === 'student'" class="sidebar-ai-entry" type="button" @click="navigateTo('ai')">
          <MessageOutlined />
          <span><strong>AI 学习助手</strong><small>随时提问课程内容</small></span>
          <ArrowRightOutlined />
        </button>
      </a-layout-sider>

      <a-layout-content class="main">
        <div class="main-content" :class="{ 'admin-main-content': mode === 'admin' }">
          <transition name="fade-slide" mode="out-in">
            <div :key="page">
          <div v-if="appLoading" class="app-loading">
            <a-spin size="large" tip="正在加载学习数据..." />
          </div>
          <StudentDashboard
            v-else-if="mode === 'student' && page === 'dashboard'"
            :dashboard="dashboard"
            :courses="courses"
            @open-course="openCourse"
            @browse-courses="navigateTo('courses')"
          />
          <CourseCenter v-else-if="mode === 'student' && page === 'courses'" :courses="filteredCourses" :categories="categories" @open-course="openCourse" />
          <CourseDetail
            v-else-if="mode === 'student' && page === 'courseDetail'"
            :course="selectedCourse"
            :authenticated="isAuthenticated"
            :initial-chapter-id="deepLinkedChapterId"
            @back="closeCourse"
            @complete="completeResource"
            @video-progress="reportVideoProgress"
            @complete-game="completeGame"
            @question-progress="handleQuestionProgress"
            @launch-lab="launchLab"
          />
          <MyLearning v-else-if="mode === 'student' && page === 'myLearning'" :courses="courses" :progress="userProgress" :question-attempts="questionAttempts" @open-course="openCourse" />
          <AiAssistant
            v-else-if="mode === 'student' && page === 'ai'"
            :messages="aiMessages"
            :conversations="aiConversations"
            :active-conversation-id="activeAiConversationId"
            @send="sendAiMessage"
            @new-conversation="createAiConversation"
            @select-conversation="selectAiConversation"
            @delete-conversation="deleteAiConversation"
          />
          <DiscussionPage v-else-if="mode === 'student' && page === 'discussion'" :courses="courses" :authenticated="isAuthenticated" @require-login="requireLogin" />
          <RankingPage v-else-if="mode === 'student' && page === 'ranking'" :ranking="ranking" :current-user="user.nickname" />
          <ProfilePage
            v-else-if="mode === 'student' && page === 'profile'"
            :user="user"
            :courses="courses"
            :progress="userProgress"
            :experience-logs="experienceLogs"
            :next-level-experience="nextLevelExperience"
            @logout="logout"
          />

          <AdminDashboard v-else-if="mode === 'admin' && page === 'adminDashboard'" :summary="adminSummary" :ranking="ranking" />
          <AdminUsers v-else-if="mode === 'admin' && page === 'adminUsers'" :users="adminUsers" />
          <AdminCourseManage v-else-if="mode === 'admin' && page === 'adminCourses'" :courses="courses" :categories="categories" />
          <AdminResourceArrange v-else-if="mode === 'admin' && page === 'adminArrange'" :courses="courses" />
          <AdminQuestionBank v-else-if="mode === 'admin' && page === 'adminQuestions'" :courses="courses" />
          <AdminGamePackages v-else-if="mode === 'admin' && page === 'adminGames'" :courses="courses" />
          <AdminLevels v-else-if="mode === 'admin' && page === 'adminLevels'" />
          <AdminRewardRules v-else-if="mode === 'admin' && page === 'adminRewards'" />
          <AdminAiLogs v-else-if="mode === 'admin' && page === 'adminAi'" :logs="adminAiLogs" />
          <AdminTable v-else-if="mode === 'admin'" :title="currentAdminTitle" :courses="courses" />
            </div>
          </transition>
        </div>
      </a-layout-content>
    </a-layout>

    <a-drawer v-model:open="mobileMenuOpen" class="mobile-nav-drawer" placement="left" :width="290" :closable="false">
      <div class="mobile-drawer-brand">
        <div class="logo"><img src="/images/logo.png" alt="领域大模型" /></div>
        <div><strong>领域大模型</strong><small>{{ mode === 'admin' ? '管理控制台' : '学习工作台' }}</small></div>
      </div>
      <div class="menu-caption">{{ mode === 'student' ? '学生学习空间' : '平台运营管理' }}</div>
      <nav class="sidebar-menu" aria-label="移动端主要导航">
        <button
          v-for="item in activeMenus"
          :key="item.key"
          class="side-item"
          :class="{ active: isMenuActive(item.key) }"
          type="button"
          @click="navigateTo(item.key)"
        >
          <component :is="item.icon" />
          <b>{{ item.label }}</b>
        </button>
      </nav>
    </a-drawer>
  </a-layout>
</template>

<script setup lang="ts">
import { computed, nextTick, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { message } from 'ant-design-vue'
import {
  ArrowRightOutlined,
  BarChartOutlined,
  BookOutlined,
  CodeOutlined,
  ControlOutlined,
  DashboardOutlined,
  ExperimentOutlined,
  FileTextOutlined,
  HomeOutlined,
  LogoutOutlined,
  MenuOutlined,
  MessageOutlined,
  PlayCircleOutlined,
  ProfileOutlined,
  ReadOutlined,
  SettingOutlined,
  TeamOutlined,
  TrophyOutlined,
  UserOutlined
} from '@ant-design/icons-vue'
import { apiDelete, apiGet, apiPost } from './api'
import { clearAuthSession, getAccessToken } from './authStorage'
import StudentDashboard from './components/StudentDashboard.vue'
import CourseCenter from './components/CourseCenter.vue'
import CourseDetail from './components/CourseDetail.vue'
import MyLearning from './components/MyLearning.vue'
import AiAssistant from './components/AiAssistant.vue'
import RankingPage from './components/RankingPage.vue'
import ProfilePage from './components/ProfilePage.vue'
import DiscussionPage from './components/DiscussionPage.vue'
import AdminDashboard from './components/AdminDashboard.vue'
import AdminUsers from './components/AdminUsers.vue'
import AdminCourseManage from './components/AdminCourseManage.vue'
import AdminResourceArrange from './components/AdminResourceArrange.vue'
import AdminQuestionBank from './components/AdminQuestionBank.vue'
import AdminGamePackages from './components/AdminGamePackages.vue'
import AdminAiLogs from './components/AdminAiLogs.vue'
import AdminTable from './components/AdminTable.vue'
import AdminLevels from './components/AdminLevels.vue'
import AdminRewardRules from './components/AdminRewardRules.vue'
const props = defineProps<{ area: 'student' | 'admin' }>()
const route = useRoute()
const router = useRouter()
const mode = ref<'student' | 'admin'>(props.area)
const page = ref('dashboard')
const keyword = ref('')
const mobileMenuOpen = ref(false)
const guestUser = { nickname: '游客', level: 1, levelName: '游客', experience: 0, role: 'GUEST' }
const user = ref<any>({ ...guestUser })
const dashboard = ref<any>({})
const categories = ref<any[]>([])
const courses = ref<any[]>([])
const selectedCourse = ref<any>(null)
const deepLinkedChapterId = ref<number | null>(null)
const ranking = ref<any[]>([])
const aiMessages = ref<any[]>([
  { role: 'ASSISTANT', content: '你好，我是课程 AI 助手。你可以问我线性回归、CNN、Notebook 实验或题目解析。' }
])
const aiConversations = ref<any[]>([])
const activeAiConversationId = ref<number | null>(null)
const adminSummary = ref<any>({})
const adminUsers = ref<any[]>([])
const adminAiLogs = ref<any[]>([])
const userProgress = ref<any>({})
const experienceLogs = ref<any[]>([])
const questionAttempts = ref<any[]>([])
const appLoading = ref(true)

const studentMenus = [
  { key: 'dashboard', label: '学习首页', icon: HomeOutlined },
  { key: 'courses', label: '课程学习', icon: BookOutlined },
  { key: 'myLearning', label: '我的学习', icon: ReadOutlined },
  { key: 'ai', label: 'AI 助手', icon: MessageOutlined },
  { key: 'discussion', label: '学习讨论', icon: TeamOutlined },
  { key: 'ranking', label: '排行榜', icon: TrophyOutlined },
  { key: 'profile', label: '个人中心', icon: UserOutlined }
]

const adminMenus = [
  { key: 'adminDashboard', label: '管理员仪表盘', icon: DashboardOutlined },
  { key: 'adminUsers', label: '用户管理', icon: UserOutlined },
  { key: 'adminCourses', label: '分类课程管理', icon: ProfileOutlined },
  { key: 'adminArrange', label: '课程资源编排', icon: ControlOutlined },
  { key: 'adminVideos', label: '视频资源管理', icon: PlayCircleOutlined },
  { key: 'adminQuestions', label: '题库管理', icon: FileTextOutlined },
  { key: 'adminGames', label: '游戏资源管理', icon: TrophyOutlined },
  { key: 'adminCodes', label: '代码资源管理', icon: CodeOutlined },
  { key: 'adminLabs', label: '实验 Notebook 管理', icon: ExperimentOutlined },
  { key: 'adminLevels', label: '等级配置管理', icon: BarChartOutlined },
  { key: 'adminRewards', label: '经验奖励规则', icon: ControlOutlined },
  { key: 'adminSettings', label: '系统配置', icon: SettingOutlined },
  { key: 'adminAi', label: 'AI 调用统计', icon: MessageOutlined }
]

const activeMenus = computed(() => (mode.value === 'student' ? studentMenus : adminMenus))
const currentAdminTitle = computed(() => adminMenus.find((item) => item.key === page.value)?.label || '管理页面')
const avatarText = computed(() => user.value?.nickname?.slice(0, 1) || (mode.value === 'admin' ? '管' : '学'))
const isAuthenticated = computed(() => user.value?.role && user.value.role !== 'GUEST')
const nextLevelExperience = computed(() => dashboard.value?.nextLevelExperience || 1000)
const levelProgress = computed(() => Math.min(100, Math.round((user.value.experience || 0) * 100 / nextLevelExperience.value)))
const filteredCourses = computed(() => {
  if (!keyword.value.trim()) return courses.value
  const text = keyword.value.trim().toLowerCase()
  return courses.value.filter((course) => {
    const chapterContent = (course.chapters || []).map((chapter: any) => {
      const resources = (chapter.resources || []).map((resource: any) =>
        `${resource.title || ''}${resource.fileName || ''}${resource.questionStem || ''}${resource.type || ''}`
      ).join(' ')
      return `${chapter.title || ''}${chapter.description || ''}${resources}`
    }).join(' ')
    return `${course.title || ''}${course.description || ''}${course.categoryName || ''}${chapterContent}`
      .toLowerCase()
      .includes(text)
  })
})

function isMenuActive(key: string) {
  return page.value === key || (key === 'courses' && page.value === 'courseDetail')
}

function navigateTo(key: string) {
  page.value = key
  mobileMenuOpen.value = false
}

function openAccount() {
  if (mode.value === 'student' && isAuthenticated.value) {
    navigateTo('profile')
  }
}

function runGlobalSearch() {
  if (mode.value === 'student') {
    page.value = 'courses'
  }
}

watch(page, async (value) => {
  if (mode.value === 'student' && ['myLearning', 'ai', 'profile'].includes(value) && !isAuthenticated.value) {
    message.info('游客可以浏览公开课程，保存进度、AI 对话和个人中心需要登录')
    page.value = 'courses'
    router.push('/login')
    return
  }
  if (mode.value === 'admin' && value === 'adminAi') {
    adminAiLogs.value = await apiGet('/api/admin/ai/logs')
  }
  if (mode.value === 'student' && value === 'ai' && isAuthenticated.value) {
    await loadAiConversations()
  }
})

async function loadPublicData() {
  categories.value = await apiGet('/api/learning/categories')
  courses.value = await apiGet('/api/learning/courses')
  ranking.value = await apiGet('/api/learning/ranking')
  userProgress.value = {}
  experienceLogs.value = []
  questionAttempts.value = []
  aiConversations.value = []
  activeAiConversationId.value = null
  aiMessages.value = defaultAiMessages()
  selectedCourse.value = selectedCourse.value
    ? courses.value.find((item) => item.id === selectedCourse.value.id) || courses.value[0]
    : courses.value[0]
  dashboard.value = buildGuestDashboard()
}

async function loadStudentData() {
  categories.value = await apiGet('/api/learning/categories')
  courses.value = await apiGet('/api/learning/courses')
  ranking.value = await apiGet('/api/learning/ranking')
  dashboard.value = await apiGet('/api/learning/dashboard')
  userProgress.value = await apiGet('/api/users/me/progress')
  experienceLogs.value = await apiGet('/api/users/me/experience-logs')
  questionAttempts.value = await apiGet('/api/users/me/question-attempts')
  selectedCourse.value = selectedCourse.value
    ? courses.value.find((item) => item.id === selectedCourse.value.id) || courses.value[0]
    : courses.value[0]
}

async function loadAdminData() {
  categories.value = await apiGet('/api/learning/categories')
  courses.value = await apiGet('/api/learning/courses')
  ranking.value = await apiGet('/api/learning/ranking')
  adminSummary.value = await apiGet('/api/admin/dashboard/summary')
  adminUsers.value = await apiGet('/api/admin/users')
  adminAiLogs.value = await apiGet('/api/admin/ai/logs')
}

async function restoreSession() {
  const token = getAccessToken(mode.value)
  if (!token) {
    if (mode.value === 'admin') {
      await router.replace('/admin/login')
      return
    }
    await loadPublicData()
    return
  }
  try {
    const current: any = await apiGet('/api/auth/me')
    user.value = current
    if (mode.value === 'admin') {
      if (current.role !== 'ADMIN') {
        message.warning('当前账号没有管理员权限')
        await router.replace('/admin/login')
        return
      }
      page.value = 'adminDashboard'
      await loadAdminData()
    } else {
      if (current.role === 'ADMIN') {
        await router.replace('/admin')
        return
      }
      mode.value = 'student'
      page.value = 'dashboard'
      await loadStudentData()
    }
  } catch {
    clearSession()
    if (mode.value === 'admin') {
      await router.replace('/admin/login')
    } else {
      await loadPublicData()
    }
  }
}

function buildGuestDashboard() {
  return {
    user: guestUser,
    nextLevelExperience: 300,
    todayMinutes: 0,
    videoCompleted: 0,
    questionAccuracy: 0,
    labCompleted: 0,
    gameCompleted: 0,
    continueCourse: courses.value[0],
    recentLogs: ['游客可浏览公开课程；登录后保存经验、进度、AI 对话和 JupyterLab 状态。']
  }
}

function logout(showMessage = true) {
  clearSession()
  user.value = { ...guestUser }
  userProgress.value = {}
  experienceLogs.value = []
  questionAttempts.value = []
  aiConversations.value = []
  activeAiConversationId.value = null
  aiMessages.value = defaultAiMessages()
  if (mode.value === 'admin') {
    router.replace('/admin/login')
  } else {
    page.value = 'courses'
    dashboard.value = buildGuestDashboard()
  }
  if (showMessage) {
    message.success('已退出，当前为游客浏览')
  }
}

function clearSession() {
  clearAuthSession(mode.value)
}

function requireLogin(tip: string) {
  if (isAuthenticated.value) return true
  message.info(tip)
  router.push('/login')
  return false
}

function openCourse(course: any) {
  selectedCourse.value = course
  deepLinkedChapterId.value = null
  page.value = 'courseDetail'
  resetPageScroll()
}

function closeCourse() {
  page.value = 'courses'
  deepLinkedChapterId.value = null
  if (route.query.courseId || route.query.chapterId) {
    router.replace({ name: 'student-platform' })
  }
}

function restoreLearningDeepLink() {
  if (mode.value !== 'student') return
  const courseId = Number(route.query.courseId || 0)
  const chapterId = Number(route.query.chapterId || 0)
  if (!courseId) return
  const course = courses.value.find((item) => item.id === courseId)
  if (!course) return
  selectedCourse.value = course
  deepLinkedChapterId.value = chapterId || null
  page.value = 'courseDetail'
  resetPageScroll()
}

function resetPageScroll() {
  void nextTick(() => window.scrollTo({ top: 0, left: 0, behavior: 'auto' }))
}

async function refreshStudentData() {
  dashboard.value = await apiGet('/api/learning/dashboard')
  userProgress.value = await apiGet('/api/users/me/progress')
  experienceLogs.value = await apiGet('/api/users/me/experience-logs')
  questionAttempts.value = await apiGet('/api/users/me/question-attempts')
  courses.value = await apiGet('/api/learning/courses')
  ranking.value = await apiGet('/api/learning/ranking')
  if (selectedCourse.value) {
    selectedCourse.value = courses.value.find((item) => item.id === selectedCourse.value.id)
  }
}

async function completeResource(resource: any) {
  if (!requireLogin('登录后才能保存完成状态并获得经验')) return
  const result: any = resource.type === 'VIDEO'
    ? await apiPost(`/api/learning/videos/${resource.id}/progress`, { progress: 100 })
    : resource.type === 'LAB'
      ? await apiPost(`/api/jupyter/labs/${resource.id}/complete`)
      : await apiPost(`/api/learning/resources/${resource.id}/complete`)
  if (result.completed) {
    message.success(result.experienceGained > 0 ? `获得 ${result.experienceGained} 经验` : '该资源已奖励过，本次不重复发放')
    user.value.experience = result.currentExperience || user.value.experience
    user.value.level = result.currentLevel || user.value.level
    user.value.levelName = result.levelName || user.value.levelName
    await refreshStudentData()
  } else {
    message.info(result.message || '资源尚未完成')
  }
}

async function completeGame(payload: any) {
  const result: any = await apiPost(`/api/learning/game-sessions/${payload.sessionId}/complete`, {
    nonce: payload.nonce,
    score: payload.score,
    durationSeconds: payload.durationSeconds,
    evidence: payload.evidence || {}
  })
  if (result.authRequiredForReward) {
    message.info('游戏已完成；登录后才能保存成绩、进度和经验')
    return
  }
  if (result.completed) {
    message.success(result.experienceGained > 0
      ? `游戏得分 ${result.gameScore}，获得 ${result.experienceGained} 经验`
      : `游戏得分 ${result.gameScore}，最佳 ${result.bestScore}，该资源已奖励过`)
    user.value.experience = result.currentExperience || user.value.experience
    user.value.level = result.currentLevel || user.value.level
    user.value.levelName = result.levelName || user.value.levelName
    await refreshStudentData()
  } else {
    message.info(result.message || '游戏成绩未保存')
  }
}

async function handleQuestionProgress(result: any) {
  if (!isAuthenticated.value) {
    message.info('本次游客练习已完成；登录后可保存进度与经验')
    return
  }
  if (result.passed) message.success('题组已通过，学习进度已更新')
  await refreshStudentData()
}

async function reportVideoProgress(payload: any) {
  if (!isAuthenticated.value) return
  try {
    const result: any = await apiPost(`/api/learning/videos/${payload.resource.id}/progress`, {
      progressPercent: payload.progressPercent,
      currentSeconds: payload.currentSeconds,
      durationSeconds: payload.durationSeconds
    })
    if (payload.progressPercent >= 100 && result.completed) {
      message.success(result.experienceGained > 0
        ? `视频学习完成，获得 ${result.experienceGained} 经验`
        : '视频学习完成，本资源经验已发放过')
      user.value.experience = result.currentExperience || user.value.experience
      user.value.level = result.currentLevel || user.value.level
      user.value.levelName = result.levelName || user.value.levelName
      await refreshStudentData()
    }
  } catch {
    // 播放进度会在下一次 timeupdate 自动重试，不打断视频播放。
  }
}

async function launchLab(resource: any) {
  if (!requireLogin('JupyterLab 实验需要登录后进入独立容器')) return
  const result: any = await apiPost(`/api/jupyter/labs/${resource.id}/launch`)
  if (result.launched === false) {
    message.warning(result.message || '实验暂不可启动')
    return
  }
  window.open(result.launchUrl, '_blank', 'noopener,noreferrer')
  message.success(`正在进入独立实验空间 ${result.workspace}`)
}

async function sendAiMessage(content: string) {
  if (!requireLogin('AI 对话需要登录后保存上下文')) return
  if (!activeAiConversationId.value) {
    await loadAiConversations()
  }
  if (!activeAiConversationId.value) {
    await createAiConversation()
  }
  aiMessages.value.push({ role: 'USER', content })
  const messages: any = await apiPost(`/api/ai/conversations/${activeAiConversationId.value}/messages`, { content })
  aiMessages.value = messages.map((item: any) => ({ role: item.role, content: item.content }))
  await loadAiConversations(false)
}

async function loadAiConversations(loadMessages = true) {
  aiConversations.value = await apiGet('/api/ai/conversations')
  if (!activeAiConversationId.value && aiConversations.value.length) {
    activeAiConversationId.value = aiConversations.value[0].id
  }
  if (loadMessages && activeAiConversationId.value) {
    await loadAiMessages(activeAiConversationId.value)
  }
}

async function loadAiMessages(conversationId: number) {
  const messages: any[] = await apiGet(`/api/ai/conversations/${conversationId}/messages`)
  aiMessages.value = messages.length
    ? messages.map((item: any) => ({ role: item.role, content: item.content }))
    : defaultAiMessages()
}

async function createAiConversation() {
  if (!requireLogin('登录后才能创建 AI 会话')) return
  const conversation: any = await apiPost('/api/ai/conversations', { title: '新的 AI 学习对话' })
  activeAiConversationId.value = conversation.id
  await loadAiConversations(false)
  aiMessages.value = defaultAiMessages()
}

async function selectAiConversation(id: number) {
  activeAiConversationId.value = id
  await loadAiMessages(id)
}

async function deleteAiConversation(id: number) {
  await apiDelete(`/api/ai/conversations/${id}`)
  if (activeAiConversationId.value === id) {
    activeAiConversationId.value = null
  }
  await loadAiConversations()
  message.success('AI 会话已删除')
}

function defaultAiMessages() {
  return [{ role: 'ASSISTANT', content: '你好，我是课程 AI 助手。你可以问我线性回归、CNN、Notebook 实验或题目解析。' }]
}

onMounted(async () => {
  try {
    await restoreSession()
    restoreLearningDeepLink()
  } finally {
    appLoading.value = false
  }
})
</script>
