<template>
  <div class="student-dashboard">
    <section class="dashboard-intro" aria-labelledby="dashboard-title">
      <div class="dashboard-intro-copy">
        <span class="dashboard-eyebrow">学习工作台</span>
        <h1 id="dashboard-title">{{ greeting }}，今天继续向前一步</h1>
        <p>课程、视频、题目、Notebook 实验和小游戏都围绕同一条学习路径组织。</p>
      </div>
      <div class="next-action">
        <span>建议下一步</span>
        <strong>{{ continueCourse?.title || '从课程中心选择学习方向' }}</strong>
        <a-button type="primary" @click="startPrimary">
          {{ continueCourse ? '继续学习' : '浏览课程' }}
          <ArrowRightOutlined />
        </a-button>
      </div>
    </section>

    <section class="dashboard-stats" aria-label="学习数据概览">
      <article v-for="stat in statCards" :key="stat.key" class="dashboard-stat-card">
        <div class="stat-icon" :class="`stat-icon-${stat.tone}`">
          <component :is="stat.icon" />
        </div>
        <div class="stat-content">
          <span>{{ stat.label }}</span>
          <strong><span v-if="typeof stat.value === 'number'" v-counter="stat.value"></span><span v-else>{{ stat.value }}</span></strong>
          <small>{{ stat.description }}</small>
        </div>
        <a-progress
          v-if="stat.progress !== undefined"
          class="stat-progress"
          :percent="stat.progress"
          :show-info="false"
          size="small"
        />
      </article>
    </section>

    <section class="dashboard-section recommended-section" aria-labelledby="recommended-title">
      <div class="section-heading">
        <div>
          <h2 id="recommended-title">推荐课程</h2>
        </div>
        <a-button type="text" @click="$emit('browse-courses')">
          查看全部
          <ArrowRightOutlined />
        </a-button>
      </div>

      <div v-if="recommendedCourses.length" class="recommended-course-grid" :class="{ 'is-single': recommendedCourses.length === 1 }">
        <article
          v-for="course in recommendedCourses"
          :key="course.id"
          class="recommended-course-card"
          tabindex="0"
          @click="$emit('open-course', course)"
          @keydown.enter="$emit('open-course', course)"
        >
          <div class="course-card-topline">
            <span class="quiet-tag">{{ course.categoryName || '通用课程' }}</span>
            <span class="course-difficulty">Lv.{{ course.difficulty || 1 }}</span>
          </div>
          <h3>{{ course.title }}</h3>
          <p>{{ course.description || '围绕核心知识点组织视频、练习、实验和互动内容。' }}</p>
          <div class="course-card-meta">
            <span><ReadOutlined /> {{ course.chapters?.length || 0 }} 章</span>
            <span><AppstoreOutlined /> {{ countResources(course) }} 项资源</span>
            <span><StarOutlined /> {{ course.totalExperience || 0 }} 经验</span>
          </div>
          <div class="course-progress-row">
            <a-progress :percent="course.progress || 0" :show-info="false" size="small" />
            <span>{{ course.progress || 0 }}%</span>
          </div>
          <a-button type="primary" ghost @click.stop="$emit('open-course', course)">
            进入课程
            <ArrowRightOutlined />
          </a-button>
        </article>
      </div>

      <div v-else class="dashboard-empty">
        <div class="empty-icon"><BookOutlined /></div>
        <div>
          <h3>课程内容正在准备中</h3>
          <p>管理员发布课程后，会在这里展示完整的学习路径。</p>
        </div>
        <a-button type="primary" @click="$emit('browse-courses')">前往课程中心</a-button>
      </div>
    </section>

    <div class="dashboard-lower-grid">
      <section class="dashboard-panel continue-panel" aria-labelledby="continue-title">
        <div class="panel-heading">
          <div>
            <span class="section-kicker">学习路径</span>
            <h2 id="continue-title">继续学习</h2>
          </div>
          <span v-if="continueCourse" class="progress-number">{{ continueCourse.progress || 0 }}%</span>
        </div>

        <template v-if="continueCourse">
          <div class="continue-course-title">
            <span>{{ continueCourse.categoryName || '课程' }}</span>
            <strong>{{ continueCourse.title }}</strong>
          </div>
          <div class="resource-summary">
            <div v-for="item in resourceSummary" :key="item.type">
              <span>{{ item.label }}</span>
              <strong>{{ item.done }}/{{ item.total }}</strong>
            </div>
          </div>
          <a-progress :percent="continueCourse.progress || 0" :show-info="false" />
          <a-button type="primary" @click="$emit('open-course', continueCourse)">
            继续当前课程
            <ArrowRightOutlined />
          </a-button>
        </template>
        <div v-else class="compact-empty">
          <p>选择一门课程后，这里会汇总各类配套资源的完成情况。</p>
          <a-button @click="$emit('browse-courses')">选择课程</a-button>
        </div>
      </section>

      <section class="dashboard-panel activity-panel" aria-labelledby="activity-title">
        <div class="panel-heading">
          <div>
            <span class="section-kicker">成长记录</span>
            <h2 id="activity-title">最近经验流水</h2>
          </div>
          <HistoryOutlined />
        </div>
        <div v-if="recentLogs.length" class="activity-list">
          <div v-for="(log, index) in recentLogs.slice(0, 5)" :key="`${log}-${index}`" class="activity-item">
            <span class="activity-dot" />
            <p>{{ log }}</p>
          </div>
        </div>
        <div v-else class="compact-empty">
          <p>完成视频、题组、实验或小游戏后，经验记录会出现在这里。</p>
        </div>
      </section>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import {
  AppstoreOutlined,
  ArrowRightOutlined,
  BookOutlined,
  CheckCircleOutlined,
  ClockCircleOutlined,
  ExperimentOutlined,
  HistoryOutlined,
  PlayCircleOutlined,
  ReadOutlined,
  StarOutlined,
  TrophyOutlined
} from '@ant-design/icons-vue'

