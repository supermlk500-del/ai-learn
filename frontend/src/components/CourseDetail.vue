<template>
  <div v-if="course">
    <section v-if="!activeChapter" class="detail-hero">
      <div>
        <a-button class="back-btn" @click="$emit('back')">返回课程学习</a-button>
        <h1>{{ course.title }}</h1>
        <p>{{ course.description }}</p>
        <div class="hero-tags">
          <a-tag color="blue">分类：{{ course.categoryName }}</a-tag>
          <a-tag color="purple">难度：Lv.{{ course.difficulty }}</a-tag>
          <a-tag color="green">总经验：{{ course.totalExperience }}</a-tag>
        </div>
      </div>
      <div class="growth-card transparent">
        <h3>课程进度</h3>
        <a-progress :percent="course.progress" />
        <p>资源按章节组织：视频、题目、Notebook 实验、互动游戏、代码资源。</p>
      </div>
    </section>

    <div v-if="!activeChapter" class="chapter-list">
      <a-card v-for="chapter in course.chapters" :key="chapter.id" class="chapter-card">
        <div class="chapter-head">
          <div>
            <h2>{{ chapter.title }}</h2>
            <p>{{ chapter.description }}</p>
          </div>
          <a-progress type="circle" :percent="chapter.progress" :size="72" />
        </div>
        <div class="chapter-start">
          <a-button type="primary" @click="startChapter(chapter)">开始本章学习</a-button>
          <span>正文中按顺序串联视频、题目、Notebook 实验、游戏和代码。</span>
        </div>
        <div class="resource-list">
          <div v-for="resource in chapter.resources" :key="resource.id" class="resource-row" :class="{ locked: resource.locked }">
            <div class="resource-icon">{{ typeIcon(resource.type) }}</div>
            <div>
              <b>{{ resource.title }}</b>
              <p>{{ typeLabel(resource.type) }} · Lv.{{ resource.difficulty }} · 奖励 {{ resource.experience }} 经验</p>
            </div>
            <a-tag :color="resource.completed ? 'green' : resource.locked ? 'orange' : 'blue'">
              {{ resource.completed ? '已完成' : resource.locked ? `Lv.${resource.difficulty} 解锁` : '可学习' }}
            </a-tag>
            <a-button :disabled="resource.locked" @click="openResource(resource)">{{ actionLabel(resource.type) }}</a-button>
          </div>
        </div>
      </a-card>
    </div>

    <section v-else class="chapter-study-page">
      <div class="study-head">
        <div>
          <a-button class="back-btn" @click="activeChapter = null">返回章节路径</a-button>
          <h1>{{ activeChapter.title }}</h1>
          <p>{{ course.title }} / 本章正文会把配套视频、题目、实验、游戏和代码按学习顺序串起来。</p>
        </div>
        <div class="study-progress-card">
          <b>章节进度</b>
          <a-progress :percent="activeChapter.progress" />
          <span>{{ completedCount(activeChapter) }} / {{ activeChapter.resources.length }} 个资源已完成</span>
        </div>
      </div>

      <article class="lesson-page">
        <div class="lesson-hero">
          <h2>本章学习路线</h2>
          <p>先看视频建立概念，再完成题目检查理解，随后进入 Notebook 实验和互动游戏巩固，最后查看代码资源复现实验。</p>
        </div>
        <div class="study-nav">
          <a
            v-for="resource in activeChapter.resources"
            :key="resource.id"
            class="study-nav-item"
            :href="`#resource-${resource.id}`"
          >
            {{ typeLabel(resource.type) }}
          </a>
        </div>

        <section
          v-for="resource in activeChapter.resources"
          :id="`resource-${resource.id}`"
          :key="resource.id"
          class="study-section"
          :class="{ locked: resource.locked }"
        >
          <div class="study-section-head">
            <div class="resource-icon">{{ typeIcon(resource.type) }}</div>
            <div>
              <h3>{{ resource.title }}</h3>
              <p>{{ sectionIntro(resource) }}</p>
            </div>
            <a-tag :color="resource.completed ? 'green' : resource.locked ? 'orange' : 'blue'">
              {{ resource.completed ? '已完成' : resource.locked ? `Lv.${resource.difficulty} 解锁` : `奖励 ${resource.experience} 经验` }}
            </a-tag>
          </div>

          <template v-if="resource.type === 'VIDEO'">
            <div class="inline-player">
              <video
                v-if="resource.fileResourceId && protectedFileUrl(resource)"
                :src="protectedFileUrl(resource)"
                controls
                preload="metadata"
                @timeupdate="updateVideoProgress($event, resource)"
                @ended="finishInlineVideo($event, resource)"
              />
              <div v-else class="video-box">视频播放区：{{ resource.title }}</div>
            </div>
            <a-alert message="观看到 100% 才会触发完成；游客只能浏览公开信息，登录后保存进度。" type="info" show-icon />
          </template>

          <template v-else-if="resource.type === 'QUESTION'">
            <div class="inline-quiz">
              <b>{{ resource.title }}</b>
              <p>本练习由多道题组成，支持单选、多选、判断和填空；完成后可查看逐题解析。</p>
            </div>
          </template>

          <template v-else-if="resource.type === 'LAB'">
            <div class="inline-lab">
              <b>Notebook：{{ resource.fileName || resource.title }}</b>
              <p>进入 JupyterLab 后会为当前学生创建独立工作区，并记录实验会话状态。</p>
            </div>
          </template>

          <template v-else-if="resource.type === 'GAME'">
            <div class="inline-game">
              <b>{{ resource.title }}</b>
              <p>通过得分和用时记录学习挑战，完成后累计到个人成长和排行榜。</p>
            </div>
          </template>

          <template v-else>
            <pre class="code-box">import numpy as np
