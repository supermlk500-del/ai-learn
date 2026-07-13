<template>
  <div>
    <div class="page-head admin-head">
      <div>
        <h1>{{ title }}</h1>
        <p>按课程章节维护资源，可上传本地文件后再绑定到资源记录。</p>
      </div>
      <a-space>
        <a-upload :before-upload="uploadFile" :show-upload-list="false">
          <a-button>上传本地文件</a-button>
        </a-upload>
        <a-button @click="loadResources">刷新</a-button>
        <a-button type="primary" @click="openCreate">新增资源</a-button>
      </a-space>
    </div>

    <a-alert
      v-if="uploadResult"
      class="mb16"
      type="success"
      show-icon
      :message="`文件已上传：${uploadResult.originalName}`"
      :description="`存储路径：${uploadResult.relativePath}，文件 ID：${uploadResult.id}`"
    />

    <a-table :data-source="resources" :pagination="{ pageSize: 8 }" row-key="id">
      <a-table-column title="标题" data-index="title" />
      <a-table-column title="绑定课程" data-index="course" />
      <a-table-column title="绑定章节" data-index="chapter" />
      <a-table-column title="类型" data-index="type" />
      <a-table-column v-if="isQuestionPage" title="题干" data-index="questionStem" ellipsis />
      <a-table-column v-if="isQuestionPage" title="正确答案" data-index="correctAnswer" />
      <a-table-column title="文件/入口" data-index="fileName" />
      <a-table-column title="文件ID" data-index="fileResourceId" />
      <a-table-column title="难度" data-index="difficulty" />
      <a-table-column title="奖励经验" data-index="experience" />
      <a-table-column title="操作" width="190">
        <template #default="{ record }">
          <a-space>
            <a-button @click="openEdit(record)">编辑</a-button>
            <a-popconfirm title="确定删除该资源？" @confirm="removeResource(record.id)">
              <a-button danger>删除</a-button>
            </a-popconfirm>
          </a-space>
        </template>
      </a-table-column>
    </a-table>

    <a-modal v-model:open="resourceModal" :title="editingId ? '编辑资源' : '新增资源'" @ok="saveResource">
      <a-form layout="vertical">
        <a-form-item label="绑定章节">
          <a-select v-model:value="resourceForm.chapterId" :options="chapterOptions" show-search option-filter-prop="label" />
        </a-form-item>
        <a-form-item label="资源标题"><a-input v-model:value="resourceForm.title" /></a-form-item>
        <a-form-item label="文件名/入口"><a-input v-model:value="resourceForm.fileName" /></a-form-item>
        <a-form-item label="绑定上传文件 ID">
          <a-input-number v-model:value="resourceForm.fileResourceId" :min="1" style="width: 100%" />
        </a-form-item>
        <template v-if="isQuestionPage">
          <a-form-item label="题干"><a-textarea v-model:value="resourceForm.questionStem" :rows="3" /></a-form-item>
          <a-form-item label="选项 A"><a-input v-model:value="resourceForm.optionA" /></a-form-item>
          <a-form-item label="选项 B"><a-input v-model:value="resourceForm.optionB" /></a-form-item>
          <a-form-item label="选项 C"><a-input v-model:value="resourceForm.optionC" /></a-form-item>
          <a-form-item label="选项 D"><a-input v-model:value="resourceForm.optionD" /></a-form-item>
          <a-form-item label="正确答案">
            <a-select v-model:value="resourceForm.correctAnswer" :options="answerOptions" />
          </a-form-item>
          <a-form-item label="解析"><a-textarea v-model:value="resourceForm.explanation" :rows="3" /></a-form-item>
        </template>
        <a-form-item label="难度"><a-input-number v-model:value="resourceForm.difficulty" :min="1" :max="10" style="width: 100%" /></a-form-item>
        <a-form-item label="奖励经验"><a-input-number v-model:value="resourceForm.experience" :min="0" style="width: 100%" /></a-form-item>
        <a-form-item label="排序"><a-input-number v-model:value="resourceForm.sortOrder" style="width: 100%" /></a-form-item>
      </a-form>
    </a-modal>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { message } from 'ant-design-vue'
import { apiDelete, apiGet, apiPost, apiPut, apiUpload } from '../api'

const props = defineProps<{ title: string; courses: any[] }>()
const uploadResult = ref<any>(null)
const resources = ref<any[]>([])
const resourceModal = ref(false)
const editingId = ref<number | null>(null)
const resourceForm = reactive<any>({
  chapterId: null,
  title: '',
  fileName: '',
  fileResourceId: null,
  difficulty: 1,
  experience: 0,
  sortOrder: 0,
  questionStem: '',
  optionA: '',
  optionB: '',
  optionC: '',
  optionD: '',
  correctAnswer: 'B',
  explanation: ''
})
const answerOptions = ['A', 'B', 'C', 'D'].map((item) => ({ label: item, value: item }))

