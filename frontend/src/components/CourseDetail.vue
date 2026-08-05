<template>
  <div v-if="course" class="course-studio-shell">
    <section class="course-studio-dark">
      <header class="course-studio-header">
        <div class="course-studio-header-inner">
          <button class="studio-brand-mark" type="button" aria-label="返回学习平台" @click="$emit('back')">
            <img src="/images/logo.png" alt="领域大模型" />
          </button>

          <h1>{{ course.title }}</h1>

          <div class="studio-course-progress" aria-label="当前课程学习进度">
            <div>
              <span>学习进度</span>
              <strong>{{ course.progress }}%</strong>
            </div>
            <a-progress :percent="course.progress" :show-info="false" />
          </div>

          <button class="studio-mobile-directory" type="button" aria-label="打开课程目录" @click="directoryOpen = true">
            <UnorderedListOutlined />
          </button>
        </div>
      </header>

      <div class="course-studio-workspace">
        <main
          ref="fullscreenStage"
          class="course-resource-stage"
          :class="`resource-${String(activeResource?.type || 'empty').toLowerCase()}`"
        >
          <header class="resource-stage-header">
            <div class="resource-stage-title">
              <component :is="activeResourceIcon" />
              <span>
                <strong>{{ activeResource?.title || '课程资源' }}</strong>
                <small>{{ activeResourceTypeLabel }}</small>
              </span>
            </div>

            <div class="resource-stage-actions">
              <span v-if="activeResource?.completed" class="resource-complete-label">
                <CheckOutlined />
                已完成
              </span>
              <button type="button" :aria-label="isFullscreen ? '退出全屏' : '进入全屏'" @click="toggleFullscreen">
                <FullscreenExitOutlined v-if="isFullscreen" />
                <FullscreenOutlined v-else />
              </button>
            </div>
          </header>

          <div class="resource-stage-content">
            <a-empty v-if="!activeResource" description="本课程暂未配置学习资源" />

            <div v-else-if="activeResource.locked" class="studio-resource-locked">
              <LockOutlined />
              <h2>该资源尚未解锁</h2>
              <p>达到 Lv.{{ activeResource.difficulty }} 后即可继续学习。</p>
            </div>

            <template v-else-if="activeResource.type === 'VIDEO'">
              <video
                v-if="videoUrl"
                :key="activeResource.id"
                ref="videoPlayer"
                :src="videoUrl"
                controls
                controlslist="nodownload"
                preload="metadata"
                @loadedmetadata="restoreVideoPosition"
                @timeupdate="updateVideoProgress"
                @ended="finishVideo"
              />
              <div v-else class="studio-video-login">
                <LockOutlined />
                <h2>登录后播放课程视频</h2>
                <p>登录后会保存观看位置，并在首次完整观看后发放经验。</p>
                <a-button type="primary" size="large" @click="goToLogin">前往登录</a-button>
              </div>
            </template>

            <LearningGame
              v-else-if="activeResource.type === 'GAME'"
              :key="activeResource.id"
              :resource="activeResource"
              immersive
              @complete="$emit('complete-game', $event)"
            />

            <div v-else-if="activeResource.type === 'QUESTION'" class="studio-light-stage">
              <QuestionSetPlayer
                :key="activeResource.id"
                :resource="activeResource"
                :authenticated="authenticated"
                @progress-updated="$emit('question-progress', $event)"
              />
            </div>

            <div v-else-if="activeResource.type === 'LAB'" class="studio-document-stage">
              <div class="studio-document-icon"><ExperimentOutlined /></div>
              <h2>{{ activeResource.title }}</h2>
              <p>进入独立 JupyterLab 工作区运行 Notebook，实验文件和会话状态会按当前账号分别保存。</p>
              <dl>
                <div>
                  <dt>实验文件</dt>
                  <dd>{{ activeResource.fileName || '课程 Notebook' }}</dd>
                </div>
                <div>
                  <dt>经验奖励</dt>
                  <dd>{{ activeResource.experience }} 经验</dd>
                </div>
              </dl>
              <div class="studio-document-actions">
                <a-button v-if="activeResource.fileResourceId" @click="openBoundFile(activeResource)">查看 Notebook</a-button>
                <a-button type="primary" @click="$emit('launch-lab', activeResource)">进入 JupyterLab</a-button>
                <a-button v-if="!activeResource.completed" @click="$emit('complete', activeResource)">标记完成</a-button>
              </div>
            </div>

            <div v-else class="studio-code-stage">
              <div class="studio-code-toolbar">
                <span>{{ activeResource.fileName || `${course.title.toLowerCase().replaceAll(' ', '_')}.py` }}</span>
                <div>
                  <a-button v-if="activeResource.fileResourceId" size="small" @click="openBoundFile(activeResource)">打开文件</a-button>
                  <a-button v-if="!activeResource.completed" size="small" type="primary" @click="$emit('complete', activeResource)">标记完成</a-button>
                </div>
              </div>
              <pre><code><span class="code-keyword">import</span> numpy <span class="code-keyword">as</span> np

