<template>
  <div class="profile-page">
    <header class="page-heading-row profile-page-heading">
      <div>
        <span class="page-eyebrow">学习档案</span>
        <h1>个人中心</h1>
        <p>集中查看账号资料、当前等级、课程进度和经验记录。</p>
      </div>
      <a-button danger @click="$emit('logout')">
        <LogoutOutlined />
        退出登录
      </a-button>
    </header>

    <section class="profile-overview-panel" aria-label="账号与等级概览">
      <div class="profile-identity">
        <a-avatar :size="64">{{ user.nickname?.slice(0, 1) || '学' }}</a-avatar>
        <div>
          <h2>{{ user.nickname || '学习者' }}</h2>
          <p>{{ profileCaption }}</p>
        </div>
      </div>

      <div class="profile-level-block">
        <div class="profile-level-heading">
          <span>当前学习等级</span>
          <strong>Lv.{{ user.level || 1 }}</strong>
        </div>
        <h3>{{ user.levelName || '初学者' }}</h3>
        <div class="profile-level-progress-label">
          <span>升级进度</span>
          <b>{{ levelProgress }}%</b>
        </div>
        <a-progress :percent="levelProgress" :show-info="false" size="small" />
        <div class="profile-level-exp">
          <span>累计经验</span>
          <strong><span v-counter="user.experience || 0"></span> / <span v-counter="nextLevelExperience"></span></strong>
        </div>
      </div>

      <div class="profile-overview-facts">
        <div>
          <BookOutlined />
          <span>参与课程</span>
          <strong v-counter="courses.length"></strong>
        </div>
        <div>
          <CheckCircleOutlined />
          <span>完成资源</span>
          <strong v-counter="progress.completedResources || 0"></strong>
        </div>
      </div>
    </section>

    <section class="profile-stat-grid" aria-label="学习统计">
      <article v-for="stat in stats" :key="stat.label">
        <span>{{ stat.label }}</span>
        <strong>{{ stat.value }}</strong>
      </article>
    </section>

    <div class="profile-content-grid">
      <section class="profile-panel profile-course-panel" aria-labelledby="profile-course-title">
        <div class="panel-heading">
          <div>
            <span class="section-kicker">课程主线</span>
            <h2 id="profile-course-title">课程学习进度</h2>
          </div>
          <BookOutlined />
        </div>
        <div v-if="courses.length" class="profile-course-list">
          <div v-for="course in courses" :key="course.id" class="profile-course-item">
            <div>
              <strong>{{ course.title }}</strong>
              <span>{{ course.categoryName || '课程' }}</span>
            </div>
            <a-progress :percent="course.progress || 0" :show-info="false" size="small" />
            <b>{{ course.progress || 0 }}%</b>
          </div>
        </div>
        <div v-else class="compact-empty"><p>暂未加入课程，进入课程中心选择学习方向。</p></div>
      </section>

      <section class="profile-panel" aria-labelledby="profile-exp-title">
        <div class="panel-heading">
          <div>
            <span class="section-kicker">成长记录</span>
            <h2 id="profile-exp-title">经验流水</h2>
          </div>
          <HistoryOutlined />
        </div>
        <div v-if="experienceLogs.length" class="profile-record-list">
          <div v-for="(log, index) in experienceLogs.slice(0, 8)" :key="log.id || index" class="profile-record-item">
            <span class="activity-dot" />
            <div>
              <strong>{{ log.description }}</strong>
              <small>{{ formatDate(log.createdAt) }}</small>
            </div>
          </div>
        </div>
        <div v-else class="compact-empty"><p>完成学习资源后，经验奖励记录会显示在这里。</p></div>
      </section>

      <section class="profile-panel profile-recent-panel" aria-labelledby="profile-recent-title">
        <div class="panel-heading">
          <div>
            <span class="section-kicker">最近学习</span>
            <h2 id="profile-recent-title">最近完成资源</h2>
          </div>
          <CheckCircleOutlined />
        </div>
        <div v-if="progress.recentCompleted?.length" class="profile-record-list">
          <div v-for="(item, index) in progress.recentCompleted" :key="`${item.title}-${index}`" class="profile-record-item recent-resource-item">
            <span class="activity-dot" />
            <div>
              <strong>{{ item.courseTitle }} / {{ item.title }}</strong>
              <small>获得 {{ item.experience || 0 }} 经验</small>
            </div>
          </div>
        </div>
        <div v-else class="compact-empty"><p>最近完成的视频、题组、实验或游戏会显示在这里。</p></div>
      </section>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { BookOutlined, CheckCircleOutlined, HistoryOutlined, LogoutOutlined } from '@ant-design/icons-vue'

defineEmits(['logout'])

const props = defineProps<{
  user: any
  courses: any[]
  progress: any
  experienceLogs: any[]
  nextLevelExperience: number
}>()

const levelProgress = computed(() => Math.min(
  100,
  Math.round((props.user?.experience || 0) * 100 / Math.max(1, props.nextLevelExperience || 1))
))

const profileCaption = computed(() => {
  const schoolInfo = [props.user?.school, props.user?.college].filter(Boolean).join(' / ')
  return schoolInfo || '领域大模型学习账号'
})

const stats = computed(() => [
  { label: '完成视频', value: props.progress.completedVideos || 0 },
  { label: '完成题目', value: props.progress.completedQuestions || 0 },
  { label: '完成实验', value: props.progress.completedLabs || 0 },
  { label: '完成游戏', value: props.progress.completedGames || 0 },
  { label: '游戏次数', value: props.progress.gameAttempts || 0 },
  { label: '游戏最高分', value: props.progress.bestGameScore || 0 },
  { label: '答题正确率', value: `${props.progress.questionAccuracy || 0}%` },
  { label: '累计经验', value: props.user?.experience || 0 }
])

function formatDate(value: string) {
  if (!value) return ''
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return value
  return new Intl.DateTimeFormat('zh-CN', {
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit'
  }).format(date)
}
</script>
