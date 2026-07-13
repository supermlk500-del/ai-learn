<template>
  <div>
    <div class="page-head admin-head">
      <div>
        <h1>分类课程管理</h1>
        <p>维护技术分类、课程和章节，资源在“课程资源编排”中绑定到章节。</p>
      </div>
      <a-space>
        <a-button @click="loadData">刷新</a-button>
        <a-button type="primary" @click="openCategory">新增分类</a-button>
        <a-button type="primary" @click="openCourse">新增课程</a-button>
      </a-space>
    </div>

    <div class="admin-course-layout">
      <a-card title="技术分类">
        <a-table :data-source="categoryRows" :pagination="false" row-key="id" size="small">
          <a-table-column title="名称" data-index="name" />
          <a-table-column title="解锁等级" data-index="levelRequired" />
          <a-table-column title="操作" width="120">
            <template #default="{ record }">
              <a-space>
                <a-button size="small" @click="openCategory(record)">编辑</a-button>
                <a-popconfirm title="确定删除该分类？" @confirm="removeCategory(record.id)">
                  <a-button size="small" danger>删</a-button>
                </a-popconfirm>
              </a-space>
            </template>
          </a-table-column>
        </a-table>
      </a-card>

      <a-card title="课程与章节">
        <a-collapse accordion>
          <a-collapse-panel v-for="course in courseRows" :key="course.id" :header="`${course.title} · ${course.categoryName}`">
            <div class="admin-inline-actions">
              <a-space>
                <a-tag color="blue">Lv.{{ course.difficulty }}</a-tag>
                <a-tag color="green">总经验 {{ course.totalExperience }}</a-tag>
              </a-space>
              <a-space>
                <a-button size="small" @click="openChapter(course.id)">新增章节</a-button>
                <a-button size="small" @click="openCourse(course)">编辑课程</a-button>
                <a-popconfirm title="删除课程会同时删除章节和资源，确定？" @confirm="removeCourse(course.id)">
                  <a-button size="small" danger>删除课程</a-button>
                </a-popconfirm>
              </a-space>
            </div>
            <a-table :data-source="course.chapters || []" :pagination="false" row-key="id" size="small" class="mt16">
              <a-table-column title="章节编码" data-index="chapterCode" width="150" />
              <a-table-column title="章节" data-index="title" />
              <a-table-column title="资源数">
                <template #default="{ record }">{{ record.resources?.length || 0 }}</template>
              </a-table-column>
              <a-table-column title="进度">
                <template #default="{ record }"><a-progress :percent="record.progress || 0" size="small" /></template>
              </a-table-column>
              <a-table-column title="操作" width="160">
                <template #default="{ record }">
                  <a-space>
                    <a-button size="small" @click="openChapter(course.id, record)">编辑</a-button>
                    <a-popconfirm title="删除章节会同时删除资源，确定？" @confirm="removeChapter(record.id)">
                      <a-button size="small" danger>删除</a-button>
                    </a-popconfirm>
                  </a-space>
                </template>
              </a-table-column>
            </a-table>
          </a-collapse-panel>
        </a-collapse>
      </a-card>
    </div>

    <a-modal v-model:open="categoryModal" :title="categoryForm.id ? '编辑分类' : '新增分类'" @ok="saveCategory">
      <a-form layout="vertical">
        <a-form-item label="分类名称"><a-input v-model:value="categoryForm.name" /></a-form-item>
        <a-form-item label="解锁等级"><a-input-number v-model:value="categoryForm.levelRequired" :min="1" :max="10" style="width: 100%" /></a-form-item>
        <a-form-item label="排序"><a-input-number v-model:value="categoryForm.sortOrder" style="width: 100%" /></a-form-item>
      </a-form>
    </a-modal>

    <a-modal v-model:open="courseModal" :title="courseForm.id ? '编辑课程' : '新增课程'" @ok="saveCourse" width="680px">
      <a-form layout="vertical">
        <a-form-item label="课程编码" required><a-input v-model:value="courseForm.courseCode" placeholder="例如 ML-LR" /></a-form-item>
        <a-form-item label="技术分类">
          <a-select v-model:value="courseForm.categoryId" :options="categoryOptions" />
        </a-form-item>
        <a-form-item label="课程标题"><a-input v-model:value="courseForm.title" /></a-form-item>
        <a-form-item label="课程说明"><a-textarea v-model:value="courseForm.description" :rows="3" /></a-form-item>
        <a-form-item label="难度"><a-input-number v-model:value="courseForm.difficulty" :min="1" :max="10" style="width: 100%" /></a-form-item>
        <a-form-item label="总经验"><a-input-number v-model:value="courseForm.totalExperience" :min="0" style="width: 100%" /></a-form-item>
        <a-form-item label="排序"><a-input-number v-model:value="courseForm.sortOrder" style="width: 100%" /></a-form-item>
      </a-form>
    </a-modal>

    <a-modal v-model:open="chapterModal" :title="chapterForm.id ? '编辑章节' : '新增章节'" @ok="saveChapter">
      <a-form layout="vertical">
        <a-form-item label="章节编码" required><a-input v-model:value="chapterForm.chapterCode" placeholder="例如 ML-LR-01" /></a-form-item>
        <a-form-item label="章节标题"><a-input v-model:value="chapterForm.title" /></a-form-item>
        <a-form-item label="章节说明"><a-textarea v-model:value="chapterForm.description" :rows="3" /></a-form-item>
        <a-form-item label="排序"><a-input-number v-model:value="chapterForm.sortOrder" style="width: 100%" /></a-form-item>
      </a-form>
    </a-modal>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { message } from 'ant-design-vue'
