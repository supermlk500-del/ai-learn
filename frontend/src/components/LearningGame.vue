<template>
  <div class="game-runtime" :class="{ immersive }">
    <div v-if="loading" class="game-loading"><a-spin tip="正在创建游戏会话..." /></div>
    <a-result v-else-if="errorText" status="warning" title="游戏暂时无法启动" :sub-title="errorText">
      <template #extra><a-button @click="loadGame">重新加载</a-button></template>
    </a-result>
    <template v-else-if="launchInfo">
      <div class="game-runtime-bar">
        <div>
          <b>{{ launchInfo.name }}</b>
          <span>v{{ launchInfo.version }} · {{ launchInfo.runtime === 'SERVICE' ? '独立服务实验' : '网页互动游戏' }}</span>
        </div>
        <a-progress :percent="progress" :show-info="false" size="small" />
      </div>
      <div class="game-frame-wrap" :style="frameStyle">
        <iframe
          ref="gameFrame"
          :src="launchInfo.launchUrl"
          :title="resource.title"
          sandbox="allow-scripts allow-forms allow-downloads allow-same-origin"
          :allow="permissionPolicy"
          allowfullscreen
          @load="frameLoaded = true"
        />
      </div>
      <a-alert
        v-if="!launchInfo.authenticated"
        type="info"
        show-icon
        message="游客可以完整体验游戏；登录后才保存成绩、进度和经验。"
      />
      <a-alert
        v-else-if="completionMessage"
        :type="completionMessage.type"
        show-icon
        :message="completionMessage.text"
      />
    </template>
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { apiGet } from '../api'

const props = withDefaults(defineProps<{ resource: any; immersive?: boolean }>(), {
  immersive: false
})
const emit = defineEmits(['complete'])
const loading = ref(false)
const errorText = ref('')
const launchInfo = ref<any>(null)
const gameFrame = ref<HTMLIFrameElement | null>(null)
const frameLoaded = ref(false)
const progress = ref(0)
const completionMessage = ref<any>(null)

const frameStyle = computed(() => {
  const viewport = launchInfo.value?.viewport || { width: 1280, height: 720 }
  return { aspectRatio: `${viewport.width} / ${viewport.height}` }
})

const permissionPolicy = computed(() => {
  const permissions = launchInfo.value?.permissions || {}
  const values = ['fullscreen']
  if (permissions.camera) values.push('camera')
  if (permissions.microphone) values.push('microphone')
  return values.join('; ')
})

onMounted(() => {
  window.addEventListener('message', handleGameMessage)
  loadGame()
})

onBeforeUnmount(() => window.removeEventListener('message', handleGameMessage))

async function loadGame() {
  loading.value = true
  errorText.value = ''
  progress.value = 0
  completionMessage.value = null
  try {
    launchInfo.value = await apiGet(`/api/learning/games/${props.resource.id}/launch`)
  } catch (error: any) {
    errorText.value = error?.message || '游戏加载失败'
  } finally {
    loading.value = false
  }
}

function handleGameMessage(event: MessageEvent) {
  if (!launchInfo.value || !['null', window.location.origin].includes(event.origin)) return
  if (event.source !== gameFrame.value?.contentWindow) return
  const payload = event.data || {}
  if (payload.sessionId !== launchInfo.value.sessionId || payload.nonce !== launchInfo.value.nonce) return
  if (payload.type === 'platform-game-ready') frameLoaded.value = true
  if (payload.type === 'platform-game-progress') progress.value = Math.max(progress.value, Number(payload.percent) || 0)
  if (payload.type === 'platform-game-complete') {
    progress.value = 100
    completionMessage.value = { type: 'success', text: '游戏目标已完成，正在保存成绩。' }
    emit('complete', {
      resource: props.resource,
      sessionId: payload.sessionId,
      nonce: payload.nonce,
      score: payload.score,
      durationSeconds: payload.durationSeconds,
      evidence: payload.evidence || {}
    })
  }
}
</script>

<style scoped>
.game-runtime { display: grid; gap: 14px; min-height: 480px; }
.game-loading { min-height: 440px; display: grid; place-items: center; }
.game-runtime-bar { display: grid; grid-template-columns: 1fr 220px; gap: 18px; align-items: center; }
.game-runtime-bar > div { display: grid; gap: 2px; }
.game-runtime-bar span { color: #64748b; font-size: 13px; }
.game-frame-wrap { width: 100%; min-height: 420px; max-height: 72vh; overflow: hidden; background: #fff; border: 1px solid #e2e8f0; }
iframe { width: 100%; height: 100%; min-height: 420px; border: 0; background: #fff; }
.game-runtime.immersive {
  display: flex;
  flex-direction: column;
  min-height: 0;
  height: 100%;
  gap: 10px;
}
.game-runtime.immersive .game-loading {
  min-height: 0;
  flex: 1;
}
.game-runtime.immersive .game-runtime-bar {
  flex: 0 0 auto;
  padding: 0 2px;
}
.game-runtime.immersive .game-frame-wrap {
  aspect-ratio: auto !important;
  min-height: 0;
  max-height: none;
  flex: 1;
}
.game-runtime.immersive iframe {
  min-height: 0;
}
@media (max-width: 720px) {
  .game-runtime-bar { grid-template-columns: 1fr; }
  .game-frame-wrap, iframe { min-height: 520px; }
  .game-runtime.immersive .game-frame-wrap,
  .game-runtime.immersive iframe { min-height: 0; }
}
</style>
