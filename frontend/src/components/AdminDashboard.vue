<template>
  <div class="admin-dashboard-page">
    <header class="page-heading-row admin-page-heading">
      <div>
        <span class="page-eyebrow">平台运营概览</span>
        <h1>管理员仪表盘</h1>
        <p>快速查看内容规模、今日活跃情况和学习排行。</p>
      </div>
      <span class="dashboard-date">{{ todayLabel }}</span>
    </header>

    <section class="admin-metric-grid" aria-label="平台数据概览">
      <article v-for="metric in metrics" :key="metric.key" class="admin-metric-card">
        <div class="admin-metric-icon" :class="`metric-${metric.tone}`">
          <component :is="metric.icon" />
        </div>
        <span>{{ metric.label }}</span>
        <strong>{{ metric.value }}</strong>
        <small>{{ metric.description }}</small>
      </article>
    </section>

    <div class="admin-overview-grid">
      <section class="admin-overview-panel trend-panel" aria-labelledby="trend-title">
        <div class="panel-heading">
          <div>
            <span class="section-kicker">活跃趋势</span>
            <h2 id="trend-title">近 7 天学习量</h2>
          </div>
          <LineChartOutlined />
        </div>
        <div v-if="trendValues.length" class="trend-chart">
          <div v-for="(item, index) in trendValues" :key="index" class="trend-column">
            <span>{{ item }}</span>
            <div class="trend-track">
              <i :style="{ height: `${trendHeight(item)}%` }" />
            </div>
            <small>{{ trendLabels[index] }}</small>
          </div>
        </div>
        <div v-else class="compact-empty"><p>暂无学习趋势数据。</p></div>
      </section>

      <section class="admin-overview-panel ranking-panel" aria-labelledby="ranking-title">
        <div class="panel-heading">
          <div>
            <span class="section-kicker">学习表现</span>
            <h2 id="ranking-title">排行榜概览</h2>
          </div>
          <TrophyOutlined />
        </div>
        <div v-if="ranking.length" class="ranking-preview-list">
          <div v-for="item in ranking.slice(0, 5)" :key="item.rank" class="ranking-preview-item">
            <span class="rank-index">{{ item.rank }}</span>
            <div>
              <strong>{{ item.nickname }}</strong>
              <small>Lv.{{ item.level || 1 }}</small>
            </div>
            <b>{{ item.experience }} 经验</b>
          </div>
        </div>
        <div v-else class="compact-empty"><p>暂无学习排行数据。</p></div>
      </section>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import {
  BookOutlined,
  ExperimentOutlined,
  FileTextOutlined,
  LineChartOutlined,
  LoginOutlined,
  MessageOutlined,
  PlayCircleOutlined,
  TeamOutlined,
  TrophyOutlined
} from '@ant-design/icons-vue'

const props = defineProps<{ summary: any; ranking: any[] }>()

const todayLabel = new Intl.DateTimeFormat('zh-CN', {
  year: 'numeric',
  month: 'long',
  day: 'numeric'
}).format(new Date())

const metrics = computed(() => [
  { key: 'users', label: '用户总数', value: props.summary?.userTotal || 0, description: '平台注册学习用户', icon: TeamOutlined, tone: 'blue' },
  { key: 'courses', label: '课程总数', value: props.summary?.courseTotal || 0, description: '已创建课程', icon: BookOutlined, tone: 'violet' },
  { key: 'videos', label: '视频总数', value: props.summary?.videoTotal || 0, description: '课程配套视频', icon: PlayCircleOutlined, tone: 'cyan' },
  { key: 'questions', label: '题目总数', value: props.summary?.questionTotal || 0, description: '题库中的题目', icon: FileTextOutlined, tone: 'green' },
  { key: 'labs', label: '实验总数', value: props.summary?.labTotal || 0, description: 'Notebook 实验', icon: ExperimentOutlined, tone: 'orange' },
  { key: 'games', label: '游戏总数', value: props.summary?.gameTotal || 0, description: '互动小游戏', icon: TrophyOutlined, tone: 'blue' },
  { key: 'logins', label: '今日登录', value: props.summary?.todayLogin || 0, description: '今日登录用户数', icon: LoginOutlined, tone: 'cyan' },
  { key: 'answers', label: '今日答题', value: props.summary?.todayAnswers || 0, description: '今日答题次数', icon: FileTextOutlined, tone: 'green' },
  { key: 'ai', label: '今日 AI 调用', value: props.summary?.todayAiCalls || 0, description: 'AI 助手调用次数', icon: MessageOutlined, tone: 'violet' }
])

const trendValues = computed<number[]>(() => props.summary?.trends || [])
const trendLabels = ['一', '二', '三', '四', '五', '六', '日']
const maxTrend = computed(() => Math.max(1, ...trendValues.value))
const trendHeight = (value: number) => Math.max(8, Math.round(value * 100 / maxTrend.value))
</script>
