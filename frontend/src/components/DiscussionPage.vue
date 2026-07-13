<template>
  <div>
    <div class="page-head">
      <div>
        <h1>学习讨论</h1>
        <p>围绕课程、实验、题目和游戏沉淀问题，游客可浏览，登录后可发帖与回复。</p>
      </div>
      <a-space>
        <a-select v-model:value="courseFilter" class="discussion-filter" placeholder="选择课程" allow-clear @change="loadTopics">
          <a-select-option v-for="course in courses" :key="course.id" :value="course.id">{{ course.title }}</a-select-option>
        </a-select>
        <a-button type="primary" @click="openComposer">发起讨论</a-button>
      </a-space>
    </div>

    <div class="discussion-layout">
      <a-card class="discussion-list" :loading="loading">
        <div
          v-for="topic in topics"
          :key="topic.id"
          class="discussion-topic"
          :class="{ active: activeTopic?.id === topic.id }"
          @click="selectTopic(topic.id)"
        >
          <div class="topic-head">
            <b>{{ topic.title }}</b>
            <a-tag v-if="topic.pinned" color="blue">置顶</a-tag>
          </div>
          <p>{{ topic.content }}</p>
          <div class="topic-meta">
            <span>{{ topic.courseTitle }}</span>
            <span>{{ topic.author }}</span>
            <span>{{ topic.replyCount }} 回复</span>
          </div>
        </div>
        <a-empty v-if="!topics.length && !loading" description="暂无讨论" />
      </a-card>

      <a-card class="discussion-detail">
        <template v-if="activeTopic">
          <div class="discussion-detail-title">
            <h2>{{ activeTopic.title }}</h2>
            <a-tag color="cyan">{{ activeTopic.courseTitle }}</a-tag>
          </div>
          <div class="topic-content">
            <div class="topic-author">{{ activeTopic.author }} · {{ activeTopic.createdAt }}</div>
            <p>{{ activeTopic.content }}</p>
          </div>
          <a-divider />
          <h3>回复</h3>
          <a-list :data-source="activeTopic.replies || []">
            <template #renderItem="{ item }">
              <a-list-item>
                <a-list-item-meta :title="`${item.author} · ${item.createdAt}`" :description="item.content" />
              </a-list-item>
            </template>
          </a-list>
          <a-textarea v-model:value="replyContent" class="reply-box" :rows="3" placeholder="写下你的思路、实验现象或解题建议" />
          <a-button type="primary" @click="submitReply">回复</a-button>
        </template>
        <a-empty v-else description="选择一个讨论主题查看详情" />
      </a-card>
    </div>

    <a-modal v-model:open="composerOpen" title="发起课程讨论" @ok="submitTopic">
      <a-form layout="vertical">
        <a-form-item label="关联课程">
          <a-select v-model:value="draft.courseId" placeholder="请选择课程">
            <a-select-option v-for="course in courses" :key="course.id" :value="course.id">{{ course.title }}</a-select-option>
          </a-select>
        </a-form-item>
        <a-form-item label="标题">
          <a-input v-model:value="draft.title" placeholder="例如：梯度下降的学习率如何判断合适？" />
        </a-form-item>
        <a-form-item label="内容">
          <a-textarea v-model:value="draft.content" :rows="5" placeholder="描述你的问题、实验现象、代码片段或思考过程" />
        </a-form-item>
      </a-form>
    </a-modal>
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { message } from 'ant-design-vue'
import { apiGet, apiPost } from '../api'

const props = defineProps<{ courses: any[]; authenticated: boolean }>()
const emit = defineEmits(['require-login'])

const loading = ref(false)
const topics = ref<any[]>([])
const activeTopic = ref<any>(null)
const courseFilter = ref<number | undefined>()
const composerOpen = ref(false)
const replyContent = ref('')
const draft = ref({ courseId: undefined as number | undefined, title: '', content: '' })

async function loadTopics() {
  loading.value = true
  try {
    const query = courseFilter.value ? `?courseId=${courseFilter.value}` : ''
    topics.value = await apiGet(`/api/discussions/topics${query}`)
    if (topics.value.length) {
      await selectTopic(activeTopic.value?.id || topics.value[0].id)
    } else {
      activeTopic.value = null
    }
  } finally {
    loading.value = false
  }
}

async function selectTopic(id: number) {
  activeTopic.value = await apiGet(`/api/discussions/topics/${id}`)
}

function openComposer() {
  if (!props.authenticated) {
    emit('require-login', '登录后才能发起课程讨论')
    return
  }
  draft.value = {
    courseId: courseFilter.value || props.courses[0]?.id,
    title: '',
    content: ''
  }
  composerOpen.value = true
}

async function submitTopic() {
  if (!props.authenticated) {
    emit('require-login', '登录后才能发起课程讨论')
    return
  }
  const created: any = await apiPost('/api/discussions/topics', draft.value)
  composerOpen.value = false
  message.success('讨论已发布')
  await loadTopics()
  await selectTopic(created.id)
}

async function submitReply() {
  if (!props.authenticated) {
    emit('require-login', '登录后才能回复讨论')
    return
  }
  if (!replyContent.value.trim() || !activeTopic.value) return
  activeTopic.value = await apiPost(`/api/discussions/topics/${activeTopic.value.id}/replies`, { content: replyContent.value })
  replyContent.value = ''
  await loadTopics()
  message.success('回复已发布')
}

onMounted(loadTopics)
</script>