def predict(x, w, b):
    return w * x + b</pre>
          </template>

          <div class="study-actions">
            <a-button :disabled="resource.locked" @click="openResource(resource)">{{ actionLabel(resource.type) }}</a-button>
            <a-button
              v-if="['LAB', 'CODE'].includes(resource.type)"
              :disabled="resource.locked"
              type="primary"
              @click="complete(resource)"
            >
              标记完成
            </a-button>
          </div>
        </section>
      </article>
    </section>

    <a-drawer
      v-model:open="drawerOpen"
      :title="activeResource?.title"
      :width="['QUESTION', 'GAME'].includes(activeResource?.type) ? 'min(1040px, calc(100vw - 32px))' : 620"
    >
      <div v-if="activeResource" class="resource-panel">
        <template v-if="activeResource.type === 'VIDEO'">
          <video
            v-if="activeResource.fileResourceId && protectedFileUrl(activeResource)"
            class="video-player"
            :src="protectedFileUrl(activeResource)"
            controls
            preload="metadata"
            @timeupdate="updateVideoProgress($event, activeResource)"
            @ended="finishVideo"
          />
          <a-alert v-else-if="activeResource.fileResourceId" message="登录后才能播放受保护视频文件。" type="warning" show-icon />
          <div v-else class="video-box">视频：{{ activeResource.title }}</div>
          <a-progress :percent="activeResource.completed ? 100 : videoProgress" />
          <a-alert message="视频观看到 100% 后首次发放经验，重复观看不再发放。" type="info" show-icon />
          <a-space>
            <a-button v-if="activeResource.fileResourceId" @click="openBoundFile(activeResource)">新窗口打开</a-button>
            <a-button v-if="!activeResource.fileResourceId" type="primary" @click="complete(activeResource)">模拟观看到 100%</a-button>
          </a-space>
        </template>

        <template v-else-if="activeResource.type === 'QUESTION'">
          <QuestionSetPlayer
            :key="activeResource.id"
            :resource="activeResource"
            :authenticated="authenticated"
            @progress-updated="$emit('question-progress', $event)"
          />
        </template>

        <template v-else-if="activeResource.type === 'LAB'">
          <a-alert message="Spring Boot 作为 OAuth2 授权入口，JupyterHub 单独运行，为当前学生创建独立容器和持久化工作目录。" type="info" show-icon />
          <div class="notebook-card">{{ activeResource.fileName }}</div>
          <a-descriptions bordered size="small" :column="1">
            <a-descriptions-item label="工作目录">/home/jovyan/work/course/{{ activeResource.fileName }}</a-descriptions-item>
            <a-descriptions-item label="会话记录">启动后写入 jupyter_lab_session，完成实验后状态更新为 COMPLETED</a-descriptions-item>
          </a-descriptions>
          <a-space>
            <a-button v-if="activeResource.fileResourceId" @click="openBoundFile(activeResource)">打开 Notebook 文件</a-button>
            <a-button type="primary" @click="$emit('launch-lab', activeResource)">进入 JupyterLab</a-button>
            <a-button @click="complete(activeResource)">标记完成实验</a-button>
          </a-space>
        </template>

        <template v-else-if="activeResource.type === 'GAME'">
          <LearningGame :key="activeResource.id" :resource="activeResource" @complete="submitGame" />
        </template>

        <template v-else>
          <pre class="code-box">import numpy as np