import { apiDelete, apiGet, apiPost, apiPut } from '../api'

const props = defineProps<{ courses: any[]; categories: any[] }>()

const categoryRows = ref<any[]>([])
const courseRows = ref<any[]>([])
const categoryModal = ref(false)
const courseModal = ref(false)
const chapterModal = ref(false)

const categoryForm = reactive<any>({ id: null, name: '', levelRequired: 1, sortOrder: 0 })
const courseForm = reactive<any>({ id: null, courseCode: '', categoryId: null, title: '', description: '', difficulty: 1, totalExperience: 0, sortOrder: 0 })
const chapterForm = reactive<any>({ id: null, chapterCode: '', courseId: null, title: '', description: '', sortOrder: 0 })

const categoryOptions = computed(() => categoryRows.value.map((item) => ({ label: item.name, value: item.id })))

async function loadData() {
  categoryRows.value = normalizeRows(await apiGet('/api/admin/categories'))
  const adminCourses: any = await apiGet('/api/admin/courses')
  courseRows.value = Array.isArray(adminCourses) ? adminCourses : props.courses
}

function openCategory(row?: any) {
  Object.assign(categoryForm, {
    id: row?.id || null,
    name: row?.name || '',
    levelRequired: row?.levelRequired || 1,
    sortOrder: row?.sortOrder || 0
  })
  categoryModal.value = true
}

async function saveCategory() {
  if (categoryForm.id) {
    await apiPut(`/api/admin/categories/${categoryForm.id}`, categoryForm)
  } else {
    await apiPost('/api/admin/categories', categoryForm)
  }
  categoryModal.value = false
  message.success('分类已保存')
  await loadData()
}

async function removeCategory(id: number) {
  await apiDelete(`/api/admin/categories/${id}`)
  message.success('分类已删除')
  await loadData()
}

function openCourse(row?: any) {
  Object.assign(courseForm, {
    id: row?.id || null,
    courseCode: row?.courseCode || '',
    categoryId: row?.categoryId || categoryRows.value[0]?.id,
    title: row?.title || '',
    description: row?.description || '',
    difficulty: row?.difficulty || 1,
    totalExperience: row?.totalExperience || 0,
    sortOrder: row?.sortOrder || 0
  })
  courseModal.value = true
}

async function saveCourse() {
  if (courseForm.id) {
    await apiPut(`/api/admin/courses/${courseForm.id}`, courseForm)
  } else {
    await apiPost('/api/admin/courses', courseForm)
  }
  courseModal.value = false
  message.success('课程已保存')
  await loadData()
}

async function removeCourse(id: number) {
  await apiDelete(`/api/admin/courses/${id}`)
  message.success('课程已删除')
  await loadData()
}

function openChapter(courseId: number, row?: any) {
  Object.assign(chapterForm, {
    id: row?.id || null,
    chapterCode: row?.chapterCode || '',
    courseId,
    title: row?.title || '',
    description: row?.description || '',
    sortOrder: row?.sortOrder || 0
  })
  chapterModal.value = true
}

async function saveChapter() {
  if (chapterForm.id) {
    await apiPut(`/api/admin/chapters/${chapterForm.id}`, chapterForm)
  } else {
    await apiPost('/api/admin/chapters', chapterForm)
  }
  chapterModal.value = false
  message.success('章节已保存')
  await loadData()
}

async function removeChapter(id: number) {
  await apiDelete(`/api/admin/chapters/${id}`)
  message.success('章节已删除')
  await loadData()
}

function normalizeRows(rows: any[]) {
  return rows.map((row) => ({
    id: row.id ?? row.ID,
    name: row.name ?? row.NAME,
    levelRequired: row.levelRequired ?? row.LEVEL_REQUIRED,
    sortOrder: row.sortOrder ?? row.SORT_ORDER
  }))
}

onMounted(loadData)
</script>