const chapterOptions = computed(() => props.courses.flatMap((course) =>
  course.chapters.map((chapter: any) => ({
    label: `${course.title} / ${chapter.title}`,
    value: chapter.id
  }))
))

const endpoint = computed(() => {
  if (props.title.includes('视频')) return '/api/admin/videos'
  if (props.title.includes('题')) return '/api/admin/questions'
  if (props.title.includes('游戏')) return '/api/admin/games'
  if (props.title.includes('实验')) return '/api/admin/labs'
  if (props.title.includes('代码')) return '/api/admin/codes'
  return '/api/admin/resources'
})
const isQuestionPage = computed(() => endpoint.value === '/api/admin/questions')

async function loadResources() {
  const rows: any[] = await apiGet(endpoint.value)
  resources.value = rows.map(normalizeResource)
}

function openCreate() {
  editingId.value = null
  Object.assign(resourceForm, {
    chapterId: chapterOptions.value[0]?.value,
    title: '',
    fileName: '',
    fileResourceId: uploadResult.value?.id || null,
    difficulty: 1,
    experience: 0,
    sortOrder: 0,
    questionStem: '',
    optionA: '',
    optionB: '',
    optionC: '',
    optionD: '',
    correctAnswer: 'B',
    explanation: ''
  })
  resourceModal.value = true
}

function openEdit(record: any) {
  editingId.value = record.id
  Object.assign(resourceForm, {
    chapterId: record.chapterId,
    title: record.title,
    fileName: record.fileName,
    fileResourceId: record.fileResourceId,
    difficulty: record.difficulty,
    experience: record.experience,
    sortOrder: record.sortOrder ?? 0,
    questionStem: record.questionStem || record.title,
    optionA: record.optionA || '',
    optionB: record.optionB || '',
    optionC: record.optionC || '',
    optionD: record.optionD || '',
    correctAnswer: record.correctAnswer || 'B',
    explanation: record.explanation || ''
  })
  resourceModal.value = true
}

async function saveResource() {
  if (editingId.value) {
    await apiPut(`${endpoint.value}/${editingId.value}`, resourceForm)
  } else {
    await apiPost(endpoint.value, resourceForm)
  }
  resourceModal.value = false
  message.success(editingId.value ? '资源已更新' : '资源已新增')
  await loadResources()
}

async function removeResource(id: number) {
  await apiDelete(`${endpoint.value}/${id}`)
  message.success('资源已删除')
  await loadResources()
}

async function uploadFile(file: File) {
  const form = new FormData()
  form.append('file', file)
  form.append('fileType', inferType(file.name))
  uploadResult.value = await apiUpload('/api/files/upload', form)
  resourceForm.fileResourceId = uploadResult.value.id
  resourceForm.fileName = uploadResult.value.originalName
  message.success('文件上传成功')
  return false
}

function normalizeResource(row: any) {
  const chapterId = row.chapterId ?? row.CHAPTER_ID
  const pair = findCourseChapter(chapterId)
  return {
    id: row.id ?? row.ID,
    chapterId,
    type: row.type ?? row.TYPE,
    title: row.title ?? row.TITLE,
    fileName: row.fileName ?? row.FILE_NAME,
    fileResourceId: row.fileResourceId ?? row.FILE_RESOURCE_ID,
    difficulty: row.difficulty ?? row.DIFFICULTY,
    experience: row.experience ?? row.EXPERIENCE,
    sortOrder: row.sortOrder ?? row.SORT_ORDER,
    questionStem: row.questionStem ?? row.QUESTION_STEM,
    optionA: row.optionA ?? row.OPTION_A,
    optionB: row.optionB ?? row.OPTION_B,
    optionC: row.optionC ?? row.OPTION_C,
    optionD: row.optionD ?? row.OPTION_D,
    correctAnswer: row.correctAnswer ?? row.CORRECT_ANSWER,
    explanation: row.explanation ?? row.EXPLANATION,
    course: pair.course,
    chapter: pair.chapter
  }
}

function findCourseChapter(chapterId: number) {
  for (const course of props.courses) {
    for (const chapter of course.chapters) {
      if (chapter.id === chapterId) {
        return { course: course.title, chapter: chapter.title }
      }
    }
  }
  return { course: '-', chapter: '-' }
}

function inferType(filename: string) {
  const lower = filename.toLowerCase()
  if (lower.endsWith('.mp4')) return 'VIDEO'
  if (lower.endsWith('.ipynb')) return 'NOTEBOOK'
  if (lower.endsWith('.py')) return 'CODE'
  if (lower.endsWith('.zip')) return 'GAME_PACKAGE'
  return 'GENERAL'
}

watch(() => props.title, loadResources)
onMounted(loadResources)
</script>
