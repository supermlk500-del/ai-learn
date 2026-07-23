<template>
  <div class="immersive-shell" :class="`is-${resourceType.toLowerCase()}`">
    <header class="immersive-header">
      <button class="header-command back-command" type="button" aria-label="返回课程章节" @click="returnToCourse">
        <ArrowLeftOutlined />
        <span class="command-label">返回课程</span>
      </button>

      <div class="resource-identity">
        <img src="/images/logo.png" alt="领域大模型" />
        <div>
          <span>{{ resourceType === 'VIDEO' ? '视频演示' : '代码游戏' }}</span>
          <strong>{{ resource?.title || '正在加载学习资源' }}</strong>
        </div>
      </div>

      <div class="header-actions">
        <span v-if="resource?.completed" class="completion-chip"><CheckCircleFilled /> 已完成</span>
        <button
          class="header-command fullscreen-command"
          type="button"
          :aria-label="isFullscreen ? '退出全屏' : '进入全屏'"
          :title="isFullscreen ? '退出全屏' : '进入全屏'"
          @click="toggleFullscreen"
        >
          <FullscreenExitOutlined v-if="isFullscreen" />
          <FullscreenOutlined v-else />
          <span class="command-label">{{ isFullscreen ? '退出全屏' : '全屏' }}</span>
        </button>
      </div>
    </header>

    <main class="immersive-main">
      <div v-if="loading" class="resource-state">
        <a-spin size="large" tip="正在准备学习空间..." />
      </div>

      <a-result
        v-else-if="errorText"
        class="resource-state"
        status="warning"
        title="暂时无法打开该资源"
        :sub-title="errorText"
      >
        <template #extra>
          <a-space>
            <a-button @click="returnToCourse">返回课程</a-button>
            <a-button type="primary" @click="loadResource">重新加载</a-button>
          </a-space>
        </template>
      </a-result>

      <section v-else-if="resourceType === 'GAME' && resource" ref="fullscreenStage" class="resource-stage immersive-game-stage">
        <LearningGame :key="resource.id" :resource="resource" immersive @complete="completeGame" />
      </section>

      <section v-else-if="resource" class="video-workspace">
        <div ref="fullscreenStage" class="resource-stage video-stage">
          <video
            v-if="videoUrl"
            ref="videoPlayer"
            :src="videoUrl"
            controls
            controlslist="nodownload"
            preload="metadata"
            @loadedmetadata="restoreVideoPosition"
            @timeupdate="updateVideoProgress"
            @ended="finishVideo"
          />
          <div v-else class="video-locked">
            <LockOutlined />
            <h2>登录后播放课程视频</h2>
            <p>登录后会保存观看位置，并在首次完整观看后发放经验。</p>
            <a-button type="primary" size="large" @click="goToLogin">前往登录</a-button>
          </div>
        </div>

        <aside class="video-notes">
          <div>
            <span class="section-label">VIDEO LESSON</span>
            <h1>{{ resource.title }}</h1>
            <p>{{ course?.title }} / {{ chapter?.title }}</p>
          </div>

          <div class="progress-panel">
            <div class="progress-heading">
              <span>观看进度</span>
              <strong>{{ displayProgress }}%</strong>
            </div>
            <a-progress :percent="displayProgress" :show-info="false" />
            <p>{{ videoStatusText }}</p>
          </div>

          <div class="video-guidance">
            <PlayCircleOutlined />
            <p>观看到 100% 后完成本节。经验仅首次发放，重复观看不会重复奖励。</p>
          </div>

          <a-button block size="large" @click="returnToCourse">返回本章学习路线</a-button>
        </aside>
      </section>
    </main>
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { message } from 'ant-design-vue'
import {
  ArrowLeftOutlined,
  CheckCircleFilled,
  FullscreenExitOutlined,
  FullscreenOutlined,
  LockOutlined,
  PlayCircleOutlined
} from '@ant-design/icons-vue'
import { apiGet, apiPost } from '../api'
import { getAccessToken } from '../authStorage'
import LearningGame from './LearningGame.vue'

const props = defineProps<{
  resourceId: number
  resourceType: 'VIDEO' | 'GAME'
}>()

