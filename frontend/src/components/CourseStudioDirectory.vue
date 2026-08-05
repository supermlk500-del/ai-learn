<template>
  <div class="studio-directory">
    <header class="studio-directory-head">
      <strong>课程目录</strong>
      <span>{{ completedResources }} / {{ totalResources }}</span>
    </header>

    <div class="studio-directory-scroll">
      <section
        v-for="(chapter, chapterIndex) in course.chapters"
        :key="chapter.id"
        class="studio-directory-chapter"
        :class="{ active: chapterContainsActiveResource(chapter) }"
      >
        <div class="studio-chapter-heading">
          <span>{{ String(chapterIndex + 1).padStart(2, '0') }}</span>
          <div class="studio-chapter-copy">
            <small>第 {{ chapterIndex + 1 }} 章</small>
            <strong>{{ chapter.title }}</strong>
          </div>
          <div class="studio-chapter-meta">
            <b>{{ chapter.progress }}%</b>
            <small>{{ completedCount(chapter) }} / {{ chapter.resources.length }}</small>
          </div>
        </div>

        <div class="studio-chapter-resources">
          <button
            v-for="resource in chapter.resources"
            :key="resource.id"
            class="studio-resource-item"
            :class="{ active: resource.id === activeResourceId, completed: resource.completed }"
            type="button"
            :disabled="resource.locked"
            @click="$emit('select', resource)"
          >
            <component :is="resourceIcon(resource.type)" />
            <span>
              <strong>{{ resource.title }}</strong>
              <small>{{ resourceStatus(resource) }}</small>
            </span>
            <CheckOutlined v-if="resource.completed" />
            <LockOutlined v-else-if="resource.locked" />
          </button>
        </div>
      </section>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import {
  CheckOutlined,
  CodeOutlined,
  ExperimentOutlined,
  FileTextOutlined,
  FormOutlined,
  LockOutlined,
  PlayCircleOutlined
} from '@ant-design/icons-vue'

const props = defineProps<{
  course: any
  activeResourceId?: number | null
}>()
const resourceTypeLabels: Record<string, string> = {
  VIDEO: '视频演示',
  GAME: '代码游戏',
  QUESTION: '关联题目',
  LAB: 'Notebook 实验',
  CODE: '代码资源'
}

defineEmits<{
  select: [resource: any]
}>()

const totalResources = computed(() =>
  (props.course?.chapters || []).reduce(
    (total: number, chapter: any) => total + (chapter.resources || []).length,
    0
  )
)

const completedResources = computed(() =>
  (props.course?.chapters || []).reduce(
    (total: number, chapter: any) => total + completedCount(chapter),
    0
  )
)

function completedCount(chapter: any) {
  return (chapter.resources || []).filter((resource: any) => resource.completed).length
}

function chapterContainsActiveResource(chapter: any) {
  return (chapter.resources || []).some((resource: any) => resource.id === props.activeResourceId)
}

function resourceIcon(type: string) {
  return {
    VIDEO: PlayCircleOutlined,
    GAME: CodeOutlined,
    QUESTION: FormOutlined,
    LAB: ExperimentOutlined,
    CODE: FileTextOutlined
  }[type] || FileTextOutlined
}

function resourceStatus(resource: any) {
  if (resource.locked) return `Lv.${resource.difficulty} 解锁`
  if (resource.completed) return '已完成'
  return resourceTypeLabels[String(resource.type || '')] || '学习资源'
}
</script>
