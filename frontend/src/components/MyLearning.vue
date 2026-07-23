<template>
  <div>
    <h1>我的学习</h1>
    <p class="page-desc">按课程查看学习进度，视频、题目、实验、游戏和代码都归属到对应章节。</p>
    <a-table :data-source="rows" :pagination="false" row-key="id">
      <a-table-column title="课程名称" data-index="title" />
      <a-table-column title="当前章节" data-index="chapter" />
      <a-table-column title="课程进度">
        <template #default="{ record }"><a-progress :percent="record.progress" /></template>
      </a-table-column>
      <a-table-column title="视频" data-index="videos" />
      <a-table-column title="题目" data-index="questions" />
      <a-table-column title="实验" data-index="labs" />
      <a-table-column title="游戏" data-index="games" />
      <a-table-column title="最近学习时间" data-index="lastLearnedAt" />
      <a-table-column title="操作">
        <template #default="{ record }"><a-button type="primary" @click="$emit('open-course', record.raw)">继续学习</a-button></template>
      </a-table-column>
    </a-table>

    <div class="two-col mt16">
      <a-card title="最近完成资源">
        <a-list :data-source="progress.recentCompleted || []">
          <template #renderItem="{ item }">
            <a-list-item>
              <a-list-item-meta
                :title="`${typeLabel(item.type)}：${item.title}`"
                :description="`${item.courseTitle} / ${item.chapterTitle} · +${item.experience} 经验 · ${item.completedAt}`"
              />
            </a-list-item>
          </template>
        </a-list>
      </a-card>
      <a-card title="答题统计">
        <div class="mini-stat-grid">
          <div><span>答题次数</span><b v-counter="progress.questionAttempts || 0"></b></div>
          <div><span>答对次数</span><b v-counter="progress.correctAnswers || 0"></b></div>
          <div><span>正确率</span><b><span v-counter="progress.questionAccuracy || 0"></span>%</b></div>
          <div><span>游戏次数</span><b v-counter="progress.gameAttempts || 0"></b></div>
          <div><span>最高分</span><b v-counter="progress.bestGameScore || 0"></b></div>
        </div>
      </a-card>
    </div>

    <a-card class="mt16" title="错题复盘与最近答题">
      <a-tabs>
        <a-tab-pane key="wrong" :tab="`错题复盘 ${wrongAttempts.length}`">
          <a-empty v-if="wrongAttempts.length === 0" description="当前没有错题记录，继续保持。" />
          <a-table v-else :data-source="wrongAttempts" :pagination="{ pageSize: 5 }" row-key="id" :scroll="{ x: 980 }">
            <a-table-column title="课程/章节" width="210">
              <template #default="{ record }">
                <b>{{ record.courseTitle }}</b>
                <div class="muted-text">{{ record.chapterTitle }}</div>
              </template>
            </a-table-column>
            <a-table-column title="题目">
              <template #default="{ record }">
                <div class="question-stem">{{ record.questionStem }}</div>
                <div class="muted-text">资源：{{ record.resourceTitle }}</div>
              </template>
            </a-table-column>
            <a-table-column title="你的答案" width="120">
              <template #default="{ record }">
                <a-tag color="red">{{ answerText(record, record.submittedAnswer) }}</a-tag>
              </template>
            </a-table-column>
            <a-table-column title="正确答案" width="120">
              <template #default="{ record }">
                <a-tag color="green">{{ answerText(record, record.correctAnswer) }}</a-tag>
              </template>
            </a-table-column>
            <a-table-column title="解析" width="260">
              <template #default="{ record }">
                <span>{{ record.explanation || '暂无解析' }}</span>
              </template>
            </a-table-column>
          </a-table>
        </a-tab-pane>
        <a-tab-pane key="recent" :tab="`最近答题 ${questionAttempts.length}`">
          <a-empty v-if="questionAttempts.length === 0" description="登录后答题记录会沉淀在这里。" />
          <a-table v-else :data-source="questionAttempts" :pagination="{ pageSize: 6 }" row-key="id" :scroll="{ x: 920 }">
            <a-table-column title="题目">
              <template #default="{ record }">
                <b>{{ record.resourceTitle }}</b>
                <div class="muted-text">{{ record.courseTitle }} / {{ record.chapterTitle }}</div>
              </template>
            </a-table-column>
            <a-table-column title="结果" width="120">
              <template #default="{ record }">
                <a-tag :color="record.correct ? 'green' : 'red'">{{ record.correct ? '正确' : '错误' }}</a-tag>
              </template>
            </a-table-column>
            <a-table-column title="答案" width="220">
              <template #default="{ record }">
                <span>提交 {{ answerText(record, record.submittedAnswer) }}</span>
                <div class="muted-text">正确 {{ answerText(record, record.correctAnswer) }}</div>
              </template>
            </a-table-column>
            <a-table-column title="得分" data-index="score" width="90" />
            <a-table-column title="提交时间" data-index="createdAt" width="190" />
          </a-table>
        </a-tab-pane>
      </a-tabs>
    </a-card>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
const props = defineProps<{ courses: any[]; progress: any; questionAttempts: any[] }>()
defineEmits(['open-course'])
const count = (course: any, type: string) => course.chapters.reduce((sum: number, chapter: any) => sum + chapter.resources.filter((resource: any) => resource.type === type && resource.completed).length, 0)
const total = (course: any, type: string) => course.chapters.reduce((sum: number, chapter: any) => sum + chapter.resources.filter((resource: any) => resource.type === type).length, 0)
const typeLabel = (type: string) => ({ VIDEO: '视频', QUESTION: '题目', LAB: '实验', GAME: '游戏', CODE: '代码' } as any)[type] || type
const questionAttempts = computed(() => props.questionAttempts || [])
const wrongAttempts = computed(() => questionAttempts.value.filter((attempt: any) => !attempt.correct))
const rows = computed(() => props.courses.map((course) => ({
  id: course.id,
  title: course.title,
  chapter: currentChapter(course),
  progress: course.progress,
  videos: `${count(course, 'VIDEO')}/${total(course, 'VIDEO')}`,
  questions: `${count(course, 'QUESTION')}/${total(course, 'QUESTION')}`,
  labs: `${count(course, 'LAB')}/${total(course, 'LAB')}`,
  games: `${count(course, 'GAME')}/${total(course, 'GAME')}`,
  lastLearnedAt: lastLearnedAt(course),
  raw: course
})))

function currentChapter(course: any) {
  const chapters = course.chapters || []
  const active = chapters.find((chapter: any) => chapter.resources.some((resource: any) => resource.lastLearnedAt))
  return active?.title || chapters[0]?.title || '-'
}

function lastLearnedAt(course: any) {
  const times = (course.chapters || [])
    .flatMap((chapter: any) => chapter.resources || [])
    .map((resource: any) => resource.lastLearnedAt)
    .filter(Boolean)
    .sort()
  return times.length ? times[times.length - 1] : '-'
}

function answerText(record: any, key: string) {
  if (!key) return '-'
  const option = record.options?.[key]
  return option ? `${key}. ${option}` : key
}
</script>