const route = useRoute()
const router = useRouter()
const loading = ref(true)
const errorText = ref('')
const course = ref<any>(null)
const chapter = ref<any>(null)
const resource = ref<any>(null)
const fullscreenStage = ref<HTMLElement | null>(null)
const videoPlayer = ref<HTMLVideoElement | null>(null)
const videoProgress = ref(0)
const savedVideoProgress = ref<any>(null)
const isFullscreen = ref(false)
const reportingVideo = ref(false)
const lastReportedSecond = ref(0)
const resumeApplied = ref(false)

const authenticated = computed(() => Boolean(getAccessToken('student')))
const videoUrl = computed(() => {
  if (props.resourceType !== 'VIDEO' || !resource.value?.fileResourceId) return ''
  const token = getAccessToken('student')
  return token
    ? `/api/learning/resources/${resource.value.id}/file?access_token=${encodeURIComponent(token)}`
    : ''
})
const displayProgress = computed(() => resource.value?.completed ? 100 : videoProgress.value)
const videoStatusText = computed(() => {
  if (resource.value?.completed) return '本视频已完成，可以随时再次复习。'
  if (videoProgress.value > 0) return `已记录到 ${videoProgress.value}%，下次可继续观看。`
  return authenticated.value ? '播放后将自动记录观看位置。' : '游客可浏览课程信息，登录后播放视频。'
})

watch(() => [props.resourceId, props.resourceType], loadResource, { immediate: true })

onMounted(() => document.addEventListener('fullscreenchange', handleFullscreenChange))
onBeforeUnmount(() => document.removeEventListener('fullscreenchange', handleFullscreenChange))

async function loadResource() {
  loading.value = true
  errorText.value = ''
  course.value = null
  chapter.value = null
  resource.value = null
  videoProgress.value = 0
  savedVideoProgress.value = null
  resumeApplied.value = false
  try {
    const courses = await apiGet<any[]>('/api/learning/courses')
    for (const candidateCourse of courses) {
      for (const candidateChapter of candidateCourse.chapters || []) {
        const candidateResource = (candidateChapter.resources || []).find((item: any) => item.id === props.resourceId)
        if (candidateResource) {
          course.value = candidateCourse
          chapter.value = candidateChapter
          resource.value = candidateResource
          break
        }
      }
      if (resource.value) break
    }
    if (!resource.value || resource.value.type !== props.resourceType) {
      throw new Error('资源不存在，或资源类型与当前页面不匹配')
    }
    if (resource.value.locked) {
      throw new Error(`当前资源需要 Lv.${resource.value.difficulty} 才能解锁`)
    }
    document.title = `${resource.value.title} - 领域大模型`
    if (props.resourceType === 'VIDEO' && authenticated.value) {
      try {
        savedVideoProgress.value = await apiGet(`/api/learning/videos/${props.resourceId}/progress`)
        videoProgress.value = Number(savedVideoProgress.value?.progressPercent || 0)
        lastReportedSecond.value = Number(savedVideoProgress.value?.currentSeconds || 0)
      } catch {
        savedVideoProgress.value = null
      }
    }
  } catch (error: any) {
    errorText.value = error?.message || '资源加载失败'
  } finally {
    loading.value = false
  }
}

function returnToCourse() {
  const courseId = Number(route.query.courseId || course.value?.id || 0)
  const chapterId = Number(route.query.chapterId || chapter.value?.id || 0)
  router.push({
    name: 'student-platform',
    query: {
      ...(courseId ? { courseId: String(courseId) } : {}),
      ...(chapterId ? { chapterId: String(chapterId) } : {})
    }
  })
}

function goToLogin() {
  router.push({ name: 'student-login', query: { redirect: route.fullPath } })
}

async function toggleFullscreen() {
  if (document.fullscreenElement) {
    await document.exitFullscreen()
    return
  }
  if (!fullscreenStage.value) return
  try {
    await fullscreenStage.value.requestFullscreen()
  } catch {
    message.warning('浏览器未允许进入全屏，请再次点击或使用播放器自带的全屏按钮')
  }
}

function handleFullscreenChange() {
  isFullscreen.value = Boolean(document.fullscreenElement)
}

function restoreVideoPosition() {
  if (!videoPlayer.value || resumeApplied.value) return
  const savedSeconds = Number(savedVideoProgress.value?.currentSeconds || 0)
  const completed = Boolean(savedVideoProgress.value?.completed || resource.value?.completed)
  if (!completed && savedSeconds > 0 && savedSeconds < videoPlayer.value.duration - 3) {
    videoPlayer.value.currentTime = savedSeconds
  }
  resumeApplied.value = true
}

