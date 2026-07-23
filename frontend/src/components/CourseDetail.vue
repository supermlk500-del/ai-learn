<template>
  <div v-if="course">
    <template v-if="!activeChapter">
      <section class="course-detail-overview">
        <a-button class="course-overview-back" @click="$emit('back')">
          <LeftOutlined />
          返回课程
        </a-button>
        <div class="course-overview-copy">
          <div class="course-overview-heading">
            <h1>{{ course.title }}</h1>
            <div class="course-overview-meta">
              <a-tag class="course-meta-tag">{{ course.categoryName }}</a-tag>
              <span>Lv.{{ course.difficulty }}</span>
              <span>{{ course.totalExperience }} 经验</span>
            </div>
          </div>
          <p>{{ course.description }}</p>
        </div>
        <div class="course-overview-progress">
          <div class="course-progress-label">
            <span>课程进度</span>
            <strong>{{ course.progress }}%</strong>
          </div>
          <a-progress :percent="course.progress" :show-info="false" />
          <small>{{ course.chapters.length }} 个章节</small>
        </div>
      </section>

      <nav class="chapter-route-nav" aria-label="课程章节导航">
        <button
          v-for="(chapter, index) in course.chapters"
          :key="chapter.id"
          type="button"
          class="chapter-route-item"
          @click="scrollToChapter(chapter.id)"
        >
          <span class="chapter-route-index">{{ String(index + 1).padStart(2, '0') }}</span>
          <span class="chapter-route-copy">
            <strong>{{ chapter.title }}</strong>
            <small>{{ completedCount(chapter) }} / {{ chapter.resources.length }} 个资源</small>
          </span>
          <span class="chapter-route-progress">{{ chapter.progress }}%</span>
        </button>
      </nav>

      <div class="chapter-list course-chapter-list">
        <a-card
          v-for="(chapter, index) in course.chapters"
          :id="`chapter-${chapter.id}`"
          :key="chapter.id"
          class="chapter-card course-chapter-card"
        >
          <div class="chapter-head">
            <div class="chapter-heading-copy">
              <span class="chapter-order">第 {{ index + 1 }} 章</span>
              <h2>{{ chapter.title }}</h2>
              <p>{{ chapter.description }}</p>
            </div>
            <div class="chapter-card-actions">
              <div class="chapter-inline-progress">
                <span>{{ completedCount(chapter) }} / {{ chapter.resources.length }} 个资源</span>
                <strong>{{ chapter.progress }}%</strong>
                <a-progress :percent="chapter.progress" :show-info="false" />
              </div>
              <a-button type="primary" @click="startChapter(chapter)">
                进入章节
                <ArrowRightOutlined />
              </a-button>
            </div>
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
    </template>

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
            <button class="inline-media-launch" type="button" @click="openResource(resource)">
              <span class="media-launch-icon"><PlayCircleOutlined /></span>
              <span class="media-launch-copy">
                <strong>{{ resource.title }}</strong>
                <small>进入独立视频学习页，自动记录观看进度</small>
              </span>
              <span class="media-launch-action">进入视频演示</span>
            </button>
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
            <button class="inline-media-launch" type="button" @click="openResource(resource)">
              <span class="media-launch-icon"><CodeOutlined /></span>
              <span class="media-launch-copy">
                <strong>{{ resource.title }}</strong>
                <small>进入沉浸式代码游戏，完成目标后自动保存成绩</small>
              </span>
              <span class="media-launch-action">进入代码游戏</span>
            </button>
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
      :width="activeResource?.type === 'QUESTION' ? 'min(1040px, calc(100vw - 32px))' : 620"
    >
      <div v-if="activeResource" class="resource-panel">
        <template v-if="activeResource.type === 'QUESTION'">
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
import { ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { message } from 'ant-design-vue'
import { ArrowRightOutlined, CodeOutlined, LeftOutlined, PlayCircleOutlined } from '@ant-design/icons-vue'
import QuestionSetPlayer from './QuestionSetPlayer.vue'
import { getAccessToken } from '../authStorage'

const props = defineProps<{ course: any; authenticated: boolean; initialChapterId?: number | null }>()
const emit = defineEmits(['complete', 'video-progress', 'complete-game', 'question-progress', 'launch-lab', 'back'])
const router = useRouter()
const drawerOpen = ref(false)
const activeResource = ref<any>(null)
const activeChapter = ref<any>(null)

const typeIcon = (type: string) => ({ VIDEO: '视', QUESTION: '题', LAB: '实', GAME: '游', CODE: '码' }[type] || '资')
const typeLabel = (type: string) => ({ VIDEO: '视频', QUESTION: '题组练习', LAB: 'Notebook 实验', GAME: '互动游戏', CODE: '代码资源' }[type] || type)
const actionLabel = (type: string) => ({ VIDEO: '学习', QUESTION: '答题', LAB: '进入实验', GAME: '开始游戏', CODE: '查看代码' }[type] || '查看')

function startChapter(chapter: any) {
  activeChapter.value = chapter
}

function scrollToChapter(chapterId: number) {
  document.getElementById(`chapter-${chapterId}`)?.scrollIntoView({
    behavior: 'smooth',
    block: 'start'
  })
}

watch(
  () => [props.course?.id, props.initialChapterId],
  () => {
    if (!props.course) {
      activeChapter.value = null
      return
    }
    const chapterId = Number(props.initialChapterId || activeChapter.value?.id || 0)
    if (chapterId) {
      activeChapter.value = (props.course.chapters || []).find((item: any) => item.id === chapterId) || null
    }
  },
  { immediate: true }
)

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
  if (['VIDEO', 'GAME'].includes(resource.type)) {
    const owningChapter = activeChapter.value || (props.course?.chapters || []).find((item: any) =>
      (item.resources || []).some((candidate: any) => candidate.id === resource.id)
    )
    router.push({
      name: resource.type === 'VIDEO' ? 'immersive-video' : 'immersive-game',
      params: { resourceId: resource.id },
      query: {
        courseId: String(props.course.id),
        ...(owningChapter?.id ? { chapterId: String(owningChapter.id) } : {})
      }
    })
    return
  }
  activeResource.value = resource
  drawerOpen.value = true
}

function complete(resource: any) {
  emit('complete', resource)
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