const props = defineProps<{ dashboard: any; courses: any[] }>()
const emit = defineEmits(['open-course', 'browse-courses'])

const continueCourse = computed(() => props.dashboard?.continueCourse || props.courses[0] || null)
const recommendedCourses = computed(() => props.courses.slice(0, 3))
const recentLogs = computed<string[]>(() => props.dashboard?.recentLogs || [])
const greeting = computed(() => {
  const nickname = props.dashboard?.user?.nickname
  return nickname && nickname !== '游客' ? `${nickname}同学` : '欢迎来到领域大模型'
})

const statCards = computed(() => [
  {
    key: 'minutes',
    label: '今日学习时长',
    value: `${props.dashboard?.todayMinutes || 0} 分钟`,
    description: '建议目标 30 分钟',
    progress: Math.min(100, Math.round((props.dashboard?.todayMinutes || 0) * 100 / 30)),
    icon: ClockCircleOutlined,
    tone: 'blue'
  },
  {
    key: 'video',
    label: '视频完成数',
    value: props.dashboard?.videoCompleted || 0,
    description: '观看到 100% 计为完成',
    icon: PlayCircleOutlined,
    tone: 'violet'
  },
  {
    key: 'question',
    label: '题目正确率',
    value: `${props.dashboard?.questionAccuracy || 0}%`,
    description: '答错不扣除经验',
    icon: CheckCircleOutlined,
    tone: 'green'
  },
  {
    key: 'lab',
    label: '实验完成数',
    value: props.dashboard?.labCompleted || 0,
    description: '独立 Notebook 工作空间',
    icon: ExperimentOutlined,
    tone: 'orange'
  },
  {
    key: 'game',
    label: '游戏完成数',
    value: props.dashboard?.gameCompleted || 0,
    description: '通关后奖励一次经验',
    icon: TrophyOutlined,
    tone: 'cyan'
  }
])

const resourceTypes = [
  { type: 'VIDEO', label: '视频' },
  { type: 'QUESTION', label: '题目' },
  { type: 'LAB', label: '实验' },
  { type: 'GAME', label: '游戏' },
  { type: 'CODE', label: '代码' }
]

const resourceSummary = computed(() => resourceTypes.map((item) => ({
  ...item,
  done: countDone(continueCourse.value, item.type),
  total: countTotal(continueCourse.value, item.type)
})))

function startPrimary() {
  if (continueCourse.value) {
    emit('open-course', continueCourse.value)
  } else {
    emit('browse-courses')
  }
}

function countResources(course: any) {
  return (course?.chapters || []).reduce(
    (sum: number, chapter: any) => sum + (chapter.resources || []).length,
    0
  )
}

function countTotal(course: any, type: string) {
  return (course?.chapters || []).reduce(
    (sum: number, chapter: any) => sum + (chapter.resources || []).filter((resource: any) => resource.type === type).length,
    0
  )
}

function countDone(course: any, type: string) {
  return (course?.chapters || []).reduce(
    (sum: number, chapter: any) => sum + (chapter.resources || []).filter((resource: any) => resource.type === type && resource.completed).length,
    0
  )
}
</script>