function updateVideoProgress() {
  const video = videoPlayer.value
  if (!video?.duration || Number.isNaN(video.duration)) return
  const currentSeconds = Math.floor(video.currentTime)
  videoProgress.value = Math.min(99, Math.round((video.currentTime * 100) / video.duration))
  if (authenticated.value && currentSeconds - lastReportedSecond.value >= 10) {
    void reportVideoProgress(videoProgress.value, currentSeconds, Math.ceil(video.duration))
  }
}

async function reportVideoProgress(progressPercent: number, currentSeconds: number, durationSeconds: number) {
  if (!authenticated.value || reportingVideo.value) return null
  reportingVideo.value = true
  try {
    const result = await apiPost<any>(`/api/learning/videos/${props.resourceId}/progress`, {
      progressPercent,
      currentSeconds,
      durationSeconds
    })
    lastReportedSecond.value = currentSeconds
    return result
  } catch {
    return null
  } finally {
    reportingVideo.value = false
  }
}

async function finishVideo() {
  const video = videoPlayer.value
  if (!video) return
  while (reportingVideo.value) {
    await new Promise((resolve) => window.setTimeout(resolve, 60))
  }
  videoProgress.value = 100
  const result = await reportVideoProgress(100, Math.ceil(video.duration), Math.ceil(video.duration))
  if (!result) {
    message.warning('视频已播放完成，但进度暂未保存，请保持网络连接后重新播放结尾')
    return
  }
  resource.value.completed = Boolean(result.completed)
  message.success(result.experienceGained > 0
    ? `视频学习完成，获得 ${result.experienceGained} 经验`
    : '视频学习完成，本资源经验已发放过')
}

async function completeGame(payload: any) {
  try {
    const result = await apiPost<any>(`/api/learning/game-sessions/${payload.sessionId}/complete`, {
      nonce: payload.nonce,
      score: payload.score,
      durationSeconds: payload.durationSeconds,
      evidence: payload.evidence || {}
    })
    if (result.authRequiredForReward) {
      message.info('游戏已完成；登录后才保存成绩、进度和经验')
      return
    }
    if (!result.completed) {
      message.info(result.message || '本次游戏尚未达到通关条件')
      return
    }
    resource.value.completed = true
    message.success(result.experienceGained > 0
      ? `游戏得分 ${result.gameScore}，获得 ${result.experienceGained} 经验`
      : `游戏得分 ${result.gameScore}，本资源经验已发放过`)
  } catch (error: any) {
    message.error(error?.message || '游戏成绩保存失败')
  }
}
</script>

<style scoped>
.immersive-shell {
  --page-bg: #f8fafc;
  --surface: #ffffff;
  --line: #e2e8f0;
  --text: #0f172a;
  --muted: #64748b;
  --primary: #2563eb;
  min-height: 100dvh;
  color: var(--text);
  background: var(--page-bg);
}

.immersive-header {
  height: 68px;
  padding: 0 18px;
  display: grid;
  grid-template-columns: minmax(170px, 1fr) minmax(0, 2fr) minmax(170px, 1fr);
  align-items: center;
  gap: 16px;
  border-bottom: 1px solid var(--line);
  background: rgba(255, 255, 255, 0.96);
}

.header-command {
  height: 40px;
  width: fit-content;
  padding: 0 13px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  color: #334155;
  font-weight: 700;
  border: 1px solid var(--line);
  border-radius: 6px;
  background: #fff;
  cursor: pointer;
  transition: border-color 160ms ease, color 160ms ease, background 160ms ease;
}

.header-command:hover,
.header-command:focus-visible {
  color: var(--primary);
  border-color: #93b4f8;
  background: #eff6ff;
  outline: none;
}

.resource-identity {
  min-width: 0;
  display: flex;
  justify-content: center;
  align-items: center;
  gap: 11px;
}

.resource-identity img {
  width: 36px;
  height: 36px;
  object-fit: contain;
}

.resource-identity > div {
  min-width: 0;
  display: grid;
  gap: 1px;
}

.resource-identity span {
  color: var(--muted);
  font-size: 11px;
  font-weight: 700;
}

