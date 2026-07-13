<template>
  <div class="course-center-page">
    <header class="page-heading-row">
      <div>
        <span class="page-eyebrow">结构化学习路径</span>
        <h1>课程学习</h1>
        <p>每门课程统一组织章节、视频、题组、Notebook 实验、小游戏和代码资源。</p>
      </div>
      <div class="course-total">
        <strong>{{ shownCourses.length }}</strong>
        <span>门课程</span>
      </div>
    </header>

    <div class="course-filter-bar">
      <span>课程方向</span>
      <a-segmented v-model:value="active" :options="categoryOptions" />
    </div>

    <div v-if="shownCourses.length" class="course-catalog-grid">
      <article v-for="course in shownCourses" :key="course.id" class="catalog-course-card">
        <div class="catalog-course-cover">
          <ReadOutlined />
          <span>{{ course.categoryName || '人工智能' }}</span>
        </div>
        <div class="catalog-course-body">
          <div class="course-card-topline">
            <span class="quiet-tag">{{ course.categoryName || '通用课程' }}</span>
            <span class="course-difficulty">Lv.{{ course.difficulty || 1 }}</span>
          </div>
          <h2>{{ course.title }}</h2>
          <p>{{ course.description || '围绕课程知识点完成配套学习资源，形成完整学习记录。' }}</p>
          <div class="catalog-meta">
            <span><ProfileOutlined /> {{ course.chapters?.length || 0 }} 个章节</span>
            <span><AppstoreOutlined /> {{ countResources(course) }} 项资源</span>
            <span><StarOutlined /> {{ course.totalExperience || 0 }} 经验</span>
          </div>
          <div class="course-progress-row">
            <a-progress :percent="course.progress || 0" :show-info="false" size="small" />
            <span>{{ course.progress || 0 }}%</span>
          </div>
          <div class="catalog-card-footer">
            <div class="resource-counts">
              <span>视频 {{ countType(course, 'VIDEO') }}</span>
              <span>题目 {{ countType(course, 'QUESTION') }}</span>
              <span>实验 {{ countType(course, 'LAB') }}</span>
              <span>游戏 {{ countType(course, 'GAME') }}</span>
            </div>
            <a-button type="primary" @click="$emit('open-course', course)">
              进入课程
              <ArrowRightOutlined />
            </a-button>
          </div>
        </div>
      </article>
    </div>

    <section v-else class="course-empty-state">
      <div class="empty-icon"><BookOutlined /></div>
      <h2>{{ active === 'ALL' ? '课程内容正在准备中' : '该方向暂未发布课程' }}</h2>
      <p>课程发布后将自动显示章节及其配套的视频、题目、实验、游戏和代码资源。</p>
      <a-button v-if="active !== 'ALL'" @click="active = 'ALL'">查看全部方向</a-button>
    </section>
  </div>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import {
  AppstoreOutlined,
  ArrowRightOutlined,
  BookOutlined,
  ProfileOutlined,
  ReadOutlined,
  StarOutlined
} from '@ant-design/icons-vue'

const props = defineProps<{ courses: any[]; categories: any[] }>()
defineEmits(['open-course'])
const active = ref('ALL')

const categoryOptions = computed(() => [
  { label: '全部', value: 'ALL' },
  ...props.categories.map((category) => ({ label: category.name, value: category.name }))
])

const shownCourses = computed(() => active.value === 'ALL'
  ? props.courses
  : props.courses.filter((course) => course.categoryName === active.value))

const countResources = (course: any) => (course.chapters || []).reduce(
  (sum: number, chapter: any) => sum + (chapter.resources || []).length,
  0
)

const countType = (course: any, type: string) => (course.chapters || []).reduce(
  (sum: number, chapter: any) => sum + (chapter.resources || []).filter((resource: any) => resource.type === type).length,
  0
)
</script>