<span class="code-keyword">def</span> <span class="code-function">train_model</span>(features, labels):
    model = create_model()
    model.fit(features, labels)
    <span class="code-keyword">return</span> model

metrics = evaluate(model, test_data)
print(metrics)</code></pre>
            </div>
          </div>
        </main>

        <aside class="course-studio-directory">
          <CourseStudioDirectory
            :course="course"
            :active-resource-id="activeResource?.id"
            @select="selectResource"
          />
        </aside>
      </div>
    </section>

    <section class="course-studio-introduction">
      <div class="course-introduction-inner">
        <article class="course-introduction-copy">
          <span>课程介绍</span>
          <h2>{{ course.title }}</h2>
          <p>{{ course.description }}</p>
        </article>

        <dl class="course-introduction-facts">
          <div>
            <dt>{{ course.chapters.length }}</dt>
            <dd>个学习章节</dd>
          </div>
          <div>
            <dt>{{ totalResources }}</dt>
            <dd>项配套资源</dd>
          </div>
          <div>
            <dt>{{ course.totalExperience }}</dt>
            <dd>课程经验</dd>
          </div>
        </dl>

        <div class="course-introduction-chapters">
          <article v-for="(chapter, index) in course.chapters" :key="chapter.id">
            <span>{{ String(index + 1).padStart(2, '0') }}</span>
            <div>
              <h3>{{ chapter.title }}</h3>
              <p>{{ chapter.description }}</p>
              <small>{{ chapter.resources.length }} 项资源 · {{ chapter.progress }}%</small>
            </div>
          </article>
        </div>
      </div>
    </section>

    <a-drawer
      v-model:open="directoryOpen"
      class="studio-directory-drawer"
      placement="right"
      :width="Math.min(360, viewportWidth)"
      :closable="false"
    >
      <CourseStudioDirectory
        :course="course"
        :active-resource-id="activeResource?.id"
        @select="selectResource"
      />
    </a-drawer>
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { message } from 'ant-design-vue'
import {
  CheckOutlined,
  CodeOutlined,
  ExperimentOutlined,
  FileTextOutlined,
  FormOutlined,
  FullscreenExitOutlined,
  FullscreenOutlined,
  LockOutlined,
  PlayCircleOutlined,
  UnorderedListOutlined
} from '@ant-design/icons-vue'
import CourseStudioDirectory from './CourseStudioDirectory.vue'
import LearningGame from './LearningGame.vue'
import QuestionSetPlayer from './QuestionSetPlayer.vue'
import { apiGet } from '../api'
import { getAccessToken } from '../authStorage'

const props = defineProps<{ course: any; authenticated: boolean; initialChapterId?: number | null }>()
const emit = defineEmits(['complete', 'video-progress', 'complete-game', 'question-progress', 'launch-lab', 'back'])
const router = useRouter()
const activeResource = ref<any>(null)
const directoryOpen = ref(false)
const fullscreenStage = ref<HTMLElement | null>(null)
const videoPlayer = ref<HTMLVideoElement | null>(null)
const savedVideoProgress = ref<any>(null)
const videoProgress = ref(0)
const lastReportedSecond = ref(0)
const resumeApplied = ref(false)
const isFullscreen = ref(false)
const viewportWidth = ref(typeof window === 'undefined' ? 360 : window.innerWidth)
const resourceIconMap: Record<string, any> = {
  VIDEO: PlayCircleOutlined,
  GAME: CodeOutlined,
  QUESTION: FormOutlined,
  LAB: ExperimentOutlined,
  CODE: FileTextOutlined
}
const resourceTypeLabels: Record<string, string> = {
  VIDEO: '视频演示',
  GAME: '代码游戏',
  QUESTION: '关联题目',
  LAB: 'Notebook 实验',
  CODE: '代码资源'
}

const allResources = computed(() =>
  (props.course?.chapters || []).flatMap((chapter: any) => chapter.resources || [])
)

const totalResources = computed(() => allResources.value.length)