.resource-identity strong {
  overflow: hidden;
  font-size: 15px;
  white-space: nowrap;
  text-overflow: ellipsis;
}

.header-actions {
  display: flex;
  justify-content: flex-end;
  align-items: center;
  gap: 10px;
}

.completion-chip {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  color: #15803d;
  font-size: 13px;
  font-weight: 700;
}

.immersive-main {
  height: calc(100dvh - 68px);
  min-height: 520px;
  padding: 14px;
}

.resource-state {
  height: 100%;
  display: grid;
  place-items: center;
  align-content: center;
}

.resource-stage {
  overflow: hidden;
  border: 1px solid var(--line);
  border-radius: 6px;
  background: var(--surface);
}

.immersive-game-stage {
  height: 100%;
  padding: 12px;
  display: block;
}

.video-workspace {
  height: 100%;
  max-width: 1680px;
  margin: 0 auto;
  display: grid;
  grid-template-columns: minmax(0, 1fr) 320px;
  gap: 14px;
}

.video-stage {
  min-width: 0;
  display: grid;
  place-items: center;
  background: #080d17;
}

.video-stage video {
  width: 100%;
  height: 100%;
  max-height: calc(100dvh - 96px);
  object-fit: contain;
  background: #080d17;
}

.video-locked {
  max-width: 430px;
  padding: 32px;
  color: #e2e8f0;
  text-align: center;
}

.video-locked > span {
  color: #93b4f8;
  font-size: 38px;
}

.video-locked h2 {
  margin: 18px 0 8px;
  color: #f8fafc;
  font-size: 24px;
}

.video-locked p {
  margin: 0 0 22px;
  color: #94a3b8;
  line-height: 1.7;
}

.video-notes {
  min-width: 0;
  padding: 26px;
  display: flex;
  flex-direction: column;
  gap: 26px;
  border: 1px solid var(--line);
  border-radius: 6px;
  background: var(--surface);
}

.section-label {
  color: var(--primary);
  font-size: 11px;
  font-weight: 800;
}

.video-notes h1 {
  margin: 10px 0 8px;
  font-size: clamp(22px, 2vw, 30px);
  line-height: 1.25;
}

.video-notes > div > p,
.progress-panel p {
  margin: 0;
  color: var(--muted);
  line-height: 1.65;
}

.progress-panel {
  padding: 18px;
  border: 1px solid var(--line);
  border-radius: 6px;
  background: #f8fafc;
}

.progress-heading {
  margin-bottom: 10px;
  display: flex;
  justify-content: space-between;
  align-items: center;
  font-size: 14px;
}

.progress-heading strong {
  color: var(--primary);
}

.progress-panel p {
  margin-top: 8px;
  font-size: 13px;
}

.video-guidance {
  display: grid;
  grid-template-columns: 34px minmax(0, 1fr);
  gap: 12px;
  align-items: start;
}

.video-guidance > span {
  color: var(--primary);
  font-size: 26px;
}

.video-guidance p {
  margin: 0;
  color: #475569;
  font-size: 13px;
  line-height: 1.7;
}

.video-notes > :last-child {
  margin-top: auto;
}

.resource-stage:fullscreen {
  width: 100vw;
  height: 100vh;
  padding: 12px;
  border: 0;
  border-radius: 0;
  background: #080d17;
}

.immersive-game-stage:fullscreen {
  background: #f8fafc;
}

@media (max-width: 900px) {
  .immersive-header {
    grid-template-columns: auto minmax(0, 1fr) auto;
  }

  .resource-identity {
    justify-content: flex-start;
  }

  .resource-identity img,
  .resource-identity span,
  .completion-chip,
  .header-command .command-label {
    display: none;
  }

  .header-command {
    width: 40px;
    padding: 0;
  }

  .video-workspace {
    grid-template-columns: 1fr;
    grid-template-rows: minmax(320px, 58dvh) auto;
    height: auto;
  }

  .immersive-main {
    height: auto;
    min-height: calc(100dvh - 68px);
    padding: 10px;
  }

  .immersive-game-stage {
    height: calc(100dvh - 88px);
    padding: 8px;
  }

  .video-notes {
    padding: 20px;
  }
}

@media (prefers-reduced-motion: reduce) {
  .header-command {
    transition: none;
  }
}
</style>
