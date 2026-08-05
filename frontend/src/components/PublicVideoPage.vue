<template>
  <div class="public-video-shell">
    <header class="public-video-header">
      <button class="header-command" type="button" aria-label="返回网站首页" @click="returnHome">
        <ArrowLeftOutlined />
        <span class="command-label">返回首页</span>
      </button>

      <div class="video-identity">
        <img src="/images/logo.png" alt="领域大模型" />
        <div>
          <span>平台介绍</span>
          <strong>领域大模型平台介绍</strong>
        </div>
      </div>

      <div class="header-actions">
        <button
          class="header-command"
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

    <main class="public-video-main">
      <section class="public-video-workspace">
        <div ref="fullscreenStage" class="public-video-stage">
          <video
            ref="videoPlayer"
            src="/media/about-platform.mp4"
            controls
            controlslist="nodownload"
            playsinline
            preload="metadata"
            @loadedmetadata="syncVideoProgress"
            @timeupdate="syncVideoProgress"
            @ended="videoEnded = true"
          />
        </div>

        <aside class="public-video-notes">
          <div>
            <span class="section-label">PLATFORM VIDEO</span>
            <h1>领域大模型平台介绍</h1>
            <p>领域大模型 / AI 教学实践平台</p>
          </div>

          <div class="progress-panel">
            <div class="progress-heading">
              <span>观看进度</span>
              <strong>{{ progressPercent }}%</strong>
            </div>
            <a-progress :percent="progressPercent" :show-info="false" />
            <p>{{ progressStatus }}</p>
          </div>

          <div class="video-guidance">
            <PlayCircleOutlined />
            <p>这是公开的平台介绍视频，不计入课程学习进度，也不发放经验。课程视频请从对应课程章节进入。</p>
          </div>

          <a-button block size="large" @click="returnHome">返回网站首页</a-button>
        </aside>
      </section>
    </main>
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { message } from 'ant-design-vue'
import {
  ArrowLeftOutlined,
  FullscreenExitOutlined,
  FullscreenOutlined,
  PlayCircleOutlined
} from '@ant-design/icons-vue'

const router = useRouter()
const fullscreenStage = ref<HTMLElement | null>(null)
const videoPlayer = ref<HTMLVideoElement | null>(null)
const progressPercent = ref(0)
const videoEnded = ref(false)
const isFullscreen = ref(false)

const progressStatus = computed(() => {
  if (videoEnded.value) return '平台介绍已观看完毕，可以随时重新播放。'
  if (progressPercent.value > 0) return `当前已观看到 ${progressPercent.value}%。`
  return '播放后将在本页面显示观看进度。'
})

onMounted(() => {
  document.title = '平台介绍 - 领域大模型'
  document.addEventListener('fullscreenchange', handleFullscreenChange)
})

onBeforeUnmount(() => {
  document.removeEventListener('fullscreenchange', handleFullscreenChange)
  document.title = '领域大模型'
})

function returnHome() {
  void router.push({ name: 'website-home' })
}

function syncVideoProgress() {
  const video = videoPlayer.value
  if (!video?.duration || Number.isNaN(video.duration)) return
  progressPercent.value = Math.min(100, Math.round((video.currentTime * 100) / video.duration))
  if (video.currentTime < video.duration) videoEnded.value = false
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
</script>

<style scoped>
.public-video-shell {
  --page-bg: #f8fafc;
  --surface: #ffffff;
  --line: #e2e8f0;
  --text: #0f172a;
  --muted: #64748b;
  --primary: #2563eb;
  width: 100%;
  min-height: 100dvh;
  overflow-x: hidden;
  color: var(--text);
  background: var(--page-bg);
}

.public-video-header {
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
  width: fit-content;
  height: 40px;
  padding: 0 13px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  border: 1px solid var(--line);
  border-radius: 6px;
  color: #334155;
  background: #fff;
  font-weight: 700;
  cursor: pointer;
  transition: border-color 160ms ease, color 160ms ease, background 160ms ease;
}

.header-command:hover,
.header-command:focus-visible {
  border-color: #93b4f8;
  color: var(--primary);
  background: #eff6ff;
  outline: none;
}

.video-identity {
  min-width: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 11px;
}

.video-identity img {
  width: 36px;
  height: 36px;
  object-fit: contain;
}

.video-identity > div {
  min-width: 0;
  display: grid;
  gap: 1px;
}

.video-identity span {
  color: var(--muted);
  font-size: 11px;
  font-weight: 700;
}

.video-identity strong {
  overflow: hidden;
  font-size: 15px;
  white-space: nowrap;
  text-overflow: ellipsis;
}

.header-actions {
  display: flex;
  justify-content: flex-end;
}

.public-video-main {
  width: 100%;
  height: calc(100dvh - 68px);
  min-height: 520px;
  padding: 14px;
}

.public-video-workspace {
  width: 100%;
  min-width: 0;
  height: 100%;
  max-width: 1680px;
  margin: 0 auto;
  display: grid;
  grid-template-columns: minmax(0, 1fr) 320px;
  gap: 14px;
}

.public-video-stage {
  width: 100%;
  max-width: 100%;
  min-width: 0;
  overflow: hidden;
  display: grid;
  place-items: center;
  border: 1px solid var(--line);
  border-radius: 6px;
  background: #080d17;
}

.public-video-stage video {
  display: block;
  width: 100%;
  min-width: 0;
  max-width: 100%;
  height: 100%;
  max-height: calc(100dvh - 96px);
  object-fit: contain;
  background: #080d17;
}

.public-video-notes {
  width: 100%;
  max-width: 100%;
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

.public-video-notes h1 {
  margin: 10px 0 8px;
  font-size: clamp(22px, 2vw, 30px);
  line-height: 1.25;
}

.public-video-notes > div > p,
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
  align-items: center;
  justify-content: space-between;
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
  align-items: start;
  gap: 12px;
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

.public-video-notes > :last-child {
  margin-top: auto;
}

.public-video-stage:fullscreen {
  width: 100vw;
  height: 100vh;
  border: 0;
  border-radius: 0;
  background: #080d17;
}

@media (max-width: 900px) {
  .public-video-header {
    grid-template-columns: auto minmax(0, 1fr) auto;
  }

  .video-identity {
    justify-content: flex-start;
  }

  .video-identity img,
  .video-identity span,
  .header-command .command-label {
    display: none;
  }

  .header-command {
    width: 40px;
    padding: 0;
  }

  .public-video-main {
    height: auto;
    min-height: calc(100dvh - 68px);
    padding: 10px;
  }

  .public-video-workspace {
    height: auto;
    grid-template-columns: 1fr;
    grid-template-rows: minmax(220px, 56dvh) auto;
  }

  .public-video-notes {
    padding: 20px;
  }
}

@media (max-width: 480px) {
  .public-video-header {
    height: 60px;
    padding: 0 10px;
    gap: 10px;
  }

  .video-identity strong {
    font-size: 14px;
  }

  .public-video-main {
    min-height: calc(100dvh - 60px);
    padding: 8px;
  }

  .public-video-workspace {
    grid-template-rows: minmax(210px, 42dvh) auto;
    gap: 8px;
  }

  .public-video-notes {
    padding: 18px;
    gap: 20px;
  }
}

@media (prefers-reduced-motion: reduce) {
  .header-command {
    transition: none;
  }
}
</style>
