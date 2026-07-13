<template>
  <div v-if="activeCourse">
    <div class="page-head admin-head">
      <div>
        <h1>课程资源编排</h1>
        <p>当前课程：{{ activeCourse.title }}。每个章节下绑定视频、题目、Notebook 实验、游戏和代码。</p>
      </div>
      <a-space>
        <a-select
          v-model:value="activeCourseId"
          :options="courseOptions"
          style="width: 260px"
          placeholder="选择需要编排的课程"
          @change="selectCourse"
        />
        <a-button @click="loadCourse">刷新</a-button>
      </a-space>
    </div>

    <a-card v-for="chapter in activeCourse.chapters" :key="chapter.id" :title="chapter.title" class="mb16">
      <a-table :data-source="chapter.resources" :pagination="false" row-key="id" size="small">
        <a-table-column title="类型" data-index="type" />
        <a-table-column title="资源标题" data-index="title" />
        <a-table-column title="文件/入口" data-index="fileName" />
        <a-table-column title="文件ID" data-index="fileResourceId" />
        <a-table-column title="难度" data-index="difficulty" />
        <a-table-column title="经验" data-index="experience" />
        <a-table-column title="操作" width="180">
          <template #default="{ record }">
            <a-space>
              <a-button size="small" @click="openEdit(record)">编辑</a-button>
              <a-popconfirm title="确定删除该资源？" @confirm="removeResource(record.id)">
                <a-button size="small" danger>删除</a-button>
              </a-popconfirm>
            </a-space>
          </template>
        </a-table-column>
      </a-table>
      <div class="arrange-actions">
        <a-button @click="openResource(chapter.id, 'VIDEO')">添加视频</a-button>
        <a-button @click="openResource(chapter.id, 'QUESTION')">添加题目</a-button>
        <a-button @click="openResource(chapter.id, 'LAB')">添加实验</a-button>
        <a-button @click="openResource(chapter.id, 'GAME')">添加游戏</a-button>
        <a-button @click="openResource(chapter.id, 'CODE')">添加代码</a-button>
      </div>
    </a-card>

    <a-modal v-model:open="resourceModal" :title="editingId ? `编辑${typeLabel(resourceForm.type)}` : `添加${typeLabel(resourceForm.type)}`" @ok="saveResource">
      <a-form layout="vertical">
        <a-form-item label="资源标题"><a-input v-model:value="resourceForm.title" /></a-form-item>
        <a-form-item label="文件名/入口"><a-input v-model:value="resourceForm.fileName" /></a-form-item>
        <a-form-item label="绑定上传文件 ID">
          <a-input-number v-model:value="resourceForm.fileResourceId" :min="1" style="width: 100%" />
        </a-form-item>
        <template v-if="resourceForm.type === 'QUESTION'">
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
import { computed, reactive, ref, watch } from 'vue'
import { message } from 'ant-design-vue'
import { apiDelete, apiGet, apiPost, apiPut } from '../api'

const props = defineProps<{ courses: any[] }>()
const activeCourseId = ref<number | null>(props.courses[0]?.id || null)
const activeCourse = ref<any>(props.courses[0] || null)
const courseOptions = computed(() => props.courses.map((course) => ({ label: course.title, value: course.id })))
const resourceModal = ref(false)
const editingId = ref<number | null>(null)
const resourceForm = reactive<any>({
  chapterId: null,
  type: 'VIDEO',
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

watch(() => props.courses, (value) => {
  if (!value.length) {
    activeCourseId.value = null
    activeCourse.value = null
    return
  }
  const selected = value.find((course) => course.id === activeCourseId.value) || value[0]
  activeCourseId.value = selected.id
  activeCourse.value = selected
}, { deep: true })

async function selectCourse(id: number) {
  activeCourseId.value = id
  await loadCourse()
}

async function loadCourse() {
  if (!activeCourseId.value) return
  activeCourse.value = await apiGet(`/api/learning/courses/${activeCourseId.value}`)
}

function openResource(chapterId: number, type: string) {
  editingId.value = null
  Object.assign(resourceForm, {
    chapterId,
    type,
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
  resourceModal.value = true
}

function openEdit(resource: any) {
  editingId.value = resource.id
  Object.assign(resourceForm, {
    chapterId: resource.chapterId,
    type: resource.type,
    title: resource.title,
    fileName: resource.fileName,
    fileResourceId: resource.fileResourceId,
    difficulty: resource.difficulty,
    experience: resource.experience,
    sortOrder: resource.sortOrder ?? 0,
    questionStem: resource.questionStem || resource.title,
    optionA: resource.optionA || '',
    optionB: resource.optionB || '',
    optionC: resource.optionC || '',
    optionD: resource.optionD || '',
    correctAnswer: resource.correctAnswer || 'B',
    explanation: resource.explanation || ''
  })
  resourceModal.value = true
}

async function saveResource() {
  if (editingId.value) {
    await apiPut(`/api/admin/resources/${editingId.value}`, resourceForm)
  } else {
    await apiPost('/api/admin/resources', resourceForm)
  }
  resourceModal.value = false
  message.success(editingId.value ? '资源已更新' : '资源已添加')
  await loadCourse()
}

async function removeResource(id: number) {
  await apiDelete(`/api/admin/resources/${id}`)
  message.success('资源已删除')
  await loadCourse()
}

function typeLabel(type: string) {
  return ({ VIDEO: '视频', QUESTION: '题目', LAB: '实验', GAME: '游戏', CODE: '代码' } as any)[type] || '资源'
}
</script>