def predict(x, w, b):
    return w * x + b</pre>
          <a-space>
            <a-button v-if="activeResource.fileResourceId" @click="openBoundFile(activeResource)">打开代码文件</a-button>
            <a-button type="primary" @click="complete(activeResource)">标记完成代码学习</a-button>
          </a-space>
        </template>
      </div>
    </a-drawer>
  </div>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { message } from 'ant-design-vue'
import LearningGame from './LearningGame.vue'
import QuestionSetPlayer from './QuestionSetPlayer.vue'
import { getAccessToken } from '../authStorage'

defineProps<{ course: any; authenticated: boolean }>()
const emit = defineEmits(['complete', 'video-progress', 'complete-game', 'question-progress', 'launch-lab', 'back'])
const drawerOpen = ref(false)
const activeResource = ref<any>(null)
const activeChapter = ref<any>(null)
const videoProgress = ref(0)
const reportedVideoSeconds = new Map<number, number>()

const typeIcon = (type: string) => ({ VIDEO: '视', QUESTION: '题', LAB: '实', GAME: '游', CODE: '码' }[type] || '资')
const typeLabel = (type: string) => ({ VIDEO: '视频', QUESTION: '题组练习', LAB: 'Notebook 实验', GAME: '互动游戏', CODE: '代码资源' }[type] || type)
const actionLabel = (type: string) => ({ VIDEO: '学习', QUESTION: '答题', LAB: '进入实验', GAME: '开始游戏', CODE: '查看代码' }[type] || '查看')

function startChapter(chapter: any) {
  activeChapter.value = chapter
}

function completedCount(chapter: any) {
  return (chapter.resources || []).filter((resource: any) => resource.completed).length
}

function sectionIntro(resource: any) {
  const intro: Record<string, string> = {
    VIDEO: '先通过视频建立概念框架，关注问题背景、核心公式和操作步骤。',
    QUESTION: '完成视频后用题目检查理解，答错不扣经验，重点阅读解析。',
    LAB: '在 Notebook 中运行代码验证本节方法，实验完成后记录独立会话状态。',
    GAME: '把抽象知识转成可观察的互动挑战，用得分和用时反馈掌握程度。',
    CODE: '下载或查看配套代码，在本地或 JupyterLab 中复现实验流程。'
  }
  return intro[resource.type] || '完成本资源后会更新学习进度。'
}

function openResource(resource: any) {
  activeResource.value = resource
  videoProgress.value = resource.completed ? 100 : 0
  drawerOpen.value = true
}

function complete(resource: any) {
  emit('complete', resource)
}

function updateVideoProgress(event: Event, resource: any) {
  const video = event.target as HTMLVideoElement
  if (!video.duration || Number.isNaN(video.duration)) return
  videoProgress.value = Math.min(99, Math.round((video.currentTime * 100) / video.duration))
  const currentSeconds = Math.floor(video.currentTime)
  const lastReported = reportedVideoSeconds.get(resource.id) || 0
  if (currentSeconds - lastReported >= 10) {
    reportedVideoSeconds.set(resource.id, currentSeconds)
    emit('video-progress', {
      resource,
      currentSeconds,
      durationSeconds: Math.ceil(video.duration),
      progressPercent: videoProgress.value
    })
  }
}

function finishVideo(event: Event) {
  videoProgress.value = 100
  if (activeResource.value) {
    reportFinalVideo(event, activeResource.value)
    complete(activeResource.value)
  }
}

function finishInlineVideo(event: Event, resource: any) {
  videoProgress.value = 100
  reportFinalVideo(event, resource)
  complete(resource)
}

function reportFinalVideo(event: Event, resource: any) {
  const video = event.target as HTMLVideoElement
  const durationSeconds = Math.max(0, Math.ceil(video.duration || 0))
  reportedVideoSeconds.set(resource.id, durationSeconds)
  emit('video-progress', {
    resource,
    currentSeconds: durationSeconds,
    durationSeconds,
    progressPercent: 100
  })
}

function submitGame(payload: any) {
  emit('complete-game', payload)
}

function protectedFileUrl(resource: any) {
  const token = getAccessToken('student')
  return token ? `/api/learning/resources/${resource.id}/file?access_token=${encodeURIComponent(token)}` : ''
}

async function openBoundFile(resource: any) {
  const token = getAccessToken('student')
  if (!token) {
    message.info('登录后才能访问受保护资源文件')
    return
  }
  const response = await fetch(`/api/learning/resources/${resource.id}/file`, {
    headers: { Authorization: `Bearer ${token}` }
  })
  if (!response.ok) {
    message.error(await response.text() || '资源文件不可访问')
    return
  }
  const blob = await response.blob()
  const url = URL.createObjectURL(blob)
  window.open(url, '_blank')
}
</script>