const activeResourceIcon = computed(() =>
  resourceIconMap[String(activeResource.value?.type || '')] || FileTextOutlined
)

const activeResourceTypeLabel = computed(() =>
  resourceTypeLabels[String(activeResource.value?.type || '')] || '课程学习资源'
)

const videoUrl = computed(() => {
  if (activeResource.value?.type !== 'VIDEO' || !activeResource.value?.fileResourceId) return ''
  const token = getAccessToken('student')
  return token
    ? `/api/learning/resources/${activeResource.value.id}/file?access_token=${encodeURIComponent(token)}`
    : ''
})

watch(
  () => [props.course, props.initialChapterId],
  selectInitialResource,
  { immediate: true }
)

watch(
  () => [activeResource.value?.id, props.authenticated],
  loadVideoProgress,
  { immediate: true }
)

onMounted(() => {
  document.addEventListener('fullscreenchange', handleFullscreenChange)
  window.addEventListener('resize', updateViewportWidth)
})

onBeforeUnmount(() => {
  document.removeEventListener('fullscreenchange', handleFullscreenChange)
  window.removeEventListener('resize', updateViewportWidth)
})

function selectInitialResource() {
  if (!props.course) {
    activeResource.value = null
    return
  }
  const current = allResources.value.find((resource: any) => resource.id === activeResource.value?.id)
  if (current) {
    activeResource.value = current
    return
  }
  const linkedChapter = Number(props.initialChapterId || 0)
    ? (props.course.chapters || []).find((chapter: any) => chapter.id === Number(props.initialChapterId))
    : null
  activeResource.value = linkedChapter?.resources?.[0]
    || allResources.value.find((resource: any) => resource.type === 'VIDEO')
    || allResources.value[0]
    || null
}

function selectResource(resource: any) {
  if (resource.locked) return
  activeResource.value = resource
  directoryOpen.value = false
}

async function loadVideoProgress() {
  savedVideoProgress.value = null
  videoProgress.value = 0
  lastReportedSecond.value = 0
  resumeApplied.value = false
  if (activeResource.value?.type !== 'VIDEO' || !props.authenticated) return
  try {
    savedVideoProgress.value = await apiGet(`/api/learning/videos/${activeResource.value.id}/progress`)
    videoProgress.value = Number(savedVideoProgress.value?.progressPercent || 0)
    lastReportedSecond.value = Number(savedVideoProgress.value?.currentSeconds || 0)
  } catch {
    savedVideoProgress.value = null
  }
}

function restoreVideoPosition() {
  if (!videoPlayer.value || resumeApplied.value) return
  const savedSeconds = Number(savedVideoProgress.value?.currentSeconds || 0)
  const completed = Boolean(savedVideoProgress.value?.completed || activeResource.value?.completed)
  if (!completed && savedSeconds > 0 && savedSeconds < videoPlayer.value.duration - 3) {
    videoPlayer.value.currentTime = savedSeconds
  }
  resumeApplied.value = true
}

function updateVideoProgress() {
  const player = videoPlayer.value
  if (!player || !Number.isFinite(player.duration) || player.duration <= 0) return
  const currentSeconds = Math.floor(player.currentTime)
  const durationSeconds = Math.floor(player.duration)
  const progressPercent = Math.min(99, Math.floor((player.currentTime / player.duration) * 100))
  videoProgress.value = progressPercent
  if (currentSeconds - lastReportedSecond.value < 10) return
  lastReportedSecond.value = currentSeconds
  emit('video-progress', { resource: activeResource.value, progressPercent, currentSeconds, durationSeconds })
}

function finishVideo() {
  const player = videoPlayer.value
  if (!player) return
  videoProgress.value = 100
  lastReportedSecond.value = Math.floor(player.duration)
  emit('video-progress', {
    resource: activeResource.value,
    progressPercent: 100,
    currentSeconds: Math.floor(player.duration),
    durationSeconds: Math.floor(player.duration)
  })
}

async function toggleFullscreen() {
  if (!fullscreenStage.value) return
  if (document.fullscreenElement) {
    await document.exitFullscreen()
  } else {
    await fullscreenStage.value.requestFullscreen()
  }
}

function handleFullscreenChange() {
  isFullscreen.value = document.fullscreenElement === fullscreenStage.value
}

function updateViewportWidth() {
  viewportWidth.value = window.innerWidth
}

function goToLogin() {
  router.push('/login')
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
  window.open(url, '_blank', 'noopener,noreferrer')
  window.setTimeout(() => URL.revokeObjectURL(url), 60_000)
}
</script>
